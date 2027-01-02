package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HtmlUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveySchemaChecker;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyPipingEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.*;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyQuestionBuildReqBO;
import lombok.Data;
import lombok.experimental.UtilityClass;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

import java.math.BigDecimal;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SURVEY_CONTENT_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SURVEY_CONTENT_TOO_LARGE;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.TEMPLATE_CONTENT_INVALID;
import static cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum.*;

/**
 * 问卷内容工具类：入库前校验结构与大小、按白名单清洗富文本，处理模板内容，以及由简单描述生成题目
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyContentUtils {

    /**
     * 单份问卷的题目上限，包含子题
     */
    public static final int MAX_QUESTION_COUNT = 500;
    /**
     * 单份问卷的逻辑规则上限
     */
    private static final int MAX_LOGIC_COUNT = 500;
    /**
     * 常用题组的题目上限
     */
    private static final int MAX_GROUP_QUESTION_COUNT = 100;
    /**
     * 问卷内容 JSON 的大小上限，单位字节
     */
    private static final int MAX_CONTENT_BYTES = 2 * 1024 * 1024;
    /**
     * 提交按钮文案的最大长度
     */
    private static final int SUBMIT_BUTTON_TEXT_MAX_LENGTH = 20;

    /**
     * 按纯文本使用的题目属性，不清洗标签；正则中的尖括号、与号等是有效内容
     */
    private static final List<String> PLAIN_TEXT_PROPS = Collections.unmodifiableList(Arrays.asList(
            SurveyValueUtils.PROP_PATTERN, SurveyValueUtils.PROP_PATTERN_MESSAGE,
            SurveyValueUtils.PROP_DEFAULT_VALUE, SurveyValueUtils.PROP_OTHER_PLACEHOLDER,
            SurveyValueUtils.PROP_QUOTA_FULL_TEXT));

    /**
     * 相对地址的解析基准，仅用于 Jsoup 判断协议，不会写入结果
     */
    private static final String BASE_URI = "http://localhost/";
    /**
     * 不允许 style，避免用定位样式伪造覆盖层
     */
    private static final Safelist SAFELIST = Safelist.relaxed()
            .addTags("s", "hr", "font")
            .addAttributes("a", "target")
            .addAttributes("font", "color")
            .addEnforcedAttribute("a", "rel", "noopener noreferrer")
            .removeProtocols("a", "href", "ftp")
            .preserveRelativeLinks(true);

    /**
     * 支持由简单描述生成的题型；其余题型需要在设计器内配置，简单描述无法表达
     */
    public static final List<SurveyQuestionTypeEnum> QUESTION_BUILD_TYPES = Collections.unmodifiableList(Arrays.asList(
            INPUT_TEXT, INPUT_TEXTAREA, INPUT_NUMBER, INPUT_MOBILE, INPUT_EMAIL, INPUT_ID_CARD,
            RADIO, CHECKBOX, BOOLEAN, SELECT_RADIO, SELECT_CHECKBOX, RATE, SCALE, NPS, SLIDER, SORT, PROPORTION,
            DATE, TIME, MATRIX_RADIO, MATRIX_CHECKBOX, MATRIX_SCALE, DESCRIPTION, PAGE_BREAK));

    /**
     * 随机标识的长度，不含前缀
     */
    private static final int RANDOM_KEY_LENGTH = 8;
    /**
     * 由简单描述生成题目时，标题的最大长度
     */
    private static final int TITLE_MAX_LENGTH = 500;
    /**
     * 站内信、邮件中问卷标题的最大长度
     */
    private static final int MESSAGE_TITLE_MAX_LENGTH = 50;
    /**
     * 由简单描述生成题目时，选项与行列名称的最大长度
     */
    private static final int LABEL_MAX_LENGTH = 200;
    /**
     * 由简单描述生成题目时，选项与行列的数量上限
     */
    private static final int MAX_OPTION_COUNT = 100;
    /**
     * 评分题的档位上限，对应 0 至 10 分
     */
    private static final int MAX_RATING_LEVEL_COUNT = 11;
    /**
     * 选项名称与它相同时，自动带上补充填写框
     */
    private static final String OTHER_LABEL = "其他";

    /**
     * 问卷模板的内容
     *
     * @author 芋道源码
     */
    @Data
    private static class SurveyTemplateContent {

        /**
         * 问卷内容
         */
        private SurveySchema schema;

    }

    /**
     * 常用题组的内容
     *
     * @author 芋道源码
     */
    @Data
    private static class QuestionTemplateContent {

        /**
         * 题目
         */
        private List<SurveyQuestion> questions;
        /**
         * 逻辑规则
         */
        private List<SurveyLogicRule> logicRules;

    }

    // ==================== 清洗内容 ====================

    /**
     * 清洗问卷内容；仅校验结构与大小，不要求内容完整，便于保存编辑中的草稿
     *
     * @param schema 问卷内容，会被修改
     * @return 问卷内容
     */
    public static SurveySchema clean(SurveySchema schema) {
        // 1. 补齐默认值，并校验数量
        schema.setQuestions(ObjUtil.defaultIfNull(schema.getQuestions(), new ArrayList<>()))
                .setLogicRules(ObjUtil.defaultIfNull(schema.getLogicRules(), new ArrayList<>()))
                .setStyle(ObjUtil.defaultIfNull(schema.getStyle(), SurveySchemaUtils.createDefaultStyle()));
        validateCount(schema);
        // 2. 题目与逻辑
        schema.setWelcome(cleanHtml(schema.getWelcome()));
        for (SurveyQuestion question : schema.getQuestions()) {
            cleanQuestion(question, false);
        }
        for (SurveyLogicRule rule : schema.getLogicRules()) {
            if (rule == null || StrUtil.isBlank(rule.getAction())) {
                throw exception(SURVEY_CONTENT_INVALID, "存在无效的逻辑规则");
            }
            if (CollUtil.contains(rule.getConditions(), Objects::isNull)) {
                throw exception(SURVEY_CONTENT_INVALID, "存在空的逻辑条件");
            }
        }
        // 3. 外观、测评与多语言
        cleanStyle(schema.getStyle());
        cleanEvaluation(schema.getEvaluation());
        cleanI18n(schema);
        // 4. 大小
        validateSize(schema);
        return schema;
    }

    /**
     * 校验内容大小
     */
    private static void validateSize(SurveySchema schema) {
        if (StrUtil.utf8Bytes(SurveySchemaUtils.toJson(schema)).length > MAX_CONTENT_BYTES) {
            throw exception(SURVEY_CONTENT_TOO_LARGE, "不能超过 2 MB");
        }
    }

    /**
     * 校验题目（包含子题）与逻辑规则的数量
     */
    private static void validateCount(SurveySchema schema) {
        int count = 0;
        for (SurveyQuestion question : schema.getQuestions()) {
            if (question == null) {
                throw exception(SURVEY_CONTENT_INVALID, "存在空题目");
            }
            count += 1 + CollUtil.size(question.getChildren());
        }
        if (count > MAX_QUESTION_COUNT) {
            throw exception(SURVEY_CONTENT_TOO_LARGE, "题目不能超过 " + MAX_QUESTION_COUNT + " 道");
        }
        if (schema.getLogicRules().size() > MAX_LOGIC_COUNT) {
            throw exception(SURVEY_CONTENT_TOO_LARGE, "逻辑规则不能超过 " + MAX_LOGIC_COUNT + " 条");
        }
    }

    /**
     * 清洗题目的文案与属性，并校验标识
     */
    private static void cleanQuestion(SurveyQuestion question, boolean child) {
        if (question == null || SurveyQuestionTypeEnum.of(question.getType()) == null) {
            throw exception(SURVEY_CONTENT_INVALID, "存在不支持的题型");
        }
        validateKey(question.getKey());
        if (SurveyOptionSourceEnum.of(question.getOptionSource()) == null) {
            throw exception(SURVEY_CONTENT_INVALID, "存在不支持的选项来源");
        }
        if (child && CollUtil.isNotEmpty(question.getChildren())) {
            throw exception(SURVEY_CONTENT_INVALID, "子表单只支持一层");
        }
        question.setTitle(cleanHtml(question.getTitle())).setDescription(cleanHtml(question.getDescription()))
                .setProps(cleanQuestionProps(question.getProps()));
        if (SurveyValueUtils.isDynamicOption(question)) {
            cleanOptionSource(question);
        } else {
            question.setOptionSource(null).setOptionDictType(null).setOptionHttp(null);
            cleanOptions(question.getOptions());
        }
        validateImages(question);
        cleanAxes(question.getRows());
        cleanAxes(question.getCols());
        cleanAxes(question.getBlanks());
        for (SurveyQuestion item : CollUtil.emptyIfNull(question.getChildren())) {
            cleanQuestion(item, true);
        }
    }

    /**
     * 校验图片热点的底图、图片轮播的图片地址；跳转链接由用户手工输入，编辑中可能不完整，发布时才检查
     */
    private static void validateImages(SurveyQuestion question) {
        if (IMAGE_HOTSPOT.getType().equals(question.getType())) {
            validateUrl(SurveyValueUtils.toText(SurveyValueUtils.getProp(question, SurveyValueUtils.PROP_IMAGE)));
        }
        if (CAROUSEL.getType().equals(question.getType())) {
            for (Object image : SurveyValueUtils.asList(SurveyValueUtils.getProp(question, SurveyValueUtils.PROP_IMAGES))) {
                validateUrl(SurveyValueUtils.toText(SurveyValueUtils.asMap(image).get("url")));
            }
        }
    }

    /**
     * 清洗动态选项：系统字典每次实时读取，不保存选项；外部接口的选项作为兜底快照保存
     */
    private static void cleanOptionSource(SurveyQuestion question) {
        // 1. 系统字典
        if (SurveyOptionSourceEnum.DICT.getSource().equals(question.getOptionSource())) {
            question.setOptionHttp(null).setOptions(null);
            return;
        }
        // 2.1 外部接口的配置
        question.setOptionDictType(null);
        if (question.getOptionHttp() != null) {
            question.setOptionHttp(SurveyHttpOptionUtils.normalizeConfig(question));
            String error = SurveyHttpOptionUtils.getConfigSizeError(question.getOptionHttp());
            if (error != null) {
                throw exception(SURVEY_CONTENT_INVALID, "外部接口" + error);
            }
        }
        // 2.2 兜底快照；级联保留层级，其它题型只保留一层
        boolean cascader = CASCADER.getType().equals(question.getType());
        List<SurveyOption> options = cleanSnapshotOptions(question.getOptions(), cascader);
        if (!cascader) {
            question.setOptions(SurveyHttpOptionUtils.distinctOptionList(options));
            return;
        }
        String error = SurveyHttpOptionUtils.getOptionTreeError(options);
        if (error != null) {
            throw exception(SURVEY_CONTENT_INVALID, error);
        }
        question.setOptions(options);
    }

    /**
     * 清洗兜底快照；Key 由外部接口决定，不校验格式，只保留 Key、文案与下级
     */
    private static List<SurveyOption> cleanSnapshotOptions(List<SurveyOption> options, boolean tree) {
        List<SurveyOption> result = new ArrayList<>();
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            if (option == null || StrUtil.isBlank(option.getKey())) {
                throw exception(SURVEY_CONTENT_INVALID, "存在空选项");
            }
            List<SurveyOption> children = tree ? cleanSnapshotOptions(option.getChildren(), true) : null;
            result.add(new SurveyOption().setKey(option.getKey()).setLabel(cleanHtml(option.getLabel()))
                    .setChildren(CollUtil.isEmpty(children) ? null : children));
        }
        return result;
    }

    /**
     * 清洗各级选项；补充说明按纯文本展示，保留原文
     */
    private static void cleanOptions(List<SurveyOption> options) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            if (option == null) {
                throw exception(SURVEY_CONTENT_INVALID, "存在空选项");
            }
            validateKey(option.getKey());
            validateUrl(option.getImage());
            option.setLabel(cleanHtml(option.getLabel())).setRemoved(null)
                    .setDescription(StrUtil.trimToNull(option.getDescription()));
            cleanOptions(option.getChildren());
        }
    }

    /**
     * 清洗行列与填空项
     */
    private static void cleanAxes(List<SurveyAxis> axes) {
        for (SurveyAxis axis : CollUtil.emptyIfNull(axes)) {
            if (axis == null) {
                throw exception(SURVEY_CONTENT_INVALID, "存在空的矩阵行列或填空项");
            }
            validateKey(axis.getKey());
            axis.setLabel(cleanHtml(axis.getLabel())).setPlaceholder(cleanHtml(axis.getPlaceholder()));
            cleanOptions(axis.getOptions());
        }
    }

    /**
     * 清洗题目属性，保留纯文本属性的原文
     */
    private static Map<String, Object> cleanQuestionProps(Map<String, Object> props) {
        Map<String, Object> result = cleanProps(props);
        for (String name : PLAIN_TEXT_PROPS) {
            if (result != null && props.get(name) instanceof String) {
                result.put(name, props.get(name));
            }
        }
        return result;
    }

    /**
     * 清洗属性 Map，可以是题目属性，也可以是其中嵌套的 Map
     */
    private static Map<String, Object> cleanProps(Map<String, Object> props) {
        if (props == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>(props);
        result.replaceAll((key, value) -> cleanValue(value));
        return result;
    }

    /**
     * 清洗属性值，递归处理嵌套的 Map 与列表
     */
    @SuppressWarnings("unchecked")
    private static Object cleanValue(Object value) {
        if (value instanceof String) {
            return cleanHtml((String) value);
        }
        if (value instanceof Map) {
            return cleanProps((Map<String, Object>) value);
        }
        if (value instanceof Collection) {
            return CollUtil.map((Collection<Object>) value, SurveyContentUtils::cleanValue, false);
        }
        return value;
    }

    /**
     * 清洗外观配置
     *
     * @param style 外观配置，会被修改
     * @return 外观配置
     */
    public static SurveyStyleConfig cleanStyle(SurveyStyleConfig style) {
        validateColor(style.getPrimaryColor());
        validateColor(style.getProgressColor());
        validateColor(style.getBackgroundColor());
        validateUrl(style.getBackgroundImage());
        validateUrl(style.getHeaderImage());
        validateUrl(style.getLogoUrl());
        if (!isValidUrl(style.getHeaderVideo())) {
            throw exception(SURVEY_CONTENT_INVALID, "页眉视频地址不正确");
        }
        if (style.getHeaderHeight() != null && (style.getHeaderHeight() < 80 || style.getHeaderHeight() > 400)) {
            throw exception(SURVEY_CONTENT_INVALID, "页眉高度须为 80 至 400");
        }
        // 按钮文案按纯文本展示，不清洗标签
        style.setSubmitButtonText(StrUtil.trimToNull(style.getSubmitButtonText()));
        if (StrUtil.length(style.getSubmitButtonText()) > SUBMIT_BUTTON_TEXT_MAX_LENGTH) {
            throw exception(SURVEY_CONTENT_INVALID, "提交按钮文案不能超过 " + SUBMIT_BUTTON_TEXT_MAX_LENGTH + " 个字符");
        }
        // 没有开启卷内随机抽题时，不保存其设置
        if (!Boolean.TRUE.equals(style.getRandomDrawEnabled())) {
            style.setRandomDrawCount(null).setFixedQuestionKeys(null);
        }
        return style.setFooterText(cleanHtml(style.getFooterText()));
    }

    /**
     * 清洗测评配置的文案
     */
    private static void cleanEvaluation(SurveyEvaluationConfig evaluation) {
        if (evaluation == null) {
            return;
        }
        if (CollUtil.contains(evaluation.getItems(), Objects::isNull)) {
            throw exception(SURVEY_CONTENT_INVALID, "存在空的计分题目");
        }
        cleanLevels(evaluation.getLevels());
        for (SurveyEvaluationDimension dimension : CollUtil.emptyIfNull(evaluation.getDimensions())) {
            if (dimension == null) {
                throw exception(SURVEY_CONTENT_INVALID, "存在空的测评维度");
            }
            dimension.setName(cleanHtml(dimension.getName()));
            cleanLevels(dimension.getLevels());
        }
    }

    /**
     * 清洗测评等级的文案
     */
    private static void cleanLevels(List<SurveyEvaluationLevel> levels) {
        for (SurveyEvaluationLevel level : CollUtil.emptyIfNull(levels)) {
            if (level == null) {
                throw exception(SURVEY_CONTENT_INVALID, "存在空的测评等级");
            }
            level.setName(cleanHtml(level.getName())).setDescription(cleanHtml(level.getDescription()));
        }
    }

    /**
     * 清洗多语言配置：默认语言排在首位，去掉未启用的语言、已不存在的题目与空译文
     */
    private static void cleanI18n(SurveySchema schema) {
        SurveyI18nConfig i18n = schema.getI18n();
        if (i18n == null) {
            return;
        }
        // 1. 语言；不区分大小写去重
        String defaultLocale = StrUtil.blankToDefault(StrUtil.trim(i18n.getDefaultLocale()), SurveyI18nConfig.DEFAULT_LOCALE);
        Map<String, String> localeMap = new LinkedHashMap<>();
        localeMap.put(defaultLocale.toLowerCase(), defaultLocale);
        for (String locale : CollUtil.emptyIfNull(i18n.getLocales())) {
            String value = StrUtil.trimToEmpty(locale);
            localeMap.putIfAbsent(value.toLowerCase(), value);
        }
        String error = SurveySchemaChecker.getLocaleError(localeMap.values());
        if (error != null) {
            throw exception(SURVEY_CONTENT_INVALID, error);
        }

        // 2. 译文
        Set<String> questionKeys = new HashSet<>();
        for (SurveyQuestion question : schema.getQuestions()) {
            questionKeys.add(question.getKey());
            questionKeys.addAll(convertSet(question.getChildren(), SurveyQuestion::getKey));
        }
        Map<String, SurveyLocaleTranslation> translations = new LinkedHashMap<>();
        MapUtil.emptyIfNull(i18n.getTranslations()).forEach((key, translation) -> {
            String locale = localeMap.get(key.toLowerCase());
            if (locale == null || locale.equals(defaultLocale) || translation == null) {
                return;
            }
            cleanTranslation(translation, questionKeys);
            if (!BeanUtil.isEmpty(translation)) {
                translations.put(locale, translation);
            }
        });
        i18n.setDefaultLocale(defaultLocale).setLocales(new ArrayList<>(localeMap.values()))
                .setTranslations(translations.isEmpty() ? null : translations);
    }

    /**
     * 清洗单个语言的译文；富文本规则与原文相同，空白译文清空后展示原文
     */
    private static void cleanTranslation(SurveyLocaleTranslation translation, Set<String> questionKeys) {
        Map<String, SurveyQuestionTranslation> questions = new LinkedHashMap<>();
        MapUtil.emptyIfNull(translation.getQuestions()).forEach((key, question) -> {
            if (question == null || !questionKeys.contains(key)) {
                return;
            }
            question.setTitle(cleanTranslationText(question.getTitle()))
                    .setDescription(cleanTranslationText(question.getDescription()))
                    .setContent(cleanTranslationText(question.getContent()))
                    .setPlaceholder(cleanTranslationText(question.getPlaceholder()))
                    .setOptions(cleanTranslationMap(question.getOptions()))
                    .setRows(cleanTranslationMap(question.getRows()))
                    .setColumns(cleanTranslationMap(question.getColumns()))
                    .setMinLabel(cleanTranslationText(question.getMinLabel()))
                    .setMaxLabel(cleanTranslationText(question.getMaxLabel()))
                    .setOtherPlaceholder(StrUtil.trimToNull(question.getOtherPlaceholder()));
            if (!BeanUtil.isEmpty(question)) {
                questions.put(key, question);
            }
        });
        translation.setTitle(StrUtil.trimToNull(translation.getTitle()))
                .setDescription(cleanTranslationText(translation.getDescription()))
                .setWelcome(cleanTranslationText(translation.getWelcome()))
                .setSubmitButtonText(StrUtil.trimToNull(translation.getSubmitButtonText()))
                .setQuestions(questions.isEmpty() ? null : questions);
    }

    private static Map<String, String> cleanTranslationMap(Map<String, String> texts) {
        Map<String, String> result = new LinkedHashMap<>();
        MapUtil.emptyIfNull(texts).forEach((key, text) -> {
            String value = cleanTranslationText(text);
            if (value != null) {
                result.put(key, value);
            }
        });
        return result.isEmpty() ? null : result;
    }

    private static String cleanTranslationText(String html) {
        return StrUtil.trimToNull(cleanHtml(html));
    }

    /**
     * 校验标识格式
     */
    private static void validateKey(String key) {
        if (!SurveyFormatUtils.isKey(key)) {
            throw exception(SURVEY_CONTENT_INVALID, "标识格式不正确（" + StrUtil.maxLength(key, 32) + "）");
        }
    }

    /**
     * 校验颜色格式，允许为空
     */
    private static void validateColor(String color) {
        if (StrUtil.isNotEmpty(color) && !SurveyFormatUtils.isColor(color)) {
            throw exception(SURVEY_CONTENT_INVALID, "颜色格式不正确");
        }
    }

    /**
     * 校验图片地址
     */
    private static void validateUrl(String url) {
        if (!isValidUrl(url)) {
            throw exception(SURVEY_CONTENT_INVALID, "图片地址不正确");
        }
    }

    /**
     * 是否为可用的图片、视频地址，为空时视为可用
     */
    public static boolean isValidUrl(String url) {
        return StrUtil.isEmpty(url) || HttpUtils.isHttpOrRelativeUrl(url);
    }

    /**
     * 按白名单清洗富文本
     *
     * @param html 富文本
     * @return 清洗后的富文本
     */
    public static String cleanHtml(String html) {
        // 不含标签时原样返回，避免把 & 等字符转义后回填到输入框
        if (!StrUtil.contains(html, '<')) {
            return html;
        }
        // 标签属性内的引用令牌会在代入答案时逃逸出属性
        if (SurveyPipingEngine.hasAttributeToken(html)) {
            throw exception(SURVEY_CONTENT_INVALID, "题目引用不能放在标签属性内");
        }
        return Jsoup.clean(html, BASE_URI, SAFELIST, new Document.OutputSettings().prettyPrint(false));
    }

    // ==================== 模板内容 ====================

    /**
     * 校验并清洗模板内容
     *
     * @param type 模板类型
     * @param json 模板内容
     * @return 清洗后的模板内容
     */
    public static String cleanTemplate(Integer type, String json) {
        try {
            if (SurveyTemplateTypeEnum.SURVEY.getType().equals(type)) {
                return buildSurveyTemplate(JsonUtils.parseObject(json, SurveyTemplateContent.class).getSchema());
            }
            if (SurveyTemplateTypeEnum.THEME.getType().equals(type)) {
                return buildThemeTemplate(JsonUtils.parseObject(json, SurveyStyleConfig.class));
            }
            QuestionTemplateContent content = JsonUtils.parseObject(json, QuestionTemplateContent.class);
            return buildQuestionTemplate(content.getQuestions(), content.getLogicRules());
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // 字段类型不匹配，例如题目列表传成对象
            throw exception(TEMPLATE_CONTENT_INVALID, "格式不正确");
        }
    }

    /**
     * 构建问卷模板的内容
     */
    public static String buildSurveyTemplate(SurveySchema schema) {
        if (schema == null || CollUtil.isEmpty(schema.getQuestions())) {
            throw exception(TEMPLATE_CONTENT_INVALID, "请至少添加 1 道题目");
        }
        return JsonUtils.toJsonString(new SurveyTemplateContent().setSchema(removeOptionHeaders(clean(schema))));
    }

    /**
     * 去掉外部接口的请求头；模板对其他人可见，请求头可能包含令牌
     */
    private static SurveySchema removeOptionHeaders(SurveySchema schema) {
        for (SurveyQuestion question : SurveySchemaUtils.getDynamicOptionQuestions(schema)) {
            if (question.getOptionHttp() != null) {
                question.getOptionHttp().setHeaders(null);
            }
        }
        return schema;
    }

    /**
     * 构建主题皮肤的内容
     */
    public static String buildThemeTemplate(SurveyStyleConfig style) {
        if (style == null || StrUtil.hasBlank(style.getTheme(), style.getPrimaryColor(), style.getProgressColor(),
                style.getBackgroundColor())) {
            throw exception(TEMPLATE_CONTENT_INVALID, "请设置完整的主题颜色");
        }
        // 抽题设置引用了具体的题目，不属于主题
        style.setRandomDrawEnabled(null);
        return JsonUtils.toJsonString(cleanStyle(style));
    }

    /**
     * 构建常用题组的内容；去掉引用组外题目的逻辑
     */
    public static String buildQuestionTemplate(List<SurveyQuestion> questions, List<SurveyLogicRule> logicRules) {
        if (CollUtil.isEmpty(questions)) {
            throw exception(TEMPLATE_CONTENT_INVALID, "请至少添加 1 道题目");
        }
        if (questions.size() > MAX_GROUP_QUESTION_COUNT) {
            throw exception(TEMPLATE_CONTENT_INVALID, "常用题组最多 " + MAX_GROUP_QUESTION_COUNT + " 道题");
        }
        SurveySchema schema = removeOptionHeaders(clean(
                new SurveySchema().setQuestions(questions).setLogicRules(logicRules)));
        Set<String> keys = convertSet(schema.getQuestions(), SurveyQuestion::getKey);
        schema.setLogicRules(filterList(schema.getLogicRules(), rule -> isClosedRule(rule, keys)));
        // 题组会插入到任意问卷，公式、文案引用了组外题目时插入后必然失效
        SurveyCheckItem error = CollUtil.getFirst(SurveySchemaChecker.check(schema));
        if (error != null) {
            throw exception(TEMPLATE_CONTENT_INVALID, error.getMessage());
        }
        return JsonUtils.toJsonString(new QuestionTemplateContent()
                .setQuestions(schema.getQuestions()).setLogicRules(schema.getLogicRules()));
    }

    /**
     * 判断逻辑规则是否只引用组内题目
     */
    private static boolean isClosedRule(SurveyLogicRule rule, Set<String> keys) {
        return keys.containsAll(SurveyLogicEngine.getQuestionKeys(rule));
    }

    /**
     * 解析模板的问卷内容
     *
     * @param type 模板类型
     * @param json 模板内容
     * @return 问卷内容；主题皮肤只含外观
     */
    public static SurveySchema parseTemplateSchema(Integer type, String json) {
        if (SurveyTemplateTypeEnum.SURVEY.getType().equals(type)) {
            return JsonUtils.parseObject(json, SurveyTemplateContent.class).getSchema();
        }
        if (SurveyTemplateTypeEnum.THEME.getType().equals(type)) {
            return new SurveySchema().setQuestions(Collections.emptyList()).setLogicRules(Collections.emptyList())
                    .setStyle(JsonUtils.parseObject(json, SurveyStyleConfig.class));
        }
        QuestionTemplateContent content = JsonUtils.parseObject(json, QuestionTemplateContent.class);
        return new SurveySchema().setQuestions(content.getQuestions()).setLogicRules(content.getLogicRules());
    }

    // ==================== 生成题目 ====================

    /**
     * 将 Excel、AI 给出的简单描述生成为完整题目，Key 随机
     *
     * @param buildReqBO 题目描述
     * @return 题目
     * @throws IllegalArgumentException 描述不完整，message 可直接展示给用户
     */
    public static SurveyQuestion buildQuestion(SurveyQuestionBuildReqBO buildReqBO) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(buildReqBO.getType());
        if (type == null || !QUESTION_BUILD_TYPES.contains(type)) {
            throw new IllegalArgumentException("题型不支持");
        }
        // 1. 版式节点
        SurveyQuestion question = new SurveyQuestion().setKey(createKey("q_")).setType(type.getType()).setTitle("");
        if (type == PAGE_BREAK) {
            return question;
        }
        String title = StrUtil.trimToEmpty(buildReqBO.getTitle());
        if (title.isEmpty() || title.length() > TITLE_MAX_LENGTH) {
            throw new IllegalArgumentException("题目标题不能为空，且不能超过 " + TITLE_MAX_LENGTH + " 个字符");
        }
        if (type == DESCRIPTION) {
            return question.setProps(MapUtil.<String, Object>builder(new LinkedHashMap<>())
                    .put("content", toHtml(title)).put("divider", false).build());
        }
        // 2. 可答题
        question.setTitle(toHtml(title)).setDescription(toHtml(StrUtil.emptyToNull(StrUtil.trim(buildReqBO.getDescription()))))
                .setRequired(Boolean.TRUE.equals(buildReqBO.getRequired()));
        if (type.isChoice() || type == SORT || type == PROPORTION) {
            question.setOptions(buildOptions(type, buildReqBO.getOptions()));
        }
        if (type.isFixedMatrix()) {
            question.setRows(buildAxes(buildReqBO.getRows(), "r_", "矩阵行", 1));
            if (type != MATRIX_SCALE) {
                question.setCols(buildAxes(buildReqBO.getOptions(), "c_", "选项", 2));
            }
        }
        return question.setProps(buildProps(type, buildReqBO));
    }

    /**
     * 根据名称构建选项，判断题默认为「是」「否」
     */
    private static List<SurveyOption> buildOptions(SurveyQuestionTypeEnum type, List<String> labels) {
        if (type == BOOLEAN && CollUtil.isEmpty(labels)) {
            labels = Arrays.asList("是", "否");
        }
        List<String> validLabels = validateLabels(labels, "选项", 2);
        if (type == BOOLEAN && validLabels.size() != 2) {
            throw new IllegalArgumentException("判断题必须有且只有 2 个选项");
        }
        boolean otherSupported = type.isChoice() && type != BOOLEAN;
        return convertList(validLabels, label -> new SurveyOption().setKey(createKey("o_")).setLabel(toHtml(label))
                .setOther(otherSupported && OTHER_LABEL.equals(label) ? true : null));
    }

    /**
     * 根据名称构建行列
     */
    private static List<SurveyAxis> buildAxes(List<String> labels, String prefix, String name, int minCount) {
        return convertList(validateLabels(labels, name, minCount),
                label -> new SurveyAxis().setKey(createKey(prefix)).setLabel(toHtml(label)));
    }

    /**
     * 去除空名称，并校验数量
     */
    private static List<String> validateLabels(List<String> labels, String name, int minCount) {
        List<String> result = filterList(convertList(labels, StrUtil::trim), StrUtil::isNotEmpty);
        if (result.size() < minCount || result.size() > MAX_OPTION_COUNT) {
            throw new IllegalArgumentException(name + "须为 " + minCount + " 至 " + MAX_OPTION_COUNT + " 个");
        }
        if (CollUtil.distinct(result).size() != result.size()) {
            throw new IllegalArgumentException(name + "不能重复");
        }
        if (CollUtil.contains(result, label -> label.length() > LABEL_MAX_LENGTH)) {
            throw new IllegalArgumentException(name + "不能超过 " + LABEL_MAX_LENGTH + " 个字符");
        }
        return result;
    }

    /**
     * 按题型构建题目属性
     */
    private static Map<String, Object> buildProps(SurveyQuestionTypeEnum type, SurveyQuestionBuildReqBO buildReqBO) {
        BigDecimal min = buildReqBO.getMin();
        BigDecimal max = buildReqBO.getMax();
        if (type == RATE) {
            min = null;
            max = ObjUtil.defaultIfNull(max, BigDecimal.valueOf(5));
            validateRatingLevels(BigDecimal.ONE, max);
        } else if (type == SCALE || type == MATRIX_SCALE) {
            min = ObjUtil.defaultIfNull(min, BigDecimal.ONE);
            max = ObjUtil.defaultIfNull(max, BigDecimal.valueOf(5));
            validateRatingLevels(min, max);
        } else if (type == SLIDER) {
            min = ObjUtil.defaultIfNull(min, BigDecimal.ZERO);
            max = ObjUtil.defaultIfNull(max, BigDecimal.valueOf(100));
            if (min.compareTo(max) >= 0) {
                throw new IllegalArgumentException("最大值必须大于最小值");
            }
        } else if (type != INPUT_NUMBER) {
            return null;
        } else if (min != null && max != null && min.compareTo(max) > 0) {
            throw new IllegalArgumentException("最小值不能大于最大值");
        }
        return MapUtil.<String, Object>builder(new LinkedHashMap<>())
                .put(min != null, "min", min).put(max != null, "max", max).put(type == SLIDER, "step", 1).build();
    }

    /**
     * 校验评分档位，档位过多时移动端无法点选
     */
    private static void validateRatingLevels(BigDecimal min, BigDecimal max) {
        boolean integer = min.stripTrailingZeros().scale() <= 0 && max.stripTrailingZeros().scale() <= 0;
        BigDecimal count = max.subtract(min).add(BigDecimal.ONE);
        if (!integer || min.signum() < 0 || count.compareTo(BigDecimal.valueOf(2)) < 0
                || count.compareTo(BigDecimal.valueOf(MAX_RATING_LEVEL_COUNT)) > 0) {
            throw new IllegalArgumentException("最小值、最大值须为整数，且档位为 2 至 " + MAX_RATING_LEVEL_COUNT + " 档");
        }
    }

    /**
     * 判断问卷是否已对外发布，包含已暂停的
     *
     * @param survey 问卷
     * @return 是否已发布
     */
    public static boolean isPublished(SurveyDO survey) {
        return survey.getVersion() != null
                && (SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())
                || SurveyStatusEnum.PAUSED.getStatus().equals(survey.getStatus()));
    }

    /**
     * 判断草稿是否有未发布的修改：标题、说明、匿名或内容与线上版本不同
     * <p>
     * 在内存中精确比较，不用 SQL：数据库的字符串比较可能忽略大小写，会漏掉只改了大小写的修改
     *
     * @param survey 问卷，需包含 content
     * @param version 线上版本，需包含 content；尚未发布时为空
     */
    public static boolean hasUnpublishedChange(SurveyDO survey, SurveyVersionDO version) {
        return version == null
                || ObjUtil.notEqual(survey.getTitle(), version.getTitle())
                || ObjUtil.notEqual(survey.getDescription(), version.getDescription())
                || ObjUtil.notEqual(survey.getAnonymous(), version.getAnonymous())
                || ObjUtil.notEqual(survey.getContent(), version.getContent());
    }

    /**
     * 标题与选项按富文本展示，纯文本中的尖括号需要转义
     */
    private static String toHtml(String text) {
        return StrUtil.contains(text, '<') ? HtmlUtil.escape(text) : text;
    }

    /**
     * 随机生成带前缀的标识
     */
    private static String createKey(String prefix) {
        return prefix + RandomUtil.randomStringLower(RANDOM_KEY_LENGTH);
    }

    /**
     * 截断站内信、邮件中的问卷标题；消息的模板参数有长度限制
     *
     * @param title 问卷标题
     * @return 截断后的标题
     */
    public static String truncateMessageTitle(String title) {
        return SurveyTextUtils.truncate(title, MESSAGE_TITLE_MAX_LENGTH);
    }

}
