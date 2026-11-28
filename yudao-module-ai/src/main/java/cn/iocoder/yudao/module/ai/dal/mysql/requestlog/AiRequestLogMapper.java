package cn.iocoder.yudao.module.ai.dal.mysql.requestlog;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogStatisticsRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

/**
 * AI 请求日志 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiRequestLogMapper extends BaseMapperX<AiRequestLogDO> {

    /**
     * 请求统计列：请求数、成功 / 失败 / 取消数、已知 Token 合计、用量已知条数
     *
     * 合计 Token 只在输入、输出都已知时落库，因此 total_tokens 非空即用量已知
     */
    String REQUEST_COLUMNS = "COUNT(*) AS request_count, "
            + "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.SUCCESS.getStatus() + " THEN 1 ELSE 0 END) AS success_count, "
            + "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.FAIL.getStatus() + " THEN 1 ELSE 0 END) AS fail_count, "
            + "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.CANCEL.getStatus() + " THEN 1 ELSE 0 END) AS cancel_count, "
            + "SUM(input_tokens) AS input_tokens, SUM(output_tokens) AS output_tokens, "
            + "SUM(total_tokens) AS total_tokens, COUNT(total_tokens) AS known_usage_count";

    /**
     * 用量分析的请求列：在请求统计列基础上，增加成功请求的平均耗时、产生模型请求的去重会话数
     */
    String USAGE_REQUEST_COLUMNS = REQUEST_COLUMNS + ", "
            + "AVG(CASE WHEN status = " + AiRequestLogStatusEnum.SUCCESS.getStatus() + " THEN duration END) AS avg_duration, "
            + "COUNT(DISTINCT session_id) AS session_count";

    default PageResult<AiRequestLogDO> selectPage(AiRequestLogPageReqVO reqVO) {
        return selectPage(reqVO, buildQueryWrapper(reqVO).orderByDesc("id"));
    }

    default AiRequestLogStatisticsRespVO selectStatistics(AiRequestLogPageReqVO reqVO) {
        // SQL 聚合查询：与分页使用相同的筛选条件
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildQueryWrapper(reqVO);
        queryWrapper.select(REQUEST_COLUMNS);
        // 转换数据：计数没有记录时为 0；SUM 没有已知值时为 null
        Map<String, Object> result = CollUtil.getFirst(selectMaps(queryWrapper));
        Long requestCount = MapUtil.getLong(result, "request_count", 0L);
        Long knownUsageCount = MapUtil.getLong(result, "known_usage_count", 0L);
        return new AiRequestLogStatisticsRespVO()
                .setRequestCount(requestCount)
                .setSuccessCount(MapUtil.getLong(result, "success_count", 0L))
                .setFailCount(MapUtil.getLong(result, "fail_count", 0L))
                .setCancelCount(MapUtil.getLong(result, "cancel_count", 0L))
                .setInputTokens(MapUtil.getLong(result, "input_tokens"))
                .setOutputTokens(MapUtil.getLong(result, "output_tokens"))
                .setTotalTokens(MapUtil.getLong(result, "total_tokens"))
                .setKnownUsageCount(knownUsageCount)
                .setUnknownUsageCount(requestCount - knownUsageCount);
    }

    /**
     * 用量分析的请求侧汇总：只取对话业务类型，按 begin_time 过滤；平均耗时只算成功记录；
     * 活跃用户、会话数为产生模型请求的去重 user_id、session_id
     */
    default Map<String, Object> selectUsageSummaryMap(AiUsageReqVO reqVO) {
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildUsageQueryWrapper(reqVO);
        queryWrapper.select(USAGE_REQUEST_COLUMNS, "COUNT(DISTINCT user_id) AS active_user_count");
        return CollUtil.getFirst(selectMaps(queryWrapper));
    }

    /**
     * 用量分析的请求侧趋势：按日分组，hour 为 true 时按日期加小时分组；只返回有请求的时间点，补零由调用方完成
     */
    default List<Map<String, Object>> selectUsageTrendMapList(AiUsageReqVO reqVO, boolean hour) {
        String dateColumn = SqlDialectUtils.castDateText("begin_time");
        String hourColumn = SqlDialectUtils.hour("begin_time");
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildUsageQueryWrapper(reqVO);
        queryWrapper.select(dateColumn + " AS stat_date", (hour ? hourColumn : "0") + " AS stat_hour",
                USAGE_REQUEST_COLUMNS, "COUNT(DISTINCT user_id) AS active_user_count")
                .groupBy(dateColumn)
                .groupBy(hour, hourColumn);
        return selectMaps(queryWrapper);
    }

    /**
     * 用量分析的请求侧明细：按维度 GROUP BY
     *
     * @param dimension 用户、Agent、模型或日期，见 {@link AiUsageReqVO#DIMENSION_USER} 等
     */
    default List<Map<String, Object>> selectUsageGroupMapList(AiUsageReqVO reqVO, String dimension) {
        String keyColumn;
        switch (dimension) {
            case AiUsageReqVO.DIMENSION_AGENT:
                keyColumn = "agent_id";
                break;
            case AiUsageReqVO.DIMENSION_MODEL:
                keyColumn = "model_id";
                break;
            case AiUsageReqVO.DIMENSION_DATE:
                keyColumn = SqlDialectUtils.castDateText("begin_time");
                break;
            default:
                keyColumn = "user_id";
        }
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildUsageQueryWrapper(reqVO);
        queryWrapper.select(keyColumn + " AS group_key", USAGE_REQUEST_COLUMNS, "MAX(begin_time) AS last_time")
                .groupBy(keyColumn);
        if (!AiUsageReqVO.DIMENSION_DATE.equals(dimension)) {
            queryWrapper.isNotNull(keyColumn);
        }
        return selectMaps(queryWrapper);
    }

    /**
     * 用量分析的请求侧筛选：只取对话业务类型，按实际使用的模型、Agent、用户与请求开始时间过滤
     */
    default QueryWrapperX<AiRequestLogDO> buildUsageQueryWrapper(AiUsageReqVO reqVO) {
        return new QueryWrapperX<AiRequestLogDO>()
                .eq("biz_type", AiRequestLogBizTypeEnum.CHAT.getType())
                .eqIfPresent("agent_id", reqVO.getAgentId())
                .eqIfPresent("model_id", reqVO.getModelId())
                .eqIfPresent("user_id", reqVO.getUserId())
                .betweenIfPresent("begin_time", reqVO.getBeginTime());
    }

    default QueryWrapperX<AiRequestLogDO> buildQueryWrapper(AiRequestLogPageReqVO reqVO) {
        return new QueryWrapperX<AiRequestLogDO>()
                .eqIfPresent("request_id", reqVO.getRequestId())
                .eqIfPresent("user_id", reqVO.getUserId())
                .eqIfPresent("biz_type", reqVO.getBizType())
                .eqIfPresent("agent_id", reqVO.getAgentId())
                .eqIfPresent("session_id", reqVO.getSessionId())
                .eqIfPresent("platform", reqVO.getPlatform())
                .eqIfPresent("model_id", reqVO.getModelId())
                .likeIfPresent("model", reqVO.getModel())
                .eqIfPresent("status", reqVO.getStatus())
                .betweenIfPresent("begin_time", reqVO.getBeginTime());
    }

}
