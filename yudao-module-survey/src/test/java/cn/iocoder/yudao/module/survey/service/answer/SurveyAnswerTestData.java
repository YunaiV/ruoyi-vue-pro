package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyDeviceEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveySystemItemContext;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationDimension;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationLevel;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyMergedQuestionUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 答卷与统计单测共用的数据构造
 *
 * @author 芋道源码
 */
public class SurveyAnswerTestData {

    public static final Long SURVEY_ID = 1024L;
    /**
     * 历史版本：q_1 多一个「保密」选项，另有已删除的 q_old
     */
    public static final Integer OLD_VERSION = 1;
    public static final Integer VERSION = 2;

    public static final LocalDateTime SUBMIT_TIME = LocalDateTime.of(2026, 1, 10, 10, 30, 15);

    public static final String LONG_TEXT = String.join("", Collections.nCopies(200, "长"));

    public static SurveySchema buildSchema(Integer version) {
        return VERSION.equals(version) ? buildLatestSchema() : buildOldSchema();
    }

    private static SurveySchema buildOldSchema() {
        return new SurveySchema().setQuestions(Arrays.asList(
                question("q_1", "radio", "性别").setOptions(Arrays.asList(
                        option("m", "先生"), option("f", "女士"), option("x", "保密"))),
                question("q_3", "nps", "推荐意愿"),
                question("q_old", "radio", "旧题").setOptions(Collections.singletonList(option("o1", "旧选项")))));
    }

    private static SurveySchema buildLatestSchema() {
        List<SurveyQuestion> questions = Arrays.asList(
                question("q_1", "radio", "性别").setOptions(Arrays.asList(option("m", "男"), option("f", "女"))),
                question("q_2", "checkbox", "关注点").setOptions(Arrays.asList(option("p", "价格"),
                        option("q", "质量"), option("o", "其他").setOther(true))),
                question("q_3", "nps", "推荐意愿"),
                question("q_4", "input_textarea", "建议"),
                question("q_5", "matrix_scale", "评价").setRows(Arrays.asList(axis("r1", "服务"), axis("r2", "环境"))),
                question("q_6", "sort", "排序").setOptions(Arrays.asList(option("a", "甲"),
                        option("b", "乙"), option("c", "丙"))),
                question("q_7", "proportion", "比重").setOptions(Arrays.asList(option("a", "甲"), option("b", "乙"))),
                question("q_8", "cascader", "地点").setOptions(Arrays.asList(
                        option("a", "A 区").setChildren(Arrays.asList(option("a1", "A1 栋"), option("a2", "A2 栋"))),
                        option("b", "B 区").setChildren(Collections.singletonList(option("b1", "B1 栋"))))),
                question("q_9", "date_range", "日期"),
                question("q_10", "input_mobile", "手机号"),
                question("q_11", "matrix_radio", "满意度").setRows(Arrays.asList(axis("r1", "食堂"), axis("r2", "班车")))
                        .setCols(Arrays.asList(axis("c1", "满意"), axis("c2", "不满意"))),
                question("q_12", "input_number", "年龄"),
                question("q_13", "upload", "附件"));
        SurveyEvaluationConfig evaluation = new SurveyEvaluationConfig().setEnabled(true)
                .setItems(Collections.singletonList(new SurveyEvaluationItem().setQuestionKey("q_1")
                        .setDimensionKey("d_1").setMode(SurveyScoreEngine.MODE_OPTION_SUM)
                        .setScores(buildScores())))
                .setDimensions(Collections.singletonList(new SurveyEvaluationDimension().setKey("d_1").setName("态度")
                        .setLevels(buildLevels("dl"))))
                .setLevels(buildLevels("l"));
        return new SurveySchema().setQuestions(questions).setEvaluation(evaluation);
    }

    private static Map<String, BigDecimal> buildScores() {
        Map<String, BigDecimal> scores = new LinkedHashMap<>();
        scores.put("m", BigDecimal.TEN);
        scores.put("f", BigDecimal.valueOf(4));
        return scores;
    }

