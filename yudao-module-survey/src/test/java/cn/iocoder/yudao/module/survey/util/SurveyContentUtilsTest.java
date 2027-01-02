package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SURVEY_CONTENT_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyContentUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyContentUtilsTest {

    @Test
    public void testCleanStyle_submitButtonText() {
        // 调用，并断言：去掉首尾空格；没有内容时为空，使用默认文案
        assertEquals("立即报名", cleanSubmitButtonText("  立即报名 "));
        assertNull(cleanSubmitButtonText("   "));
        assertNull(cleanSubmitButtonText(null));

        // 调用，并断言：纯文本，尖括号保持原样
        assertEquals("提交 <完成>", cleanSubmitButtonText("提交 <完成>"));

        // 调用，并断言：长度按去掉空格后计算
        String maxText = StrUtil.repeat('提', 20);
        assertEquals(maxText, cleanSubmitButtonText(" " + maxText + " "));

        // 调用，并断言异常：超出长度
        assertServiceException(() -> cleanSubmitButtonText(maxText + "交"),
                SURVEY_CONTENT_INVALID, "提交按钮文案不能超过 20 个字符");
    }

    @Test
    public void testCleanStyle_headerVideo() {
        // 调用，并断言：http(s) 地址、站内地址，或没有设置
        for (String url : Arrays.asList("https://www.iocoder.cn/a.mp4", "/admin-api/infra/file/1/get/a.webm", "", null)) {
            assertEquals(url, SurveyContentUtils.cleanStyle(new SurveyStyleConfig().setHeaderVideo(url)).getHeaderVideo());
        }

        // 调用，并断言异常：其它协议
        for (String url : Arrays.asList("javascript:alert(1)", "data:video/mp4;base64,AA==", "//evil.com/a.mp4")) {
            assertServiceException(() -> SurveyContentUtils.cleanStyle(new SurveyStyleConfig().setHeaderVideo(url)),
                    SURVEY_CONTENT_INVALID, "页眉视频地址不正确");
        }
    }

    @Test
    public void testClean_submitButtonText() {
        // 准备参数
        SurveySchema schema = new SurveySchema().setStyle(new SurveyStyleConfig().setSubmitButtonText(" 交卷 "));

        // 调用
        SurveySchema result = SurveyContentUtils.clean(schema);
        // 断言：保存草稿时一并整理
        assertEquals("交卷", result.getStyle().getSubmitButtonText());
    }

    @Test
    public void testClean_plainTextProps() {
        // 准备参数：正则、提示与默认值包含尖括号
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("pattern", "^(?<code>[^<>&]+)$");
        props.put("patternMessage", "不能包含 <b> & </b>");
        props.put("defaultValue", "<p>原文</p>");
        props.put("quotaFullText", "已满 <请选其它>");
        props.put("placeholder", "<script>alert(1)</script>请输入");
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("input_text").setTitle("编码")
                .setProps(new LinkedHashMap<>(props));

        // 调用
        SurveySchema result = SurveyContentUtils.clean(new SurveySchema().setQuestions(Collections.singletonList(question)));
        // 断言：纯文本属性保持原文，其它属性仍然清洗
        Map<String, Object> cleanedProps = result.getQuestions().get(0).getProps();
        assertEquals(props.get("pattern"), cleanedProps.get("pattern"));
        assertEquals(props.get("patternMessage"), cleanedProps.get("patternMessage"));
        assertEquals(props.get("defaultValue"), cleanedProps.get("defaultValue"));
        assertEquals(props.get("quotaFullText"), cleanedProps.get("quotaFullText"));
        assertEquals("请输入", cleanedProps.get("placeholder"));
    }

    @Test
    public void testClean_optionDescription() {
        // 准备参数：说明包含尖括号、只有空格
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("radio").setTitle("套餐").setOptions(Arrays.asList(
                new SurveyOption().setKey("o_1").setLabel("基础版").setDescription(" 适合 <10 人 & 以下 "),
                new SurveyOption().setKey("o_2").setLabel("专业版").setDescription("  "),
                new SurveyOption().setKey("o_3").setLabel("企业版")));

        // 调用
        SurveySchema result = SurveyContentUtils.clean(new SurveySchema().setQuestions(Collections.singletonList(question)));
        // 断言：纯文本保持原文，只去掉首尾空格；没有内容时为空
        List<SurveyOption> options = result.getQuestions().get(0).getOptions();
        assertEquals("适合 <10 人 & 以下", options.get(0).getDescription());
        assertNull(options.get(1).getDescription());
        assertNull(options.get(2).getDescription());
    }

    @Test
    public void testClean_imageUrl() {
        // 准备参数：图片轮播、图片热点的地址不正确
        SurveyQuestion carousel = new SurveyQuestion().setKey("q_1").setType("carousel").setTitle("").setProps(
                Collections.singletonMap("images", Collections.singletonList(
                        Collections.singletonMap("url", "javascript:alert(1)"))));
        SurveyQuestion hotspot = new SurveyQuestion().setKey("q_1").setType("image_hotspot").setTitle("热点")
                .setProps(Collections.singletonMap("image", "//evil.com/a.png"));

        // 调用，并断言异常
        for (SurveyQuestion question : Arrays.asList(carousel, hotspot)) {
            assertServiceException(() -> SurveyContentUtils.clean(
                    new SurveySchema().setQuestions(Collections.singletonList(question))),
                    SURVEY_CONTENT_INVALID, "图片地址不正确");
        }
    }

    @Test
    public void testClean_imageDraft() {
        // 准备参数：还没有上传图片，跳转链接尚未填写完整
        Map<String, Object> image = new LinkedHashMap<>();
        image.put("url", "");
        image.put("caption", "说明<script>alert(1)</script>");
        image.put("link", "https:");
        SurveyQuestion carousel = new SurveyQuestion().setKey("q_1").setType("carousel").setTitle("")
                .setProps(Collections.singletonMap("images", Collections.singletonList(image)));

        // 调用
        SurveySchema result = SurveyContentUtils.clean(new SurveySchema().setQuestions(Collections.singletonList(carousel)));
        // 断言：可以保存草稿，图片说明被清洗
        List<?> images = (List<?>) result.getQuestions().get(0).getProps().get("images");
        Map<?, ?> cleanedImage = (Map<?, ?>) images.get(0);
        assertEquals("说明", cleanedImage.get("caption"));
        assertEquals("https:", cleanedImage.get("link"));
    }

    @Test
    public void testCleanHtml_keepFormat() {
        // 准备参数：加粗、颜色、列表
        String html = "<p><strong>感谢</strong><font color=\"#ff0000\">参与</font></p><ul><li>第一</li></ul>";

        // 调用，并断言：保留白名单内的排版
        assertEquals(html, SurveyContentUtils.cleanHtml(html));

        // 调用，并断言：链接补充安全属性
        String link = SurveyContentUtils.cleanHtml("<a href=\"https://www.iocoder.cn\" target=\"_blank\">官网</a>");
        assertTrue(link.contains("href=\"https://www.iocoder.cn\""));
        assertTrue(link.contains("rel=\"noopener noreferrer\""));

        // 调用，并断言：纯文本保持原样，不转义也不丢失换行
        assertEquals("感谢 A&B\n再见", SurveyContentUtils.cleanHtml("感谢 A&B\n再见"));
    }

    @Test
    public void testCleanHtml_xss() {
        // 准备参数
        String html = "<p style=\"position:fixed\" onclick=\"alert(1)\">谢谢</p><script>alert(1)</script>"
                + "<img src=\"x\" onerror=\"alert(1)\"><a href=\"javascript:alert(1)\">链接</a>"
                + "<iframe src=\"https://www.iocoder.cn\"></iframe><svg onload=\"alert(1)\"></svg>";

        // 调用
        String result = SurveyContentUtils.cleanHtml(html);
        // 断言：只留下安全的内容
        assertTrue(result.contains("<p>谢谢</p>"));
        for (String keyword : new String[]{"alert", "style", "onclick", "onerror", "onload",
                "javascript", "<script", "<iframe", "<svg"}) {
            assertFalse(result.contains(keyword), keyword);
        }
    }

    private static String cleanSubmitButtonText(String text) {
        return SurveyContentUtils.cleanStyle(new SurveyStyleConfig().setSubmitButtonText(text)).getSubmitButtonText();
    }

}
