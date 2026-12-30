package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerNormalizer;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.asKeys;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.asMap;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.toText;

/**
 * 名额槽位工具类
 *
 * 名额项 Key 的格式：选项为 {选项 Key}，矩阵格为 {行 Key}:{列 Key}，预约时段为 {yyyyMMdd}:{HHmm-HHmm}
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveySlotKeyUtils {

    /**
     * 名额项 Key 中各部分的分隔符
     */
    private static final String SEPARATOR = ":";

    /**
     * 名额槽位的统一顺序；插入与扣减都按此顺序加锁，避免死锁
     */
    public static final Comparator<SurveySlot> COMPARATOR = Comparator.comparing(SurveySlot::getQuestionKey)
            .thenComparing(SurveySlot::getItemKey);

    /**
     * 构建选项的槽位
     */
    public static SurveySlot option(String questionKey, String optionKey) {
        return new SurveySlot(questionKey, SurveyOptionQuotaTypeEnum.OPTION.getType(), optionKey);
    }

    /**
     * 构建矩阵格的槽位
     */
    public static SurveySlot matrix(String questionKey, String rowKey, String columnKey) {
        return new SurveySlot(questionKey, SurveyOptionQuotaTypeEnum.MATRIX.getType(), rowKey + SEPARATOR + columnKey);
    }

    /**
     * 构建预约时段的槽位
     *
     * @param date 日期，格式 yyyyMMdd
     * @param slot 时段，格式 HHmm-HHmm
     */
    public static SurveySlot booking(String questionKey, String date, String slot) {
        return new SurveySlot(questionKey, SurveyOptionQuotaTypeEnum.BOOKING.getType(), date + SEPARATOR + slot);
    }

    /**
     * 拆分矩阵格、预约时段的名额项 Key
     *
     * @return 固定 2 段：行 Key 与列 Key，或日期与时段；格式不正确时返回 null
     */
    public static String[] splitItemKey(String itemKey) {
        String[] parts = itemKey.split(SEPARATOR, -1);
        return parts.length == 2 && !parts[0].isEmpty() && !parts[1].isEmpty() ? parts : null;
    }

    /**
     * 格式化预约时段为 yyyy-MM-dd HH:mm-HH:mm；写法不符时原样拼接
     *
     * @param date 日期，格式 yyyyMMdd
     * @param slot 时段，格式 HHmm-HHmm
     */
    public static String formatBooking(String date, String slot) {
        if (!SurveyFormatUtils.isBookingDate(date) || !SurveyFormatUtils.isBookingSlot(slot)) {
            return SurveyTextUtils.trimBlank(date + " " + slot);
        }
        return date.substring(0, 4) + "-" + date.substring(4, 6) + "-" + date.substring(6) + " "
                + slot.substring(0, 2) + ":" + slot.substring(2, 7) + ":" + slot.substring(7);
    }

    /**
     * 是否为可设名额的题型
     */
    public static boolean isQuotable(String type) {
        SurveyQuestionTypeEnum typeEnum = SurveyQuestionTypeEnum.of(type);
        return typeEnum != null && (typeEnum.isCarrySource() || typeEnum == SurveyQuestionTypeEnum.MATRIX_RADIO
                || typeEnum == SurveyQuestionTypeEnum.MATRIX_CHECKBOX || typeEnum == SurveyQuestionTypeEnum.BOOKING);
    }

    /**
     * 获得答案占用的全部槽位
     *
     * @param schema 问卷内容
     * @param answers 清洗后的答案
     * @return 按统一顺序排列、去重的槽位
     */
    public static List<SurveySlot> build(SurveySchema schema, Map<String, Object> answers) {
        TreeSet<SurveySlot> slots = new TreeSet<>(COMPARATOR);
        SurveySchemaUtils.getQuestionMap(schema).forEach((key, question) -> {
            Object answer = isQuotable(question.getType())
                    ? SurveyAnswerNormalizer.normalize(question, answers.get(key)) : null;
            if (answer == null) {
                return;
            }
            Map<String, Object> value = asMap(answer);
            switch (SurveyQuestionTypeEnum.of(question.getType())) {
                case MATRIX_RADIO:
                    value.forEach((rowKey, columnKey) -> slots.add(matrix(key, rowKey, toText(columnKey))));
                    break;
                case MATRIX_CHECKBOX:
                    value.forEach((rowKey, columnKeys) -> asKeys(columnKeys)
                            .forEach(columnKey -> slots.add(matrix(key, rowKey, columnKey))));
                    break;
                case BOOKING:
                    slots.add(booking(key, toText(value.get("date")), toText(value.get("slot"))));
                    break;
                default:
                    asKeys(value.get("keys")).forEach(optionKey -> slots.add(option(key, optionKey)));
            }
        });
        return new ArrayList<>(slots);
    }

}
