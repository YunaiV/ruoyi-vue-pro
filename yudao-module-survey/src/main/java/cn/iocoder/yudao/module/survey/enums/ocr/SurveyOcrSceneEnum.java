package cn.iocoder.yudao.module.survey.enums.ocr;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 问卷 OCR 识别场景枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyOcrSceneEnum implements ArrayValuable<String> {

    GENERAL_TEXT("general_text", "通用文字", SurveyOcrFieldConstants.TEXT,
            Collections.singletonList(SurveyOcrFieldConstants.TEXT)),
    ID_CARD("id_card", "身份证", SurveyOcrFieldConstants.ID_NUMBER,
            Arrays.asList(SurveyOcrFieldConstants.NAME, SurveyOcrFieldConstants.ID_NUMBER,
                    SurveyOcrFieldConstants.GENDER, SurveyOcrFieldConstants.NATION,
                    SurveyOcrFieldConstants.BIRTH_DATE, SurveyOcrFieldConstants.ADDRESS)),
    BUSINESS_LICENSE("business_license", "营业执照", SurveyOcrFieldConstants.CREDIT_CODE,
            Arrays.asList(SurveyOcrFieldConstants.COMPANY_NAME, SurveyOcrFieldConstants.CREDIT_CODE,
                    SurveyOcrFieldConstants.LEGAL_PERSON, SurveyOcrFieldConstants.ADDRESS,
                    SurveyOcrFieldConstants.REGISTER_DATE)),
    BANK_CARD("bank_card", "银行卡", SurveyOcrFieldConstants.BANK_CARD_NO,
            Arrays.asList(SurveyOcrFieldConstants.BANK_CARD_NO, SurveyOcrFieldConstants.BANK_NAME,
                    SurveyOcrFieldConstants.CARD_TYPE));

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyOcrSceneEnum::getCode).toArray(String[]::new);

    /**
     * 场景编码
     */
    private final String code;
    /**
     * 场景名
     */
    private final String name;
    /**
     * 默认主字段；文本题没有配置映射时，写入本题的字段
     */
    private final String defaultField;
    /**
     * 可提取的字段，参见 {@link SurveyOcrFieldConstants}
     */
    private final List<String> fields;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static SurveyOcrSceneEnum of(String code) {
        return ArrayUtil.firstMatch(scene -> scene.getCode().equals(code), values());
    }

    /**
     * 是否为该场景可提取的字段
     *
     * @param field 字段
     * @return 是否合法
     */
    public boolean isValidField(String field) {
        return fields.contains(field);
    }

}
