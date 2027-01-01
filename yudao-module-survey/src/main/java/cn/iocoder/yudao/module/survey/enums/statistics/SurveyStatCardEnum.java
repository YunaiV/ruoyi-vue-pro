package cn.iocoder.yudao.module.survey.enums.statistics;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum.*;

/**
 * 分题统计卡片枚举，47 种可作答题型各归入一类；未归类的题型是版式元素，没有答案
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyStatCardEnum {

    /**
     * 选择：各选项频次与作答人数占比
     */
    CHOICE(Arrays.asList(RADIO, CHECKBOX, IMAGE_RADIO, IMAGE_CHECKBOX, IMAGE_HOTSPOT, BOOLEAN,
            SELECT_RADIO, SELECT_CHECKBOX, CASCADER, USER_SELECT, DEPT_SELECT)),
    /**
     * 矩阵：行列交叉频次与行均分
     */
    MATRIX(Arrays.asList(MATRIX_RADIO, MATRIX_CHECKBOX, MATRIX_SCALE, MATRIX_RATE, MATRIX_SLIDER,
            MATRIX_SELECT, MATRIX_NUMBER)),
    /**
     * 评分：均分、中位数、标准差、NPS 与分值分布
     */
    SCORE(Arrays.asList(RATE, SCALE, NPS, SLIDER)),
    /**
     * 数字：最小、最大、平均、求和
     */
    NUMBER(Arrays.asList(INPUT_NUMBER, FORMULA)),
    /**
     * 排序：综合得分与名次分布；比重题的综合得分是平均比重
     */
    SORT(Arrays.asList(SurveyQuestionTypeEnum.SORT, PROPORTION)),
    /**
     * 列表：最近的作答内容
     */
    LIST(Arrays.asList(INPUT_TEXT, INPUT_TEXTAREA, INPUT_MOBILE, INPUT_EMAIL, INPUT_ID_CARD, COLOR,
            MULTI_BLANK, HORZ_BLANK, ADDRESS, DATE, TIME, DATE_RANGE,
            MATRIX_INPUT, MATRIX_MIXED, MATRIX_AUTO, SUBFORM,
            BOOKING, RANDOM_NUMBER, UPLOAD, SIGNATURE, LOCATION));

    /**
     * 归入该卡片的题型
     */
    private final List<SurveyQuestionTypeEnum> types;

    /**
     * 获得题型对应的卡片
     *
     * @param type 题型编码
     * @return 卡片；版式元素返回 null
     */
    public static SurveyStatCardEnum of(String type) {
        SurveyQuestionTypeEnum typeEnum = SurveyQuestionTypeEnum.of(type);
        return ArrayUtil.firstMatch(card -> card.getTypes().contains(typeEnum), values());
    }

}
