package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import lombok.Getter;

import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 题目最近作答内容的收集
 *
 * @author 芋道源码
 */
public class SurveyTextStatBuilder {

    /**
     * 最多收集的作答内容条数
     */
    private static final int MAX_COUNT = 20;

    /**
     * 题目 Key
     */
    @Getter
    private final String questionKey;
    /**
     * 填空项、列或子题 Key，为空时取整题
     */
    private final String colKey;

    /**
     * 是否匿名问卷
     */
    private final boolean anonymous;

    /**
     * 排在最前的作答内容，按展示顺序排列
     */
    private final TreeMap<SurveyAnswerDO, String> textMap;

    /**
     * @param questionKey 题目 Key
     * @param colKey 填空项、列或子题 Key，为空时取整题
     * @param anonymous 是否匿名问卷
     */
    public SurveyTextStatBuilder(String questionKey, String colKey, boolean anonymous) {
        this.questionKey = questionKey;
        this.colKey = colKey;
        this.anonymous = anonymous;
        // 编号反映提交先后，匿名时同一天内改按随机的提交标识排序；入选也按该顺序，避免对比前后两次结果找出最新的提交
        this.textMap = new TreeMap<>(anonymous
                ? Comparator.comparing((SurveyAnswerDO answer) -> answer.getEndTime().toLocalDate()).reversed()
                        .thenComparing(SurveyAnswerDO::getClientAnswerId)
                : Comparator.comparing(SurveyAnswerDO::getId).reversed());
    }

    /**
     * 添加一份答卷，没有作答该题或排在已收集的内容之后时忽略
     *
     * @param answer 答卷
     * @param schema 答卷所属版本的问卷内容，避免选项文案被后续版本改写
     */
    public void add(SurveyAnswerDO answer, SurveySchema schema) {
        Object value = answer.getAnswers().get(questionKey);
        if (value == null || (textMap.size() >= MAX_COUNT
                && textMap.comparator().compare(answer, textMap.lastKey()) >= 0)) {
            return;
        }
        SurveyQuestion question = SurveySchemaUtils.getQuestionMap(schema).get(questionKey);
        String text = question != null ? formatText(question, value, colKey) : null;
        if (StrUtil.isNotBlank(text)) {
            textMap.put(answer, text);
            if (textMap.size() > MAX_COUNT) {
                textMap.pollLastEntry();
            }
        }
    }

    /**
     * 翻译统计展示的作答内容；定位题只展示地址，没有地址时返回空串，不展示经纬度
     */
    private static String formatText(SurveyQuestion question, Object value, String colKey) {
        if (SurveyQuestionTypeEnum.LOCATION.getType().equals(question.getType())) {
            return SurveyValueUtils.toText(SurveyValueUtils.asMap(value).get("addr"));
        }
        return StrUtil.isEmpty(colKey) ? SurveyAnswerUtils.format(question, value)
                : SurveyAnswerUtils.formatColumn(question, value, colKey);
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

}
