package cn.iocoder.yudao.module.survey.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    @ParameterizedTest
    @CsvSource({
            // 没有参数、已有参数、只有问号
            "https://www.iocoder.cn/done,https://www.iocoder.cn/done?dataId=1024",
            "https://www.iocoder.cn/done?a=1,https://www.iocoder.cn/done?a=1&dataId=1024",
            "https://www.iocoder.cn/done?,https://www.iocoder.cn/done?dataId=1024",
            // 参数放在锚点之前；锚点中的问号不作为参数
            "https://www.iocoder.cn/done#top,https://www.iocoder.cn/done?dataId=1024#top",
            "https://www.iocoder.cn/done?a=1#top,https://www.iocoder.cn/done?a=1&dataId=1024#top",
            "https://www.iocoder.cn/#/done?a=1,https://www.iocoder.cn/?dataId=1024#/done?a=1",
            // 替换同名参数，不影响名称相近的参数
            "https://www.iocoder.cn/done?dataId=1&a=1&dataId=2,https://www.iocoder.cn/done?a=1&dataId=1024",
            "https://www.iocoder.cn/done?dataId&dataIds=1,https://www.iocoder.cn/done?dataIds=1&dataId=1024",
            // 其余参数保持原有编码
            "https://www.iocoder.cn/done?name=%E8%8A%8B+a%26b,https://www.iocoder.cn/done?name=%E8%8A%8B+a%26b&dataId=1024"
    })
    public void testAppendAnswerId(String url, String expectedUrl) {
        // 调用，并断言
        assertEquals(expectedUrl, SurveyUrlUtils.appendAnswerId(url, 1024L));
    }

}
