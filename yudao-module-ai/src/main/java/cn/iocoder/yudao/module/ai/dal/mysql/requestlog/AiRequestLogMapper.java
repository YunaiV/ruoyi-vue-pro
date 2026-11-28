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

    // TODO @AI：这个是否过度了？感觉非必要把？
    String USAGE_KNOWN_CONDITION = "input_tokens IS NOT NULL AND output_tokens IS NOT NULL AND total_tokens IS NOT NULL";

    default PageResult<AiRequestLogDO> selectPage(AiRequestLogPageReqVO reqVO) {
        return selectPage(reqVO, buildQueryWrapper(reqVO).orderByDesc("id"));
    }

    default AiRequestLogStatisticsRespVO selectStatistics(AiRequestLogPageReqVO reqVO) {
        // SQL 聚合查询：与分页使用相同的筛选条件
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildQueryWrapper(reqVO);
        queryWrapper.select("COUNT(*) AS request_count",
                "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.SUCCESS.getStatus() + " THEN 1 ELSE 0 END) AS success_count",
                "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.FAIL.getStatus() + " THEN 1 ELSE 0 END) AS fail_count",
                "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.CANCEL.getStatus() + " THEN 1 ELSE 0 END) AS cancel_count",
                "SUM(input_tokens) AS input_tokens",
                "SUM(output_tokens) AS output_tokens",
                "SUM(CASE WHEN " + USAGE_KNOWN_CONDITION + " THEN total_tokens END) AS total_tokens",
                "SUM(CASE WHEN " + USAGE_KNOWN_CONDITION + " THEN 1 ELSE 0 END) AS known_usage_count");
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

    // ========== 用量分析：请求侧，直接查请求日志，不建日汇总表 ========== TODO @AI：这一行注释去掉吧。

    // TODO @AI：是不是拿到上面？

    String USAGE_TOKEN_COLUMNS = "SUM(input_tokens) AS input_tokens, SUM(output_tokens) AS output_tokens, "
            + "SUM(CASE WHEN " + USAGE_KNOWN_CONDITION + " THEN total_tokens END) AS total_tokens, "
            + "SUM(CASE WHEN " + USAGE_KNOWN_CONDITION + " THEN 1 ELSE 0 END) AS known_usage_count";

    // TODO @AI：能不能抽成一个方法？因为 20、/30、/40 想尽量用 status 静态变量噢；（或者里面用上 + 拼接。）
    // TODO @AI：是不是拿到上面？
    String USAGE_REQUEST_COLUMNS = "COUNT(*) AS request_count, "
            + "SUM(CASE WHEN status = 20 THEN 1 ELSE 0 END) AS success_count, "
            + "SUM(CASE WHEN status = 30 THEN 1 ELSE 0 END) AS fail_count, "
            + "SUM(CASE WHEN status = 40 THEN 1 ELSE 0 END) AS cancel_count, "
            + USAGE_TOKEN_COLUMNS + ", "
            + "AVG(CASE WHEN status = 20 THEN duration END) AS avg_duration, "
            + "COUNT(DISTINCT session_id) AS session_count";

    /**
     * 活跃用户：产生模型请求的去重用户
     */
    // TODO @AI：一次性，是不是不用静态枚举噢？
    String USAGE_ACTIVE_USER_COLUMN = "COUNT(DISTINCT user_id) AS active_user_count";

    /**
     * 请求侧汇总：只取对话业务类型，按 begin_time 过滤；平均耗时只算成功记录；
     * 活跃用户、会话数为产生模型请求的去重 user_id、session_id
     */
    default Map<String, Object> selectUsageSummaryMap(AiUsageReqVO reqVO) {
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildUsageQueryWrapper(reqVO);
        queryWrapper.select(USAGE_REQUEST_COLUMNS, USAGE_ACTIVE_USER_COLUMN);
        return CollUtil.getFirst(selectMaps(queryWrapper));
    }

    /**
     * 请求侧趋势：按日分组，hour 为 true 时按日期加小时分组；只返回有请求的时间点，补零由调用方完成
     */
    default List<Map<String, Object>> selectUsageTrendMapList(AiUsageReqVO reqVO, boolean hour) {
        String dateColumn = SqlDialectUtils.castDateText("begin_time");
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildUsageQueryWrapper(reqVO);
        queryWrapper.select(dateColumn + " AS stat_date", hour ? SqlDialectUtils.hour("begin_time") + " AS stat_hour" : "0 AS stat_hour",
                USAGE_REQUEST_COLUMNS, USAGE_ACTIVE_USER_COLUMN).groupBy(dateColumn);
        if (hour) {
            queryWrapper.groupBy(SqlDialectUtils.hour("begin_time"));
        }
        return selectMaps(queryWrapper);
    }

    /**
     * 请求侧明细：按维度 GROUP BY，维度为空的记录不计入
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
        // TODO @AI：这个判断，是不是不用噢？会存在这个情况么？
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
