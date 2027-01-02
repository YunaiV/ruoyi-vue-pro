package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrFieldConstants;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;

/**
 * 演示模式的 {@link SurveyOcrClient} 实现类，不识别图片，各场景返回固定内容
 *
 * @author 芋道源码
 */
public class MockSurveyOcrClient implements SurveyOcrClient {

    @Override
    public SurveyOcrResultDTO recognize(SurveyOcrRequestDTO reqDTO) {
        SurveyOcrResultDTO result = new SurveyOcrResultDTO().setScene(reqDTO.getScene()).setClient(SurveyOcrClientEnum.MOCK);
        switch (reqDTO.getScene()) {
            case ID_CARD:
                return result.setRawText("姓名 张三\n性别 男 民族 汉\n出生 1990 年 1 月 1 日\n住址 北京市朝阳区建国路 88 号\n"
                                + "公民身份号码 110101199001011234")
                        .addField(SurveyOcrFieldConstants.NAME, "张三")
                        .addField(SurveyOcrFieldConstants.ID_NUMBER, "110101199001011234")
                        .addField(SurveyOcrFieldConstants.GENDER, "男")
                        .addField(SurveyOcrFieldConstants.NATION, "汉")
                        .addField(SurveyOcrFieldConstants.BIRTH_DATE, "1990-01-01")
                        .addField(SurveyOcrFieldConstants.ADDRESS, "北京市朝阳区建国路 88 号");
            case BUSINESS_LICENSE:
                return result.setRawText("统一社会信用代码 91110105MA01ABCD2X\n名称 北京示例科技有限公司\n法定代表人 李四\n"
                                + "成立日期 2018 年 6 月 1 日\n住所 北京市海淀区中关村大街 1 号")
                        .addField(SurveyOcrFieldConstants.COMPANY_NAME, "北京示例科技有限公司")
                        .addField(SurveyOcrFieldConstants.CREDIT_CODE, "91110105MA01ABCD2X")
                        .addField(SurveyOcrFieldConstants.LEGAL_PERSON, "李四")
                        .addField(SurveyOcrFieldConstants.ADDRESS, "北京市海淀区中关村大街 1 号")
                        .addField(SurveyOcrFieldConstants.REGISTER_DATE, "2018-06-01");
            case BANK_CARD:
                return result.setRawText("中国工商银行\n6222 0212 3456 7890 123\n借记卡")
                        .addField(SurveyOcrFieldConstants.BANK_CARD_NO, "6222021234567890123")
                        .addField(SurveyOcrFieldConstants.BANK_NAME, "中国工商银行")
                        .addField(SurveyOcrFieldConstants.CARD_TYPE, "借记卡");
            case GENERAL_TEXT:
            default:
                String text = "这是第一行识别文字\n这是第二行识别文字\n联系电话：010-12345678";
                return result.setRawText(text).addField(SurveyOcrFieldConstants.TEXT, text);
        }
    }

}
