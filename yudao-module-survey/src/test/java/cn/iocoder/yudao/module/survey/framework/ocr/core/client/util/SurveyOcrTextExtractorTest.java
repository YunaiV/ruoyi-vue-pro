package cn.iocoder.yudao.module.survey.framework.ocr.core.client.util;

import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyOcrTextExtractor} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyOcrTextExtractorTest {

    @Test
    public void testExtract_idCard() {
        // 准备参数：姓名中间有空格，住址折为两行
        String text = "姓 名 张三\n性别 男 民族 汉\n出生 1990 年 1 月 1 日\n住址 北京市朝阳区\n建国路88号\n"
                + "公民身份号码 11010119900101123x";

        // 调用
        Map<String, String> fields = SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.ID_CARD, text);
        // 断言
        assertEquals("张三", fields.get("name"));
        assertEquals("男", fields.get("gender"));
        assertEquals("汉", fields.get("nation"));
        assertEquals("1990-01-01", fields.get("birthDate"));
        assertEquals("北京市朝阳区建国路88号", fields.get("address"));
        assertEquals("11010119900101123X", fields.get("idNumber"));
    }

    @Test
    public void testExtract_idCardSingleLine() {
        // 调用：各字段之间没有换行与空格
        Map<String, String> fields = SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.ID_CARD,
                "姓名李四性别女民族蒙古出生1988年12月31日住址上海市浦东新区1号公民身份号码310115198812310022");
        // 断言
        assertEquals("李四", fields.get("name"));
        assertEquals("女", fields.get("gender"));
        assertEquals("蒙古", fields.get("nation"));
        assertEquals("1988-12-31", fields.get("birthDate"));
        assertEquals("上海市浦东新区1号", fields.get("address"));
        assertEquals("310115198812310022", fields.get("idNumber"));
    }

    @Test
    public void testExtract_businessLicense() {
        // 调用
        Map<String, String> fields = SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.BUSINESS_LICENSE,
                "营业执照\n统一社会信用代码：91110105MA01ABCD2X\n名 称：北京示例科技有限公司\n类型：有限责任公司\n"
                        + "法定代表人：李四\n成立日期：2018年06月01日\n住 所：北京市海淀区中关村大街1号");
        // 断言
        assertEquals("91110105MA01ABCD2X", fields.get("creditCode"));
        assertEquals("北京示例科技有限公司", fields.get("companyName"));
        assertEquals("李四", fields.get("legalPerson"));
        assertEquals("2018-06-01", fields.get("registerDate"));
        assertEquals("北京市海淀区中关村大街1号", fields.get("address"));
    }

    @Test
    public void testExtract_bankCard() {
        // 调用
        Map<String, String> fields = SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.BANK_CARD,
                "中国工商银行\n6222 0212 3456 7890 123\n准贷记卡 12/30");
        // 断言
        assertEquals("6222021234567890123", fields.get("bankCardNo"));
        assertEquals("中国工商银行", fields.get("bankName"));
        assertEquals("准贷记卡", fields.get("cardType"));
    }

    @Test
    public void testExtract_generalText() {
        // 调用，并断言
        assertEquals(Collections.singletonMap("text", "第一行\n第二行"),
                SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.GENERAL_TEXT, " 第一行\n第二行\n"));
    }

    @Test
    public void testExtract_json() {
        // 准备参数：模型以代码块返回 JSON，没有返回的字段不影响其它字段
        String text = "识别结果：\n```json\n{\"name\": \"张三\", \"birthDate\": \"1990年1月1日\", \"gender\": null}\n```";

        // 调用
        Map<String, String> fields = SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.ID_CARD, text);
        // 断言
        assertEquals(2, fields.size());
        assertEquals("张三", fields.get("name"));
        assertEquals("1990-01-01", fields.get("birthDate"));
    }

    @Test
    public void testExtract_unrecognized() {
        // 调用，并断言：没有匹配的内容时返回空，不包含空字段
        for (SurveyOcrSceneEnum scene : SurveyOcrSceneEnum.values()) {
            assertTrue(SurveyOcrTextExtractor.extract(scene, null).isEmpty());
            assertTrue(SurveyOcrTextExtractor.extract(scene, " \n").isEmpty());
        }
        assertTrue(SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.ID_CARD, "一张风景照").isEmpty());
        assertTrue(SurveyOcrTextExtractor.extract(SurveyOcrSceneEnum.BANK_CARD, "订单号 12345678").isEmpty());
    }

    @Test
    public void testNormalizeDate() {
        // 调用，并断言
        assertEquals("1990-01-01", SurveyOcrTextExtractor.normalizeDate("1990年01月01日"));
        assertEquals("1990-01-01", SurveyOcrTextExtractor.normalizeDate("1990 年 1 月 1 日"));
        assertEquals("1990-01-01", SurveyOcrTextExtractor.normalizeDate("1990/1/1"));
        assertEquals("1990-01-01", SurveyOcrTextExtractor.normalizeDate("1990.01.01"));
        assertEquals("1990-01-01", SurveyOcrTextExtractor.normalizeDate("19900101"));

        // 调用，并断言：不是合法日期
        assertNull(SurveyOcrTextExtractor.normalizeDate(null));
        assertNull(SurveyOcrTextExtractor.normalizeDate("长期"));
        assertNull(SurveyOcrTextExtractor.normalizeDate("2023-02-30"));
        assertNull(SurveyOcrTextExtractor.normalizeDate("110101199001011234"));
    }

}
