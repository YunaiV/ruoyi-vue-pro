package cn.iocoder.yudao.module.ai1.dal.mysql.session;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import org.apache.ibatis.annotations.Mapper;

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

    default List<AiSessionMessageDO> selectListBySessionIdAndIdLessThan(Long sessionId, Long id, Integer limit) {
        return selectListLimitN(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .eq(AiSessionMessageDO::getSessionId, sessionId)
                .lt(AiSessionMessageDO::getId, id)
                .orderByDesc(AiSessionMessageDO::getId), limit);
    }

    default AiSessionMessageDO selectFirstBySessionIdsAndStatusAndIdGt(Collection<Long> sessionIds, Integer status, Long id) {
        return selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .in(AiSessionMessageDO::getSessionId, sessionIds)
                .eq(AiSessionMessageDO::getStatus, status)
                .gt(AiSessionMessageDO::getId, id)
                .orderByAsc(AiSessionMessageDO::getId));
    }

    /**
     * 获得多个会话中，编号在 (minId, maxId) 之间的指定状态消息，按编号升序取前 limit 条；maxId 为空时不限上界
     */
    default List<AiSessionMessageDO> selectListBySessionIdsAndStatusAndIdBetween(Collection<Long> sessionIds, Integer status,
                                                                                    Long minId, Long maxId, Integer limit) {
        return selectListLimitN(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .in(AiSessionMessageDO::getSessionId, sessionIds)
                .eq(AiSessionMessageDO::getStatus, status)
                .gt(AiSessionMessageDO::getId, minId)
                .lt(maxId != null, AiSessionMessageDO::getId, maxId)
                .orderByAsc(AiSessionMessageDO::getId), limit);
    }

    /**
     * 获得多个会话中指定状态的最大消息编号；没有时返回空
     */
    default Long selectMaxIdBySessionIdsAndStatus(Collection<Long> sessionIds, Integer status) {
        AiSessionMessageDO message = selectFirstOne(new LambdaQueryWrapperX<AiSessionMessageDO>()
                .select(AiSessionMessageDO::getId)
                .in(AiSessionMessageDO::getSessionId, sessionIds)
                .eq(AiSessionMessageDO::getStatus, status)
                .orderByDesc(AiSessionMessageDO::getId));
        return message != null ? message.getId() : null;
    }

    default Long selectCountBySessionId(Long sessionId) {
        return selectCount(AiSessionMessageDO::getSessionId, sessionId);
    }

    /**
     * 按会话分组统计消息数；没有消息的会话不在结果中
     *
     * @param sessionIds 会话编号集合，不能为空
     * @return 会话编号 => 消息数
     */
    default Map<Long, Long> selectCountMapBySessionIds(Collection<Long> sessionIds) {
        QueryWrapperX<AiSessionMessageDO> queryWrapper = new QueryWrapperX<>();
        queryWrapper.select(SESSION_MESSAGE_COUNT_COLUMNS);
        queryWrapper.in("session_id", sessionIds);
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

    default int deleteBySessionIds(Collection<Long> sessionIds) {
        return delete(new LambdaQueryWrapperX<AiSessionMessageDO>().in(AiSessionMessageDO::getSessionId, sessionIds));
    }

}
