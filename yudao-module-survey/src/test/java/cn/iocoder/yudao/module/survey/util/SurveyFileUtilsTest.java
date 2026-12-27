package cn.iocoder.yudao.module.survey.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyFileUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyFileUtilsTest {

    @Test
    public void testIsAllowedExtension() {
        assertTrue(SurveyFileUtils.isAllowedExtension("png"));
        for (String extension : new String[]{"html", "htm", "svg", "js", "jsp", "", null}) {
            assertFalse(SurveyFileUtils.isAllowedExtension(extension));
        }
    }

}
