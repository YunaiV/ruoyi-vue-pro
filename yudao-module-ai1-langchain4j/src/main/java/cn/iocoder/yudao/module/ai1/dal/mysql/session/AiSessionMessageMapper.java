package cn.iocoder.yudao.module.ai1.dal.mysql.session;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 会话消息 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSessionMessageMapper extends BaseMapperX<AiSessionMessageDO> {

    /**
     * 会话消息数的统计列：会话编号、消息条数
     */
    String SESSION_MESSAGE_COUNT_COLUMNS = "session_id, COUNT(*) AS message_count";

    default PageResult<AiSessionMessageDO> selectPage(AiSessionMessagePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, reqVO.getSessionId())
                .orderByDesc(AiSessionMessageDO::getId));
    }

    default List<AiSessionMessageDO> selectListBySessionId(Long sessionId) {
        return selectList(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .orderByAsc(AiSessionMessageDO::getId));
    }

    default List<Long> selectIdListBySessionIdAndRoleAndStatus(Long sessionId, String role, Integer status) {
        return convertList(selectList(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .select(AiSessionMessageDO::getId)
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .eq(AiSessionMessageDO::getRole, role)
                .eq(AiSessionMessageDO::getStatus, status)
                .orderByAsc(AiSessionMessageDO::getId)), AiSessionMessageDO::getId);
    }

    /**
     * 查询会话中指定状态的消息编号，包含已逻辑删除的消息：只用于已删除的会话（消息随会话逻辑删除，停止是异步的），
     * 沙箱回收、目录清理前判断其回复是否仍在执行
     */
    @Select("SELECT id FROM ai1_session_message WHERE session_id = #{sessionId} AND status = #{status}")
    List<Long> selectIdListBySessionIdAndStatusIgnoreDeleted(@Param("sessionId") Long sessionId, @Param("status") Integer status);

    /**
     * 锁定读取会话中指定角色、状态的消息编号：读取最新提交的数据，需要在事务中调用
     */
    default List<Long> selectIdListBySessionIdAndRoleAndStatusForUpdate(Long sessionId, String role, Integer status) {
        return convertList(selectListForUpdate(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .select(AiSessionMessageDO::getId)
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .eq(AiSessionMessageDO::getRole, role)
                .eq(AiSessionMessageDO::getStatus, status)
                .orderByAsc(AiSessionMessageDO::getId)), AiSessionMessageDO::getId);
    }

    /**
     * 获得会话中编号在 (minId, maxId) 之间的全部普通消息，不含上下文摘要，按编号升序
     */
    default List<AiSessionMessageDO> selectNormalListBySessionIdAndIdBetween(Long sessionId, Long minId, Long maxId) {
        return selectList(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .in(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.NORMAL_ROLES)
                .gt(AiSessionMessageDO::getId, minId)
                .lt(AiSessionMessageDO::getId, maxId)
                .orderByAsc(AiSessionMessageDO::getId));
    }

    /**
     * 获得会话中编号小于 maxId 的最后一条 user 消息
     */
    default AiSessionMessageDO selectLastUserBySessionIdAndIdLt(Long sessionId, Long maxId) {
        return selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .eq(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.USER.getRole())
                .lt(AiSessionMessageDO::getId, maxId)
                .orderByDesc(AiSessionMessageDO::getId));
    }

    /**
     * 获得会话最新的一条上下文摘要：只落成功的摘要，按编号倒序取第一条
     */
    default AiSessionMessageDO selectLatestCompactSummaryBySessionId(Long sessionId) {
        return selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .eq(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.SUMMARY.getRole())
                .eq(AiSessionMessageDO::getStatus, AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .orderByDesc(AiSessionMessageDO::getId));
    }

    /**
     * 按请求编号获得会话的上下文摘要，用于摘要落库的幂等判断
     */
    default AiSessionMessageDO selectCompactSummaryBySessionIdAndRequestId(Long sessionId, String requestId) {
        return selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .eq(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.SUMMARY.getRole())
                .eq(AiSessionMessageDO::getRequestId, requestId)
                .orderByDesc(AiSessionMessageDO::getId));
    }

    /**
     * 获得会话中编号大于 id 的第一条指定角色的消息，不限状态
     */
    default AiSessionMessageDO selectFirstBySessionIdAndRoleAndIdGt(Long sessionId, String role, Long id) {
        return selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .eq(AiSessionMessageDO::getRole, role)
                .gt(AiSessionMessageDO::getId, id)
                .orderByAsc(AiSessionMessageDO::getId));
    }

    default AiSessionMessageDO selectFirstBySessionIdsAndStatusAndIdGt(Collection<Long> sessionIds, Integer status, Long id) {
        return selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .in(AiSessionMessageDO::getSessionId, sessionIds)
                .eq(AiSessionMessageDO::getStatus, status)
                .gt(AiSessionMessageDO::getId, id)
                .orderByAsc(AiSessionMessageDO::getId));
    }

    /**
     * 获得多个会话中，编号在 (minId, maxId) 之间的指定状态普通消息（不含上下文摘要），按编号升序取前 limit 条；maxId 为空时不限上界
     */
    default List<AiSessionMessageDO> selectListBySessionIdsAndStatusAndIdBetween(Collection<Long> sessionIds, Integer status,
                                                                                    Long minId, Long maxId, Integer limit) {
        return selectListLimitN(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .in(AiSessionMessageDO::getSessionId, sessionIds)
                .in(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.NORMAL_ROLES)
                .eq(AiSessionMessageDO::getStatus, status)
                .gt(AiSessionMessageDO::getId, minId)
                .lt(maxId != null, AiSessionMessageDO::getId, maxId)
                .orderByAsc(AiSessionMessageDO::getId), limit);
    }

    /**
     * 获得多个会话中指定状态的最大普通消息编号（不含上下文摘要）；没有时返回空
     */
    default Long selectMaxIdBySessionIdsAndStatus(Collection<Long> sessionIds, Integer status) {
        AiSessionMessageDO message = selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .select(AiSessionMessageDO::getId)
                .in(AiSessionMessageDO::getSessionId, sessionIds)
                .in(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.NORMAL_ROLES)
                .eq(AiSessionMessageDO::getStatus, status)
                .orderByDesc(AiSessionMessageDO::getId));
        return message != null ? message.getId() : null;
    }

    default List<AiSessionMessageDO> selectListBySessionIdsAndRole(Collection<Long> sessionIds, String role) {
        return selectList(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .in(AiSessionMessageDO::getSessionId, sessionIds)
                .eq(AiSessionMessageDO::getRole, role)
                .orderByAsc(AiSessionMessageDO::getId));
    }

    /**
     * 获得会话的普通消息数，不含上下文摘要
     */
    default Long selectCountBySessionId(Long sessionId) {
        return selectCount(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .in(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.NORMAL_ROLES));
    }

    /**
     * 按会话分组统计普通消息数，不含上下文摘要；没有消息的会话不在结果中
     *
     * @param sessionIds 会话编号集合，不能为空
     * @return 会话编号 => 普通消息数
     */
    default Map<Long, Long> selectCountMapBySessionIds(Collection<Long> sessionIds) {
        QueryWrapperX<AiSessionMessageDO> queryWrapper = new QueryWrapperX<>();
        queryWrapper.select(SESSION_MESSAGE_COUNT_COLUMNS);
        queryWrapper.in("session_id", sessionIds);
        queryWrapper.in("role", AiSessionMessageRoleEnum.NORMAL_ROLES);
        queryWrapper.groupBy("session_id");
        // 计数的返回类型随数据库而异（如 Long、BigDecimal），统一按 Long 读取
        return convertMap(selectMaps(queryWrapper), row -> MapUtil.getLong(row, "session_id"),
                row -> MapUtil.getLong(row, "message_count"));
    }

    /**
     * 按「编号 + 原状态」更新：原状态已变化时不更新，避免覆盖其他执行方已回填的终态
     *
     * @return 影响行数
     */
    default int updateByIdAndStatus(Long id, Integer whereStatus, AiSessionMessageDO updateObj) {
        return update(updateObj, new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getId, id)
                .eq(AiSessionMessageDO::getStatus, whereStatus));
    }

    /**
     * 取得助手消息的行锁，持有到事务提交；只匹配指定会话下仍为原状态的消息，不改任何字段
     *
     * 与 {@link #updateByIdAndStatus} 是同一行上的条件更新，互相串行：对方先提交则这里匹配不到；这里先取得行锁，则对方等到本事务提交后才执行。
     * 更新语句是当前读，不受事务快照影响；按「匹配行数」判断，MySQL 驱动需保持默认的 useAffectedRows=false
     *
     * @return 匹配行数；为 0 表示消息不存在、不属于该会话，或原状态已变化
     */
    default int updateForLockByIdAndSessionIdAndStatus(Long id, Long sessionId, Integer whereStatus) {
        return update(new LambdaUpdateWrapper<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getId, id)
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .eq(AiSessionMessageDO::getStatus, whereStatus)
                .setSql("update_time = update_time"));
    }

    default int deleteListBySessionIds(Collection<Long> sessionIds) {
        return delete(new LambdaQueryWrapperX<AiSessionMessageDO>().in(AiSessionMessageDO::getSessionId, sessionIds));
    }

}
