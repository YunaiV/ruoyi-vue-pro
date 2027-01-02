package cn.iocoder.yudao.module.survey.framework.engine.core.check;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyDateGranularityEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyLogicOperatorEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerError;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerValidator;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyConditionMatcher;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyFormulaEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyPipingEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationDimension;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyI18nConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLocaleTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicCondition;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLogicRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyNumberRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyPatternUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomNumberUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.util.SurveyHttpOptionUtils;
import cn.iocoder.yudao.module.survey.util.SurveyUrlUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 问卷内容检查，覆盖只依赖内容本身的检查项；设置、预约时段、历史版本由发布服务补充
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveySchemaChecker {

    /**
     * 题目、选项与属性不完整
     */
    private static final String CODE_STRUCTURE = "E01";
    /**
     * 引用的题目、选项或行列不存在
     */
    private static final String CODE_REFERENCE = "E02";
    /**
     * Piping、选项关联、公式的引用方向或题型不支持
     */
    private static final String CODE_PIPING = "E03";
    /**
     * 显示、跳转、结束规则的方向错误
     */
    private static final String CODE_DIRECTION = "E04";
    /**
     * 轻测评配置错误
     */
    private static final String CODE_EVALUATION = "E07";

    /**
     * 子表单最多包含的子题数
     */
    private static final int MAX_SUBFORM_CHILDREN = 20;
    /**
     * 级联题最多支持的选项级数
     */
    private static final int MAX_CASCADER_DEPTH = 4;
    /**
     * 测评维度的数量上限
     */
    private static final int MAX_DIMENSIONS = 10;

    /**
     * 评分题可用的图标样式：星星、爱心、数字
     */
    private static final Set<String> RATE_ICONS = new HashSet<>(Arrays.asList("star", "heart", "number"));
    /**
     * NPS 分值的上限
     */
    private static final BigDecimal NPS_MAX = BigDecimal.TEN;
    /**
     * 分值释义的最大码点数
     */
    private static final int MAX_SCORE_EXPLAIN_LENGTH = 50;
    /**
     * 追问提示的最大码点数
     */
    private static final int MAX_SCORE_PLACEHOLDER_LENGTH = 100;
    /**
     * 低分、高分文案的最大码点数
     */
    private static final int MAX_SCORE_TEXT_LENGTH = 100;
    /**
     * 选项说明的最大码点数
     */
    private static final int MAX_OPTION_DESCRIPTION_LENGTH = 200;
    /**
     * 颜色选择题预设色板的数量上限
     */
    private static final int MAX_COLOR_PRESETS = 12;
    /**
     * 热区右边界、下边界的最大百分比；略大于 100，兼容坐标取整产生的误差
     */
    private static final double MAX_HOTSPOT_EDGE = 100.01;
    /**
     * 图片轮播的图片数量上限
     */
    private static final int MAX_CAROUSEL_IMAGES = 10;
    /**
     * 轮播图片说明的最大码点数
     */
    private static final int MAX_CAROUSEL_CAPTION_LENGTH = 100;
    /**
     * 满额提示文案的最大码点数
     */
    private static final int MAX_QUOTA_FULL_TEXT_LENGTH = 60;
    /**
     * 单题 OCR 字段映射的数量上限
     */
    private static final int MAX_OCR_MAPPINGS = 20;

    /**
     * 检查问卷内容
     *
     * @param schema 问卷内容
     * @return 检查项，只含未通过的
     */
    public static List<SurveyCheckItem> check(SurveySchema schema) {
        CheckContext context = new CheckContext(schema);
        // 1. 题目结构
        if (SurveySchemaUtils.getAnswerableQuestions(schema).isEmpty()) {
            context.addItem(CODE_STRUCTURE, "question", "请至少添加 1 道题目");
        }
        Set<String> questionKeys = new HashSet<>();
        for (int i = 0; i < context.questions.size(); i++) {
            SurveyQuestion question = context.questions.get(i);
            checkKey(context, i, question.getKey(), questionKeys, "题目");
            checkQuestion(context, i, question);
        }
        checkSharedOptionKeys(context);
        // 2. 逻辑、公式与 Piping 引用
        checkReferences(context);
        // 3. 测评规则
        checkEvaluations(context);
        // 4. 外观与随机抽题
        checkStyle(context);
        checkRandomDraw(context);
        // 5. 多语言
        checkI18n(context);
        return context.items;
    }

    /**
     * 检查多语言的语言与译文长度；没有翻译完整时展示原文，因此不检查
     */
    private static void checkI18n(CheckContext context) {
        SurveyI18nConfig i18n = context.schema.getI18n();
        if (i18n == null) {
            return;
        }
        // 1. 语言
        String error = getLocaleError(i18n.getLocales());
        if (error != null) {
            context.addItem(CODE_STRUCTURE, "survey", error + "，请在多语言中修改");
        }
        // 2. 译文长度
        MapUtil.emptyIfNull(i18n.getTranslations()).forEach((locale, translation) -> {
            checkTranslationLength(context, locale, "问卷标题", translation.getTitle(), SurveyDO.TITLE_MAX_LENGTH);
            checkTranslationLength(context, locale, "问卷说明", translation.getDescription(), SurveyDO.DESCRIPTION_MAX_LENGTH);
            checkTranslationLength(context, locale, "提交按钮文案", translation.getSubmitButtonText(),
                    SurveyLocaleTranslation.SUBMIT_BUTTON_TEXT_MAX_LENGTH);
        });
    }

    private static void checkTranslationLength(CheckContext context, String locale, String name, String text, int maxLength) {
        if (StrUtil.length(text) > maxLength) {
            context.addItem(CODE_STRUCTURE, "survey",
                    name + "的 " + locale + " 译文不能超过 " + maxLength + " 个字符，请在多语言中修改");
        }
    }

    /**
     * 获得启用的语言不合法的原因：数量超出上限，或语言代码格式不正确
     *
     * @param locales 语言代码，可为空
     * @return 原因；合法时返回 null
     */
    public static String getLocaleError(Collection<String> locales) {
        if (CollUtil.isEmpty(locales)) {
            return null;
        }
        if (locales.size() > SurveyI18nConfig.LOCALE_MAX_COUNT) {
            return "最多启用 " + SurveyI18nConfig.LOCALE_MAX_COUNT + " 种语言";
        }
        for (String locale : locales) {
            if (!ReUtil.isMatch(SurveyI18nConfig.LOCALE_REGEX, locale)) {
                return "语言代码「" + StrUtil.maxLength(locale, 32) + "」格式不正确";
            }
        }
        return null;
    }

    /**
     * 检查外观中的页眉视频地址
     */
    private static void checkStyle(CheckContext context) {
        SurveyStyleConfig style = context.schema.getStyle();
        if (style != null && StrUtil.isNotEmpty(style.getHeaderVideo())
                && !SurveyUrlUtils.isSafeUrl(style.getHeaderVideo())) {
            context.addItem(CODE_STRUCTURE, "survey", "页眉视频地址不正确，请在外观中修改");
        }
    }

    /**
     * 检查卷内随机抽题：抽取题数不超过随机池；逻辑、公式与文案不能引用随机池的题目，否则没有抽中时会失效
     */
    private static void checkRandomDraw(CheckContext context) {
        if (!SurveyRandomDrawUtils.isEnabled(context.schema)) {
            return;
        }
        // 1. 抽取题数
        List<String> poolKeys = SurveyRandomDrawUtils.getPoolKeys(context.schema);
        Integer drawCount = context.schema.getStyle().getRandomDrawCount();
        if (drawCount == null || drawCount < 1) {
            context.addItem(CODE_STRUCTURE, "survey", "卷内随机抽题的抽取题数不能小于 1，请在外观中修改");
        } else if (drawCount > poolKeys.size()) {
            context.addItem(CODE_STRUCTURE, "survey", "卷内随机抽题每次抽取 " + drawCount + " 题，超过了随机池的 "
                    + poolKeys.size() + " 题，请在外观中修改");
        }
        // 2. 逻辑规则
        List<SurveyLogicRule> rules = CollUtil.emptyIfNull(context.schema.getLogicRules());
        for (int i = 0; i < rules.size(); i++) {
            for (String key : CollUtil.intersectionDistinct(SurveyLogicEngine.getQuestionKeys(rules.get(i)), poolKeys)) {
                addRuleError(context, CODE_REFERENCE, i, rules.get(i), "引用了随机池中的"
                        + context.getLabel(context.orderMap.get(key)) + "，请先将其设为固定必出题");
            }
        }
        // 3. 公式与文案
        for (int i = 0; i < context.questions.size(); i++) {
            SurveyQuestion question = context.questions.get(i);
            Set<String> keys = new HashSet<>();
            if (SurveyQuestionTypeEnum.FORMULA.getType().equals(question.getType())) {
                SurveyFormulaEngine.parseReferences(toText(getProp(question, "expression")))
                        .forEach(reference -> keys.add(reference.getQuestionKey()));
            }
            collectTexts(question).forEach(text -> keys.addAll(SurveyPipingEngine.parseReferences(text)));
            for (String key : CollUtil.intersectionDistinct(keys, poolKeys)) {
                context.addQuestionItem(CODE_REFERENCE, i, "的公式或文案引用了随机池中的"
                        + context.getLabel(context.orderMap.get(key)) + "，请先将其设为固定必出题");
            }
        }
    }

    /**
     * 检查标识的格式与唯一性
     */
    private static void checkKey(CheckContext context, int index, String key, Set<String> usedKeys, String name) {
        if (!SurveyFormatUtils.isKey(key)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的" + name + "标识不合法");
        } else if (!usedKeys.add(key)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "存在重复的" + name + "标识");
        }
    }

    /**
     * 检查题目的结构与属性
     */
    private static void checkQuestion(CheckContext context, int index, SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的题型不支持");
            return;
        }
        if (type.isStatic()) {
            if (Boolean.TRUE.equals(question.getRequired())) {
                context.addQuestionItem(CODE_STRUCTURE, index, "不收集答案，不能设为必填");
            }
            if (type == SurveyQuestionTypeEnum.CAROUSEL) {
                checkCarousel(context, index, question);
            }
            return;
        }
        if (isBlankTitle(question.getTitle())) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的标题不能为空");
        }
        Set<String> optionKeys = new HashSet<>();
        checkQuestionOptions(context, index, question, type, optionKeys);
        checkAxes(context, index, question, type, optionKeys);
        checkProps(context, index, question, type);
        checkDefaultValue(context, index, question, type);
        if (type == SurveyQuestionTypeEnum.SUBFORM) {
            checkChildren(context, index, question, optionKeys);
        }
    }

    /**
     * 检查图片轮播的图片、切换间隔与高度
     */
    private static void checkCarousel(CheckContext context, int index, SurveyQuestion question) {
        // 1. 图片
        List<Object> images = asList(getProp(question, PROP_IMAGES));
        if (images.isEmpty()) {
            context.addQuestionItem(CODE_STRUCTURE, index, "没有图片");
        } else if (images.size() > MAX_CAROUSEL_IMAGES) {
            context.addQuestionItem(CODE_STRUCTURE, index, "最多包含 " + MAX_CAROUSEL_IMAGES + " 张图片");
        }
        for (int i = 0; i < images.size(); i++) {
            Map<String, Object> image = asMap(images.get(i));
            String name = "的第 " + (i + 1) + " 张图片";
            if (!SurveyUrlUtils.isSafeUrl(toText(image.get("url")))) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "地址为空或不正确");
            }
            String link = toText(image.get("link"));
            if (!link.isEmpty() && !SurveyUrlUtils.isSafeUrl(link)) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "跳转链接不正确");
            }
            if (getPlainLength(image.get("caption")) > MAX_CAROUSEL_CAPTION_LENGTH) {
                context.addQuestionItem(CODE_STRUCTURE, index,
                        name + "说明不能超过 " + MAX_CAROUSEL_CAPTION_LENGTH + " 个字");
            }
        }
        // 2. 播放设置
        checkBooleanProp(context, index, question, "autoplay", "自动轮播");
        checkIntegerRange(context, index, question, "interval", 2, 30, "切换间隔");
        checkIntegerRange(context, index, question, "height", 120, 600, "高度");
    }

    /**
     * 标题是否为空；只放一张图片也算有标题
     */
    private static boolean isBlankTitle(String title) {
        return SurveyTextUtils.toPlainText(title).isEmpty() && !StrUtil.contains(title, "<img");
    }

    /**
     * 检查题目是否缺少选项，以及选项的内容
     */
    private static void checkQuestionOptions(CheckContext context, int index, SurveyQuestion question,
                                             SurveyQuestionTypeEnum type, Set<String> optionKeys) {
        // 动态选项的 Key 由外部决定，不检查格式；是否有可用选项，由发布服务实时读取后检查
        if (isDynamicOption(question)) {
            checkOptionSource(context, index, question);
            return;
        }
        boolean needOptions = type.isChoice() || type == SurveyQuestionTypeEnum.SORT
                || type == SurveyQuestionTypeEnum.PROPORTION || type == SurveyQuestionTypeEnum.CASCADER;
        if (needOptions && CollUtil.isEmpty(question.getOptions())) {
            context.addQuestionItem(CODE_STRUCTURE, index, "没有选项");
        }
        if (type == SurveyQuestionTypeEnum.BOOLEAN && CollUtil.size(question.getOptions()) != 2) {
            context.addQuestionItem(CODE_STRUCTURE, index, "必须有且只有 2 个选项");
        }
        if (type == SurveyQuestionTypeEnum.CASCADER
                && SurveyItemProjector.getDepth(question.getOptions()) > MAX_CASCADER_DEPTH) {
            context.addQuestionItem(CODE_STRUCTURE, index, "最多支持 " + MAX_CASCADER_DEPTH + " 级选项");
        }
        checkOptions(context, index, question.getOptions(), optionKeys);
    }

    /**
     * 检查动态选项的来源配置
     */
    private static void checkOptionSource(CheckContext context, int index, SurveyQuestion question) {
        if (SurveyOptionSourceEnum.DICT.getSource().equals(question.getOptionSource())) {
            if (StrUtil.isBlank(question.getOptionDictType())) {
                context.addQuestionItem(CODE_STRUCTURE, index, "没有选择系统字典");
            }
            return;
        }
        String error = SurveyHttpOptionUtils.getConfigError(question.getOptionHttp());
        if (error != null) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的外部接口" + error);
        }
    }

    /**
     * 判断动态选项是否尚未填充；此时无法判断引用的选项是否存在
     */
    private static boolean isOptionUnresolved(SurveyQuestion question) {
        return isDynamicOption(question) && CollUtil.isEmpty(question.getOptions());
    }

    /**
     * 检查各级选项的标识、名称与说明
     */
    private static void checkOptions(CheckContext context, int index, List<SurveyOption> options,
                                     Set<String> optionKeys) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            checkKey(context, index, option.getKey(), optionKeys, "选项");
            String label = SurveyTextUtils.toPlainText(option.getLabel());
            if (label.isEmpty() && StrUtil.isEmpty(option.getImage())) {
                context.addQuestionItem(CODE_STRUCTURE, index, "存在空选项");
            }
            if (SurveyTextUtils.getCodePointLength(StrUtil.nullToEmpty(option.getDescription()))
                    > MAX_OPTION_DESCRIPTION_LENGTH) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的选项" + (label.isEmpty() ? "" : "「" + label + "」")
                        + "说明不能超过 " + MAX_OPTION_DESCRIPTION_LENGTH + " 个字");
            }
            checkOptions(context, index, option.getChildren(), optionKeys);
        }
    }

    /**
     * 检查矩阵行列与填空项
     */
    private static void checkAxes(CheckContext context, int index, SurveyQuestion question,
                                  SurveyQuestionTypeEnum type, Set<String> optionKeys) {
        if (type.isFixedMatrix()) {
            checkAxisList(context, index, question.getRows(), "矩阵行", true);
        }
        boolean numberRow = type == SurveyQuestionTypeEnum.MATRIX_SCALE || type == SurveyQuestionTypeEnum.MATRIX_RATE
                || type == SurveyQuestionTypeEnum.MATRIX_SLIDER;
        if ((type.isFixedMatrix() && !numberRow) || type == SurveyQuestionTypeEnum.MATRIX_AUTO) {
            checkAxisList(context, index, question.getCols(), "矩阵列", true);
            for (SurveyAxis col : CollUtil.emptyIfNull(question.getCols())) {
                if (getCellType(question, col).isChoice() && getCellOptions(question, col).isEmpty()) {
                    context.addQuestionItem(CODE_STRUCTURE, index, "的矩阵列没有选项");
                }
                checkOptions(context, index, col.getOptions(), optionKeys);
            }
        }
        if (type == SurveyQuestionTypeEnum.MULTI_BLANK || type == SurveyQuestionTypeEnum.HORZ_BLANK) {
            // 横向填空由句子说明含义，填空项可以没有名称
            boolean horizontal = type == SurveyQuestionTypeEnum.HORZ_BLANK;
            checkAxisList(context, index, question.getBlanks(), "填空项", !horizontal);
            checkBlankLimits(context, index, question);
            if (horizontal && countTemplateBlanks(toText(getProp(question, "template")))
                    != CollUtil.size(question.getBlanks())) {
                context.addQuestionItem(CODE_STRUCTURE, index, "句子中的空位数量与填空项不一致");
            }
        }
    }

    /**
     * 检查行、列或填空项的标识与名称
     */
    private static void checkAxisList(CheckContext context, int index, List<SurveyAxis> axes, String name,
                                      boolean labelRequired) {
        if (CollUtil.isEmpty(axes)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "没有" + name);
            return;
        }
        Set<String> keys = new HashSet<>();
        for (SurveyAxis axis : axes) {
            checkKey(context, index, axis.getKey(), keys, name);
            if (labelRequired && SurveyTextUtils.toPlainText(axis.getLabel()).isEmpty()) {
                context.addQuestionItem(CODE_STRUCTURE, index, "存在没有名称的" + name);
            }
        }
    }

    /**
     * 检查填空项的格式与字数限制；数字类型的填空项不生效，不报错
     */
    private static void checkBlankLimits(CheckContext context, int index, SurveyQuestion question) {
        int maxLimit = SurveyAnswerValidator.MAX_TEXT_LENGTH;
        for (int i = 0; i < CollUtil.size(question.getBlanks()); i++) {
            SurveyAxis blank = question.getBlanks().get(i);
            if (getCellType(question, blank) != SurveyCellTypeEnum.TEXT) {
                continue;
            }
            String name = "的填空项「" + getBlankLabel(blank, i) + "」";
            if (StrUtil.isNotEmpty(blank.getFormat()) && !SurveyFormatUtils.TEXT_FORMATS.contains(blank.getFormat())) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "格式不支持");
            }
            int minLength = ObjUtil.defaultIfNull(blank.getMinLength(), 0);
            int maxLength = ObjUtil.defaultIfNull(blank.getMaxLength(), maxLimit);
            if (minLength < 0 || minLength > maxLimit) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "最少字数须为 0 到 " + maxLimit);
            } else if (maxLength < 1 || maxLength > maxLimit) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "最多字数须为 1 到 " + maxLimit);
            } else if (minLength > maxLength) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "最少字数不能大于最多字数");
            }
        }
    }

    /**
     * 统计句子中的空位，连续 3 个及以上下划线算 1 个
     */
    private static int countTemplateBlanks(String template) {
        int count = 0;
        int length = 0;
        for (int i = 0; i <= template.length(); i++) {
            if (i < template.length() && template.charAt(i) == '_') {
                length++;
                continue;
            }
            count += length >= 3 ? 1 : 0;
            length = 0;
        }
        return count;
    }

    /**
     * 检查子表单的子题
     */
    private static void checkChildren(CheckContext context, int index, SurveyQuestion question,
                                      Set<String> optionKeys) {
        List<SurveyQuestion> children = CollUtil.emptyIfNull(question.getChildren());
        if (children.isEmpty()) {
            context.addQuestionItem(CODE_STRUCTURE, index, "没有子题");
        } else if (children.size() > MAX_SUBFORM_CHILDREN) {
            context.addQuestionItem(CODE_STRUCTURE, index, "最多包含 " + MAX_SUBFORM_CHILDREN + " 个子题");
        }
        Set<String> childKeys = new HashSet<>();
        for (SurveyQuestion child : children) {
            checkKey(context, index, child.getKey(), childKeys, "子题");
            SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(child.getType());
            if (type == null || !type.isSubformChild()) {
                context.addQuestionItem(CODE_STRUCTURE, index, "包含不支持的子题题型");
                continue;
            }
            if (isBlankTitle(child.getTitle())) {
                context.addQuestionItem(CODE_STRUCTURE, index, "存在没有标题的子题");
            }
            checkQuestionOptions(context, index, child, type, optionKeys);
            checkProps(context, index, child, type);
            if (isVerifySms(child)) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的子题不支持短信验证码校验");
            }
            if (isOcrEnabled(child)) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的子题不支持 OCR 识图填表");
            }
        }
    }

    /**
     * 检查互相矛盾的属性，避免发布后无法作答
     */
    private static void checkProps(CheckContext context, int index, SurveyQuestion question,
                                   SurveyQuestionTypeEnum type) {
        SurveyNumberRule rule = SurveyNumberRule.of(question);
        String min = toText(getProp(question, "min"));
        String max = toText(getProp(question, "max"));
        boolean dateRange = type == SurveyQuestionTypeEnum.DATE || type == SurveyQuestionTypeEnum.DATE_RANGE
                || type == SurveyQuestionTypeEnum.TIME;
        if (type == SurveyQuestionTypeEnum.NPS) {
            checkNpsRange(context, index, question, rule);
        } else if ((rule.getMin() != null && rule.getMax() != null && rule.getMin().compareTo(rule.getMax()) > 0)
                || (dateRange && !min.isEmpty() && !max.isEmpty() && SurveyFormatUtils.compareDate(min, max) > 0)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的最小值不能大于最大值");
        } else if (!SurveyAnswerValidator.hasValidNumber(rule)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的取值范围内没有可填写的数值，请调整范围或小数位数");
        }
        BigDecimal precision = getDecimalProp(question, "precision");
        if (precision != null && (precision.signum() < 0 || precision.compareTo(new BigDecimal(SurveyNumberRule.MAX_SCALE)) > 0)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的小数位数须为 0 到 " + SurveyNumberRule.MAX_SCALE);
        }
        checkLimitProps(context, index, question, "minLength", "maxLength", "字数");
        checkLimitProps(context, index, question, "minSelect", "maxSelect", "选择数");
        checkLimitProps(context, index, question, "minRows", "maxRows", "行数");
        if (isMultiChoice(question) && !isOptionUnresolved(question)
                && getIntProp(question, "minSelect", 0) > CollUtil.size(question.getOptions())) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的最少选择数不能大于选项数");
        }
        if (type == SurveyQuestionTypeEnum.MATRIX_AUTO || type == SurveyQuestionTypeEnum.SUBFORM) {
            checkCountProp(context, index, question, "maxRows", SurveyAnswerValidator.MAX_DYNAMIC_ROWS, "最多行数");
        }
        if (type == SurveyQuestionTypeEnum.UPLOAD) {
            checkCountProp(context, index, question, "maxCount", SurveyAnswerValidator.MAX_UPLOAD_COUNT, "最多文件数");
        }
        if (type == SurveyQuestionTypeEnum.RATE) {
            Object icon = getProp(question, "icon");
            if (!isEmptyValue(icon) && !RATE_ICONS.contains(toText(icon))) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的图标样式不正确");
            }
        }
        if (type == SurveyQuestionTypeEnum.RATE || type == SurveyQuestionTypeEnum.NPS) {
            checkScoreConfigs(context, index, question);
        }
        if (type == SurveyQuestionTypeEnum.SCALE || type == SurveyQuestionTypeEnum.NPS
                || type == SurveyQuestionTypeEnum.MATRIX_SCALE || type == SurveyQuestionTypeEnum.MATRIX_RATE) {
            checkScoreTexts(context, index, question);
        }
        if (type == SurveyQuestionTypeEnum.INPUT_TEXT || type == SurveyQuestionTypeEnum.INPUT_TEXTAREA) {
            checkPattern(context, index, question);
        }
        if (type == SurveyQuestionTypeEnum.INPUT_TEXT) {
            checkBooleanProp(context, index, question, PROP_SCAN_ENABLED, "扫码填写开关");
        }
        if (type == SurveyQuestionTypeEnum.COLOR) {
            checkColorPresets(context, index, question);
        }
        if (type == SurveyQuestionTypeEnum.IMAGE_HOTSPOT) {
            checkHotspot(context, index, question);
        }
        if (type.isCarrySource()) {
            checkOtherProps(context, index, question);
        }
        if (SurveySlotKeyUtils.isQuotable(type.getType()) && SurveyTextUtils.getCodePointLength(
                toText(getProp(question, PROP_QUOTA_FULL_TEXT))) > MAX_QUOTA_FULL_TEXT_LENGTH) {
            context.addQuestionItem(CODE_STRUCTURE, index,
                    "的满额提示文案不能超过 " + MAX_QUOTA_FULL_TEXT_LENGTH + " 个字");
        }
        if (type == SurveyQuestionTypeEnum.DATE) {
            checkDateGranularity(context, index, question, min, max);
        }
        if (type == SurveyQuestionTypeEnum.DATE_RANGE && (!isIntegerProp(question, PROP_MAX_SPAN_DAYS)
                || getIntProp(question, PROP_MAX_SPAN_DAYS, 0) < 0)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的最大跨度须为不小于 0 的整数");
        }
        if (type == SurveyQuestionTypeEnum.RANDOM_NUMBER) {
            String error = SurveyRandomNumberUtils.getRuleError(question);
            if (error != null) {
                context.addQuestionItem(CODE_STRUCTURE, index, error);
            }
        }
    }

    /**
     * 检查单行、多行文本的自定义正则与提示
     */
    private static void checkPattern(CheckContext context, int index, SurveyQuestion question) {
        Object pattern = getProp(question, PROP_PATTERN);
        if (pattern != null && !(pattern instanceof String)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的自定义正则格式不正确");
        } else if (StrUtil.isNotEmpty((String) pattern)) {
            String error = SurveyPatternUtils.getPatternError((String) pattern);
            if (error != null) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的自定义正则" + error);
            }
        }
        if (SurveyTextUtils.getCodePointLength(toText(getProp(question, PROP_PATTERN_MESSAGE)))
                > SurveyPatternUtils.MAX_PATTERN_MESSAGE_LENGTH) {
            context.addQuestionItem(CODE_STRUCTURE, index,
                    "的正则提示不能超过 " + SurveyPatternUtils.MAX_PATTERN_MESSAGE_LENGTH + " 个字");
        }
    }

    /**
     * 检查颜色选择题的预设色板
     */
    private static void checkColorPresets(CheckContext context, int index, SurveyQuestion question) {
        Object presets = getProp(question, PROP_PRESETS);
        if (presets != null && !(presets instanceof Collection)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的预设颜色格式不正确");
            return;
        }
        List<Object> colors = asList(presets);
        if (colors.size() > MAX_COLOR_PRESETS) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的预设颜色不能超过 " + MAX_COLOR_PRESETS + " 个");
        }
        if (CollUtil.contains(colors, color -> !SurveyFormatUtils.isColor(toText(color)))) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的预设颜色须为 #RRGGBB 格式");
        }
    }

    /**
     * 检查图片热点的底图与热区
     */
    private static void checkHotspot(CheckContext context, int index, SurveyQuestion question) {
        if (!SurveyUrlUtils.isSafeUrl(toText(getProp(question, PROP_IMAGE)))) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的底图为空或地址不正确");
        }
        checkBooleanProp(context, index, question, PROP_MULTIPLE, "多选开关");
        List<SurveyOption> options = CollUtil.emptyIfNull(question.getOptions());
        for (int i = 0; i < options.size(); i++) {
            String name = "的第 " + (i + 1) + " 个热区";
            if (!isHotspotAreaValid(options.get(i))) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "位置不正确，请在底图范围内重新框选");
            }
            if (Boolean.TRUE.equals(options.get(i).getOther())) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + "不支持补充填写");
            }
        }
    }

    /**
     * 判断热区的坐标是否完整，且位于底图范围内
     */
    private static boolean isHotspotAreaValid(SurveyOption option) {
        return !ArrayUtil.hasNull(option.getX(), option.getY(), option.getW(), option.getH())
                && option.getX() >= 0 && option.getX() < 100 && option.getY() >= 0 && option.getY() < 100
                && option.getW() > 0 && option.getH() > 0
                && option.getX() + option.getW() <= MAX_HOTSPOT_EDGE
                && option.getY() + option.getH() <= MAX_HOTSPOT_EDGE;
    }

    /**
     * 检查选项补充内容的格式与字数限制
     */
    private static void checkOtherProps(CheckContext context, int index, SurveyQuestion question) {
        Object format = getProp(question, PROP_OTHER_FORMAT);
        if (!isEmptyValue(format) && !SurveyFormatUtils.TEXT_FORMATS.contains(toText(format))) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的补充内容格式不支持");
        }
        int maxLimit = SurveyAnswerValidator.MAX_OTHER_TEXT_LENGTH;
        int minLength = getIntProp(question, PROP_OTHER_MIN_LENGTH, 0);
        int maxLength = getIntProp(question, PROP_OTHER_MAX_LENGTH, maxLimit);
        if (!isIntegerProp(question, PROP_OTHER_MIN_LENGTH) || minLength < 0 || minLength > maxLimit) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的补充内容最少字数须为 0 到 " + maxLimit + " 的整数");
        } else if (!isIntegerProp(question, PROP_OTHER_MAX_LENGTH) || maxLength < 1 || maxLength > maxLimit) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的补充内容最多字数须为 1 到 " + maxLimit + " 的整数");
        } else if (minLength > maxLength) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的补充内容最少字数不能大于最多字数");
        }
    }

    /**
     * 检查日期题的填写粒度，以及最早、最晚日期的格式；日期范围也可以只精确到日
     */
    private static void checkDateGranularity(CheckContext context, int index, SurveyQuestion question,
                                             String min, String max) {
        Object value = getProp(question, PROP_GRANULARITY);
        if (!isEmptyValue(value) && !ArrayUtil.contains(SurveyDateGranularityEnum.ARRAYS, toText(value))) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的填写粒度不支持");
            return;
        }
        SurveyDateGranularityEnum granularity = getDateGranularity(question);
        for (String date : Arrays.asList(min, max)) {
            if (!date.isEmpty() && !SurveyFormatUtils.isDate(date) && !SurveyFormatUtils.isDate(date, granularity)) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的日期范围格式不正确");
                return;
            }
        }
    }

    /**
     * 检查默认值是否可以作为答案；动态选项由外部决定，不检查。日期题默认为当前时间时，默认值不生效
     */
    private static void checkDefaultValue(CheckContext context, int index, SurveyQuestion question,
                                          SurveyQuestionTypeEnum type) {
        if (!type.isDefaultValueSupported() || isDynamicOption(question)
                || (type == SurveyQuestionTypeEnum.DATE && isTrueProp(question, PROP_DEFAULT_NOW))) {
            return;
        }
        for (SurveyAnswerError error : SurveyAnswerEngine.validateDefaultValue(question)) {
            context.addQuestionItem(CODE_STRUCTURE, index, error.getMessage());
        }
    }

    /**
     * 检查 NPS 的分值范围；未设置时按 0 到 10 处理
     */
    private static void checkNpsRange(CheckContext context, int index, SurveyQuestion question, SurveyNumberRule rule) {
        if (!isIntegerProp(question, "min") || !isIntegerProp(question, "max")) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的最小值与最大值须为整数");
        } else if (rule.getMin().signum() < 0 || rule.getMax().compareTo(NPS_MAX) > 0) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的分值范围须为 0 到 " + NPS_MAX);
        } else if (rule.getMin().compareTo(rule.getMax()) >= 0) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的最大值必须大于最小值");
        }
    }

    /**
     * 判断属性是否为整数，未设置时视为符合
     */
    private static boolean isIntegerProp(SurveyQuestion question, String name) {
        if (getProp(question, name) == null) {
            return true;
        }
        BigDecimal value = getDecimalProp(question, name);
        return value != null && value.stripTrailingZeros().scale() <= 0;
    }

    /**
     * 检查整数属性的取值范围，未设置时不检查
     */
    private static void checkIntegerRange(CheckContext context, int index, SurveyQuestion question, String propName,
                                          int min, int max, String name) {
        int value = getIntProp(question, propName, min);
        if (!isIntegerProp(question, propName) || value < min || value > max) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的" + name + "须为 " + min + " 到 " + max + " 的整数");
        }
    }

    /**
     * 检查开关属性的类型，未设置时不检查
     */
    private static void checkBooleanProp(CheckContext context, int index, SurveyQuestion question, String propName,
                                         String name) {
        Object value = getProp(question, propName);
        if (value != null && !(value instanceof Boolean)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的" + name + "格式不正确");
        }
    }

    /**
     * 检查评分、NPS 各分值的释义与追问设置；调整范围后多出的分值不生效，不报错
     */
    private static void checkScoreConfigs(CheckContext context, int index, SurveyQuestion question) {
        Object configs = getProp(question, PROP_SCORE_CONFIGS);
        if (configs == null) {
            return;
        }
        if (!(configs instanceof Map)) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的分值设置格式不正确");
            return;
        }
        for (Map.Entry<String, Object> entry : asMap(configs).entrySet()) {
            String name = "的分值 " + entry.getKey();
            if (toDecimal(entry.getKey()) == null || !(entry.getValue() instanceof Map)) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + " 设置格式不正确");
                continue;
            }
            Map<String, Object> config = asMap(entry.getValue());
            if (getPlainLength(config.get("explain")) > MAX_SCORE_EXPLAIN_LENGTH) {
                context.addQuestionItem(CODE_STRUCTURE, index, name + " 释义不能超过 " + MAX_SCORE_EXPLAIN_LENGTH + " 个字");
            }
            if (getPlainLength(config.get("placeholder")) > MAX_SCORE_PLACEHOLDER_LENGTH) {
                context.addQuestionItem(CODE_STRUCTURE, index,
                        name + " 追问提示不能超过 " + MAX_SCORE_PLACEHOLDER_LENGTH + " 个字");
            }
        }
    }

    /**
     * 检查低分、高分文案的字数
     */
    private static void checkScoreTexts(CheckContext context, int index, SurveyQuestion question) {
        if (getPlainLength(getProp(question, "lowText")) > MAX_SCORE_TEXT_LENGTH) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的低分文案不能超过 " + MAX_SCORE_TEXT_LENGTH + " 个字");
        }
        if (getPlainLength(getProp(question, "highText")) > MAX_SCORE_TEXT_LENGTH) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的高分文案不能超过 " + MAX_SCORE_TEXT_LENGTH + " 个字");
        }
    }

    /**
     * 获得文案的字数；保存时特殊字符已转义，需按纯文本计算
     */
    private static int getPlainLength(Object text) {
        return SurveyTextUtils.getCodePointLength(SurveyTextUtils.toPlainText(toText(text)));
    }

    /**
     * 检查最少与最多限制的大小关系
     */
    private static void checkLimitProps(CheckContext context, int index, SurveyQuestion question, String minName,
                                        String maxName, String name) {
        int max = getIntProp(question, maxName, 0);
        if (max > 0 && getIntProp(question, minName, 0) > max) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的最少" + name + "不能大于最多" + name);
        }
        if (getProp(question, maxName) != null && max < 1 && Boolean.TRUE.equals(question.getRequired())) {
            context.addQuestionItem(CODE_STRUCTURE, index, "为必填题，最多" + name + "不能小于 1");
        }
    }

    /**
     * 检查数量属性的取值范围
     */
    private static void checkCountProp(CheckContext context, int index, SurveyQuestion question, String propName,
                                       int limit, String name) {
        int value = getIntProp(question, propName, 1);
        if (value < 1 || value > limit) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的" + name + "须为 1 到 " + limit);
        }
    }

    /**
     * 检查选项标识全卷唯一；由选项关联连在一起的题目允许共用
     */
    private static void checkSharedOptionKeys(CheckContext context) {
        // 1. 按选项关联把题目归组
        Map<String, String> groups = new HashMap<>();
        for (SurveyLogicRule rule : CollUtil.emptyIfNull(context.schema.getLogicRules())) {
            if (!SurveyLogicEngine.ACTION_SHOW_OPTIONS.equals(rule.getAction())
                    || rule.getSourceQuestionKey() == null || rule.getTargetQuestionKey() == null) {
                continue;
            }
            String source = findGroup(groups, rule.getSourceQuestionKey());
            String target = findGroup(groups, rule.getTargetQuestionKey());
            if (!source.equals(target)) {
                groups.put(target, source);
            }
        }
        // 2. 不同组的题目不能出现相同选项标识，每题只报一次
        Map<String, List<Integer>> owners = new HashMap<>();
        for (int i = 0; i < context.questions.size(); i++) {
            Integer conflict = null;
            for (String key : new HashSet<>(collectOptionKeys(context.questions.get(i)))) {
                List<Integer> indexes = owners.computeIfAbsent(key, k -> new ArrayList<>());
                for (Integer owner : indexes) {
                    if (!findGroup(groups, context.questions.get(owner).getKey())
                            .equals(findGroup(groups, context.questions.get(i).getKey()))) {
                        conflict = conflict == null ? owner : Math.min(conflict, owner);
                    }
                }
                indexes.add(i);
            }
            if (conflict != null) {
                context.addQuestionItem(CODE_STRUCTURE, i, "的选项标识与" + context.getLabel(conflict) + "重复");
            }
        }
    }

    /**
     * 查找标识所在分组的根标识
     */
    private static String findGroup(Map<String, String> groups, String key) {
        String group = String.valueOf(key);
        while (groups.containsKey(group)) {
            group = groups.get(group);
        }
        return group;
    }

    /**
     * 收集题目、列与子题的全部选项 Key；动态选项在各题内独立，允许不同题目出现相同的 Key
     */
    private static List<String> collectOptionKeys(SurveyQuestion question) {
        List<String> keys = new ArrayList<>();
        if (!isDynamicOption(question)) {
            collectOptionKeys(question.getOptions(), keys);
        }
        CollUtil.emptyIfNull(question.getCols()).forEach(col -> collectOptionKeys(col.getOptions(), keys));
        for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
            if (!isDynamicOption(child)) {
                collectOptionKeys(child.getOptions(), keys);
            }
        }
        return keys;
    }

    /**
     * 收集各级选项的 Key
     */
    private static void collectOptionKeys(List<SurveyOption> options, List<String> keys) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            keys.add(option.getKey());
            collectOptionKeys(option.getChildren(), keys);
        }
    }

    // ========== 逻辑、公式与 Piping 引用 ==========

    /**
     * 检查逻辑规则、公式与文案的引用
     */
    private static void checkReferences(CheckContext context) {
        Set<String> ruleIds = new HashSet<>();
        List<SurveyLogicRule> rules = CollUtil.emptyIfNull(context.schema.getLogicRules());
        for (int i = 0; i < rules.size(); i++) {
            SurveyLogicRule rule = rules.get(i);
            if (StrUtil.isEmpty(rule.getId()) || !ruleIds.add(rule.getId())) {
                context.addRuleItem(CODE_STRUCTURE, i, rule, "的编号为空或重复");
            }
            checkRule(context, i, rule);
        }
        for (int i = 0; i < context.questions.size(); i++) {
            checkFormula(context, i);
            checkPiping(context, i);
            checkOcr(context, i);
        }
    }

    /**
     * 按动作检查一条逻辑规则
     */
    private static void checkRule(CheckContext context, int ruleIndex, SurveyLogicRule rule) {
        if (SurveyLogicEngine.ACTION_SHOW_OPTIONS.equals(rule.getAction())) {
            checkCarryRule(context, ruleIndex, rule);
            return;
        }
        boolean show = SurveyLogicEngine.ACTION_SHOW.equals(rule.getAction());
        boolean setValue = SurveyLogicEngine.ACTION_SET_VALUE.equals(rule.getAction());
        if (!show && !setValue && !SurveyLogicEngine.isFlowAction(rule.getAction())) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "的动作不支持");
            return;
        }
        // 1. 条件
        int lastConditionIndex = -1;
        for (SurveyLogicCondition condition : CollUtil.emptyIfNull(rule.getConditions())) {
            Integer index = context.orderMap.get(condition.getQuestionKey());
            if (index != null) {
                lastConditionIndex = Math.max(lastConditionIndex, index);
            }
            String error = getConditionError(context, condition);
            if (error != null) {
                addRuleError(context, CODE_REFERENCE, ruleIndex, rule, error);
            }
        }
        // 2. 目标与触发题
        if (show) {
            checkShowTargets(context, ruleIndex, rule, lastConditionIndex);
        } else if (setValue) {
            checkSetValueRule(context, ruleIndex, rule, lastConditionIndex);
        } else {
            checkFlowRule(context, ruleIndex, rule, lastConditionIndex);
        }
    }

    /**
     * 检查显示规则的条件与目标题
     */
    private static void checkShowTargets(CheckContext context, int ruleIndex, SurveyLogicRule rule,
                                         int lastConditionIndex) {
        if (CollUtil.isEmpty(rule.getTargets())) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "没有目标题");
        }
        for (String target : CollUtil.emptyIfNull(rule.getTargets())) {
            Integer index = context.orderMap.get(target);
            if (index == null) {
                addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "的目标题不存在");
            } else if (index <= lastConditionIndex) {
                addRuleError(context, CODE_DIRECTION, ruleIndex, rule,
                        "的显示条件必须在目标" + context.getLabel(index) + "之前");
            }
        }
    }

    /**
     * 检查赋值规则的条件、目标题与赋值内容；目标题在全部条件题之后，因此不会循环赋值
     */
    private static void checkSetValueRule(CheckContext context, int ruleIndex, SurveyLogicRule rule,
                                          int lastConditionIndex) {
        // 1. 条件与目标题
        if (CollUtil.isEmpty(rule.getConditions())) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "没有条件，请至少设置 1 个");
        }
        Integer targetIndex = context.orderMap.get(rule.getTargetQuestionKey());
        if (targetIndex == null) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "的目标题不存在");
            return;
        }
        String label = context.getLabel(targetIndex);
        if (targetIndex <= lastConditionIndex) {
            addRuleError(context, CODE_DIRECTION, ruleIndex, rule, "的条件题必须在目标" + label + "之前");
        }
        SurveyQuestion target = context.questions.get(targetIndex);
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(target.getType());
        if (type == null || !type.isSetValueSupported()) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "不能为" + label + "赋值，该题型不支持");
            return;
        }
        // 2. 赋值内容
        String error = getSetValueError(target, type, rule.getSetValue());
        if (error != null) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, error);
        }
    }

    /**
     * 获得赋值内容的错误原因，合法时返回 null
     */
    private static String getSetValueError(SurveyQuestion question, SurveyQuestionTypeEnum type, Object value) {
        // 1. 值的类型
        boolean choice = type.isChoice() && type != SurveyQuestionTypeEnum.BOOLEAN;
        if (isEmptyValue(choice ? asMap(value).get("keys") : value)) {
            return "缺少赋值内容";
        }
        if (type == SurveyQuestionTypeEnum.BOOLEAN) {
            return value instanceof Boolean ? null : "的赋值内容与题型不一致";
        }
        if ((type.isText() && !(value instanceof String)) || (type.isNumber() && !(value instanceof Number))) {
            return "的赋值内容与题型不一致";
        }
        // 2. 选项、范围与字数
        if (isOptionUnresolved(question)) {
            return null;
        }
        SurveyAnswerError error = CollUtil.getFirst(SurveyAnswerEngine.validateInitialValue(question, value, ""));
        return error != null ? "的赋值内容有误：" + error.getMessage() : null;
    }

    /**
     * 检查跳转、结束规则的触发题与目标题
     */
    private static void checkFlowRule(CheckContext context, int ruleIndex, SurveyLogicRule rule,
                                      int lastConditionIndex) {
        Integer anchorIndex = SurveyLogicEngine.getAnchorIndex(rule, context.orderMap);
        if (anchorIndex == null) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "的触发题不存在");
        } else if (anchorIndex < lastConditionIndex) {
            addRuleError(context, CODE_DIRECTION, ruleIndex, rule, "的触发题不能早于条件题");
        }
        if (!SurveyLogicEngine.ACTION_JUMP.equals(rule.getAction())) {
            return;
        }
        Integer targetIndex = context.orderMap.get(CollUtil.getFirst(rule.getTargets()));
        if (targetIndex == null) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "的跳转目标不存在");
        } else if (anchorIndex != null && targetIndex <= anchorIndex) {
            addRuleError(context, CODE_DIRECTION, ruleIndex, rule, "只能跳转到触发题之后的题目");
        }
    }

    /**
     * 获得条件的错误原因，合法时返回 null
     */
    private static String getConditionError(CheckContext context, SurveyLogicCondition condition) {
        SurveyQuestion question = context.questionMap.get(condition.getQuestionKey());
        if (question == null) {
            return "引用了不存在的题目";
        }
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        // 随机编号在提交时才生成，作答过程中没有值
        if (type == null || type.isStatic() || type == SurveyQuestionTypeEnum.RANDOM_NUMBER) {
            return "引用的题型不能作为条件";
        }
        // 1. 行、列、填空项、选项
        String rowKey = condition.getRowKey();
        String columnKey = condition.getColKey();
        String subKey = StrUtil.isNotEmpty(columnKey) ? columnKey : rowKey;
        if (type.isFixedMatrix()) {
            if (StrUtil.isNotEmpty(rowKey) && findAxis(question.getRows(), rowKey) == null) {
                return "引用了不存在的矩阵行";
            }
            if (StrUtil.isNotEmpty(columnKey) && findAxis(question.getCols(), columnKey) == null) {
                return "引用了不存在的矩阵列";
            }
        } else if (StrUtil.isNotEmpty(subKey)) {
            boolean blank = type == SurveyQuestionTypeEnum.MULTI_BLANK || type == SurveyQuestionTypeEnum.HORZ_BLANK;
            boolean option = type == SurveyQuestionTypeEnum.SORT || type == SurveyQuestionTypeEnum.PROPORTION;
            if ((blank && findAxis(question.getBlanks(), subKey) == null)
                    || (option && findOption(question.getOptions(), subKey) == null)) {
                return blank ? "引用了不存在的填空项" : "引用了不存在的选项";
            }
        }
        // 2. 操作符与比较值
        SurveyLogicOperatorEnum operator = SurveyLogicOperatorEnum.of(condition.getOp());
        if (ObjectUtils.equalsAny(operator, SurveyLogicOperatorEnum.ANSWERED, SurveyLogicOperatorEnum.NOT_ANSWERED)) {
            return null;
        }
        if (!SurveyConditionMatcher.getOperators(question, rowKey, columnKey).contains(operator)) {
            return "的条件不适用于该题型";
        }
        Object value = condition.getValue();
        List<Object> values = value instanceof Collection ? asList(value) : Collections.singletonList(value);
        boolean missing = isEmptyValue(value) || values.stream().anyMatch(item -> toText(item).isEmpty());
        if (missing || (operator == SurveyLogicOperatorEnum.BETWEEN && values.size() != 2)) {
            return "缺少比较值";
        }
        // 日期按文本比较，写法必须与填写粒度一致
        if (type == SurveyQuestionTypeEnum.DATE && getProp(question, PROP_GRANULARITY) != null
                && values.stream().anyMatch(item -> !SurveyFormatUtils.isDate(toText(item), getDateGranularity(question)))) {
            return "的比较值与日期题的填写粒度不一致";
        }
        if (isOptionUnresolved(question)) {
            return null;
        }
        List<String> keys = SurveyConditionMatcher.getValueKeys(question, columnKey);
        return keys != null && !keys.containsAll(asKeys(values)) ? "引用了不存在的选项" : null;
    }

    /**
     * 检查选项关联规则的源题与目标题
     */
    private static void checkCarryRule(CheckContext context, int ruleIndex, SurveyLogicRule rule) {
        Integer sourceIndex = context.orderMap.get(rule.getSourceQuestionKey());
        Integer targetIndex = context.orderMap.get(rule.getTargetQuestionKey());
        if (sourceIndex == null || targetIndex == null) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, sourceIndex == null ? "的源题不存在" : "的目标题不存在");
            return;
        }
        boolean applyRows = "matrix_rows".equals(rule.getApplyTo());
        if (ObjectUtils.notEqualsAny(rule.getMode(), "selected", "unselected")
                || ObjectUtils.notEqualsAny(rule.getApplyTo(), "options", "matrix_rows")) {
            addRuleError(context, CODE_REFERENCE, ruleIndex, rule, "的关联方式不完整");
            return;
        }
        if (sourceIndex >= targetIndex) {
            addRuleError(context, CODE_PIPING, ruleIndex, rule, "的源题必须在目标题之前");
        }
        SurveyQuestion source = context.questions.get(sourceIndex);
        SurveyQuestion target = context.questions.get(targetIndex);
        SurveyQuestionTypeEnum sourceType = SurveyQuestionTypeEnum.of(source.getType());
        SurveyQuestionTypeEnum targetType = SurveyQuestionTypeEnum.of(target.getType());
        if (sourceType == null || targetType == null || !sourceType.isCarrySource()
                || !(applyRows ? targetType.isFixedMatrix() : targetType.isCarryOptionTarget())) {
            addRuleError(context, CODE_PIPING, ruleIndex, rule, "的题型不支持选项关联");
            return;
        }
        if (isOptionUnresolved(source) || (!applyRows && isOptionUnresolved(target))) {
            return;
        }
        List<String> targetKeys = applyRows ? getAxisKeys(target.getRows()) : getOptionKeys(target.getOptions());
        if (!CollUtil.containsAny(targetKeys, getOptionKeys(source.getOptions()))) {
            addRuleError(context, CODE_PIPING, ruleIndex, rule, "的源题与目标题没有相同的选项，请先从源题同步");
        }
    }

    /**
     * 检查公式题的表达式与引用
     */
    private static void checkFormula(CheckContext context, int index) {
        SurveyQuestion question = context.questions.get(index);
        if (!SurveyQuestionTypeEnum.FORMULA.getType().equals(question.getType())) {
            return;
        }
        String expression = toText(getProp(question, "expression"));
        String syntaxError = SurveyFormulaEngine.validateSyntax(expression);
        if (syntaxError != null) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的公式有误：" + syntaxError);
            return;
        }
        for (SurveyFormulaEngine.Reference reference : SurveyFormulaEngine.parseReferences(expression)) {
            Integer referenceIndex = context.orderMap.get(reference.getQuestionKey());
            if (referenceIndex == null) {
                context.addQuestionItem(CODE_REFERENCE, index, "的公式引用了不存在的题目");
                continue;
            }
            String label = context.getLabel(referenceIndex);
            SurveyQuestion target = context.questions.get(referenceIndex);
            if (referenceIndex >= index) {
                context.addQuestionItem(CODE_PIPING, index, "的公式只能引用前面的题目，不能引用" + label);
            } else if (!SurveyFormulaEngine.isNumberReference(target, reference.getSubKeys())) {
                context.addQuestionItem(CODE_PIPING, index, "的公式无法从" + label + "取到数字，请检查引用的行、列或题型");
            } else if (SurveyFormulaEngine.isListReference(target) && !Boolean.TRUE.equals(reference.getAggregated())) {
                context.addQuestionItem(CODE_PIPING, index, "的公式引用" + label + "的列时，须放在 SUM、AVG、MIN 或 MAX 内");
            }
        }
    }

    /**
     * 检查 OCR 识图填表的场景与字段映射；目标题可以在本题之前或之后
     */
    private static void checkOcr(CheckContext context, int index) {
        // 1. 题型与场景
        SurveyQuestion question = context.questions.get(index);
        if (!isOcrEnabled(question)) {
            return;
        }
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null || !type.isOcrSupported()) {
            context.addQuestionItem(CODE_STRUCTURE, index, "不支持 OCR 识图填表");
            return;
        }
        SurveyOcrSceneEnum scene = getOcrScene(question);
        if (scene == null) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的 OCR 识别场景不正确");
            return;
        }

        // 2. 字段映射
        List<Object> mappings = asList(asMap(getProp(question, PROP_OCR)).get("mappings"));
        if (mappings.size() > MAX_OCR_MAPPINGS) {
            context.addQuestionItem(CODE_STRUCTURE, index, "的 OCR 字段映射不能超过 " + MAX_OCR_MAPPINGS + " 条");
        }
        List<String> poolKeys = SurveyRandomDrawUtils.isEnabled(context.schema)
                ? SurveyRandomDrawUtils.getPoolKeys(context.schema) : Collections.emptyList();
        Set<String> targetKeys = new HashSet<>();
        for (Object mapping : mappings) {
            if (!scene.isValidField(toText(asMap(mapping).get("field")))) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的 OCR 字段映射包含" + scene.getName() + "不支持的字段");
            }
            String targetKey = toText(asMap(mapping).get("targetKey"));
            Integer targetIndex = context.orderMap.get(targetKey);
            if (targetIndex == null) {
                context.addQuestionItem(CODE_REFERENCE, index, "的 OCR 字段映射引用了不存在的题目");
                continue;
            }
            SurveyQuestionTypeEnum targetType = SurveyQuestionTypeEnum.of(context.questions.get(targetIndex).getType());
            if (targetType == null || !targetType.isOcrTarget()) {
                context.addQuestionItem(CODE_REFERENCE, index, "的 OCR 字段不能回填到" + context.getLabel(targetIndex));
            } else if (!targetKeys.add(targetKey)) {
                context.addQuestionItem(CODE_STRUCTURE, index, "的多个 OCR 字段回填到了" + context.getLabel(targetIndex));
            } else if (poolKeys.contains(targetKey) && !targetKey.equals(question.getKey())) {
                // 没有抽中目标题时无法回填；回填到本题时，两者同时出现，不受影响
                context.addQuestionItem(CODE_REFERENCE, index, "的 OCR 字段映射引用了随机池中的"
                        + context.getLabel(targetIndex) + "，请先将其设为固定必出题");
            }
        }
    }

    /**
     * 检查题目文案中的引用
     */
    private static void checkPiping(CheckContext context, int index) {
        List<String> texts = collectTexts(context.questions.get(index));
        // 同一题多处引用同一题目时，只报一次
        Set<String> checkedKeys = new HashSet<>();
        for (String text : texts) {
            for (String key : SurveyPipingEngine.parseReferences(text)) {
                if (checkedKeys.add(key)) {
                    checkPipingReference(context, index, key);
                }
            }
        }
        if (texts.stream().anyMatch(SurveyPipingEngine::hasAttributeToken)) {
            context.addQuestionItem(CODE_PIPING, index, "的引用不能放在链接、图片等 HTML 标签的属性中");
        }
    }

    /**
     * 收集题目及子题中支持引用其它题目的文案
     */
    private static List<String> collectTexts(SurveyQuestion question) {
        List<String> texts = new ArrayList<>();
        texts.add(question.getTitle());
        texts.add(question.getDescription());
        texts.add(toText(getProp(question, "content")));
        // 动态选项的文案来自外部，不支持引用题目
        if (!isDynamicOption(question)) {
            collectLabels(question.getOptions(), texts);
        }
        CollUtil.emptyIfNull(question.getCols()).forEach(col -> collectLabels(col.getOptions(), texts));
        for (SurveyQuestion child : CollUtil.emptyIfNull(question.getChildren())) {
            texts.add(child.getTitle());
            texts.add(child.getDescription());
            if (!isDynamicOption(child)) {
                collectLabels(child.getOptions(), texts);
            }
        }
        return texts;
    }

    /**
     * 检查文案引用的题目是否存在，以及能否在当前位置引用
     */
    private static void checkPipingReference(CheckContext context, int index, String key) {
        Integer referenceIndex = context.orderMap.get(key);
        if (referenceIndex == null) {
            context.addQuestionItem(CODE_PIPING, index, "的文案引用了不存在的题目");
            return;
        }
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(context.questions.get(referenceIndex).getType());
        if (referenceIndex >= index) {
            context.addQuestionItem(CODE_PIPING, index, "的文案只能引用前面的题目，不能引用" + context.getLabel(referenceIndex));
        } else if (type == null || !type.isPipeable()) {
            context.addQuestionItem(CODE_PIPING, index, "的文案不能引用" + context.getLabel(referenceIndex) + "，该题型没有可展示的文本");
        }
    }

    /**
     * 收集各级选项的名称
     */
    private static void collectLabels(List<SurveyOption> options, List<String> labels) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            labels.add(option.getLabel());
            collectLabels(option.getChildren(), labels);
        }
    }

    /**
     * 添加逻辑规则的错误
     */
    private static void addRuleError(CheckContext context, String code, int ruleIndex, SurveyLogicRule rule,
                                     String message) {
        context.addRuleItem(code, ruleIndex, rule, message);
    }

    // ========== 测评规则 ==========

    /**
     * 检查测评配置，未启用时跳过
     */
    private static void checkEvaluations(CheckContext context) {
        SurveyEvaluationConfig evaluation = context.schema.getEvaluation();
        if (evaluation != null && Boolean.TRUE.equals(evaluation.getEnabled())) {
            checkEvaluation(context, evaluation);
        }
    }

    /**
     * 检查测评的维度、计分题与等级
     */
    private static void checkEvaluation(CheckContext context, SurveyEvaluationConfig evaluation) {
        // 1. 维度
        List<SurveyEvaluationDimension> dimensions = CollUtil.emptyIfNull(evaluation.getDimensions());
        if (dimensions.size() > MAX_DIMENSIONS) {
            addEvaluationError(context, "测评维度不能超过 " + MAX_DIMENSIONS + " 个");
        }
        Set<String> dimensionKeys = new HashSet<>();
        for (SurveyEvaluationDimension dimension : dimensions) {
            if (!SurveyFormatUtils.isKey(dimension.getKey()) || !dimensionKeys.add(dimension.getKey())) {
                addEvaluationError(context, "测评维度标识不合法或重复");
            }
            if (SurveyTextUtils.isBlank(dimension.getName())) {
                addEvaluationError(context, "测评维度名称不能为空");
            }
        }
        // 2. 计分题
        List<SurveyEvaluationItem> items = CollUtil.emptyIfNull(evaluation.getItems());
        if (items.isEmpty()) {
            addEvaluationError(context, "请至少设置 1 道计分题");
        }
        Set<String> questionKeys = new HashSet<>();
        for (SurveyEvaluationItem item : items) {
            Integer index = context.orderMap.get(item.getQuestionKey());
            if (index == null) {
                addEvaluationError(context, "计分规则引用了不存在的题目");
                continue;
            }
            String error = getItemError(context.questions.get(index), item);
            if (!questionKeys.add(item.getQuestionKey())) {
                error = "重复设置了计分规则";
            } else if (error == null && StrUtil.isNotEmpty(item.getDimensionKey())
                    && !dimensionKeys.contains(item.getDimensionKey())) {
                error = "所属的测评维度不存在";
            }
            if (error != null) {
                context.items.add(new SurveyCheckItem().setCode(CODE_EVALUATION)
                        .setTarget("evaluation").setMessage(context.getLabel(index) + error)
                        .setQuestionKey(item.getQuestionKey()));
            }
        }
        // 3. 总分范围与等级区间
        SurveyScoreEngine.validateRange(context.schema).forEach(message -> addEvaluationError(context, message));
        SurveyScoreEngine.validateLevels(context.schema).forEach(message -> addEvaluationError(context, message));
    }

    /**
     * 获得计分规则的错误原因，合法时返回 null
     */
    private static String getItemError(SurveyQuestion question, SurveyEvaluationItem item) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return "的题型不支持计分";
        }
        if (isDynamicOption(question)) {
            return "的选项来自系统字典或外部接口，暂不支持按选项计分，请改为静态选项或移除该计分题";
        }
        boolean matrixChoice = type == SurveyQuestionTypeEnum.MATRIX_RADIO || type == SurveyQuestionTypeEnum.MATRIX_CHECKBOX;
        boolean matrixNumber = type == SurveyQuestionTypeEnum.MATRIX_SCALE || type == SurveyQuestionTypeEnum.MATRIX_RATE
                || type == SurveyQuestionTypeEnum.MATRIX_SLIDER;
        List<String> keys = SurveyConditionMatcher.getValueKeys(question, null);
        switch (StrUtil.nullToEmpty(item.getMode())) {
            case SurveyScoreEngine.MODE_OPTION_SUM:
            case SurveyScoreEngine.MODE_MATRIX_ROW:
                boolean optionSum = SurveyScoreEngine.MODE_OPTION_SUM.equals(item.getMode());
                if (optionSum ? !type.isChoice() : !matrixChoice && !matrixNumber) {
                    return "不支持所选的计分方式";
                }
                return !matrixNumber && item.getScores() != null && !keys.containsAll(item.getScores().keySet())
                        ? "的计分规则引用了不存在的选项" : null;
            case SurveyScoreEngine.MODE_ALL_CORRECT:
                if (SurveyAnswerEngine.getAnswerKeys(question, null) == null) {
                    return "不支持所选的计分方式";
                }
                if (CollUtil.isEmpty(item.getCorrectKeys()) || item.getFullScore() == null) {
                    return "缺少正确答案或满分";
                }
                return keys != null && !keys.containsAll(item.getCorrectKeys()) ? "的计分规则引用了不存在的选项" : null;
            case SurveyScoreEngine.MODE_NUMBER_VALUE:
                return type.isNumber() || type == SurveyQuestionTypeEnum.FORMULA ? null : "不支持所选的计分方式";
            default:
                return "不支持所选的计分方式";
        }
    }

    /**
     * 添加测评配置的错误
     */
    private static void addEvaluationError(CheckContext context, String message) {
        context.addItem(CODE_EVALUATION, "evaluation", message);
    }

    /**
     * 检查上下文，收集检查项并生成定位文案
     *
     * @author 芋道源码
     */
    private static class CheckContext {

        /**
         * 问卷内容
         */
        final SurveySchema schema;
        /**
         * 题目列表
         */
        final List<SurveyQuestion> questions;
        /**
         * 题目 Map，Key 为题目 Key
         */
        final Map<String, SurveyQuestion> questionMap;
        /**
         * 题目的顺序，Key 为题目 Key
         */
        final Map<String, Integer> orderMap;
        /**
         * 未通过的检查项
         */
        final List<SurveyCheckItem> items = new ArrayList<>();
        /**
         * 各题的定位文案，与题目列表下标对应
         */
        private final List<String> labels = new ArrayList<>();

        private CheckContext(SurveySchema schema) {
            this.schema = schema;
            this.questions = CollUtil.emptyIfNull(schema.getQuestions());
            this.questionMap = SurveySchemaUtils.getQuestionMap(schema);
            this.orderMap = SurveyLogicEngine.getOrderMap(questions);
            int number = 0;
            for (SurveyQuestion question : questions) {
                SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
                boolean isStatic = type != null && type.isStatic();
                labels.add(isStatic ? type.getName() : "第 " + (++number) + " 题");
            }
        }

        String getLabel(int index) {
            return labels.get(index);
        }

        void addQuestionItem(String code, int index, String message) {
            items.add(new SurveyCheckItem().setCode(code).setTarget("question")
                    .setMessage(labels.get(index) + message).setQuestionKey(questions.get(index).getKey()));
        }

        void addRuleItem(String code, int ruleIndex, SurveyLogicRule rule, String message) {
            items.add(new SurveyCheckItem().setCode(code).setTarget("logic")
                    .setMessage("第 " + (ruleIndex + 1) + " 条逻辑" + message).setRuleId(rule.getId()));
        }

        void addItem(String code, String target, String message) {
            items.add(new SurveyCheckItem().setCode(code).setTarget(target).setMessage(message));
        }

    }

}
