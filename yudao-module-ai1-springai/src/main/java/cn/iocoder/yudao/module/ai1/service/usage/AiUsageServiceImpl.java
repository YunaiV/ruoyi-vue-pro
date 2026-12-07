package cn.iocoder.yudao.module.ai1.service.usage;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.map.CaseInsensitiveMap;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageDetailRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageMyRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageTrendRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.usage.AiUsageMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.usage.AiUsageMessageMapper;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.UNAUTHORIZED;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.getDayBeginTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.getDayEndTime;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.USAGE_DAYS_INVALID;

/**
 * AI 用量分析 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AiUsageServiceImpl implements AiUsageService {

    /**
     * 用量趋势默认时间范围：最近 7 天
     */
    private static final int DEFAULT_TREND_DAYS = 7;
    /**
     * 用量趋势补零的最大点数：超过时只返回有数据的时间点，避免按超大时间范围生成大量空点
     */
    // TODO @AI：是不是忽略掉这个；有点过度了；别的模块都没有的；
    private static final long MAX_TREND_FILL_POINTS = 1000;
    /**
     * 【我的】使用概览允许的最大统计天数
     */
    // TODO @AI：不限制噢；
    private static final long MAX_MY_DAYS = 366;

    /**
     * 用量趋势按小时统计的时间轴格式
     */
    // TODO @AI：是不是 dateutils 里面有个 HOUR_FORMATTER
    private static final DateTimeFormatter HOUR_FORMATTER = DateTimeFormatter.ofPattern(FORMAT_YEAR_MONTH_DAY_HOUR);

    @Resource
    private AiUsageMapper usageMapper;
    @Resource
    private AiUsageMessageMapper usageMessageMapper;

    @Resource
    private AiAgentService agentService;

    /**
     * 消息数来自会话消息；其余指标（请求、成功失败、Token、耗时、活跃用户 / Agent / 会话数、缓存命中）来自对话业务类型的请求日志
     */
    @Override
    public AiUsageSummaryRespVO getUsageSummary(AiUsageReqVO reqVO) {
        Long messageCount = usageMessageMapper.selectUsageCount(reqVO);
        Map<String, Object> row = ignoreCase(usageMapper.selectSummaryMap(reqVO));
        long requestCount = MapUtil.getLong(row, "request_count", 0L);
        long knownUsageCount = MapUtil.getLong(row, "known_usage_count", 0L);
        Long cacheReadTokens = MapUtil.getLong(row, "cache_read_token_sum");
        Long cacheCoveredInputTokens = MapUtil.getLong(row, "cache_covered_input_token_sum");
        return new AiUsageSummaryRespVO()
                .setActiveUserCount(MapUtil.getLong(row, "active_user_count", 0L))
                .setActiveAgentCount(MapUtil.getLong(row, "active_agent_count", 0L))
                .setSessionCount(MapUtil.getLong(row, "session_count", 0L))
                .setMessageCount(ObjectUtil.defaultIfNull(messageCount, 0L))
                .setRequestCount(requestCount)
                .setSuccessCount(MapUtil.getLong(row, "success_count", 0L))
                .setFailCount(MapUtil.getLong(row, "fail_count", 0L))
                .setCancelCount(MapUtil.getLong(row, "cancel_count", 0L))
                .setInputTokens(MapUtil.getLong(row, "input_tokens"))
                .setOutputTokens(MapUtil.getLong(row, "output_tokens"))
                .setTotalTokens(MapUtil.getLong(row, "total_tokens"))
                .setKnownUsageCount(knownUsageCount)
                .setUnknownUsageCount(requestCount - knownUsageCount)
                .setAvgDuration(MapUtil.getLong(row, "avg_duration"))
                .setCacheCoveredRequestCount(MapUtil.getLong(row, "cache_covered_request_count", 0L))
                .setCacheEligibleRequestCount(knownUsageCount)
                .setCacheReadInputTokens(cacheReadTokens)
                .setCacheCoveredInputTokens(cacheCoveredInputTokens)
                .setCacheHitRate(calculateCacheHitRate(cacheReadTokens, cacheCoveredInputTokens));
    }

    @Override
    public List<AiUsageTrendRespVO> getUsageTrendList(AiUsageReqVO reqVO) {
        // 1.1 补全时间范围：缺省最近 7 天
        boolean hour = AiUsageReqVO.GRANULARITY_HOUR.equals(reqVO.getGranularity());
        LocalDateTime beginTime = ArrayUtil.get(reqVO.getBeginTime(), 0);
        LocalDateTime endTime = ArrayUtil.get(reqVO.getBeginTime(), 1);
        if (beginTime == null || endTime == null) {
            endTime = getDayEndTime(LocalDateTime.now());
            beginTime = getDayBeginTime(endTime.minusDays(DEFAULT_TREND_DAYS - 1L));
            reqVO.setBeginTime(new LocalDateTime[]{beginTime, endTime});
        }

        // 1.2 生成连续的时间轴：没有数据的时间点计数补 0，缓存命中率、缓存 Token 保持为空。
        // 点数超过上限时不补零，只返回有数据的时间点（由下方统计结果按需创建）；时间键的字典序即时间顺序，用 TreeMap 保持升序
        long pointCount = hour ? ChronoUnit.HOURS.between(beginTime.truncatedTo(ChronoUnit.HOURS), endTime) + 1
                : ChronoUnit.DAYS.between(beginTime.toLocalDate(), endTime.toLocalDate()) + 1;
        boolean fill = pointCount <= MAX_TREND_FILL_POINTS;
        Map<String, AiUsageTrendRespVO> trendMap = new TreeMap<>();
        if (fill && hour) {
            for (LocalDateTime time = beginTime.truncatedTo(ChronoUnit.HOURS); !time.isAfter(endTime); time = time.plusHours(1)) {
                String key = time.format(HOUR_FORMATTER);
                trendMap.put(key, new AiUsageTrendRespVO().setTime(key));
            }
        } else if (fill) {
            for (LocalDate date = beginTime.toLocalDate(); !date.isAfter(endTime.toLocalDate()); date = date.plusDays(1)) {
                String key = date.toString();
                trendMap.put(key, new AiUsageTrendRespVO().setTime(key));
            }
        }

        // 2.1 消息侧：用户与助手消息数
        for (Map<String, Object> row : ignoreCaseList(usageMessageMapper.selectUsageTrendMapList(reqVO, hour))) {
            AiUsageTrendRespVO trend = getTrend(trendMap, buildTrendKey(row, hour), fill);
            if (trend != null) {
                trend.setMessageCount(MapUtil.getLong(row, "message_count", 0L));
            }
        }
        // 2.2 请求侧：产生模型请求的活跃用户、会话，以及请求、失败、Token、缓存命中。
        // 有请求但用量全部未知时 Token 合计为空（不显示为 0）；没有请求的时间点保持补零，明确为 0 的用量仍为 0
        for (Map<String, Object> row : ignoreCaseList(usageMapper.selectTrendMapList(reqVO, hour))) {
            AiUsageTrendRespVO trend = getTrend(trendMap, buildTrendKey(row, hour), fill);
            if (trend == null) {
                continue;
            }
            Long cacheReadTokens = MapUtil.getLong(row, "cache_read_token_sum");
            Long cacheCoveredInputTokens = MapUtil.getLong(row, "cache_covered_input_token_sum");
            trend.setActiveUserCount(MapUtil.getLong(row, "active_user_count", 0L))
                    .setSessionCount(MapUtil.getLong(row, "session_count", 0L))
                    .setRequestCount(MapUtil.getLong(row, "request_count", 0L))
                    .setFailCount(MapUtil.getLong(row, "fail_count", 0L))
                    .setInputTokens(MapUtil.getLong(row, "input_tokens"))
                    .setOutputTokens(MapUtil.getLong(row, "output_tokens"))
                    .setTotalTokens(MapUtil.getLong(row, "total_tokens"))
                    .setCacheCoveredRequestCount(MapUtil.getLong(row, "cache_covered_request_count", 0L))
                    .setCacheEligibleRequestCount(MapUtil.getLong(row, "known_usage_count", 0L))
                    .setCacheReadInputTokens(cacheReadTokens)
                    .setCacheCoveredInputTokens(cacheCoveredInputTokens)
                    .setCacheHitRate(calculateCacheHitRate(cacheReadTokens, cacheCoveredInputTokens));
        }
        return new ArrayList<>(trendMap.values());
    }

    /**
     * 获得统计结果对应的时间点：已补零时只取时间轴上的点；未补零时按需创建
     */
    private static AiUsageTrendRespVO getTrend(Map<String, AiUsageTrendRespVO> trendMap, String key, boolean fill) {
        return fill ? trendMap.get(key) : trendMap.computeIfAbsent(key, k -> new AiUsageTrendRespVO().setTime(k));
    }

    /**
     * 构建趋势的时间点键：按日为日期，按小时为「日期 HH:00」
     */
    private static String buildTrendKey(Map<String, Object> row, boolean hour) {
        String date = StrUtil.subPre(MapUtil.getStr(row, "stat_date"), 10);
        return hour ? String.format("%s %02d:00", date, MapUtil.getInt(row, "stat_hour", 0)) : date;
    }

    @Override
    public PageResult<AiUsageDetailRespVO> getUsageDetailPage(AiUsageReqVO reqVO) {
        // 1. 两组 GROUP BY 各查一次，按分组键合并：任一侧出现的分组都计入全集
        String dimension = normalizeDimension(reqVO.getDimension());
        Map<Object, AiUsageDetailRespVO> detailMap = new LinkedHashMap<>();
        for (Map<String, Object> row : ignoreCaseList(usageMessageMapper.selectUsageGroupMapList(reqVO, dimension))) {
            AiUsageDetailRespVO detail = getDetail(detailMap, dimension, row);
            detail.setMessageCount(MapUtil.getLong(row, "message_count", 0L));
            detail.setLastUsedTime(max(detail.getLastUsedTime(), getLastTime(row)));
        }
        // 请求侧：有请求但用量全部未知时 Token 合计为空；只有消息、没有请求的分组保持 0
        for (Map<String, Object> row : ignoreCaseList(usageMapper.selectGroupMapList(reqVO, dimension))) {
            AiUsageDetailRespVO detail = getDetail(detailMap, dimension, row);
            Long cacheReadTokens = MapUtil.getLong(row, "cache_read_token_sum");
            Long cacheCoveredInputTokens = MapUtil.getLong(row, "cache_covered_input_token_sum");
            detail.setSessionCount(MapUtil.getLong(row, "session_count", 0L))
                    .setRequestCount(MapUtil.getLong(row, "request_count", 0L))
                    .setFailCount(MapUtil.getLong(row, "fail_count", 0L))
                    .setInputTokens(MapUtil.getLong(row, "input_tokens"))
                    .setOutputTokens(MapUtil.getLong(row, "output_tokens"))
                    .setTotalTokens(MapUtil.getLong(row, "total_tokens"))
                    .setAvgDuration(MapUtil.getLong(row, "avg_duration"))
                    .setCacheCoveredRequestCount(MapUtil.getLong(row, "cache_covered_request_count", 0L))
                    .setCacheEligibleRequestCount(MapUtil.getLong(row, "known_usage_count", 0L))
                    .setCacheReadInputTokens(cacheReadTokens)
                    .setCacheCoveredInputTokens(cacheCoveredInputTokens)
                    .setCacheHitRate(calculateCacheHitRate(cacheReadTokens, cacheCoveredInputTokens));
            detail.setLastUsedTime(max(detail.getLastUsedTime(), getLastTime(row)));
        }

        // 2. 排序：默认按消息数、请求数倒序，分组键升序兜底；按日期时按日期倒序
        List<AiUsageDetailRespVO> list = new ArrayList<>(detailMap.values());
        if (AiUsageReqVO.DIMENSION_DATE.equals(dimension)) {
            list.sort(Comparator.comparing(AiUsageDetailRespVO::getDate).reversed());
        } else {
            list.sort(Comparator.comparing(AiUsageDetailRespVO::getMessageCount).reversed()
                    .thenComparing(Comparator.comparing(AiUsageDetailRespVO::getRequestCount).reversed())
                    .thenComparing(detail -> getKey(detail, dimension), Comparator.comparingLong(key -> (Long) key)));
        }

        // 3. 分页：pageSize 为 -1 时返回全部
        if (PageParam.PAGE_SIZE_NONE.equals(reqVO.getPageSize())) {
            return new PageResult<>(list, (long) list.size());
        }
        return new PageResult<>(CollUtil.page(reqVO.getPageNo() - 1, reqVO.getPageSize(), list), (long) list.size());
    }

    @Override
    public AiUsageMyRespVO getUsageMy(Long userId, Integer days) {
        // 1.1 校验：必须是确定的用户，避免用户为空时退化为全量统计；天数在查询前限制在 [1, 366]
        if (userId == null) {
            throw exception(UNAUTHORIZED);
        }
        if (days == null || days < 1 || days > MAX_MY_DAYS) {
            throw exception(USAGE_DAYS_INVALID, MAX_MY_DAYS);
        }
        // 1.2 时间范围：含今天的最近 days 天；上一周期为紧邻的前 days 天。用户范围固定为传入的用户
        LocalDateTime endTime = getDayEndTime(LocalDateTime.now());
        LocalDateTime beginTime = getDayBeginTime(endTime.minusDays(days - 1L));
        // 1.3 查询的结束时间截到微秒：MySQL 绑定 23:59:59.999999999 时会四舍五入到次日 00:00:00，上一周期会纳入本周期零点的记录
        LocalDateTime queryEndTime = endTime.truncatedTo(ChronoUnit.MICROS);

        // 2.1 汇总：本周期，以及上一周期的会话数（对话请求日志去重）、消息数（消息表）
        AiUsageSummaryRespVO summary = getUsageSummary(buildMyUsageReqVO(userId, beginTime, queryEndTime));
        AiUsageSummaryRespVO previousSummary = getUsageSummary(
                buildMyUsageReqVO(userId, beginTime.minusDays(days), queryEndTime.minusDays(days)));
        // 2.2 趋势：按日
        List<AiUsageMyRespVO.Trend> trends = BeanUtils.toBean(
                getUsageTrendList(buildMyUsageReqVO(userId, beginTime, queryEndTime)), AiUsageMyRespVO.Trend.class);
        // 2.3 按 Agent：只保留有消息的 Agent；名称、头像只取当前用户可用的 Agent，避免暴露已不可见的 Agent 信息
        Map<Long, AiAgentDO> agentMap = convertMap(agentService.getUsableAgentList(userId), AiAgentDO::getId);
        List<AiUsageMyRespVO.Agent> agents = BeanUtils.toBean(filterList(getUsageDetailPage(
                        buildMyUsageReqVO(userId, beginTime, queryEndTime).setDimension(AiUsageReqVO.DIMENSION_AGENT)).getList(),
                detail -> detail.getMessageCount() > 0), AiUsageMyRespVO.Agent.class,
                agent -> MapUtils.findAndThen(agentMap, agent.getAgentId(), agentDO ->
                        agent.setAgentName(agentDO.getName()).setAgentAvatar(agentDO.getAvatar())));

        // 3. 拼接返回：汇总字段按同名复制（活跃 Agent、缓存命中等不在概览中返回），再设置天数、时间范围与上一周期
        return BeanUtils.toBean(summary, AiUsageMyRespVO.class)
                .setDays(days).setBeginTime(beginTime).setEndTime(endTime)
                .setPreviousSessionCount(previousSummary.getSessionCount())
                .setPreviousMessageCount(previousSummary.getMessageCount())
                .setTrends(trends).setAgents(agents);
    }

    /**
     * 构建【我的】使用概览的用量筛选条件：只按用户与时间范围，明细不分页
     */
    private static AiUsageReqVO buildMyUsageReqVO(Long userId, LocalDateTime beginTime, LocalDateTime endTime) {
        AiUsageReqVO reqVO = new AiUsageReqVO().setUserId(userId).setBeginTime(new LocalDateTime[]{beginTime, endTime});
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        return reqVO;
    }

    /**
     * 计算缓存命中率：覆盖请求的缓存读取 Token 合计 ÷ 覆盖请求的完整输入 Token 合计 × 100
     *
     * 分子、分母来自同一覆盖集合（见 {@link AiUsageMapper#CACHE_COVERED_CONDITION}），不是单条命中率的平均；
     * 没有覆盖请求（合计为 NULL）或分母为 0 时为空
     *
     * @param cacheReadTokens    覆盖请求的缓存读取 Token 合计
     * @param coveredInputTokens 覆盖请求的完整输入 Token 合计
     * @return 命中率，单位：百分比，保留 2 位小数
     */
    private static BigDecimal calculateCacheHitRate(Long cacheReadTokens, Long coveredInputTokens) {
        if (cacheReadTokens == null || coveredInputTokens == null || coveredInputTokens <= 0) {
            return null;
        }
        return BigDecimal.valueOf(cacheReadTokens).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(coveredInputTokens), 2, RoundingMode.HALF_UP);
    }

    /**
     * 聚合结果的列名按大小写不敏感读取：Oracle、达梦等数据库返回大写列名
     */
    private static Map<String, Object> ignoreCase(Map<String, Object> row) {
        return row != null ? new CaseInsensitiveMap<>(row) : null;
    }

    /**
     * 把查询结果的每一行转为忽略列名大小写的 Map
     */
    private static List<Map<String, Object>> ignoreCaseList(List<Map<String, Object>> rows) {
        return convertList(rows, row -> ignoreCase(row));
    }

    /**
     * 按维度的分组值获得明细，不存在时创建
     */
    private static AiUsageDetailRespVO getDetail(Map<Object, AiUsageDetailRespVO> detailMap, String dimension,
                                                 Map<String, Object> row) {
        Object key = AiUsageReqVO.DIMENSION_DATE.equals(dimension)
                ? StrUtil.subPre(MapUtil.getStr(row, "group_key"), 10) : MapUtil.getLong(row, "group_key");
        return detailMap.computeIfAbsent(key, k -> {
            AiUsageDetailRespVO detail = new AiUsageDetailRespVO();
            switch (dimension) {
                case AiUsageReqVO.DIMENSION_AGENT:
                    return detail.setAgentId((Long) k);
                case AiUsageReqVO.DIMENSION_MODEL:
                    return detail.setModelId((Long) k);
                case AiUsageReqVO.DIMENSION_DATE:
                    return detail.setDate((String) k);
                default:
                    return detail.setUserId((Long) k);
            }
        });
    }

    /**
     * 按维度获得明细的分组值
     */
    private static Object getKey(AiUsageDetailRespVO detail, String dimension) {
        switch (dimension) {
            case AiUsageReqVO.DIMENSION_AGENT:
                return detail.getAgentId();
            case AiUsageReqVO.DIMENSION_MODEL:
                return detail.getModelId();
            default:
                return detail.getUserId();
        }
    }

    /**
     * 规范化维度：不是 Agent、模型、日期时按用户处理
     */
    private static String normalizeDimension(String dimension) {
        if (AiUsageReqVO.DIMENSION_AGENT.equals(dimension) || AiUsageReqVO.DIMENSION_MODEL.equals(dimension)
                || AiUsageReqVO.DIMENSION_DATE.equals(dimension)) {
            return dimension;
        }
        return AiUsageReqVO.DIMENSION_USER;
    }

    /**
     * 读取最后时间列
     */
    private static LocalDateTime getLastTime(Map<String, Object> row) {
        return Convert.toLocalDateTime(MapUtil.get(row, "last_time", Object.class));
    }

    /**
     * 取较晚的时间；任一为空时返回另一个
     */
    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        if (a == null) {
            return b;
        }
        return b != null && b.isAfter(a) ? b : a;
    }

}
