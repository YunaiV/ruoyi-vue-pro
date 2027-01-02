package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.*;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.experimental.UtilityClass;

import java.time.LocalDateTime;
import java.util.Map;

import static cn.hutool.core.date.DatePattern.PURE_DATETIME_FORMATTER;

/**
 * 名额槽位与问卷内容的对照工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveySlotUtils {

    /**
     * 合并草稿与线上版本的题目：草稿里新加的题可以提前设置，草稿已删但线上仍在用的题也要可管理
     *
     * @param survey 问卷
     * @param version 线上版本，未发布时为空
     * @return 题目 Map，同一题以草稿为准
     */
    public static Map<String, SurveyQuestion> getQuestionMap(SurveyDO survey, SurveyVersionDO version) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(survey.getContent());
        if (version != null) {
            SurveySchemaUtils.getQuestionMap(version.getContent())
                    .forEach(questionMap::putIfAbsent);
        }
        return questionMap;
    }

    /**
     * 槽位对应的题目、选项或行列是否存在
     */
    public static boolean exists(Map<String, SurveyQuestion> questionMap, SurveySlot slot) {
        if (slot != null && SurveyOptionQuotaTypeEnum.CROSS.getType().equals(slot.getType())) {
            return existsCross(questionMap, slot);
        }
        SurveyQuestion question = slot != null ? questionMap.get(slot.getQuestionKey()) : null;
        if (question == null || !SurveySlotKeyUtils.isQuotable(question.getType())) {
            return false;
        }
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == SurveyQuestionTypeEnum.BOOKING) {
            return SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(slot.getType());
        }
        if (type.isFixedMatrix()) {
            String[] keys = SurveySlotKeyUtils.splitItemKey(slot.getItemKey());
            return SurveyOptionQuotaTypeEnum.MATRIX.getType().equals(slot.getType()) && keys != null
                    && SurveyValueUtils.findAxis(question.getRows(), keys[0]) != null
                    && SurveyValueUtils.findAxis(question.getCols(), keys[1]) != null;
        }
        return SurveyOptionQuotaTypeEnum.OPTION.getType().equals(slot.getType())
                && SurveyValueUtils.findOption(question.getOptions(), slot.getItemKey()) != null;
    }

    /**
     * 交叉配额的两道题、两个选项是否都存在，且为不同的单选、多选题
     */
    private static boolean existsCross(Map<String, SurveyQuestion> questionMap, SurveySlot slot) {
        String[] questionKeys = SurveySlotKeyUtils.splitCrossKey(slot.getQuestionKey());
        String[] optionKeys = SurveySlotKeyUtils.splitCrossKey(slot.getItemKey());
        if (questionKeys == null || optionKeys == null || questionKeys[0].equals(questionKeys[1])) {
            return false;
        }
        for (int i = 0; i < questionKeys.length; i++) {
            SurveyQuestion question = questionMap.get(questionKeys[i]);
            SurveyQuestionTypeEnum type = question != null ? SurveyQuestionTypeEnum.of(question.getType()) : null;
            if (type == null || !type.isCrossQuotaSupported()
                    || SurveyValueUtils.findOption(question.getOptions(), optionKeys[i]) == null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 预约时段是否已截止：到达开始时间前 closeBeforeMinutes 分钟
     */
    public static boolean isBookingExpired(SurveyQuestion question, SurveySlot slot, LocalDateTime now) {
        String[] keys = SurveySlotKeyUtils.splitItemKey(slot.getItemKey());
        LocalDateTime startTime = LocalDateTime.parse(keys[0] + keys[1].substring(0, 4) + "00", PURE_DATETIME_FORMATTER);
        int closeBeforeMinutes = SurveyValueUtils.getIntProp(question, "closeBeforeMinutes", 0);
        return !startTime.minusMinutes(closeBeforeMinutes).isAfter(now);
    }

    /**
     * 槽位的展示文案
     */
    public static String getLabel(SurveyQuestion question, SurveySlot slot) {
        if (SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(slot.getType())) {
            String[] keys = SurveySlotKeyUtils.splitItemKey(slot.getItemKey());
            return SurveySlotKeyUtils.formatBooking(keys[0], keys[1]);
        }
        if (SurveyOptionQuotaTypeEnum.MATRIX.getType().equals(slot.getType())) {
            String[] keys = SurveySlotKeyUtils.splitItemKey(slot.getItemKey());
            SurveyAxis row = SurveyValueUtils.findAxis(question.getRows(), keys[0]);
            SurveyAxis col = SurveyValueUtils.findAxis(question.getCols(), keys[1]);
            return (row != null ? SurveyTextUtils.toPlainText(row.getLabel()) : keys[0])
                    + " - " + (col != null ? SurveyTextUtils.toPlainText(col.getLabel()) : keys[1]);
        }
        SurveyOption option = SurveyValueUtils.findOption(question.getOptions(), slot.getItemKey());
        return option != null ? SurveyTextUtils.toPlainText(option.getLabel()) : slot.getItemKey();
    }

    /**
     * 获得题目在填报页的题号，口径与答案校验的提示一致：只数可见的可答题
     */
    public static int getQuestionNumber(SurveySchema schema, Map<String, Object> answers, String questionKey) {
        Map<String, SurveyQuestion> questionMap = SurveySchemaUtils.getQuestionMap(schema);
        int number = 0;
        for (String key : CollUtil.emptyIfNull(SurveyLogicEngine.evaluate(schema, answers).getVisibleKeys())) {
            if (SurveySchemaUtils.isAnswerable(questionMap.get(key).getType())) {
                number++;
            }
            if (key.equals(questionKey)) {
                break;
            }
        }
        return number;
    }

}