    private static List<SurveyEvaluationLevel> buildLevels(String prefix) {
        return Arrays.asList(
                new SurveyEvaluationLevel().setKey(prefix + "_1").setName("一般")
                        .setMin(BigDecimal.ZERO).setMax(BigDecimal.valueOf(5)),
                new SurveyEvaluationLevel().setKey(prefix + "_2").setName("优秀").setMin(BigDecimal.valueOf(5)));
    }

    /**
     * 版本列表，按版本号倒序
     */
    public static List<SurveyVersionDO> buildVersions(boolean anonymous) {
        return Arrays.asList(buildVersion(VERSION, anonymous), buildVersion(OLD_VERSION, anonymous));
    }

    private static SurveyVersionDO buildVersion(Integer version, boolean anonymous) {
        return SurveyVersionDO.builder().id(version.longValue()).surveyId(SURVEY_ID).version(version)
                .anonymous(anonymous).content(buildSchema(version)).build();
    }

    /**
     * 构造一份有效、实名的正式答卷
     *
     * @param answers 键值交替的答案
     */
    public static SurveyAnswerDO buildAnswer(Integer version, Object... answers) {
        Map<String, Object> answerMap = map(answers);
        SurveyScoreResult score = score(version, answerMap);
        SurveyAnswerDO answer = SurveyAnswerDO.builder().clientAnswerId(IdUtil.fastUUID()).surveyId(SURVEY_ID)
                .version(version).channelCode("default").status(SurveyAnswerStatusEnum.VALID.getStatus())
                .answers(answerMap).totalScore(score != null ? score.getTotal() : null)
                .dimensionScores(score != null ? score.getDimensions() : null)
                .userId(100L).deptId(10L).startTime(SUBMIT_TIME.minusMinutes(2)).endTime(SUBMIT_TIME)
                .duration(120).userIp("127.0.0.1").userAgent("Mozilla").extValue("ext").anonymous(false).build();
        answer.setCreator("100"); // 由员工本人提交；单测没有登录用户，不会自动填充
        return answer;
    }

    /**
     * 用真实引擎把答卷展开为统计明细
     */
    public static List<SurveyItem> buildItems(SurveyAnswerDO answer) {
        List<SurveyItem> items = new ArrayList<>(
                SurveyItemProjector.project(buildSchema(answer.getVersion()), answer.getAnswers()));
        items.addAll(SurveyItemProjector.projectSystem(new SurveySystemItemContext()
                .setAnonymous(answer.getAnonymous()).setInternal(true).setChannelCode(answer.getChannelCode())
                .setDuration(answer.getDuration()).setDevice(SurveyDeviceEnum.PC.getDevice())
                .setDeptId(answer.getDeptId()).setScore(score(answer.getVersion(), answer.getAnswers()))));
        items.forEach(item -> item.setAnswerId(answer.getId()));
        return items;
    }

    private static SurveyScoreResult score(Integer version, Map<String, Object> answers) {
        SurveySchema schema = buildSchema(version);
        return SurveyScoreEngine.score(schema, SurveyLogicEngine.evaluate(schema, answers), answers);
    }

    public static Map<String, Object> choice(String... keys) {
        return map("keys", Arrays.asList(keys));
    }

    public static Map<String, Object> map(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }

    private static SurveyQuestion question(String key, String type, String title) {
        return new SurveyQuestion().setKey(key).setType(type).setTitle(title);
    }

    private static SurveyOption option(String key, String label) {
        return new SurveyOption().setKey(key).setLabel(label);
    }

    private static SurveyAxis axis(String key, String label) {
        return new SurveyAxis().setKey(key).setLabel(label);
    }

    /**
     * mock 问卷内容列表与合并后的题目，按 versionService 当前返回的历史版本与内容计算
     */
    public static void mockVersionContent(SurveyVersionService versionService) {
        when(versionService.getSchemaList(any())).thenAnswer(invocation -> {
            Long surveyId = invocation.getArgument(0);
            return convertList(versionService.getVersionListBySurveyId(surveyId),
                    version -> versionService.getSchema(surveyId, version.getVersion()));
        });
        when(versionService.getMergedQuestionMap(any())).thenAnswer(invocation -> {
            Long surveyId = invocation.getArgument(0);
            return SurveyMergedQuestionUtils.mergeQuestionMap(versionService.getVersionListBySurveyId(surveyId),
                    version -> versionService.getSchema(surveyId, version));
        });
    }

}
