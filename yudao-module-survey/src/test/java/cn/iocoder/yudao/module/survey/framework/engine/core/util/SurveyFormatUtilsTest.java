package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyDateGranularityEnum;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    public void testIsDate_granularity() {
        // 调用，并断言：示例只符合自己的粒度
        for (SurveyDateGranularityEnum granularity : SurveyDateGranularityEnum.values()) {
            for (SurveyDateGranularityEnum other : SurveyDateGranularityEnum.values()) {
                assertEquals(granularity == other, SurveyFormatUtils.isDate(granularity.getExample(), other));
            }
        }

        // 调用，并断言：日期须真实存在
        assertFalse(SurveyFormatUtils.isDate("2026-00", SurveyDateGranularityEnum.MONTH));
        assertFalse(SurveyFormatUtils.isDate("2026-02-29 00:00:00", SurveyDateGranularityEnum.DATETIME));
        assertFalse(SurveyFormatUtils.isDate("2026-02-28T00:00:00", SurveyDateGranularityEnum.DATETIME));
    }

    @Test
    public void testCompareDate() {
        // 调用，并断言：粒度相同
        assertTrue(SurveyFormatUtils.compareDate("2026-01", "2026-02") < 0);
        assertTrue(SurveyFormatUtils.compareDate("2026-01-31 09:30:01", "2026-01-31 09:30:00") > 0);

        // 调用，并断言：粒度不同时，只比较共有的部分
        assertEquals(0, SurveyFormatUtils.compareDate("2026", "2026-01-31"));
        assertEquals(0, SurveyFormatUtils.compareDate("2026-01-31 23:59:59", "2026-01-31"));
        assertTrue(SurveyFormatUtils.compareDate("2026-02-01 00:00:00", "2026-01-31") > 0);
    }

}
