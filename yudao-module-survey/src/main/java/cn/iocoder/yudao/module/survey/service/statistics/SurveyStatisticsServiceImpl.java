package cn.iocoder.yudao.module.survey.service.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeSummaryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyCrossStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsCrossReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsExportWordReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyDeviceEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.enums.statistics.SurveyStatCardEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.statistics.SurveyCrossStatBuilder;
import cn.iocoder.yudao.module.survey.framework.engine.core.statistics.SurveyEvaluationStatBuilder;
import cn.iocoder.yudao.module.survey.framework.engine.core.statistics.SurveyQuestionStatBuilder;
import cn.iocoder.yudao.module.survey.framework.engine.core.statistics.SurveyStatCounter;
import cn.iocoder.yudao.module.survey.framework.engine.core.statistics.SurveyTextStatBuilder;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyClientInfoUtils;
import cn.iocoder.yudao.module.survey.util.SurveyItemUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.survey.util.SurveyReportExportUtils;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import cn.iocoder.yudao.module.survey.util.SurveyStatUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LongSummaryStatistics;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷统计 Service 实现类
 *
 * 分批读取答卷并在内存中累加，参见 {@link SurveyStatCounter}
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyStatisticsServiceImpl implements SurveyStatisticsService {

    /**
     * 按天查询趋势时的最大天数
     */
    private static final int TREND_MAX_DAYS = 90;
    /**
     * 按小时查询趋势时的最大小时数
     */
    private static final int TREND_MAX_HOURS = 3 * 24;
    /**
     * 统计报告中，回收趋势的天数，包含今天
     */
    private static final int REPORT_TREND_DAYS = 30;

    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyAnswerQueryService answerQueryService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyRespondentService respondentService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyService surveyService;

    @Resource
    private DeptApi deptApi;

    // ==================== 概览 ====================

    @Override
    public SurveyStatisticsOverviewRespVO getOverview(Long surveyId, Long userId) {
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        return buildOverview(survey);
    }

    /**
     * 构建数据概览
     */
    private SurveyStatisticsOverviewRespVO buildOverview(SurveyDO survey) {
        // 1. 答卷数、浏览数、回收率
        Long surveyId = survey.getId();
        Integer validStatus = SurveyAnswerStatusEnum.VALID.getStatus();
        SurveyStatisticsOverviewRespVO respVO = new SurveyStatisticsOverviewRespVO()
                .setAnonymous(answerQueryService.isAnonymousSurvey(surveyId))
                .setAnswerCount(answerQueryService.getAnswerCount(surveyId, validStatus, null))
                .setTodayCount(answerQueryService.getAnswerCount(surveyId, validStatus, LocalDate.now().atStartOfDay()))
                .setInvalidCount(answerQueryService.getAnswerCount(surveyId,
                        SurveyAnswerStatusEnum.INVALID.getStatus(), null))
                .setScreenedCount(answerQueryService.getAnswerCount(surveyId,
                        SurveyAnswerStatusEnum.SCREENED.getStatus(), null))
                .setViewCount(survey.getViewCount().longValue());
        fillRecoveryRate(respVO, survey);

        // 2. 平均用时，渠道、设备、地域、操作系统与浏览器分布；匿名答卷隐藏身份后没有这些分布
        LongSummaryStatistics durations = new LongSummaryStatistics();
        Map<String, Long> channelCounts = new HashMap<>();
        Map<String, Long> deviceCounts = new HashMap<>();
        Map<String, Long> regionCounts = new HashMap<>();
        Map<String, Long> osCounts = new HashMap<>();
        Map<String, Long> browserCounts = new HashMap<>();
        answerQueryService.forEachSimpleAnswerBatch(buildValidQuery(surveyId), answers -> {
            for (SurveyAnswerDO answer : SurveyPrivacyUtils.hideIdentity(answers)) {
                // 后台补录的答卷没有作答用时，不参与平均
                if (answer.getDuration() != null) {
                    durations.accept(answer.getDuration());
                }
                increase(channelCounts, answer.getChannelCode());
                increase(deviceCounts, StrUtil.toStringOrNull(SurveyItemUtils.getDevice(answer.getUserAgent())));
                increase(regionCounts, SurveyClientInfoUtils.getProvinceName(answer.getUserIp()));
                increase(osCounts, SurveyClientInfoUtils.getOsName(answer.getUserAgent()));
                increase(browserCounts, SurveyClientInfoUtils.getBrowserName(answer.getUserAgent()));
            }
        });
        return respVO.setAvgDuration(SurveyStatUtils.divide(BigDecimal.valueOf(durations.getSum()), durations.getCount(), 0))
                .setChannels(buildItems(channelCounts, SurveySettingUtils.getChannelNameMap(survey.getChannels())))
                .setDevices(buildItems(deviceCounts, convertMap(Arrays.asList(SurveyDeviceEnum.values()),
                        device -> String.valueOf(device.getDevice()), SurveyDeviceEnum::getName)))
                .setRegions(buildItems(regionCounts, Collections.emptyMap()))
                .setOses(buildItems(osCounts, Collections.emptyMap()))
                .setBrowsers(buildItems(browserCounts, Collections.emptyMap()));
    }

    /**
     * 累加一份答卷，取值为空时忽略
     */
    private static void increase(Map<String, Long> counts, String code) {
        if (code != null) {
            counts.merge(code, 1L, Long::sum);
        }
    }

    /**
     * 构建有效答卷的查询条件
     */
    private static SurveyAnswerQueryReqBO buildValidQuery(Long surveyId) {
        return new SurveyAnswerQueryReqBO().setSurveyId(surveyId).setStatus(SurveyAnswerStatusEnum.VALID.getStatus());
    }

    /**
     * 填充回收率；名单问卷按名单人数计算，其它问卷按浏览数计算
     */
    private void fillRecoveryRate(SurveyStatisticsOverviewRespVO respVO, SurveyDO survey) {
        Integer respondentType = SurveyRespondentUtils.getAssignedRespondentType(survey);
        if (respondentType == null) {
            respVO.setRecoveryRate(calculateRecoveryRate(respVO.getAnswerCount(), respVO.getViewCount()));
            return;
        }
        // 自动登记、已从名单移除的对象来源都是 AUTO，不属于名单
        long respondentCount = respondentService.getAssignedRespondentCount(survey.getId(), respondentType);
        long filledCount = respondentService.getFilledRespondentCount(survey.getId(), respondentType);
        respVO.setRespondentCount(respondentCount).setFilledCount(filledCount)
                .setRecoveryRate(calculateRecoveryRate(filledCount, respondentCount));
    }

    /**
     * 计算回收率，分母为 0 时返回空；清空浏览器标识、内部入口直达都可能让答卷多于浏览，最高按 1 展示
     */
    private static BigDecimal calculateRecoveryRate(long count, long total) {
        return total <= 0 ? null : SurveyStatUtils.rate(count, total).min(BigDecimal.ONE);
    }

    /**
     * 构建分布列表，按答卷数降序；没有对应名称时，名称同编码
     */
    private static List<SurveyStatisticsOverviewRespVO.Item> buildItems(Map<String, Long> counts, Map<String, String> names) {
        List<SurveyStatisticsOverviewRespVO.Item> items = convertList(counts.entrySet(),
                entry -> new SurveyStatisticsOverviewRespVO.Item(entry.getKey(),
                        names.getOrDefault(entry.getKey(), entry.getKey()), entry.getValue()));
        items.sort(Comparator.comparing(SurveyStatisticsOverviewRespVO.Item::getCount).reversed()
                .thenComparing(SurveyStatisticsOverviewRespVO.Item::getCode));
        return items;
    }

    // ==================== 趋势 ====================

    @Override
    public List<SurveyStatisticsTrendRespVO> getTrendList(SurveyStatisticsTrendReqVO reqVO, Long userId) {
        permissionService.validateSurveyReadable(reqVO.getSurveyId(), userId);
        // 1. 按粒度取整，并校验跨度
        boolean byHour = SurveyStatisticsTrendReqVO.GRANULARITY_HOUR.equals(reqVO.getGranularity());
        ChronoUnit unit = byHour ? ChronoUnit.HOURS : ChronoUnit.DAYS;
        LocalDateTime beginTime = reqVO.getStartTime().truncatedTo(unit);
        LocalDateTime lastTime = reqVO.getEndTime().truncatedTo(unit);
        validateTrend(reqVO.getSurveyId(), byHour, beginTime, lastTime);

        // 2. 统计
        return buildTrendList(reqVO.getSurveyId(), beginTime, lastTime, unit);
    }

    /**
     * 构建回收趋势
     *
     * @param surveyId 问卷编号
     * @param beginTime 首个时间，已按粒度取整
     * @param lastTime 最后一个时间，已按粒度取整
     * @param unit 粒度
     * @return 趋势列表，按时间升序
     */
    private List<SurveyStatisticsTrendRespVO> buildTrendList(Long surveyId, LocalDateTime beginTime,
                                                             LocalDateTime lastTime, ChronoUnit unit) {
        // 1. 统计
        Map<LocalDateTime, Long> countMap = new HashMap<>();
        SurveyAnswerQueryReqBO query = buildValidQuery(surveyId)
                .setEndTime(new LocalDateTime[]{beginTime, lastTime.plus(1, unit).minusSeconds(1)});
        answerQueryService.forEachSimpleAnswerBatch(query, answers -> answers.forEach(answer ->
                countMap.merge(answer.getEndTime().truncatedTo(unit), 1L, Long::sum)));

        // 2. 补零
        List<SurveyStatisticsTrendRespVO> trends = new ArrayList<>();
        for (LocalDateTime time = beginTime; !time.isAfter(lastTime); time = time.plus(1, unit)) {
            trends.add(new SurveyStatisticsTrendRespVO(time, countMap.getOrDefault(time, 0L)));
        }
        return trends;
    }

    /**
     * 校验趋势统计的时间范围；匿名问卷只能按天查询
     */
    @VisibleForTesting
    void validateTrend(Long surveyId, boolean byHour, LocalDateTime beginTime, LocalDateTime lastTime) {
        if (lastTime.isBefore(beginTime)) {
            throw exception(STATISTICS_TREND_INVALID, "结束时间不能早于开始时间");
        }
        Duration duration = Duration.between(beginTime, lastTime);
        if (byHour && duration.toHours() >= TREND_MAX_HOURS) {
            throw exception(STATISTICS_TREND_INVALID, "按小时最多查询 3 天");
        }
        if (!byHour && duration.toDays() >= TREND_MAX_DAYS) {
            throw exception(STATISTICS_TREND_INVALID, "按天最多查询 90 天");
        }
        // 匿名答卷的提交时间只公开到天，小时趋势会暴露更细的时刻
        if (byHour && answerQueryService.isAnonymousSurvey(surveyId)) {
            throw exception(STATISTICS_TREND_INVALID, "匿名问卷只能按天查询");
        }
    }

    // ==================== 分题统计 ====================

    @Override
    public List<SurveyQuestionStatRespVO> getQuestionStatList(Long surveyId, Collection<String> questionKeys,
                                                              String channelCode, Long userId) {
        permissionService.validateSurveyReadable(surveyId, userId);
        Map<String, SurveyMergedQuestionRespBO> questionMap = versionService.getMergedQuestionMap(surveyId);
        List<SurveyMergedQuestionRespBO> questions = convertList(new LinkedHashSet<>(questionKeys),
                key -> validateQuestionExists(questionMap, key));
        return buildQuestionStatList(surveyId, questions, channelCode);
    }

    /**
     * 构建分题统计，一次读取全部答卷，不限制题目数量
     *
     * @param channelCode 渠道码，为空时不限；匿名问卷不公开渠道，忽略该条件
     */
    private List<SurveyQuestionStatRespVO> buildQuestionStatList(Long surveyId, List<SurveyMergedQuestionRespBO> questions,
                                                                 String channelCode) {
        // 1. 分题统计，列表类题目同时收集最近的作答内容与高频词
        SurveyQuestionStatBuilder builder = new SurveyQuestionStatBuilder(questions, getMultiChoiceKeys(surveyId));
        boolean anonymous = answerQueryService.isAnonymousSurvey(surveyId);
        List<SurveyTextStatBuilder> textBuilders = convertList(questions,
                merged -> new SurveyTextStatBuilder(merged.getQuestion().getKey(), null, anonymous),
                merged -> SurveyStatCardEnum.of(merged.getQuestion().getType()) == SurveyStatCardEnum.LIST);
        answerQueryService.forEachValidAnswer(surveyId, anonymous ? null : channelCode, (answer, schema) -> {
            builder.add(SurveyItemUtils.buildItemList(answer, schema, false));
            textBuilders.forEach(textBuilder -> textBuilder.add(answer, schema));
        });

        // 2. 拼接结果
        Map<String, SurveyTextStatBuilder> textBuilderMap = convertMap(textBuilders, SurveyTextStatBuilder::getQuestionKey);
        List<SurveyQuestionStatRespVO> stats = builder.build();
        stats.forEach(stat -> MapUtils.findAndThen(textBuilderMap, stat.getQuestionKey(),
                textBuilder -> stat.setTexts(textBuilder.build()).setWords(textBuilder.buildWords())));
        return stats;
    }

    /**
     * 获得任一版本为多选的题目 Key，包含可多选的成员、部门选择题；单选与多选允许跨版本互换，最新版本是单选时，历史答卷仍可能选了多项
     */
    private Set<String> getMultiChoiceKeys(Long surveyId) {
        Set<String> keys = new HashSet<>();
        for (SurveySchema schema : versionService.getSchemaList(surveyId)) {
            SurveySchemaUtils.getQuestionMap(schema).forEach((key, question) -> {
                SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
                if (SurveyValueUtils.isMultiChoice(question) || (type != null && type.isOrganizationSelect()
                        && SurveyValueUtils.isTrueProp(question, SurveyValueUtils.PROP_MULTIPLE))) {
                    keys.add(key);
                }
            });
        }
        return keys;
    }

    @Override
    // 结果的顺序与 questionKeys 一致，因此按传入顺序拼接；不使用 hashCode，避免不同题目碰撞后返回错误的票数
    @Cacheable(cacheNames = "survey:vote_stat#10s", key = "#surveyId + ':' + T(String).join(',', #questionKeys)")
    public List<SurveyQuestionStatRespVO> getVoteStatList(Long surveyId, List<String> questionKeys) {
        Map<String, SurveyMergedQuestionRespBO> questionMap = versionService.getMergedQuestionMap(surveyId);
        List<SurveyMergedQuestionRespBO> questions = filterList(convertList(new LinkedHashSet<>(questionKeys), questionMap::get),
                merged -> merged != null && SurveyQuestionTypeEnum.isVotable(merged.getQuestion().getType())
                        && SurveyValueUtils.isStatEnabled(merged.getQuestion()));
        SurveyQuestionStatBuilder builder = new SurveyQuestionStatBuilder(questions, getMultiChoiceKeys(surveyId));
        answerQueryService.forEachValidAnswer(surveyId, (answer, schema) ->
                builder.add(SurveyItemUtils.buildItemList(answer, schema, false)));
        return builder.build();
    }

    @Override
    public List<SurveyTextStatRespVO> getTextStatList(Long surveyId, String questionKey, String columnKey, Long userId) {
        permissionService.validateSurveyReadable(surveyId, userId);
        validateQuestionExists(versionService.getMergedQuestionMap(surveyId), questionKey);
        SurveyTextStatBuilder builder = new SurveyTextStatBuilder(questionKey, columnKey,
                answerQueryService.isAnonymousSurvey(surveyId));
        answerQueryService.forEachValidAnswer(surveyId, builder::add);
        return builder.build();
    }

    /**
     * 校验统计的题目存在
     */
    @VisibleForTesting
    static SurveyMergedQuestionRespBO validateQuestionExists(Map<String, SurveyMergedQuestionRespBO> questionMap,
                                                         String questionKey) {
        SurveyMergedQuestionRespBO question = questionMap.get(questionKey);
        if (question == null) {
            throw exception(STATISTICS_QUESTION_INVALID, questionKey);
        }
        return question;
    }

    // ==================== 交叉分析 ====================

    @Override
    public SurveyCrossStatRespVO getCrossStat(SurveyStatisticsCrossReqVO reqVO, Long userId) {
        // 1. 校验
        Long surveyId = reqVO.getSurveyId();
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        // 2. 统计；只有按等级分析时才需要计分
        SurveyCrossStatBuilder builder = new SurveyCrossStatBuilder(versionService.getMergedQuestionMap(surveyId),
                answerQueryService.isAnonymousSurvey(surveyId), reqVO.getRowKey(), reqVO.getColumnKey());
        String levelKey = SurveySystemKeyEnum.LEVEL.getKey();
        boolean needScore = levelKey.equals(reqVO.getRowKey()) || levelKey.equals(reqVO.getColumnKey());
        answerQueryService.forEachValidAnswer(surveyId, (answer, schema) ->
                builder.add(SurveyItemUtils.buildItemList(answer, schema, needScore)));
        return builder.build((systemKey, values) -> getSystemLabelMap(survey, systemKey, values));
    }

    /**
     * 获得系统变量的取值名；等级列出全部定义，渠道、部门只列实际出现的
     */
    private Map<String, String> getSystemLabelMap(SurveyDO survey, String systemKey, Set<String> values) {
        if (SurveySystemKeyEnum.LEVEL.getKey().equals(systemKey)) {
            return SurveyEvaluationStatBuilder.getLevelNameMap(getEvaluationSchemaList(survey.getId()));
        }
        Map<String, String> names = SurveySystemKeyEnum.DEPT.getKey().equals(systemKey) ? getDeptNameMap(values)
                : SurveySettingUtils.getChannelNameMap(survey.getChannels());
        Map<String, String> labels = new LinkedHashMap<>();
        new TreeSet<>(values).forEach(value -> labels.put(value, names.getOrDefault(value, value)));
        return labels;
    }

    /**
     * 获得部门名，Key 为部门编号
     */
    private Map<String, String> getDeptNameMap(Set<String> values) {
        Map<String, String> names = new HashMap<>();
        deptApi.getDeptMap(convertSet(values, Long::valueOf))
                .forEach((id, dept) -> names.put(String.valueOf(id), dept.getName()));
        return names;
    }

    // ==================== 测评汇总 ====================

    @Override
    public SurveyEvaluationStatRespVO getEvaluationStat(Long surveyId, Long userId) {
        permissionService.validateSurveyReadable(surveyId, userId);
        return buildEvaluationStat(surveyId, getEvaluationSchemaList(surveyId));
    }

    /**
     * 构建测评汇总
     */
    private SurveyEvaluationStatRespVO buildEvaluationStat(Long surveyId, List<SurveySchema> schemas) {
        SurveyEvaluationStatBuilder builder = new SurveyEvaluationStatBuilder(schemas);
        answerQueryService.forEachValidAnswer(surveyId, (answer, schema) -> {
            if (answer.getTotalScore() != null) {
                builder.add(SurveyItemUtils.buildItemList(answer, schema, true));
            }
        });
        return builder.build();
    }

    /**
     * 获得开启了测评的各版本内容，按版本号倒序
     */
    private List<SurveySchema> getEvaluationSchemaList(Long surveyId) {
        return filterList(versionService.getSchemaList(surveyId), schema -> schema.getEvaluation() != null
                && Boolean.TRUE.equals(schema.getEvaluation().getEnabled()));
    }

    // ==================== 统计报告 ====================

    @Override
    public byte[] exportWordReport(SurveyStatisticsExportWordReqVO reqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyReadable(reqVO.getSurveyId(), userId);

        // 2. 统计并生成文档
        boolean showRemoved = !Boolean.FALSE.equals(reqVO.getShowRemoved());
        SurveyStatisticsReportRespBO report = buildReport(survey,
                merged -> showRemoved || !Boolean.TRUE.equals(merged.getRemoved()));
        return SurveyReportExportUtils.buildDocx(survey, report, Boolean.TRUE.equals(reqVO.getHideEmpty()),
                reqVO.getChartImages());
    }

    @Override
    @Cacheable(cacheNames = "survey:public_report#10s", key = "#survey.id")
    public SurveyStatisticsReportRespBO getPublicReport(SurveyDO survey) {
        // 不包含已删除的题目，以及关闭了公开统计的题目
        return buildReport(survey, merged -> !Boolean.TRUE.equals(merged.getRemoved())
                && SurveyValueUtils.isStatEnabled(merged.getQuestion()));
    }

    /**
     * 构建统计报告
     *
     * @param survey 问卷
     * @param questionPredicate 题目的过滤条件，只统计符合条件的题目
     * @return 统计报告
     */
    private SurveyStatisticsReportRespBO buildReport(SurveyDO survey,
                                                     Predicate<SurveyMergedQuestionRespBO> questionPredicate) {
        // 1. 概览与近期趋势
        Long surveyId = survey.getId();
        LocalDateTime today = LocalDate.now().atStartOfDay();
        SurveyStatisticsReportRespBO report = new SurveyStatisticsReportRespBO().setOverview(buildOverview(survey))
                .setTrends(buildTrendList(surveyId, today.minusDays(REPORT_TREND_DAYS - 1L), today, ChronoUnit.DAYS));

        // 2. 分题统计
        List<SurveyMergedQuestionRespBO> questions = filterList(
                versionService.getMergedQuestionMap(surveyId).values(), questionPredicate);
        report.setQuestions(buildQuestionStatList(surveyId, questions, null));

        // 3. 测评汇总
        List<SurveySchema> schemas = getEvaluationSchemaList(surveyId);
        if (CollUtil.isNotEmpty(schemas)) {
            report.setEvaluation(buildEvaluationStat(surveyId, schemas));
        }
        return report;
    }

    // ==================== 首页 ====================

    @Override
    public SurveyHomeSummaryRespVO getHomeSummary(Long userId) {
        // 1. 查询协作的问卷
        Set<Long> collaboratedSurveyIds = convertSet(permissionService.getPermissionListByUserId(userId),
                SurveyPermissionDO::getSurveyId);

        // 2. 首页为个人视角，超级管理员同样只统计自己负责或协作的问卷
        return new SurveyHomeSummaryRespVO()
                .setSurveyCount(surveyService.getHomeSurveyCount(userId, null))
                .setCollectingCount(surveyService.getHomeSurveyCount(userId, SurveyStatusEnum.COLLECTING.getStatus()))
                .setAnswerCount(surveyService.getHomeAnswerCount(userId, collaboratedSurveyIds))
                .setTodayAnswerCount(getHomeTrendList(1, userId).get(0).getCount());
    }

    @Override
    public List<SurveyHomeTrendRespVO> getHomeTrendList(int days, Long userId) {
        // 1. 查询有答卷的日期
        LocalDate beginDate = LocalDate.now().minusDays(days - 1L);
        Map<String, Long> countMap = answerQueryService.getAnswerCountMapByDay(userId, beginDate.atStartOfDay());
        // 2. 补齐日期
        List<SurveyHomeTrendRespVO> trends = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            String date = beginDate.plusDays(i).toString();
            trends.add(new SurveyHomeTrendRespVO().setDate(date).setCount(countMap.getOrDefault(date, 0L)));
        }
        return trends;
    }

}
