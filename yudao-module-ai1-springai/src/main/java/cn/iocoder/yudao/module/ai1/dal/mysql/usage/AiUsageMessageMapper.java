package cn.iocoder.yudao.module.ai1.dal.mysql.usage;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

/**
 * AI 用量分析 Mapper：消息侧
 *
 * 只读聚合，以会话消息为主表；请求侧见 {@link AiUsageMapper}
 *
 * @author 芋道源码
 */
@Mapper
public interface AiUsageMessageMapper extends BaseMapperX<AiSessionMessageDO> {

    // ========== 用量分析：消息数（用户与助手消息合计，不含上下文摘要），关联会话，排除已删除的会话与消息 ==========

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
        queryWrapper.in(AiSessionMessageDO::getRole, AiSessionMessageRoleEnum.NORMAL_ROLES);
        queryWrapper.isNull(AiSessionDO::getParentSessionId); // 子 Agent 会话的消息不计入：消息数只统计用户会话；子会话的模型请求仍按请求日志计入用量
        queryWrapper.eqIfPresent(AiSessionDO::getAgentId, reqVO.getAgentId())
                .eqIfPresent(AiSessionDO::getUserId, reqVO.getUserId())
                .eqIfPresent(AiSessionMessageDO::getModelId, reqVO.getModelId())
                .betweenIfPresent(AiSessionMessageDO::getCreateTime, reqVO.getBeginTime());
        return queryWrapper;
    }

}
