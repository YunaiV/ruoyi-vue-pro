package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SurveyFormatUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyFormatUtilsTest {

    @Test
    public void testIsAcceptedFile() {
        // 调用，并断言：图片题
        assertTrue(SurveyFormatUtils.isAcceptedFile("https://example.com/a/b.PNG?x=1.html", true, Collections.emptyList()));
        assertTrue(SurveyFormatUtils.isAcceptedFile("b.png", true, Collections.emptyList()));
        assertFalse(SurveyFormatUtils.isAcceptedFile("https://example.com/b.pdf", true, Collections.emptyList()));

        // 调用，并断言：域名后缀不是扩展名
        assertFalse(SurveyFormatUtils.isAcceptedFile("https://example.png", true, Collections.emptyList()));
        assertFalse(SurveyFormatUtils.isAcceptedFile("https://example.png?a=1", true, Collections.emptyList()));
        assertFalse(SurveyFormatUtils.isAcceptedFile("https://example.pdf", false, Collections.singletonList(".pdf")));
        assertTrue(SurveyFormatUtils.isAcceptedFile("https://example.js/a.pdf", false, Collections.singletonList("pdf")));
    }

    @Test
    public void testIsAcceptedFile_blankAccept() {
        // 调用，并断言：空的扩展名不参与匹配
        assertFalse(SurveyFormatUtils.isAcceptedFile("https://example.com/a", false, Arrays.asList("", " . ", "pdf")));
        assertTrue(SurveyFormatUtils.isAcceptedFile("https://example.com/a.pdf", false, Arrays.asList("", "pdf")));

        // 调用，并断言：全部为空时按未设置处理
        assertTrue(SurveyFormatUtils.isAcceptedFile("https://example.com/a.docx", false, Collections.singletonList(" ")));
        assertFalse(SurveyFormatUtils.isAcceptedFile("https://example.com/a.docx", true, Collections.singletonList(" ")));
    }

}
