package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 题目最近作答内容与高频词的收集
 *
 * @author 芋道源码
 */
public class SurveyTextStatBuilder {

    /**
     * 最多收集的作答内容条数
     */
    private static final int MAX_COUNT = 20;

    /**
     * 最多返回的高频词个数
     */
    private static final int MAX_WORD_COUNT = 50;
    /**
     * 词语的最小长度
     */
    private static final int MIN_WORD_LENGTH = 2;
    /**
     * 词语的最大长度
     */
    private static final int MAX_WORD_LENGTH = 20;
    /**
     * 词语之间的分隔符：空白与中英文标点；数字前的英文句点视为小数点，不拆分
     */
    private static final Pattern WORD_SEPARATOR = Pattern.compile(
            "[\\s\\u00A0\\u3000,，、;；。!！?？/／|｜]|\\.(?!\\d)");
    /**
     * 没有统计意义的词语
     */
    private static final Set<String> STOP_WORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "暂无", "没有", "暂无意见", "无意见", "没意见", "没有意见", "暂时没有", "不确定", "不知道", "不清楚",
            "一般", "可以", "很好", "还行", "还好")));

    /**
     * 题目 Key
     */
    @Getter
    private final String questionKey;
    /**
     * 填空项、列或子题 Key，为空时取整题
     */
    private final String columnKey;

    /**
     * 是否匿名问卷
     */
    private final boolean anonymous;

    /**
     * 排在最前的作答内容，按展示顺序排列
     */
    private final TreeMap<SurveyAnswerDO, String> textMap;
    /**
     * 词语出现次数，统计全部答卷
     */
    private final Map<String, Long> wordCountMap = new HashMap<>();

    /**
     * @param questionKey 题目 Key
     * @param columnKey 填空项、列或子题 Key，为空时取整题
     * @param anonymous 是否匿名问卷
     */
    public SurveyTextStatBuilder(String questionKey, String columnKey, boolean anonymous) {
        this.questionKey = questionKey;
        this.columnKey = columnKey;
        this.anonymous = anonymous;
        // 编号反映提交先后，匿名时同一天内改按随机的提交标识排序；入选也按该顺序，避免对比前后两次结果找出最新的提交
        this.textMap = new TreeMap<>(anonymous
                ? Comparator.comparing((SurveyAnswerDO answer) -> answer.getEndTime().toLocalDate()).reversed()
                        .thenComparing(SurveyAnswerDO::getClientAnswerId)
                : Comparator.comparing(SurveyAnswerDO::getId).reversed());
    }

    /**
     * 添加一份答卷，没有作答该题时忽略；高频词统计全部答卷，作答内容只保留排在最前的
     *
     * @param answer 答卷
     * @param schema 答卷所属版本的问卷内容，避免选项文案被后续版本改写
     */
    public void add(SurveyAnswerDO answer, SurveySchema schema) {
        Object value = answer.getAnswers().get(questionKey);
        if (value == null) {
            return;
        }
        SurveyQuestion question = CollUtil.findOne(schema.getQuestions(), item -> questionKey.equals(item.getKey()));
        if (question == null) {
            return;
        }
        // 1. 累计高频词
        addWords(question, value);

        // 2. 收集作答内容，排在已收集的内容之后时忽略
        if (textMap.size() >= MAX_COUNT && textMap.comparator().compare(answer, textMap.lastKey()) >= 0) {
            return;
        }
        String text = formatText(question, value, columnKey);
        if (StrUtil.isNotBlank(text)) {
            textMap.put(answer, text);
            if (textMap.size() > MAX_COUNT) {
                textMap.pollLastEntry();
            }
        }
    }

    /**
     * 累计一题的高频词，只统计文本题、颜色选择题与填空题的文本项；填空题逐项统计，不包含填空项名称
     */
    private void addWords(SurveyQuestion question, Object value) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == SurveyQuestionTypeEnum.INPUT_TEXT || type == SurveyQuestionTypeEnum.INPUT_TEXTAREA) {
            // 网址拆分后没有统计意义
            if (!"url".equals(SurveyValueUtils.getProp(question, "format"))) {
                addWords(SurveyValueUtils.toText(value));
            }
            return;
        }
        if (type == SurveyQuestionTypeEnum.COLOR) {
            addWords(SurveyValueUtils.toText(value));
            return;
        }
        if (type == SurveyQuestionTypeEnum.MULTI_BLANK || type == SurveyQuestionTypeEnum.HORZ_BLANK) {
            Map<String, Object> cells = SurveyValueUtils.asMap(value);
            for (SurveyAxis blank : CollUtil.emptyIfNull(question.getBlanks())) {
                if (SurveyValueUtils.getCellType(question, blank) == SurveyCellTypeEnum.TEXT) {
                    addWords(SurveyValueUtils.toText(cells.get(blank.getKey())));
                }
            }
        }
    }

    /**
     * 按分隔符拆分文本并累计；没有分隔符时整句为一个词语
     */
    private void addWords(String text) {
        for (String word : WORD_SEPARATOR.split(text)) {
            int length = SurveyTextUtils.getCodePointLength(word);
            if (length >= MIN_WORD_LENGTH && length <= MAX_WORD_LENGTH && !STOP_WORDS.contains(word)) {
                wordCountMap.merge(word, 1L, Long::sum);
            }
        }
    }

    /**
     * 翻译统计展示的作答内容；定位题只展示地址，没有地址时返回空串，不展示经纬度
     */
    private static String formatText(SurveyQuestion question, Object value, String columnKey) {
        if (SurveyQuestionTypeEnum.LOCATION.getType().equals(question.getType())) {
            return SurveyValueUtils.toText(SurveyValueUtils.asMap(value).get("addr"));
        }
        return StrUtil.isEmpty(columnKey) ? SurveyAnswerUtils.format(question, value)
                : SurveyAnswerUtils.formatColumn(question, value, columnKey);
    }

    /**
     * 构建作答内容列表；匿名问卷不返回答卷编号，提交时间只精确到天
     */
    public List<SurveyTextStatRespVO> build() {
        return convertList(textMap.entrySet(), entry -> {
            SurveyAnswerDO answer = entry.getKey();
            return new SurveyTextStatRespVO(anonymous ? null : answer.getId(), entry.getValue(),
                    anonymous ? answer.getEndTime().toLocalDate().atStartOfDay() : answer.getEndTime());
        });
    }

    /**
     * 构建高频词列表，按出现次数倒序、词语正序；没有词语时返回空列表
     */
    public List<SurveyQuestionStatRespVO.WordItem> buildWords() {
        List<SurveyQuestionStatRespVO.WordItem> words = convertList(wordCountMap.entrySet(),
                entry -> new SurveyQuestionStatRespVO.WordItem(entry.getKey(), entry.getValue()));
        words.sort(Comparator.comparing(SurveyQuestionStatRespVO.WordItem::getCount).reversed()
                .thenComparing(SurveyQuestionStatRespVO.WordItem::getWord));
        return CollUtil.sub(words, 0, MAX_WORD_COUNT);
    }

}
