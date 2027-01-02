package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyI18nConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLocaleTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestionTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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

    @Test
    public void testClean_i18n() {
        // 准备参数：默认语言不在首位、大小写重复的语言、未启用的语言、已删除的题目与空译文
        Map<String, SurveyQuestionTranslation> questions = new LinkedHashMap<>();
        questions.put("q_1", new SurveyQuestionTranslation().setTitle(" Members ").setOptions(Collections.singletonMap("o_1", " ")));
        questions.put("q_child", new SurveyQuestionTranslation().setPlaceholder("Name"));
        questions.put("q_2", new SurveyQuestionTranslation().setTitle("  ").setRows(Collections.singletonMap("r_1", "")));
        questions.put("q_deleted", new SurveyQuestionTranslation().setTitle("Deleted"));
        Map<String, SurveyLocaleTranslation> translations = new LinkedHashMap<>();
        translations.put("EN-us", new SurveyLocaleTranslation().setTitle(" Survey ").setDescription(" ").setQuestions(questions));
        translations.put("ja-JP", new SurveyLocaleTranslation().setTitle(" ").setQuestions(new LinkedHashMap<>()));
        translations.put("zh-CN", new SurveyLocaleTranslation().setTitle("默认语言"));
        translations.put("fr-FR", new SurveyLocaleTranslation().setTitle("Enquête"));
        SurveyI18nConfig i18n = new SurveyI18nConfig().setDefaultLocale("zh-CN")
                .setLocales(Arrays.asList("en-US", "zh-cn", "ja-JP", "en-us")).setTranslations(translations);

        // 调用
        SurveyI18nConfig result = cleanI18n(i18n);
        // 断言：默认语言排在首位，语言去重
        assertEquals("zh-CN", result.getDefaultLocale());
        assertEquals(Arrays.asList("zh-CN", "en-US", "ja-JP"), result.getLocales());
        // 断言：只保留有效译文，语言代码与启用的语言一致
        assertEquals(Collections.singleton("en-US"), result.getTranslations().keySet());
        SurveyLocaleTranslation translation = result.getTranslations().get("en-US");
        assertEquals("Survey", translation.getTitle());
        assertNull(translation.getDescription());
        assertEquals(new LinkedHashSet<>(Arrays.asList("q_1", "q_child")), translation.getQuestions().keySet());
        assertEquals("Members", translation.getQuestions().get("q_1").getTitle());
        assertNull(translation.getQuestions().get("q_1").getOptions());
        assertEquals("Name", translation.getQuestions().get("q_child").getPlaceholder());
    }

    @Test
    public void testClean_i18nEmpty() {
        // 调用，并断言：旧问卷没有多语言
        assertNull(cleanI18n(null));

        // 调用，并断言：没有设置时补全默认语言
        SurveyI18nConfig result = cleanI18n(new SurveyI18nConfig());
        assertEquals("zh-CN", result.getDefaultLocale());
        assertEquals(Collections.singletonList("zh-CN"), result.getLocales());
        assertNull(result.getTranslations());
    }

    @Test
    public void testClean_i18nXss() {
        // 准备参数
        String html = "<b onclick=\"alert(1)\">Hi</b><script>alert(1)</script><img src=\"x\" onerror=\"alert(1)\">";
        Map<String, String> texts = Collections.singletonMap("k_1", html);
        SurveyQuestionTranslation question = new SurveyQuestionTranslation().setTitle(html).setDescription(html).setContent(html)
                .setPlaceholder(html).setOptions(texts).setRows(texts).setColumns(texts).setMinLabel(html).setMaxLabel(html);
        SurveyLocaleTranslation translation = new SurveyLocaleTranslation().setDescription(html).setWelcome(html)
                .setSubmitButtonText("Submit <now>").setQuestions(Collections.singletonMap("q_1", question));

        // 调用
        SurveyLocaleTranslation result = cleanI18n(new SurveyI18nConfig().setLocales(Arrays.asList("zh-CN", "en-US"))
                .setTranslations(Collections.singletonMap("en-US", translation))).getTranslations().get("en-US");
        // 断言：富文本只留下安全的内容
        SurveyQuestionTranslation resultQuestion = result.getQuestions().get("q_1");
        for (String text : Arrays.asList(result.getDescription(), result.getWelcome(), resultQuestion.getTitle(),
                resultQuestion.getDescription(), resultQuestion.getContent(), resultQuestion.getPlaceholder(),
                resultQuestion.getOptions().get("k_1"), resultQuestion.getRows().get("k_1"),
                resultQuestion.getColumns().get("k_1"), resultQuestion.getMinLabel(), resultQuestion.getMaxLabel())) {
            assertTrue(text.contains("<b>Hi</b>"), text);
            assertFalse(text.contains("alert"), text);
        }
        // 断言：纯文本保持原样
        assertEquals("Submit <now>", result.getSubmitButtonText());
    }

    @Test
    public void testClean_i18nInvalid() {
        // 调用，并断言异常：语言代码格式不正确
        for (String locale : Arrays.asList("中文", "english", "en_US", "en-US-x", "<script>", "")) {
            assertServiceException(() -> cleanI18n(new SurveyI18nConfig().setLocales(Arrays.asList("zh-CN", locale))),
                    SURVEY_CONTENT_INVALID, "语言代码「" + locale + "」格式不正确");
        }
        assertServiceException(() -> cleanI18n(new SurveyI18nConfig().setDefaultLocale("x")),
                SURVEY_CONTENT_INVALID, "语言代码「x」格式不正确");

        // 调用，并断言异常：加上默认语言后超过 10 种
        assertServiceException(() -> cleanI18n(new SurveyI18nConfig().setLocales(
                        Arrays.asList("aa", "ab", "ac", "ad", "ae", "af", "ag", "ah", "ai", "aj"))),
                SURVEY_CONTENT_INVALID, "最多启用 10 种语言");
    }

    /**
     * 清洗多语言；问卷包含子表单 q_1（子题 q_child）与 q_2
     */
    private static SurveyI18nConfig cleanI18n(SurveyI18nConfig i18n) {
        SurveyQuestion child = new SurveyQuestion().setKey("q_child").setType("input_text").setTitle("姓名");
        SurveyQuestion subform = new SurveyQuestion().setKey("q_1").setType("subform").setTitle("成员")
                .setChildren(Collections.singletonList(child));
        SurveyQuestion text = new SurveyQuestion().setKey("q_2").setType("input_text").setTitle("备注");
        return SurveyContentUtils.clean(new SurveySchema().setQuestions(Arrays.asList(subform, text)).setI18n(i18n)).getI18n();
    }

    private static String cleanSubmitButtonText(String text) {
        return SurveyContentUtils.cleanStyle(new SurveyStyleConfig().setSubmitButtonText(text)).getSubmitButtonText();
    }

}
