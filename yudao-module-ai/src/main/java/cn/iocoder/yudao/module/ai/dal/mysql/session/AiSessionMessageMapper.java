package cn.iocoder.yudao.module.ai.dal.mysql.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.message.AiSessionMessagePageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * AI 会话消息 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSessionMessageMapper extends BaseMapperX<AiSessionMessageDO> {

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

    // ========== 用量分析：消息数（用户与助手消息合计），关联会话，排除已删除的会话与消息 ==========

    /**
     * 获得消息数汇总
     */
    default Long selectUsageCount(AiUsageReqVO reqVO) {
        return selectJoinCount(buildUsageQueryWrapper(reqVO));
    }

    /**
     * 获得消息数趋势：按日分组，hour 为 true 时按日期加小时分组；只返回有消息的时间点
     */
    default List<Map<String, Object>> selectUsageTrendMapList(AiUsageReqVO reqVO, boolean hour) {
        String dateColumn = SqlDialectUtils.castDateText("t.create_time");
        String hourColumn = SqlDialectUtils.hour("t.create_time");
        MPJLambdaWrapperX<AiSessionMessageDO> queryWrapper = buildUsageQueryWrapper(reqVO);
        queryWrapper.select(dateColumn + " AS stat_date", (hour ? hourColumn : "0") + " AS stat_hour",
                "COUNT(*) AS message_count");
        queryWrapper.groupBy(dateColumn);
        queryWrapper.groupBy(hour, hourColumn);
        return selectJoinMaps(queryWrapper);
    }

    /**
     * 获得消息数明细：按维度分组，返回消息数与最后消息时间；分组值为空的消息（如用户消息没有模型）不计入
     *
     * @param dimension 用户、Agent、模型或日期，见 {@link AiUsageReqVO#DIMENSION_USER} 等
     */
    default List<Map<String, Object>> selectUsageGroupMapList(AiUsageReqVO reqVO, String dimension) {
        String keyColumn;
        switch (dimension) {
            case AiUsageReqVO.DIMENSION_AGENT:
                keyColumn = "t1.agent_id";
                break;
            case AiUsageReqVO.DIMENSION_MODEL:
                keyColumn = "t.model_id";
                break;
            case AiUsageReqVO.DIMENSION_DATE:
                keyColumn = SqlDialectUtils.castDateText("t.create_time");
                break;
            default:
                keyColumn = "t1.user_id";
        }
        MPJLambdaWrapperX<AiSessionMessageDO> queryWrapper = buildUsageQueryWrapper(reqVO);
        queryWrapper.select(keyColumn + " AS group_key", "COUNT(*) AS message_count", "MAX(t.create_time) AS last_time");
        queryWrapper.isNotNull(keyColumn);
        queryWrapper.groupBy(keyColumn);
        return selectJoinMaps(queryWrapper);
    }

    /**
     * 用量分析的消息侧筛选：主表 t 为消息、关联表 t1 为会话；Agent、用户按会话，模型、时间按消息
     */
    default MPJLambdaWrapperX<AiSessionMessageDO> buildUsageQueryWrapper(AiUsageReqVO reqVO) {
        MPJLambdaWrapperX<AiSessionMessageDO> queryWrapper = new MPJLambdaWrapperX<>();
        queryWrapper.innerJoin(AiSessionDO.class, AiSessionDO::getId, AiSessionMessageDO::getSessionId);
        queryWrapper.eqIfPresent(AiSessionDO::getAgentId, reqVO.getAgentId())
                .eqIfPresent(AiSessionDO::getUserId, reqVO.getUserId())
                .eqIfPresent(AiSessionMessageDO::getModelId, reqVO.getModelId())
                .betweenIfPresent(AiSessionMessageDO::getCreateTime, reqVO.getBeginTime());
        return queryWrapper;
    }

}
