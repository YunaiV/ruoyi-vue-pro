package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveySchemaChecker;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyPipingEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationDimension;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationLevel;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;

/**
 * 问卷发布检查工具类；内容自身的检查由 {@link SurveySchemaChecker} 完成，这里补充依赖设置、名额与历史版本的部分
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyPublishCheckUtils {

    /**
     * 匿名冲突
     */
    private static final String CODE_ANONYMOUS = "E05";
    /**
     * 预约与名额
     */
    private static final String CODE_BOOKING = "E06";
    /**
     * 与历史版本的答案形态不一致
     */
    private static final String CODE_SHAPE = "E09";
    /**
     * 投放设置
     */
    private static final String CODE_SETTING = "E10";
    /**
     * 包含敏感词
     */
    private static final String CODE_SENSITIVE_WORD = "E11";
    /**
     * 动态选项不可用
     */
    private static final String CODE_OPTION_SOURCE = "E12";

    /**
     * 定位目标：设计器中的题目
     */
    private static final String TARGET_QUESTION = "question";
    /**
     * 定位目标：收集设置
     */
    private static final String TARGET_SETTING = "setting";
    /**
     * 定位目标：预约时段
     */
    private static final String TARGET_BOOKING = "booking";
    /**
     * 定位目标：填报对象
     */
    private static final String TARGET_RESPONDENT = "respondent";
    /**
     * 定位目标：公开查询
     */
    private static final String TARGET_QUERY = "query";
    /**
     * 定位目标：设计器顶部的问卷标题与说明
     */
    private static final String TARGET_SURVEY = "survey";
    /**
     * 定位目标：测评设置
     */
    private static final String TARGET_EVALUATION = "evaluation";

    /**
     * 题型属性中对填写者展示的文案：图文说明正文、占位提示、单位、低分与高分文案、横向填空的句子、
     * 自定义正则与选项补充内容的提示、满额提示
     */
    private static final List<String> TEXT_PROPS = Collections.unmodifiableList(Arrays.asList(
            "content", "placeholder", "unit", "lowText", "highText", "template",
            SurveyValueUtils.PROP_PATTERN_MESSAGE, SurveyValueUtils.PROP_OTHER_PLACEHOLDER,
            SurveyValueUtils.PROP_QUOTA_FULL_TEXT));

    /**
     * 检查问卷草稿与投放设置是否可以发布
     *
     * @param survey 问卷，须包含 content 与投放设置；content 中的动态选项须已填充为当前可选的选项
     * @param respondentCount 名单人数；没有固定名单的问卷为空
     * @param bookingQuestionKeys 已设置时段的预约题 Key
     * @param optionQuotaQuestionKeys 已设置选项名额的题目 Key
     * @param versions 历史版本列表，按版本号倒序，须包含 content；尚未发布过时为空列表
     * @param sensitiveWordFinder 查找纯文本中的敏感词，没有命中时返回空列表
     * @param optionSourceErrorFinder 查找题目的动态选项无法使用的原因，可以使用时返回 null
     * @return 阻断发布的错误，为空表示可以发布
     */
    public static List<SurveyCheckItem> check(SurveyDO survey, Long respondentCount, Set<String> bookingQuestionKeys,
                                              Set<String> optionQuotaQuestionKeys, List<SurveyVersionDO> versions,
                                              Function<String, List<String>> sensitiveWordFinder,
                                              Function<SurveyQuestion, String> optionSourceErrorFinder) {
        // 1. 检查问卷内容自身
        SurveySchema schema = survey.getContent();
        List<SurveyCheckItem> items = new ArrayList<>(SurveySchemaChecker.check(schema));

        // 2.1 检查投放设置：匿名、填写身份、公开查询
        checkAnonymous(survey, items);
        checkAccess(survey, respondentCount, items);
        checkShareQueries(survey, items);
        // 2.2 检查预约时段
        Map<String, String> labels = buildQuestionLabels(schema);
        checkBookings(survey, bookingQuestionKeys, labels, items);
        // 2.3 检查题目是否适用于当前的投放设置
        checkQuestionSettings(survey, labels, items);
        // 2.4 检查与历史版本的答案形态是否冲突
        checkShape(survey, versions, labels, items);
        // 2.5 检查展示文案是否包含敏感词
        checkSensitiveWords(survey, labels, sensitiveWordFinder, items);
        // 2.6 检查动态选项是否可用
        checkOptionSources(schema, labels, optionQuotaQuestionKeys, optionSourceErrorFinder, items);
        return items;
    }

    /**
     * 构建题目的定位文案；说明与分页不计入题号
     */
    private static Map<String, String> buildQuestionLabels(SurveySchema schema) {
        Map<String, String> labels = new HashMap<>();
        int number = 0;
        for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(schema)) {
            labels.putIfAbsent(question.getKey(), "第 " + (++number) + " 题");
        }
        return labels;
    }

    // ========== 投放设置 ==========

    /**
     * 检查匿名问卷不支持的设置
     */
    private static void checkAnonymous(SurveyDO survey, List<SurveyCheckItem> items) {
        if (!Boolean.TRUE.equals(survey.getAnonymous())) {
            return;
        }
        if (CollUtil.isNotEmpty(getEnabledShareQueries(survey))) {
            addItem(items, CODE_ANONYMOUS, TARGET_QUERY, "匿名问卷不能开启公开查询，请先停用");
        }
        if (SurveyResultTypeEnum.VOTE.getType().equals(SurveySettingUtils.getCollect(survey).getResultType())) {
            addItem(items, CODE_ANONYMOUS, TARGET_SETTING, "匿名问卷不能公开投票结果，请更换提交后的展示内容");
        }
        if (Boolean.TRUE.equals(SurveySettingUtils.getCollect(survey).getCheckInEnabled())) {
            addItem(items, CODE_ANONYMOUS, TARGET_SETTING, "匿名问卷不能开启签到核销，请先关闭");
        }
    }

    /**
     * 检查填写身份所需的密码与名单；复制、导入的问卷不带密码与名单
     */
    private static void checkAccess(SurveyDO survey, Long respondentCount, List<SurveyCheckItem> items) {
        Integer accessMode = survey.getAccessMode();
        if (SurveyAccessModeEnum.PASSWORD.getMode().equals(accessMode)) {
            if (StrUtil.isEmpty(SurveySettingUtils.getCollect(survey).getPassword())) {
                addItem(items, CODE_SETTING, TARGET_SETTING, "已选择密码访问，请设置访问密码");
            }
        } else if (SurveyAccessModeEnum.WHITELIST.getMode().equals(accessMode)) {
            if (respondentCount != null && respondentCount == 0) {
                addItem(items, CODE_SETTING, TARGET_RESPONDENT, "已选择外部白名单，请先添加名单");
            }
        } else if (SurveyAccessModeEnum.PRIVATE.getMode().equals(accessMode)) {
            if (survey.getRespondentScope() == null) {
                addItem(items, CODE_SETTING, TARGET_SETTING, "已选择内部员工填写，请设置填写范围");
            } else if (SurveyRespondentScopeEnum.SPECIFIED.getScope().equals(survey.getRespondentScope())
                    && respondentCount != null && respondentCount == 0) {
                addItem(items, CODE_SETTING, TARGET_RESPONDENT, "已选择指定员工填写，请先添加员工");
            }
        }
    }

    /**
     * 检查题目是否适用于当前的投放设置：成员、部门名单不对外公开，匿名问卷不公开实时票数
     */
    private static void checkQuestionSettings(SurveyDO survey, Map<String, String> labels, List<SurveyCheckItem> items) {
        boolean internal = SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode());
        for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(survey.getContent())) {
            SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
            if (!internal && type.isOrganizationSelect()) {
                addQuestionItem(items, CODE_SETTING, TARGET_QUESTION, question.getKey(), labels.get(question.getKey())
                        + "为" + type.getName() + "题，仅支持内部员工填写，请将访问模式改为内部员工填写或删除该题");
            }
            if (Boolean.TRUE.equals(survey.getAnonymous()) && SurveyValueUtils.isVoteStatShown(question)) {
                addQuestionItem(items, CODE_ANONYMOUS, TARGET_QUESTION, question.getKey(),
                        labels.get(question.getKey()) + "开启了作答页实时票数，匿名问卷不支持，请先关闭");
            }
        }
    }

    /**
     * 检查公开查询的条件题；保存设置后，草稿可能又删除了题目或修改了题型
     */
    private static void checkShareQueries(SurveyDO survey, List<SurveyCheckItem> items) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(survey.getContent());
        for (SurveyDO.ShareQuery shareQuery : getEnabledShareQueries(survey)) {
            if (!questionMap.keySet().containsAll(shareQuery.getConditionKeys())) {
                addItem(items, CODE_SETTING, TARGET_QUERY,
                        "公开查询「" + shareQuery.getName() + "」的条件题已被删除，请重新选择或停用");
                continue;
            }
            boolean invalid = shareQuery.getConditionKeys().stream().map(questionMap::get)
                    .anyMatch(question -> !SurveyQuestionTypeEnum.isQueryCondition(question.getType()));
            if (invalid) {
                addItem(items, CODE_SETTING, TARGET_QUERY,
                        "公开查询「" + shareQuery.getName() + "」的条件题须为单行文本、数字、日期、单选或随机编号题，请重新选择或停用");
            }
        }
    }

    /**
     * 获得已开启的公开查询
     */
    private static List<SurveyDO.ShareQuery> getEnabledShareQueries(SurveyDO survey) {
        return filterList(survey.getShareQueries(), shareQuery -> Boolean.TRUE.equals(shareQuery.getEnabled()));
    }

    // ========== 预约时段 ==========

    /**
     * 检查预约题是否已设置时段
     */
    private static void checkBookings(SurveyDO survey, Set<String> bookingQuestionKeys, Map<String, String> labels,
                                      List<SurveyCheckItem> items) {
        // 1. 筛选预约题
        List<SurveyQuestion> questions = filterList(SurveySchemaUtils.getAnswerableQuestions(survey.getContent()),
                question -> SurveyQuestionTypeEnum.BOOKING.getType().equals(question.getType()));

        // 2. 逐题检查
        for (SurveyQuestion question : questions) {
            if (!bookingQuestionKeys.contains(question.getKey())) {
                addQuestionItem(items, CODE_BOOKING, TARGET_BOOKING, question.getKey(),
                        labels.get(question.getKey()) + "尚未设置预约时段");
            }
        }
    }

    // ========== 历史版本 ==========

    /**
     * 检查题目的答案形态是否与全部历史版本冲突；没有答卷时也要检查，旧版本可能仍有人在填写
     */
    private static void checkShape(SurveyDO survey, List<SurveyVersionDO> versions, Map<String, String> labels,
                                   List<SurveyCheckItem> items) {
        // 从新到旧逐个版本比对，每道题只提示一次
        List<SurveyQuestion> questions = SurveySchemaUtils.getAnswerableQuestions(survey.getContent());
        Set<String> conflictKeys = new HashSet<>();
        for (SurveyVersionDO version : versions) {
            Map<String, SurveyQuestion> historyMap = SurveySchemaUtils.getQuestionMap(version.getContent());
            for (SurveyQuestion question : questions) {
                SurveyQuestion history = historyMap.get(question.getKey());
                if (history == null || SurveyAnswerUtils.isSameShape(question, history)
                        || !conflictKeys.add(question.getKey())) {
                    continue;
                }
                String message = ObjUtil.equal(question.getType(), history.getType())
                        ? "的列或子题类型与历史版本不一致，请删除后新建"
                        : "已由" + getTypeName(history.getType()) + "改为" + getTypeName(question.getType()) + "，请删除后新建题目";
                addQuestionItem(items, CODE_SHAPE, TARGET_QUESTION, question.getKey(),
                        labels.get(question.getKey()) + message);
            }
        }
    }

    /**
     * 获得题型名称，未知题型返回编码
     */
    private static String getTypeName(String type) {
        SurveyQuestionTypeEnum typeEnum = SurveyQuestionTypeEnum.of(type);
        return typeEnum != null ? typeEnum.getName() : type;
    }

    // ========== 动态选项 ==========

    /**
     * 检查动态选项题目：系统字典、外部接口须有可用选项；选项会随时变化，不支持选项名额
     */
    private static void checkOptionSources(SurveySchema schema, Map<String, String> labels,
                                           Set<String> optionQuotaQuestionKeys,
                                           Function<SurveyQuestion, String> optionSourceErrorFinder,
                                           List<SurveyCheckItem> items) {
        for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(schema)) {
            String label = labels.get(question.getKey());
            // 1. 题目自身
            String error = optionSourceErrorFinder.apply(question);
            if (error != null) {
                addQuestionItem(items, CODE_OPTION_SOURCE, TARGET_QUESTION, question.getKey(), label + error);
            }
            if (SurveyValueUtils.isDynamicOption(question) && optionQuotaQuestionKeys.contains(question.getKey())) {
                addQuestionItem(items, CODE_OPTION_SOURCE, TARGET_QUESTION, question.getKey(),
                        label + "的选项来自系统字典或外部接口，暂不支持选项名额，请删除名额或改为静态选项");
            }
            // 2. 子表单的子题
            for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
                String childError = optionSourceErrorFinder.apply(child);
                if (childError != null) {
                    addQuestionItem(items, CODE_OPTION_SOURCE, TARGET_QUESTION, question.getKey(),
                            label + "的子题「" + SurveyAnswerUtils.toSingleLineText(child.getTitle()) + "」" + childError);
                }
            }
        }
    }

    // ========== 敏感词 ==========

    /**
     * 检查问卷标题、说明、收集设置、测评与题目中对填写者展示的文案是否包含敏感词；同一位置的多个敏感词合并为一项
     */
    private static void checkSensitiveWords(SurveyDO survey, Map<String, String> labels,
                                            Function<String, List<String>> sensitiveWordFinder,
                                            List<SurveyCheckItem> items) {
        // 1.1 标题与说明
        String titleWords = findSensitiveWords(Collections.singletonList(survey.getTitle()), sensitiveWordFinder);
        if (!titleWords.isEmpty()) {
            addItem(items, CODE_SENSITIVE_WORD, TARGET_SURVEY, "问卷标题包含敏感词：" + titleWords);
        }
        String descriptionWords = findSensitiveWords(Collections.singletonList(survey.getDescription()), sensitiveWordFinder);
        if (!descriptionWords.isEmpty()) {
            addItem(items, CODE_SENSITIVE_WORD, TARGET_SURVEY, "问卷说明包含敏感词：" + descriptionWords);
        }
        // 1.2 收集设置：关闭提示、提交确认提示、感谢语与微信分享文案
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        String closedWords = findSensitiveWords(Collections.singletonList(collect.getClosedMessage()), sensitiveWordFinder);
        if (!closedWords.isEmpty()) {
            addItem(items, CODE_SENSITIVE_WORD, TARGET_SETTING, "收集设置中的关闭提示包含敏感词：" + closedWords);
        }
        String confirmWords = findSensitiveWords(Collections.singletonList(collect.getSubmitConfirmMessage()), sensitiveWordFinder);
        if (!confirmWords.isEmpty()) {
            addItem(items, CODE_SENSITIVE_WORD, TARGET_SETTING, "收集设置中的提交确认提示包含敏感词：" + confirmWords);
        }
        String resultWords = findSensitiveWords(Collections.singletonList(collect.getResultMessage()), sensitiveWordFinder);
        if (!resultWords.isEmpty()) {
            addItem(items, CODE_SENSITIVE_WORD, TARGET_SETTING, "收集设置中的感谢语包含敏感词：" + resultWords);
        }
        String wechatShareWords = findSensitiveWords(Arrays.asList(collect.getWechatShareTitle(), collect.getWechatShareDesc()),
                sensitiveWordFinder);
        if (!wechatShareWords.isEmpty()) {
            addItem(items, CODE_SENSITIVE_WORD, TARGET_SETTING, "收集设置中的微信分享文案包含敏感词：" + wechatShareWords);
        }
        // 1.3 测评：维度名称，以及总分、各维度的等级名称与评语
        String evaluationWords = findSensitiveWords(getEvaluationTexts(survey.getContent().getEvaluation()), sensitiveWordFinder);
        if (!evaluationWords.isEmpty()) {
            addItem(items, CODE_SENSITIVE_WORD, TARGET_EVALUATION, "测评的维度或等级包含敏感词：" + evaluationWords);
        }

        // 2. 题目；图文说明、图片轮播、分页符没有题号，用题型名称提示
        for (SurveyQuestion question : survey.getContent().getQuestions()) {
            List<String> texts = new ArrayList<>();
            collectQuestionTexts(question, texts);
            String questionWords = findSensitiveWords(texts, sensitiveWordFinder);
            if (!questionWords.isEmpty()) {
                String label = labels.getOrDefault(question.getKey(), getTypeName(question.getType()));
                addQuestionItem(items, CODE_SENSITIVE_WORD, TARGET_QUESTION, question.getKey(),
                        label + "包含敏感词：" + questionWords);
            }
        }
    }

    /**
     * 查找多段文案中的敏感词；先转纯文本，标签属性不会误报，被标签拆开的词也能命中
     *
     * @return 去重后的敏感词，以顿号分隔；没有命中时返回空串
     */
    private static String findSensitiveWords(List<String> texts, Function<String, List<String>> sensitiveWordFinder) {
        Set<String> words = new LinkedHashSet<>();
        for (String text : texts) {
            // 引用的题目 Key 不展示给填写者，不参与检查
            String plainText = SurveyPipingEngine.removeReferences(SurveyTextUtils.toPlainText(text));
            if (!plainText.isEmpty()) {
                words.addAll(sensitiveWordFinder.apply(plainText));
            }
        }
        return String.join("、", words);
    }

    /**
     * 获得测评对填写者展示的文案；没有开启测评时为空
     */
    private static List<String> getEvaluationTexts(SurveyEvaluationConfig evaluation) {
        if (evaluation == null || !Boolean.TRUE.equals(evaluation.getEnabled())) {
            return Collections.emptyList();
        }
        List<String> texts = new ArrayList<>();
        List<SurveyEvaluationLevel> levels = new ArrayList<>(CollUtil.emptyIfNull(evaluation.getLevels()));
        for (SurveyEvaluationDimension dimension : CollUtil.emptyIfNull(evaluation.getDimensions())) {
            texts.add(dimension.getName());
            levels.addAll(CollUtil.emptyIfNull(dimension.getLevels()));
        }
        for (SurveyEvaluationLevel level : levels) {
            texts.add(level.getName());
            texts.add(level.getDescription());
        }
        return texts;
    }

    /**
     * 收集题目对填写者展示的文案，包含子表单的子题
     */
    private static void collectQuestionTexts(SurveyQuestion question, List<String> texts) {
        // 1. 标题、说明、选项与行列
        texts.add(question.getTitle());
        texts.add(question.getDescription());
        collectOptionTexts(question.getOptions(), texts);
        collectAxisTexts(question.getRows(), texts);
        collectAxisTexts(question.getCols(), texts);
        collectAxisTexts(question.getBlanks(), texts);

        // 2. 题型属性，包含各分值的释义与追问提示、轮播图片的说明
        for (String prop : TEXT_PROPS) {
            texts.add(SurveyValueUtils.toText(SurveyValueUtils.getProp(question, prop)));
        }
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type != null && type.isText()) {
            texts.add(SurveyValueUtils.toText(SurveyValueUtils.getProp(question, SurveyValueUtils.PROP_DEFAULT_VALUE)));
        }
        Object scoreConfigs = SurveyValueUtils.getProp(question, SurveyValueUtils.PROP_SCORE_CONFIGS);
        for (Object value : SurveyValueUtils.asMap(scoreConfigs).values()) {
            Map<String, Object> scoreConfig = SurveyValueUtils.asMap(value);
            texts.add(SurveyValueUtils.toText(scoreConfig.get("explain")));
            texts.add(SurveyValueUtils.toText(scoreConfig.get("placeholder")));
        }
        for (Object image : SurveyValueUtils.asList(SurveyValueUtils.getProp(question, SurveyValueUtils.PROP_IMAGES))) {
            texts.add(SurveyValueUtils.toText(SurveyValueUtils.asMap(image).get("caption")));
        }

        // 3. 子题
        for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
            collectQuestionTexts(child, texts);
        }
    }

    /**
     * 收集各级选项的文案与补充说明
     */
    private static void collectOptionTexts(List<SurveyOption> options, List<String> texts) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            texts.add(option.getLabel());
            texts.add(option.getDescription());
            collectOptionTexts(option.getChildren(), texts);
        }
    }

    /**
     * 收集矩阵行列、填空项的文案
     */
    private static void collectAxisTexts(List<SurveyAxis> axes, List<String> texts) {
        for (SurveyAxis axis : CollUtil.emptyIfNull(axes)) {
            texts.add(axis.getLabel());
            texts.add(axis.getPlaceholder());
            collectOptionTexts(axis.getOptions(), texts);
        }
    }

    // ========== 公共方法 ==========

    /**
     * 添加检查结果
     */
    private static void addItem(List<SurveyCheckItem> items, String code, String target, String message) {
        items.add(new SurveyCheckItem().setCode(code).setTarget(target).setMessage(message));
    }

    /**
     * 添加带题目定位的检查结果
     */
    private static void addQuestionItem(List<SurveyCheckItem> items, String code, String target,
                                        String questionKey, String message) {
        items.add(new SurveyCheckItem().setCode(code).setTarget(target).setMessage(message).setQuestionKey(questionKey));
    }

}
