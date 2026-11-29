package cn.iocoder.yudao.module.ai1.dal.mysql.usage;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.requestlog.AiRequestLogMapper;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

/**
 * AI 用量分析 Mapper：请求侧聚合，查询 ai1_request_log 表
 *
 * 只读聚合，不负责请求日志的写入；消息侧（消息数）由 {@link AiUsageMessageMapper} 聚合
 *
 * @author 芋道源码
 */
@Mapper
public interface AiUsageMapper extends BaseMapperX<AiRequestLogDO> {

    /**
     * 缓存覆盖条件：用量已知（合计 Token 非空，即输入、输出都已知），且明确记录了不超过完整输入的缓存读取
     *
     * 覆盖请求是用量已知请求（{@code known_usage_count}）的子集，保证命中率的分子样本落在分母样本内；
     * 缓存读取为 NULL（厂商未返回、历史数据）不计入，不按 0 处理
     */
    String CACHE_COVERED_CONDITION = "total_tokens IS NOT NULL AND input_tokens IS NOT NULL"
            + " AND cache_read_input_tokens IS NOT NULL"
            + " AND cache_read_input_tokens >= 0 AND cache_read_input_tokens <= input_tokens";

    /**
     * 用量分析的请求列：在请求日志统计列基础上，增加
     * 1. 成功请求的平均耗时、产生模型请求的去重会话数
     * 2. 缓存覆盖的请求数，以及覆盖请求的缓存读取 Token、完整输入 Token 合计：命中率 = 二者之比，在同一覆盖集合上计算，不是单条命中率的平均
     */
    String USAGE_COLUMNS = AiRequestLogMapper.REQUEST_COLUMNS + ", "
            + "AVG(CASE WHEN status = " + AiRequestLogStatusEnum.SUCCESS.getStatus() + " THEN duration END) AS avg_duration, "
            + "COUNT(DISTINCT session_id) AS session_count, "
            + "SUM(CASE WHEN " + CACHE_COVERED_CONDITION + " THEN 1 ELSE 0 END) AS cache_covered_request_count, "
            + "SUM(CASE WHEN " + CACHE_COVERED_CONDITION + " THEN cache_read_input_tokens END) AS cache_read_token_sum, "
            + "SUM(CASE WHEN " + CACHE_COVERED_CONDITION + " THEN input_tokens END) AS cache_covered_input_token_sum";

    /**
     * 活跃用户列：产生模型请求的去重 user_id
     */
    String ACTIVE_USER_COLUMN = "COUNT(DISTINCT user_id) AS active_user_count";

    /**
     * 活跃 Agent 列：产生模型请求的去重 agent_id，COUNT DISTINCT 不计 NULL
     */
    String ACTIVE_AGENT_COLUMN = "COUNT(DISTINCT agent_id) AS active_agent_count";

    /**
     * 用量汇总：活跃用户、Agent、会话数为产生模型请求的去重 user_id、agent_id、session_id
     */
    default Map<String, Object> selectSummaryMap(AiUsageReqVO reqVO) {
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildQueryWrapper(reqVO);
        queryWrapper.select(USAGE_COLUMNS, ACTIVE_USER_COLUMN, ACTIVE_AGENT_COLUMN);
        return CollUtil.getFirst(selectMaps(queryWrapper));
    }

    /**
     * 用量趋势：按日分组，hour 为 true 时按日期加小时分组；只返回有请求的时间点，补零由调用方完成
     */
    default List<Map<String, Object>> selectTrendMapList(AiUsageReqVO reqVO, boolean hour) {
        String dateColumn = SqlDialectUtils.castDateText("begin_time");
        String hourColumn = SqlDialectUtils.hour("begin_time");
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildQueryWrapper(reqVO);
        queryWrapper.select(dateColumn + " AS stat_date", (hour ? hourColumn : "0") + " AS stat_hour",
                        USAGE_COLUMNS, ACTIVE_USER_COLUMN)
                .groupBy(dateColumn)
                .groupBy(hour, hourColumn);
        return selectMaps(queryWrapper);
    }

    /**
     * 用量明细：按维度 GROUP BY；除按日期外，分组值为空的请求不生成分组
     *
     * @param dimension 用户、Agent、模型或日期，见 {@link AiUsageReqVO#DIMENSION_USER} 等
     */
    default List<Map<String, Object>> selectGroupMapList(AiUsageReqVO reqVO, String dimension) {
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
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildQueryWrapper(reqVO);
        queryWrapper.select(keyColumn + " AS group_key", USAGE_COLUMNS, "MAX(begin_time) AS last_time")
                .groupBy(keyColumn);
        if (!AiUsageReqVO.DIMENSION_DATE.equals(dimension)) {
            queryWrapper.isNotNull(keyColumn);
        }
        return selectMaps(queryWrapper);
    }

    /**
     * 用量分析的请求侧筛选：只取对话业务类型，按实际使用的模型、Agent、用户与请求开始时间过滤
     */
    default QueryWrapperX<AiRequestLogDO> buildQueryWrapper(AiUsageReqVO reqVO) {
        return new QueryWrapperX<AiRequestLogDO>()
                .eq("biz_type", AiRequestLogBizTypeEnum.CHAT.getType())
                .eqIfPresent("agent_id", reqVO.getAgentId())
                .eqIfPresent("model_id", reqVO.getModelId())
                .eqIfPresent("user_id", reqVO.getUserId())
                .betweenIfPresent("begin_time", reqVO.getBeginTime());
    }

}
