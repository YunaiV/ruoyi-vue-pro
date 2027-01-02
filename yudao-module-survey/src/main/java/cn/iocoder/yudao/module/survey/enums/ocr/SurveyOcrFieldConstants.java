package cn.iocoder.yudao.module.survey.enums.ocr;

/**
 * 问卷 OCR 识别字段常量
 *
 * @author 芋道源码
 */
public interface SurveyOcrFieldConstants {

    // ========== 通用文字 ==========

    /**
     * 识别文字
     */
    String TEXT = "text";

    // ========== 身份证 ==========

    /**
     * 姓名
     */
    String NAME = "name";
    /**
     * 身份证号
     */
    String ID_NUMBER = "idNumber";
    /**
     * 性别
     */
    String GENDER = "gender";
    /**
     * 民族
     */
    String NATION = "nation";
    /**
     * 出生日期，格式为 yyyy-MM-dd
     */
    String BIRTH_DATE = "birthDate";
    /**
     * 身份证的住址，或营业执照的住所
     */
    String ADDRESS = "address";

    // ========== 营业执照 ==========

    /**
     * 企业名称
     */
    String COMPANY_NAME = "companyName";
    /**
     * 统一社会信用代码
     */
    String CREDIT_CODE = "creditCode";
    /**
     * 法定代表人
     */
    String LEGAL_PERSON = "legalPerson";
    /**
     * 成立日期，格式为 yyyy-MM-dd
     */
    String REGISTER_DATE = "registerDate";

    // ========== 银行卡 ==========

    /**
     * 银行卡号，不含空格
     */
    String BANK_CARD_NO = "bankCardNo";
    /**
     * 开户银行
     */
    String BANK_NAME = "bankName";
    /**
     * 卡类型
     */
    String CARD_TYPE = "cardType";

}
