package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerNormalizer;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.asKeys;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.asMap;
import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.toText;

/**
 * 名额槽位工具类
 *
 * 名额项 Key 的格式：选项为 {选项 Key}，矩阵格为 {行 Key}:{列 Key}，预约时段为 {yyyyMMdd}:{HHmm-HHmm}，
 * 交叉配额为 {选项 A 的 Key}|{选项 B 的 Key}，此时题目 Key 为 {题目 A 的 Key}|{题目 B 的 Key}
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
     * 交叉配额中两道题、两个选项的分隔符；题目与选项 Key 只含字母、数字与下划线，不会冲突
     */
    private static final String CROSS_SEPARATOR = "|";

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
     * 构建交叉配额的槽位
     */
    public static SurveySlot cross(String questionKeyA, String questionKeyB, String optionKeyA, String optionKeyB) {
        return new SurveySlot(questionKeyA + CROSS_SEPARATOR + questionKeyB, SurveyOptionQuotaTypeEnum.CROSS.getType(),
                optionKeyA + CROSS_SEPARATOR + optionKeyB);
    }

    /**
     * 拆分交叉配额的题目 Key 或名额项 Key
     *
     * @return 固定 2 段；格式不正确时返回 null
     */
    public static String[] splitCrossKey(String key) {
        String[] parts = key.split(Pattern.quote(CROSS_SEPARATOR), -1);
        return parts.length == 2 && !parts[0].isEmpty() && !parts[1].isEmpty() ? parts : null;
    }

    /**
     * 获得名额关联的题目 Key；交叉配额有 2 个，其余类型只有 1 个
     *
     * @param questionKey 名额的题目 Key
     */
    public static List<String> getQuestionKeys(String questionKey) {
        return StrUtil.split(questionKey, CROSS_SEPARATOR);
    }

    /**
     * 根据选项槽位构建占用的交叉配额槽位：两道题选中项的笛卡尔积
     *
     * @param slots 答案占用的槽位
     * @param crossQuestionKeys 已设置交叉配额的题对，格式 {题目 A 的 Key}|{题目 B 的 Key}
     * @return 按统一顺序排列、去重的交叉槽位
     */
    public static List<SurveySlot> buildCross(Collection<SurveySlot> slots, Collection<String> crossQuestionKeys) {
        // 1. 各题选中的选项
        Map<String, Set<String>> optionKeyMap = new HashMap<>();
        for (SurveySlot slot : slots) {
            if (SurveyOptionQuotaTypeEnum.OPTION.getType().equals(slot.getType())) {
                optionKeyMap.computeIfAbsent(slot.getQuestionKey(), key -> new LinkedHashSet<>()).add(slot.getItemKey());
            }
        }
        // 2. 逐个题对组合
        TreeSet<SurveySlot> crossSlots = new TreeSet<>(COMPARATOR);
        for (String crossQuestionKey : new LinkedHashSet<>(crossQuestionKeys)) {
            String[] questionKeys = splitCrossKey(crossQuestionKey);
            if (questionKeys == null) {
                continue;
            }
            for (String optionKeyA : optionKeyMap.getOrDefault(questionKeys[0], Collections.emptySet())) {
                for (String optionKeyB : optionKeyMap.getOrDefault(questionKeys[1], Collections.emptySet())) {
                    crossSlots.add(cross(questionKeys[0], questionKeys[1], optionKeyA, optionKeyB));
                }
            }
        }
        return new ArrayList<>(crossSlots);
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
