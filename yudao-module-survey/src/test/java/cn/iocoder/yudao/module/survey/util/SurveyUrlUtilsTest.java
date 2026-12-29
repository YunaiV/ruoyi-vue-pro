package cn.iocoder.yudao.module.survey.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link SurveyUrlUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyUrlUtilsTest {

    @Test
    public void testBuildShareUrl() {
        // 调用，并断言：没有凭证
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail",
                SurveyUrlUtils.buildShareUrl("https://www.iocoder.cn/", "Ab12Cd34", null));

        // 调用，并断言：凭证中的特殊字符被编码
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail&k=a%26b%7B%7D",
                SurveyUrlUtils.buildShareUrl("https://www.iocoder.cn", "Ab12Cd34", "a&b{}"));
    }

    @Test
    public void testBuildFillUrl() {
        // 调用，并断言
        assertEquals("https://www.iocoder.cn/survey/portal/answer?id=1024",
                SurveyUrlUtils.buildFillUrl("https://www.iocoder.cn/", 1024L));
    }

    @Test
    public void testBuildDataUrl() {
        // 调用，并断言
        assertEquals("https://www.iocoder.cn/survey/survey/detail?id=1024&tab=data",
                SurveyUrlUtils.buildDataUrl("https://www.iocoder.cn/", 1024L));
    }

}
