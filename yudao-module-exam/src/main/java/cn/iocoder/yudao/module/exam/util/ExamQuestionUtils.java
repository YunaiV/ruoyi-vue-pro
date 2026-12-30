package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportItemRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * 试题工具类：试题内容的规范化与校验，以及纯文本、Excel 试题的解析
 *
 * 1. 规范化与校验：表单、文本导入、Excel 导入共用，保证口径一致
 * 2. 文本解析：把从 Word、网页、AI 对话粘贴的文本，逐行识别题目起始、选项、答案、解析、难度等行，
 *    其它行拼接到当前所在的部分；没有标注题型时，按选项与答案推断
 * 3. 解析只负责识别，内容是否正确由 {@link #validate(ExamQuestionSaveReqVO)} 校验
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamQuestionUtils {

    /**
     * 判断题的标准答案：对
     */
    public static final String JUDGE_TRUE = "TRUE";
    /**
     * 判断题的标准答案：错
     */
    public static final String JUDGE_FALSE = "FALSE";

    /**
     * 选项数量下限
     */
    private static final int OPTION_MIN_COUNT = 2;
    /**
     * 选项数量上限：与选项标识 A ~ H 对应
     */
    private static final int OPTION_MAX_COUNT = 8;
    /**
     * 默认分值：未填写分值时使用
     */
    private static final BigDecimal DEFAULT_SCORE = new BigDecimal("2");
    /**
     * 分值、权重的上限
     */
    private static final BigDecimal MAX_SCORE = new BigDecimal("1000");
    /**
     * 题干音频、视频地址允许的前缀
     */
    private static final String[] MEDIA_URL_PREFIXES = {"http://", "https://", "/"};
    /**
     * 题干中的空位：连续 3 个及以上的下划线；文本解析时也用于推断填空题
     */
    private static final Pattern BLANK_PATTERN = Pattern.compile("_{3,}");
    /**
     * 题目起始：1. / 1、 / 1) / (1) / （1） / 第 1 题；“3.14”这类小数不算
     */
    private static final Pattern NUMBER_PATTERN = Pattern.compile(
            "^(?:第\\s*(\\d{1,4})\\s*题\\s*[.、．:：]?|[(（]\\s*(\\d{1,4})\\s*[)）]\\s*[.、．]?|(\\d{1,4})\\s*(?:[、．)）:：]|\\.(?!\\d)))\\s*(.*)$");
    /**
     * 大题标题：一、单选题
     */
    private static final Pattern SECTION_PATTERN = Pattern.compile(
            "^[一二三四五六七八九十]{1,3}\\s*[、.．]\\s*(单选|单项选择|多选|多项选择|不定项选择|判断|填空|简答|问答)题?.*$");
    /**
     * 选项：A. / A、 / A) / （A）
     */
    private static final Pattern OPTION_PATTERN = Pattern.compile("^(?:[(（]\\s*([A-H])\\s*[)）]|([A-H])\\s*[.、．)）:：])\\s*(.*)$");
    /**
     * 同一行多个选项的分隔：2 个以上空格或 Tab
     */
    private static final Pattern OPTION_SPLIT_PATTERN = Pattern.compile(
            "(?:\\s{2,}|\\t+)(?=[(（]?\\s*[A-H]\\s*[.、．)）:：])");
    /**
     * 解析行：解析：/ 答案解析：/ 【解析】
     */
    private static final Pattern ANALYSIS_PATTERN = Pattern.compile(
            "^(?:【\\s*(?:答案|试题)?解析\\s*】\\s*[:：]?|(?:答案|试题)?解析\\s*[:：])\\s*(.*)$");
    /**
     * 答案行：答案：/ 参考答案：/ 【正确答案】
     */
    private static final Pattern ANSWER_PATTERN = Pattern.compile(
            "^(?:【\\s*(?:参考|标准|正确)?答案\\s*】\\s*[:：]?|(?:参考|标准|正确)?答案\\s*[:：])\\s*(.*)$");
    /**
     * 单独一行的答案：[A] / [ABD] / [对]
     */
    private static final Pattern BRACKET_ANSWER_PATTERN = Pattern.compile(
            "^[\\[［]\\s*([A-H]{1,8}|对|错|正确|错误|√|×|T|F)\\s*[]］]$");
    /**
     * 属性行：难度：/ 分值：/ 知识点：/ 规则：/ 关键词：，也支持【难度】形式
     */
    private static final Pattern META_PATTERN = Pattern.compile(
            "^(?:【\\s*(难度|分值|知识点|规则|关键词)\\s*】\\s*[:：]?|(难度|分值|知识点|规则|关键词)\\s*[:：])\\s*(.*)$");
    /**
     * 题干中的标记：[单选] / [2分] / 【漏选得半分】
     */
    private static final Pattern TAG_PATTERN = Pattern.compile("[\\[［【]\\s*([^\\[\\]［］【】]{1,20}?)\\s*[]］】]");
    /**
     * 分值：2 / 2.5 / 2 分，最多 2 位小数
     */
    private static final Pattern SCORE_PATTERN = Pattern.compile("^(\\d{1,4}(?:\\.\\d{1,2})?)\\s*分?$");
    /**
     * 选择题答案：去掉分隔符后只包含 A ~ H 的字母
     */
    private static final Pattern CHOICE_ANSWER_PATTERN = Pattern.compile("^[A-H]+$");

    /**
     * 判断题答案中表示“对”的写法
     */
    private static final List<String> JUDGE_TRUE_WORDS = Arrays.asList("对", "正确", "√", "T", "TRUE", "是", "✓");
    /**
     * 判断题答案中表示“错”的写法
     */
    private static final List<String> JUDGE_FALSE_WORDS = Arrays.asList("错", "错误", "×", "F", "FALSE", "否", "✗", "X");
    /**
     * 允许附件中表示“允许”的写法，忽略大小写
     */
    private static final String[] ALLOW_ATTACHMENT_TRUE_WORDS = {"是", "允许", "true", "1", "yes", "y"};
    /**
     * 允许附件中表示“不允许”的写法，忽略大小写
     */
    private static final String[] ALLOW_ATTACHMENT_FALSE_WORDS = {"否", "不允许", "false", "0", "no", "n"};

    /**
     * 规范化试题内容：补齐默认值，并清空与题型无关的字段
     *
     * 选项内容按纯文本存储，只去掉首尾空白
     *
     * @param reqVO 试题
     */
    public static void normalize(ExamQuestionSaveReqVO reqVO) {
        // 1. 通用字段；解析为空时归一为空字符串，保证更新时可以清空
        reqVO.setAnalysis(StrUtil.blankToDefault(reqVO.getAnalysis(), StrUtil.EMPTY))
                .setKnowledgeId(ObjUtil.defaultIfNull(reqVO.getKnowledgeId(), ExamQuestionDO.KNOWLEDGE_ID_NONE))
                .setDifficulty(ObjUtil.defaultIfNull(reqVO.getDifficulty(), ExamQuestionDifficultyEnum.MEDIUM.getDifficulty()))
                .setDefaultScore(ObjUtil.defaultIfNull(reqVO.getDefaultScore(), DEFAULT_SCORE))
                .setStatus(ObjUtil.defaultIfNull(reqVO.getStatus(), CommonStatusEnum.ENABLE.getStatus()));
        boolean choice = isChoice(reqVO.getType());
        boolean blank = isType(reqVO.getType(), ExamQuestionTypeEnum.BLANK);
        boolean essay = isType(reqVO.getType(), ExamQuestionTypeEnum.ESSAY);
        reqVO.setAllowAttachment(essay && Boolean.TRUE.equals(reqVO.getAllowAttachment()));
        // 2. 选项；null 元素原样保留，交由 validateChoice 提示
        if (!choice || reqVO.getOptions() == null) {
            reqVO.setOptions(null);
        } else {
            List<ExamQuestionDO.Option> options = new ArrayList<>(reqVO.getOptions().size());
            reqVO.getOptions().forEach(option -> options.add(option == null ? null
                    : new ExamQuestionDO.Option(option.getKey(), StrUtil.trimToEmpty(option.getContent()))));
            reqVO.setOptions(options);
        }
        // 3. 标准答案
        ExamQuestionDO.StandardAnswer source = ObjUtil.defaultIfNull(reqVO.getStandardAnswer(), new ExamQuestionDO.StandardAnswer());
        ExamQuestionDO.StandardAnswer answer = new ExamQuestionDO.StandardAnswer();
        if (blank) {
            answer.setBlanks(convertList(source.getBlanks(), ExamQuestionUtils::trimList));
        } else if (essay) {
            answer.setText(StrUtil.trimToEmpty(source.getText()))
                    .setKeywords(normalizeKeywords(source.getKeywords()));
        } else {
            List<String> values = trimList(source.getValues());
            values.sort(String::compareTo);
            answer.setValues(values);
        }
        reqVO.setStandardAnswer(answer);
        // 4. 判分规则
        reqVO.setScoreRule(normalizeScoreRule(reqVO.getType(), reqVO.getScoreRule()));
        // 5. 多媒体配置
        reqVO.setMediaConfig(normalizeMediaConfig(reqVO.getMediaConfig()));
    }

    /**
     * 规范化多媒体配置：去掉地址的首尾空白；没有音频时，清空听力播放上限
     *
     * @param source 多媒体配置，允许为空
     * @return 规范化后的多媒体配置；音频、视频都没有时返回 null
     */
    private static ExamQuestionDO.MediaConfig normalizeMediaConfig(ExamQuestionDO.MediaConfig source) {
        if (source == null) {
            return null;
        }
        String audioUrl = StrUtil.trimToNull(source.getAudioUrl());
        String videoUrl = StrUtil.trimToNull(source.getVideoUrl());
        if (audioUrl == null && videoUrl == null) {
            return null;
        }
        return new ExamQuestionDO.MediaConfig().setAudioUrl(audioUrl)
                .setAudioPlayLimit(audioUrl != null ? source.getAudioPlayLimit() : null).setVideoUrl(videoUrl);
    }

    /**
     * 按题型规范化判分规则：补齐默认值，并清空与题型无关的字段
     *
     * @param type 题型
     * @param source 判分规则，允许为空
     * @return 规范化后的判分规则；单选题、判断题没有可配置的字段，返回空规则
     */
    public static ExamQuestionDO.ScoreRule normalizeScoreRule(Integer type, ExamQuestionDO.ScoreRule source) {
        ExamQuestionDO.ScoreRule sourceRule = ObjUtil.defaultIfNull(source, new ExamQuestionDO.ScoreRule());
        ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule();
        if (isType(type, ExamQuestionTypeEnum.MULTIPLE)) {
            rule.setPartialScoreMode(ObjUtil.defaultIfNull(sourceRule.getPartialScoreMode(),
                    ExamPartialScoreModeEnum.HALF.getMode()));
        } else if (isType(type, ExamQuestionTypeEnum.BLANK)) {
            rule.setBlankOrdered(ObjUtil.defaultIfNull(sourceRule.getBlankOrdered(), true))
                    .setIgnoreCase(ObjUtil.defaultIfNull(sourceRule.getIgnoreCase(), true))
                    .setBlankContain(Boolean.TRUE.equals(sourceRule.getBlankContain()))
                    .setBlankWeights(normalizeWeights(sourceRule.getBlankWeights()));
        } else if (isType(type, ExamQuestionTypeEnum.ESSAY)) {
            rule.setKeywordAutoScore(Boolean.TRUE.equals(sourceRule.getKeywordAutoScore()))
                    .setKeywordWeights(normalizeWeights(sourceRule.getKeywordWeights()));
        }
        return rule;
    }

    /**
     * 规范化权重：全部未填写时返回 null，表示均分；部分未填写时原样返回，由校验提示
     */
    private static List<BigDecimal> normalizeWeights(List<BigDecimal> weights) {
        return weights == null || weights.stream().allMatch(Objects::isNull) ? null : weights;
    }

    /**
     * 规范化关键词：每个关键词的同义词统一用 | 分隔，并去掉空白、重复的同义词与关键词
     */
    private static List<String> normalizeKeywords(List<String> keywords) {
        return trimList(convertList(keywords, keyword -> String.join("|", splitSynonyms(keyword))));
    }

    /**
     * 拆分关键词中的同义词，支持中英文竖线分隔
     *
     * @param keyword 关键词，例如：断电|切断电源
     * @return 同义词列表，不包含空白与重复项
     */
    public static List<String> splitSynonyms(String keyword) {
        return trimList(StrUtil.split(StrUtil.nullToEmpty(keyword).replace('｜', '|'), '|'));
    }

    /**
     * 校验判分规则；需要先调用 {@link #normalizeScoreRule(Integer, ExamQuestionDO.ScoreRule)}
     *
     * @param type 题型
     * @param rule 判分规则
     * @param answer 标准答案，用于校验简答题的关键词，以及权重的数量
     * @return 错误列表；为空表示通过
     */
    public static List<String> validateScoreRule(Integer type, ExamQuestionDO.ScoreRule rule,
                                                 ExamQuestionDO.StandardAnswer answer) {
        List<String> errors = new ArrayList<>();
        if (isType(type, ExamQuestionTypeEnum.MULTIPLE)
                && !ArrayUtil.contains(ExamPartialScoreModeEnum.ARRAYS, rule.getPartialScoreMode())) {
            errors.add("漏选判分方式不正确");
        }
        if (isType(type, ExamQuestionTypeEnum.ESSAY) && Boolean.TRUE.equals(rule.getKeywordAutoScore())
                && (answer == null || CollUtil.isEmpty(answer.getKeywords()))) {
            errors.add("开启关键词初评时，至少填写 1 个关键词");
        }
        if (isType(type, ExamQuestionTypeEnum.BLANK)) {
            validateWeights("每空权重", rule.getBlankWeights(),
                    "空位", answer == null ? 0 : CollUtil.size(answer.getBlanks()), errors);
        }
        if (isType(type, ExamQuestionTypeEnum.ESSAY)) {
            validateWeights("关键词权重", rule.getKeywordWeights(),
                    "去重后的关键词", answer == null ? 0 : CollUtil.size(answer.getKeywords()), errors);
        }
        return errors;
    }

    /**
     * 校验权重：为空表示均分，不校验；否则数量必须一致，且每一项都合法
     *
     * @param name 权重名称，用于错误提示
     * @param weights 权重数组
     * @param targetName 权重对应的内容名称，用于错误提示
     * @param targetCount 权重对应的内容数量
     * @param errors 错误列表，校验失败时写入
     */
    private static void validateWeights(String name, List<BigDecimal> weights, String targetName, int targetCount,
                                        List<String> errors) {
        if (CollUtil.isEmpty(weights)) {
            return;
        }
        if (weights.size() != targetCount) {
            errors.add(StrUtil.format("{}有 {} 个，{}有 {} 个，数量必须一致", name, weights.size(), targetName, targetCount));
            return;
        }
        if (!weights.stream().allMatch(ExamQuestionUtils::isScoreValid)) {
            errors.add(StrUtil.format("{}必须全部填写，且大于 0、不超过 1000，最多 2 位小数", name));
        }
    }

    /**
     * 判断分值、权重是否合法：大于 0、不超过上限，且最多 2 位小数
     */
    private static boolean isScoreValid(BigDecimal score) {
        return score != null && score.signum() > 0 && score.compareTo(MAX_SCORE) <= 0
                && score.stripTrailingZeros().scale() <= 2;
    }

    /**
     * 校验试题内容；需要先调用 {@link #normalize(ExamQuestionSaveReqVO)}
     *
     * @param reqVO 试题
     * @return 错误列表；为空表示通过
     */
    public static List<String> validate(ExamQuestionSaveReqVO reqVO) {
        List<String> errors = new ArrayList<>();
        // 1. 通用校验
        if (StrUtil.isEmpty(ExamHtmlUtils.toText(reqVO.getStem()))) {
            errors.add("题干不能为空");
        }
        validateMediaConfig(reqVO.getMediaConfig(), errors);
        if (reqVO.getType() == null) {
            errors.add("题型不能为空");
            return errors;
        }
        if (!isScoreValid(reqVO.getDefaultScore())) {
            errors.add("分值必须大于 0、不超过 1000，且最多 2 位小数");
        }
        // 2. 按题型校验
        if (isChoice(reqVO.getType())) {
            validateChoice(reqVO, errors);
        } else if (isType(reqVO.getType(), ExamQuestionTypeEnum.JUDGE)) {
            validateJudge(reqVO, errors);
        } else if (isType(reqVO.getType(), ExamQuestionTypeEnum.BLANK)) {
            validateBlank(reqVO, errors);
        } else if (isType(reqVO.getType(), ExamQuestionTypeEnum.ESSAY)) {
            validateEssay(reqVO, errors);
        } else {
            errors.add("题型不正确");
        }
        return errors;
    }

    /**
     * 校验多媒体配置：为空表示没有音频、视频，不校验
     *
     * @param mediaConfig 多媒体配置
     * @param errors 错误列表，校验失败时写入
     */
    private static void validateMediaConfig(ExamQuestionDO.MediaConfig mediaConfig, List<String> errors) {
        if (mediaConfig == null) {
            return;
        }
        validateMediaUrl("题干音频", mediaConfig.getAudioUrl(), errors);
        validateMediaUrl("题干视频", mediaConfig.getVideoUrl(), errors);
        Integer audioPlayLimit = mediaConfig.getAudioPlayLimit();
        if (audioPlayLimit != null && (audioPlayLimit < 1 || audioPlayLimit > ExamQuestionDO.AUDIO_PLAY_LIMIT_MAX)) {
            errors.add(StrUtil.format("听力限播次数必须在 1 到 {} 之间", ExamQuestionDO.AUDIO_PLAY_LIMIT_MAX));
        }
    }

    /**
     * 校验音频、视频地址：为空表示没有配置，不校验
     *
     * @param name 地址名称，用于错误提示
     * @param url 地址
     * @param errors 错误列表，校验失败时写入
     */
    private static void validateMediaUrl(String name, String url, List<String> errors) {
        if (url == null) {
            return;
        }
        if (!StrUtil.startWithAny(url, MEDIA_URL_PREFIXES)) {
            errors.add(StrUtil.format("{}地址必须以 http://、https:// 或 / 开头", name));
        }
        if (url.length() > ExamQuestionDO.MEDIA_URL_MAX_LENGTH) {
            errors.add(StrUtil.format("{}地址长度不能超过 {} 个字符", name, ExamQuestionDO.MEDIA_URL_MAX_LENGTH));
        }
    }

    private static void validateChoice(ExamQuestionSaveReqVO reqVO, List<String> errors) {
        List<ExamQuestionDO.Option> options = reqVO.getOptions();
        if (CollUtil.size(options) < OPTION_MIN_COUNT || CollUtil.size(options) > OPTION_MAX_COUNT) {
            errors.add(StrUtil.format("选项数量必须在 {} 到 {} 之间", OPTION_MIN_COUNT, OPTION_MAX_COUNT));
            return;
        }
        // 1. 选项标识必须从 A 开始连续，内容不能为空
        for (int i = 0; i < options.size(); i++) {
            String key = String.valueOf((char) ('A' + i));
            ExamQuestionDO.Option option = options.get(i);
            if (option == null || !key.equals(option.getKey())) {
                errors.add(StrUtil.format("选项标识必须从 A 开始连续，缺少选项 {}", key));
                return;
            }
            if (StrUtil.isBlank(option.getContent())) {
                errors.add(StrUtil.format("选项 {} 的内容不能为空", key));
            }
        }
        // 2. 答案必须在选项中，且数量符合题型
        List<String> values = reqVO.getStandardAnswer().getValues();
        if (CollUtil.isEmpty(values)) {
            errors.add("标准答案不能为空");
            return;
        }
        Set<String> keys = new HashSet<>(convertList(options, ExamQuestionDO.Option::getKey));
        values.stream().filter(value -> !keys.contains(value)).forEach(
                value -> errors.add(StrUtil.format("标准答案 {} 不在选项中", value)));
        boolean multiple = isType(reqVO.getType(), ExamQuestionTypeEnum.MULTIPLE);
        if (!multiple && values.size() != 1) {
            errors.add("单选题只能有 1 个标准答案");
        }
        if (multiple && values.size() < 2) {
            errors.add("多选题至少有 2 个标准答案");
        }
        // 3. 判分规则
        errors.addAll(validateScoreRule(reqVO.getType(), reqVO.getScoreRule(), reqVO.getStandardAnswer()));
    }

    private static void validateJudge(ExamQuestionSaveReqVO reqVO, List<String> errors) {
        List<String> values = reqVO.getStandardAnswer().getValues();
        if (CollUtil.size(values) != 1 || !Arrays.asList(JUDGE_TRUE, JUDGE_FALSE).contains(values.get(0))) {
            errors.add("判断题的标准答案必须是“对”或“错”");
        }
    }

    private static void validateBlank(ExamQuestionSaveReqVO reqVO, List<String> errors) {
        int blankCount = getBlankCount(reqVO.getStem());
        if (blankCount == 0) {
            errors.add("填空题的题干至少包含 1 个空位（___）");
            return;
        }
        List<List<String>> blanks = reqVO.getStandardAnswer().getBlanks();
        if (CollUtil.size(blanks) != blankCount) {
            errors.add(StrUtil.format("题干有 {} 个空位，标准答案有 {} 个", blankCount, CollUtil.size(blanks)));
            return;
        }
        for (int i = 0; i < blanks.size(); i++) {
            if (CollUtil.isEmpty(blanks.get(i))) {
                errors.add(StrUtil.format("第 {} 空的标准答案不能为空", i + 1));
            }
        }
        errors.addAll(validateScoreRule(reqVO.getType(), reqVO.getScoreRule(), reqVO.getStandardAnswer()));
    }

    private static void validateEssay(ExamQuestionSaveReqVO reqVO, List<String> errors) {
        if (StrUtil.isBlank(reqVO.getStandardAnswer().getText())) {
            errors.add("参考答案不能为空");
        }
        errors.addAll(validateScoreRule(reqVO.getType(), reqVO.getScoreRule(), reqVO.getStandardAnswer()));
    }

    /**
     * 查询题干中的空位数量
     *
     * @param stem 题干
     * @return 空位数量
     */
    public static int getBlankCount(String stem) {
        Matcher matcher = BLANK_PATTERN.matcher(ExamHtmlUtils.toText(stem));
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    /**
     * 判断试题是否自动判分：除未开启关键词初评的简答题外，都自动判分
     *
     * @param type 题型
     * @param rule 判分规则
     * @return 是否自动判分
     */
    public static boolean isAutoMark(Integer type, ExamQuestionDO.ScoreRule rule) {
        return !isType(type, ExamQuestionTypeEnum.ESSAY)
                || (rule != null && Boolean.TRUE.equals(rule.getKeywordAutoScore()));
    }

    private static boolean isChoice(Integer type) {
        return isType(type, ExamQuestionTypeEnum.SINGLE) || isType(type, ExamQuestionTypeEnum.MULTIPLE);
    }

    private static boolean isType(Integer type, ExamQuestionTypeEnum typeEnum) {
        return ObjUtil.equal(type, typeEnum.getType());
    }

    private static List<String> trimList(List<String> values) {
        List<String> trimmed = filterList(convertList(values, StrUtil::trim), StrUtil::isNotEmpty);
        return CollUtil.distinct(trimmed);
    }

    // ========== 文本解析 ==========

    /**
     * 解析文本
     *
     * @param text 文本
     * @return 试题列表，包含原始行号；其中的题干、解析已转换成富文本，选项保留纯文本
     */
    public static List<ExamQuestionImportItemRespVO> parseText(String text) {
        List<ExamQuestionImportItemRespVO> items = new ArrayList<>();
        if (StrUtil.isBlank(text)) {
            return items;
        }
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        Integer sectionType = null;
        int lastNumber = 0;
        boolean afterBlankLine = true;
        Draft draft = null;
        for (int i = 0; i < lines.length; i++) {
            String line = normalizeLine(lines[i]);
            if (line.isEmpty()) {
                afterBlankLine = true;
                continue;
            }
            // 1. 大题标题：结束上一题，作为后续试题的默认题型
            Matcher section = SECTION_PATTERN.matcher(line);
            if (section.matches()) {
                addItem(items, draft);
                draft = null;
                sectionType = parseType(section.group(1));
                lastNumber = 0;
                afterBlankLine = true;
                continue;
            }
            // 2. 题目起始
            Matcher number = NUMBER_PATTERN.matcher(line);
            if (number.matches()) {
                int current = Integer.parseInt(StrUtil.blankToDefault(number.group(1),
                        StrUtil.blankToDefault(number.group(2), number.group(3))));
                if (isQuestionStart(draft, current, lastNumber, afterBlankLine, number.group(4))) {
                    addItem(items, draft);
                    draft = new Draft(i + 1, sectionType);
                    draft.stem.add(number.group(4));
                    lastNumber = current;
                    afterBlankLine = false;
                    continue;
                }
                if (draft != null && (draft.part == Part.ANSWER || draft.part == Part.ANALYSIS) && !afterBlankLine) {
                    draft.subNumber = current;
                }
            }
            // 3. 没有题号，但空行后又出现正文，且上一题已有答案：视为新的一题
            boolean plainLine = isPlainLine(line);
            if (draft == null || (plainLine && afterBlankLine && draft.answer != null)) {
                addItem(items, draft);
                draft = new Draft(i + 1, sectionType);
            }
            afterBlankLine = false;
            // 4. 归入当前试题
            draft.endLine = i + 1;
            appendLine(draft, line, plainLine);
        }
        addItem(items, draft);
        return items;
    }

    /**
     * 判断题号行是否为新的一题：带显式题型标签的必为新题；答案、解析中无空行分隔的 1. 2. 分点优先归入当前部分
     */
    private static boolean isQuestionStart(Draft draft, int number, int lastNumber, boolean afterBlankLine, String body) {
        if (draft == null || (draft.part != Part.ANSWER && draft.part != Part.ANALYSIS) || hasTypeTag(body)) {
            return true;
        }
        if (!afterBlankLine && (number == 1 || (draft.subNumber > 0 && number == draft.subNumber + 1))) {
            return false;
        }
        return afterBlankLine || number == lastNumber + 1;
    }

    private static boolean hasTypeTag(String body) {
        Matcher matcher = TAG_PATTERN.matcher(body);
        while (matcher.find()) {
            if (parseType(matcher.group(1)) != null) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPlainLine(String line) {
        return !OPTION_PATTERN.matcher(line).matches() && !ANALYSIS_PATTERN.matcher(line).matches()
                && !ANSWER_PATTERN.matcher(line).matches() && !BRACKET_ANSWER_PATTERN.matcher(line).matches()
                && !META_PATTERN.matcher(line).matches();
    }

    private static void appendLine(Draft draft, String line, boolean plainLine) {
        // 情况一：普通正文，拼接到当前所在的部分
        if (plainLine) {
            draft.append(line);
            return;
        }
        // 情况二：解析；需要先于答案判断，避免“答案解析”被识别成答案
        Matcher analysis = ANALYSIS_PATTERN.matcher(line);
        if (analysis.matches()) {
            draft.setPart(Part.ANALYSIS);
            draft.append(analysis.group(1));
            return;
        }
        // 情况三：答案；已有答案内容时，[A] 这类行作为答案正文追加，不覆盖已有答案
        Matcher answer = ANSWER_PATTERN.matcher(line);
        Matcher bracketAnswer = BRACKET_ANSWER_PATTERN.matcher(line);
        if (!answer.matches() && bracketAnswer.matches() && draft.part == Part.ANSWER
                && draft.answer.stream().anyMatch(StrUtil::isNotBlank)) {
            draft.append(line);
            return;
        }
        if (answer.matches() || bracketAnswer.matches()) {
            draft.setPart(Part.ANSWER);
            draft.answer = new ArrayList<>();
            draft.append(answer.matches() ? answer.group(1) : bracketAnswer.group(1));
            return;
        }
        // 情况四：难度、分值等
        Matcher meta = META_PATTERN.matcher(line);
        if (meta.matches()) {
            draft.setPart(Part.META);
            appendMeta(draft, StrUtil.blankToDefault(meta.group(1), meta.group(2)), meta.group(3).trim());
            return;
        }
        // 情况五：选项；答案、解析中以 A. 开头的行仍属于原来的部分
        if (draft.part == Part.ANSWER || draft.part == Part.ANALYSIS) {
            draft.append(line);
            return;
        }
        draft.setPart(Part.OPTION);
        String[] texts = OPTION_SPLIT_PATTERN.split(line);
        for (String text : texts) {
            Matcher option = OPTION_PATTERN.matcher(text.trim());
            if (option.matches()) {
                draft.options.add(new ExamQuestionDO.Option(
                        StrUtil.blankToDefault(option.group(1), option.group(2)), option.group(3).trim()));
            }
        }
    }

    private static void appendMeta(Draft draft, String name, String value) {
        switch (name) {
            case "难度":
                draft.difficulty = parseDifficulty(value);
                if (draft.difficulty == null) {
                    draft.errors.add(StrUtil.format("无法识别难度“{}”", value));
                }
                break;
            case "分值":
                Matcher score = SCORE_PATTERN.matcher(value);
                if (score.matches()) {
                    draft.score = new BigDecimal(score.group(1));
                } else {
                    draft.errors.add(StrUtil.format("无法识别分值“{}”", value));
                }
                break;
            case "知识点":
                draft.knowledgeName = value;
                break;
            case "关键词":
                draft.keywords.addAll(StrUtil.splitTrim(value.replaceAll("[，、;；]", ","), ','));
                break;
            default:
                parseRules(value, draft.rule, draft.errors, draft);
        }
    }

    private static void addItem(List<ExamQuestionImportItemRespVO> items, Draft draft) {
        if (draft == null) {
            return;
        }
        // 1. 提取题干中的标记
        String stem = extractTags(String.join("\n", draft.stem), draft);
        String answerText = draft.answer == null ? "" : String.join("\n", draft.answer).trim();
        Integer type = draft.type != null ? draft.type : inferType(stem, draft, answerText);

        // 2. 构建试题
        ExamQuestionSaveReqVO question = new ExamQuestionSaveReqVO().setType(type)
                .setDifficulty(ObjUtil.defaultIfNull(draft.difficulty, ExamQuestionDifficultyEnum.MEDIUM.getDifficulty()))
                .setStem(ExamHtmlUtils.fromText(stem)).setAnalysis(ExamHtmlUtils.fromText(String.join("\n", draft.analysis)))
                .setDefaultScore(draft.score).setScoreRule(draft.rule).setAllowAttachment(draft.allowAttachment);
        if (CollUtil.isNotEmpty(draft.options)) {
            question.setOptions(new ArrayList<>(draft.options));
        }
        question.setStandardAnswer(parseAnswer(type, answerText, draft.errors));
        if (CollUtil.isNotEmpty(draft.keywords)) {
            question.getStandardAnswer().setKeywords(draft.keywords);
            draft.rule.setKeywordAutoScore(true);
        }

        // 3. 添加到结果
        ExamQuestionImportItemRespVO item = new ExamQuestionImportItemRespVO().setQuestion(question)
                .setStartLine(draft.startLine).setEndLine(draft.endLine).setKnowledgeName(draft.knowledgeName);
        if (draft.answer == null) {
            item.getErrors().add("缺少答案行");
        }
        item.getErrors().addAll(draft.errors);
        items.add(item);
    }

    /**
     * 提取并去掉题干中可识别的标记；不能识别的方括号内容，保留在题干中
     */
    private static String extractTags(String stem, Draft draft) {
        Matcher matcher = TAG_PATTERN.matcher(stem);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            boolean matched = applyTag(matcher.group(1).trim(), draft);
            matcher.appendReplacement(result, matched ? "" : Matcher.quoteReplacement(matcher.group()));
        }
        matcher.appendTail(result);
        return result.toString().trim();
    }

    private static boolean applyTag(String tag, Draft draft) {
        Integer type = parseType(StrUtil.removeSuffix(tag, "题"));
        if (type != null) {
            draft.type = type;
            return true;
        }
        Matcher score = SCORE_PATTERN.matcher(tag);
        if (tag.endsWith("分") && score.matches()) {
            draft.score = new BigDecimal(score.group(1));
            return true;
        }
        Integer difficulty = parseDifficulty(tag);
        if (difficulty != null) {
            draft.difficulty = difficulty;
            return true;
        }
        return applyRule(tag, draft.rule, draft);
    }

    /**
     * 解析判分规则文本，多个规则用逗号、分号或空格分隔
     *
     * @param text 规则文本，例如：漏选得半分；无序；包含匹配；关键词:断电|切断电源,隔离
     * @param question 试题，解析结果写入其中的判分规则、关键词与是否允许附件
     * @return 不能识别的规则
     */
    public static List<String> parseScoreRule(String text, ExamQuestionSaveReqVO question) {
        Draft draft = new Draft(0, null);
        List<String> errors = new ArrayList<>();
        // 关键词单独成段：它的内容可能包含逗号；竖线用于分隔同义词，不拆分
        List<String> rules = new ArrayList<>();
        List<String> parts = StrUtil.splitTrim(StrUtil.nullToEmpty(text).replace('；', ';'), ';');
        for (String part : parts) {
            if (part.startsWith("关键词")) {
                String keywords = StrUtil.removePrefix(part, "关键词").replaceAll("^[:：]", "");
                draft.keywords.addAll(StrUtil.splitTrim(keywords.replaceAll("[，、]", ","), ','));
            } else {
                rules.add(part);
            }
        }
        parseRules(String.join(" ", rules), draft.rule, errors, draft);
        if (CollUtil.isNotEmpty(draft.keywords)) {
            question.getStandardAnswer().setKeywords(draft.keywords);
            draft.rule.setKeywordAutoScore(true);
        }
        question.setScoreRule(draft.rule);
        if (draft.allowAttachment) {
            question.setAllowAttachment(true);
        }
        return errors;
    }

    private static void parseRules(String text, ExamQuestionDO.ScoreRule rule, List<String> errors, Draft draft) {
        List<String> names = StrUtil.splitTrim(text.replaceAll("[，、;；\\s]+", ","), ',');
        for (String name : names) {
            if (!applyRule(name, rule, draft)) {
                errors.add(StrUtil.format("无法识别判分规则“{}”", name));
            }
        }
    }

    private static boolean applyRule(String name, ExamQuestionDO.ScoreRule rule, Draft draft) {
        switch (name) {
            case "漏选得半分":
            case "漏选得一半分":
                rule.setPartialScoreMode(ExamPartialScoreModeEnum.HALF.getMode());
                return true;
            case "漏选按比例":
            case "漏选按比例得分":
                rule.setPartialScoreMode(ExamPartialScoreModeEnum.RATIO.getMode());
                return true;
            case "漏选不得分":
            case "全对得分":
                rule.setPartialScoreMode(ExamPartialScoreModeEnum.NONE.getMode());
                return true;
            case "无序":
            case "答案无顺序":
                rule.setBlankOrdered(false);
                return true;
            case "有序":
                rule.setBlankOrdered(true);
                return true;
            case "区分大小写":
                rule.setIgnoreCase(false);
                return true;
            case "忽略大小写":
                rule.setIgnoreCase(true);
                return true;
            case "包含":
            case "包含匹配":
                rule.setBlankContain(true);
                return true;
            case "允许附件":
                draft.allowAttachment = true;
                return true;
            default:
                return false;
        }
    }

    /**
     * 解析题型
     *
     * @param name 题型名称，例如：单选、多选题、判断
     * @return 题型；不能识别时返回 null
     */
    public static Integer parseType(String name) {
        switch (StrUtil.removeSuffix(StrUtil.trimToEmpty(name), "题")) {
            case "单选":
            case "单项选择":
                return ExamQuestionTypeEnum.SINGLE.getType();
            case "多选":
            case "多项选择":
            case "不定项选择":
                return ExamQuestionTypeEnum.MULTIPLE.getType();
            case "判断":
                return ExamQuestionTypeEnum.JUDGE.getType();
            case "填空":
                return ExamQuestionTypeEnum.BLANK.getType();
            case "简答":
            case "问答":
                return ExamQuestionTypeEnum.ESSAY.getType();
            default:
                return null;
        }
    }

    /**
     * 解析难度
     *
     * @param name 难度名称
     * @return 难度；不能识别时返回 null
     */
    public static Integer parseDifficulty(String name) {
        ExamQuestionDifficultyEnum[] difficulties = ExamQuestionDifficultyEnum.values();
        for (ExamQuestionDifficultyEnum difficulty : difficulties) {
            if (difficulty.getName().equals(StrUtil.trim(name))) {
                return difficulty.getDifficulty();
            }
        }
        return null;
    }

    private static Integer inferType(String stem, Draft draft, String answerText) {
        // 1. 有选项：按答案字母的数量，区分单选、多选
        if (CollUtil.isNotEmpty(draft.options)) {
            return parseChoiceValues(answerText).size() > 1
                    ? ExamQuestionTypeEnum.MULTIPLE.getType() : ExamQuestionTypeEnum.SINGLE.getType();
        }
        // 2. 没有选项：依次判断填空、判断、简答
        if (BLANK_PATTERN.matcher(stem).find()) {
            return ExamQuestionTypeEnum.BLANK.getType();
        }
        if (parseJudgeValue(answerText) != null) {
            return ExamQuestionTypeEnum.JUDGE.getType();
        }
        return ExamQuestionTypeEnum.ESSAY.getType();
    }

    /**
     * 解析标准答案
     *
     * @param type 题型
     * @param text 答案文本
     * @param errors 错误列表，解析失败时写入
     * @return 标准答案，不会为 null
     */
    public static ExamQuestionDO.StandardAnswer parseAnswer(Integer type, String text, List<String> errors) {
        ExamQuestionDO.StandardAnswer answer = new ExamQuestionDO.StandardAnswer();
        if (StrUtil.isBlank(text)) {
            return answer;
        }
        // 情况一：判断
        if (ObjUtil.equal(type, ExamQuestionTypeEnum.JUDGE.getType())) {
            String value = parseJudgeValue(text);
            if (value == null) {
                errors.add(StrUtil.format("无法识别判断题答案“{}”", StrUtil.maxLength(text, 20)));
                return answer;
            }
            answer.setValues(CollUtil.newArrayList(value));
            return answer;
        }
        // 情况二：填空；; 分隔多个空，| 分隔同一个空的多个等价答案
        if (ObjUtil.equal(type, ExamQuestionTypeEnum.BLANK.getType())) {
            List<List<String>> blanks = new ArrayList<>();
            String[] blankTexts = text.replace('；', ';').replace('\n', ';').split(";", -1);
            for (String blank : blankTexts) {
                blanks.add(StrUtil.splitTrim(blank.replace('｜', '|'), '|'));
            }
            // 去掉结尾多余的分隔符
            while (blanks.size() > 1 && CollUtil.getLast(blanks).isEmpty()) {
                blanks.remove(blanks.size() - 1);
            }
            answer.setBlanks(blanks);
            return answer;
        }
        // 情况三：简答（前后端统一纯文本语义，保留真实换行与特殊字符）
        if (ObjUtil.equal(type, ExamQuestionTypeEnum.ESSAY.getType())) {
            answer.setText(StrUtil.trimToEmpty(text));
            return answer;
        }
        // 情况四：单选、多选
        List<String> values = parseChoiceValues(text);
        if (values.isEmpty()) {
            errors.add(StrUtil.format("无法识别选择题答案“{}”", StrUtil.maxLength(text, 20)));
        }
        answer.setValues(values);
        return answer;
    }

    private static List<String> parseChoiceValues(String text) {
        String letters = text.toUpperCase().replaceAll("[\\s,，、;；.。]", "");
        if (!CHOICE_ANSWER_PATTERN.matcher(letters).matches()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(new TreeSet<>(StrUtil.splitTrim(letters.replaceAll("(.)", "$1,"), ',')));
    }

    private static String parseJudgeValue(String text) {
        String value = StrUtil.trim(text).replaceAll("[。.]$", "").toUpperCase();
        if (JUDGE_TRUE_WORDS.contains(value)) {
            return JUDGE_TRUE;
        }
        return JUDGE_FALSE_WORDS.contains(value) ? JUDGE_FALSE : null;
    }

    /**
     * 规范化一行文本：全角空格、不间断空格转换成普通空格，全角字母转换成半角
     */
    private static String normalizeLine(String line) {
        StringBuilder result = new StringBuilder(line.length());
        char[] chars = line.toCharArray();
        for (char c : chars) {
            if (c == '\u3000' || c == '\u00A0') {
                result.append(' ');
            } else if (c == '\uFEFF' || c == '\u200B') {
                continue;
            } else if ((c >= '\uFF21' && c <= '\uFF3A') || (c >= '\uFF10' && c <= '\uFF19') || c == '\uFF3F') {
                result.append((char) (c - 0xFEE0)); // 全角大写字母、数字、下划线
            } else {
                result.append(c);
            }
        }
        return result.toString().trim();
    }

    /**
     * 解析分值
     *
     * @param text 分值文本，例如：2、2.5、2 分
     * @return 分值；不能识别时返回 null
     */
    public static BigDecimal parseScore(String text) {
        Matcher matcher = SCORE_PATTERN.matcher(StrUtil.trimToEmpty(text));
        return matcher.matches() && NumberUtil.isNumber(matcher.group(1)) ? new BigDecimal(matcher.group(1)) : null;
    }

    /**
     * 解析是否允许附件
     *
     * @param text 文本，例如：是、否、允许、true、1
     * @param errors 错误列表，不能识别时追加错误
     * @return 是否允许附件；为空或不能识别时返回 false
     */
    public static Boolean parseAllowAttachment(String text, List<String> errors) {
        String value = StrUtil.trim(text);
        if (StrUtil.isEmpty(value)) {
            return false;
        }
        if (StrUtil.equalsAnyIgnoreCase(value, ALLOW_ATTACHMENT_TRUE_WORDS)) {
            return true;
        }
        if (StrUtil.equalsAnyIgnoreCase(value, ALLOW_ATTACHMENT_FALSE_WORDS)) {
            return false;
        }
        errors.add(StrUtil.format("无法识别允许附件值“{}”，请填写“是”或“否”", value));
        return false;
    }

    /**
     * 当前所在的部分
     */
    private enum Part {

        /**
         * 题干：题号行及其后的正文
         */
        STEM,
        /**
         * 选项：A. / (A) 等选项行；换行的内容拼接到最后一个选项
         */
        OPTION,
        /**
         * 答案：答案行、[A] 这类单独一行的答案及其后的正文
         */
        ANSWER,
        /**
         * 解析：解析行及其后的正文
         */
        ANALYSIS,
        /**
         * 属性：难度、分值、知识点、规则、关键词行；其后的正文不拼接
         */
        META

    }

    /**
     * 正在解析的试题
     */
    private static class Draft {

        /**
         * 起始行号，从 1 开始
         */
        private final int startLine;
        /**
         * 结束行号，从 1 开始
         */
        private int endLine;
        /**
         * 当前所在的部分
         */
        private Part part = Part.STEM;
        /**
         * 答案、解析中最近一个分点的序号；0 表示没有分点
         *
         * 用于区分 1. 2. 分点与下一题的题号
         */
        private int subNumber;

        /**
         * 切换当前所在的部分；部分变化时清空分点序号
         *
         * @param nextPart 新的部分
         */
        private void setPart(Part nextPart) {
            if (this.part != nextPart) {
                this.part = nextPart;
                this.subNumber = 0;
            }
        }

        /**
         * 题型，参见 {@link ExamQuestionTypeEnum} 枚举；为空时按选项与答案推断
         */
        private Integer type;
        /**
         * 难度，参见 {@link ExamQuestionDifficultyEnum} 枚举
         */
        private Integer difficulty;
        /**
         * 分值
         */
        private BigDecimal score;
        /**
         * 知识点名称
         */
        private String knowledgeName;
        /**
         * 是否允许上传附件
         */
        private boolean allowAttachment;
        /**
         * 答案的各行；为 null 表示还没有出现答案行
         */
        private List<String> answer;
        /**
         * 题干的各行
         */
        private final List<String> stem = new ArrayList<>();
        /**
         * 选项列表
         */
        private final List<ExamQuestionDO.Option> options = new ArrayList<>();
        /**
         * 解析的各行
         */
        private final List<String> analysis = new ArrayList<>();
        /**
         * 简答题的关键词；不为空时开启关键词自动判分
         */
        private final List<String> keywords = new ArrayList<>();
        /**
         * 解析过程中的错误
         */
        private final List<String> errors = new ArrayList<>();
        /**
         * 判分规则
         */
        private final ExamQuestionDO.ScoreRule rule = new ExamQuestionDO.ScoreRule();

        /**
         * 创建正在解析的试题
         *
         * @param startLine 起始行号，从 1 开始
         * @param type 题型；大题标题指定的默认题型，可以为空
         */
        private Draft(int startLine, Integer type) {
            this.startLine = startLine;
            this.endLine = startLine;
            this.type = type;
        }

        /**
         * 把一行正文拼接到当前所在的部分；属性部分的正文忽略
         *
         * @param text 正文
         */
        private void append(String text) {
            if (part == Part.ANSWER) {
                answer.add(text);
            } else if (part == Part.ANALYSIS) {
                analysis.add(text);
            } else if (part == Part.OPTION) {
                // 选项换行：拼接到最后一个选项
                ExamQuestionDO.Option option = CollUtil.getLast(options);
                option.setContent(option.getContent() + "\n" + text);
            } else if (part == Part.STEM) {
                stem.add(text);
            }
        }

    }

}
