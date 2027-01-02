package cn.iocoder.yudao.module.survey.framework.engine.core.check;

import cn.hutool.core.map.MapBuilder;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyI18nConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLocaleTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveySchemaChecker} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveySchemaCheckerTest {

    @Test
    public void testCheck_i18nIncomplete() {
        // 调用，并断言：没有多语言，或启用后没有翻译，都不影响发布
        assertEquals(Collections.emptyList(), check(null));
        assertEquals(Collections.emptyList(), check(buildI18n("zh-CN", "zh-TW", "en-US", "ja-JP", "ko-KR",
                "fr-FR", "de-DE", "es-ES", "fil", "pt-BR")));
        assertEquals(Collections.emptyList(), check(buildI18n("zh-CN", "en-US").setTranslations(
                Collections.singletonMap("en-US", new SurveyLocaleTranslation().setTitle("Survey")))));
    }

    @Test
    public void testCheck_i18nLocale() {
        // 准备参数：超过 10 种语言
        List<String> locales = new ArrayList<>();
        for (char c = 'a'; c <= 'k'; c++) {
            locales.add("a" + c);
        }

        // 调用，并断言
        assertEquals(Collections.singletonList("最多启用 10 种语言，请在多语言中修改"),
                check(buildI18n(locales.toArray(new String[0]))));
        for (String locale : Arrays.asList("中文", "e", "en_US", "en-", "en-US-x", "<b>", "")) {
            assertEquals(Collections.singletonList("语言代码「" + locale + "」格式不正确，请在多语言中修改"),
                    check(buildI18n("zh-CN", locale)), locale);
        }
    }

    @Test
    public void testCheck_i18nLength() {
        // 准备参数：长度等于上限
        SurveyLocaleTranslation translation = new SurveyLocaleTranslation().setTitle(StrUtil.repeat('a', 200))
                .setDescription(StrUtil.repeat('a', 1000)).setSubmitButtonText(StrUtil.repeat('a', 50));
        SurveyI18nConfig i18n = buildI18n("zh-CN", "en-US")
                .setTranslations(Collections.singletonMap("en-US", translation));

        // 调用，并断言
        assertEquals(Collections.emptyList(), check(i18n));

        // 准备参数：长度超过上限
        translation.setTitle(translation.getTitle() + "b").setDescription(translation.getDescription() + "b")
                .setSubmitButtonText(translation.getSubmitButtonText() + "b");

        // 调用，并断言
        assertEquals(Arrays.asList("问卷标题的 en-US 译文不能超过 200 个字符，请在多语言中修改",
                "问卷说明的 en-US 译文不能超过 1000 个字符，请在多语言中修改",
                "提交按钮文案的 en-US 译文不能超过 50 个字符，请在多语言中修改"), check(i18n));
    }

    @Test
    public void testCheck_ocr() {
        // 调用，并断言：没有启用、没有字段映射、回填到全部支持的题型
        assertEquals(Collections.emptyList(), checkOcr("rate", buildOcr("passport").put("enabled", false)));
        for (String type : Arrays.asList("upload", "input_text", "input_textarea")) {
            assertEquals(Collections.emptyList(), checkOcr(type, buildOcr("id_card")), type);
        }
        assertEquals(Collections.emptyList(), checkOcr("upload", buildOcr("id_card", "name", "q_text", "address", "q_textarea",
                "idNumber", "q_id_card", "nation", "q_number", "gender", "q_radio", "birthDate", "q_date")));
        assertEquals(Collections.emptyList(), checkOcr("input_text", buildOcr("bank_card", "cardType", "q_select", "bankCardNo", "q_ocr")));
    }

    @Test
    public void testCheck_ocrScene() {
        // 调用，并断言：题型不支持、场景不正确
        assertEquals(Collections.singletonList("第 1 题不支持 OCR 识图填表"), checkOcr("rate", buildOcr("id_card")));
        assertEquals(Collections.singletonList("第 1 题的 OCR 识别场景不正确"), checkOcr("upload", buildOcr("passport")));
        assertEquals(Collections.singletonList("第 1 题的 OCR 识别场景不正确"), checkOcr("upload", buildOcr(null)));
    }

    @Test
    public void testCheck_ocrMapping() {
        // 调用，并断言：字段不属于场景
        assertEquals(Collections.singletonList("第 1 题的 OCR 字段映射包含身份证不支持的字段"),
                checkOcr("upload", buildOcr("id_card", "bankCardNo", "q_text")));

        // 调用，并断言：目标题不存在、是子题、是说明文字、是附件题
        assertEquals(Collections.singletonList("第 1 题的 OCR 字段映射引用了不存在的题目"),
                checkOcr("upload", buildOcr("id_card", "name", "q_unknown")));
        assertEquals(Collections.singletonList("第 1 题的 OCR 字段映射引用了不存在的题目"),
                checkOcr("upload", buildOcr("id_card", "name", "q_child")));
        for (String targetKey : Arrays.asList("q_ocr", "q_description", "q_subform")) {
            List<String> messages = checkOcr("upload", buildOcr("id_card", "name", targetKey));
            assertEquals(1, messages.size(), targetKey);
            assertTrue(messages.get(0).startsWith("第 1 题的 OCR 字段不能回填到"), messages.get(0));
        }

        // 调用，并断言：多个字段回填到同一题
        assertEquals(Collections.singletonList("第 1 题的多个 OCR 字段回填到了第 2 题"),
                checkOcr("upload", buildOcr("id_card", "name", "q_text", "address", "q_text")));
    }

    @Test
    public void testCheck_ocrRandomDraw() {
        // 准备参数：q_fixed 固定必出，q_ocr、q_pool 在随机池中
        SurveyQuestion question = buildQuestion("q_ocr", "input_text");
        SurveyStyleConfig style = new SurveyStyleConfig().setRandomDrawEnabled(true).setRandomDrawCount(1)
                .setFixedQuestionKeys(Collections.singletonList("q_fixed"));
        SurveySchema schema = new SurveySchema().setStyle(style).setQuestions(Arrays.asList(question,
                buildQuestion("q_fixed", "input_text"), buildQuestion("q_pool", "input_text")));

        // 调用，并断言：可以回填到固定题与本题
        question.setProps(MapUtil.of("ocr", buildOcr("id_card", "name", "q_fixed", "address", "q_ocr").build()));
        assertEquals(Collections.emptyList(), SurveySchemaChecker.check(schema));

        // 调用，并断言：不能回填到随机池中的其它题
        question.setProps(MapUtil.of("ocr", buildOcr("id_card", "name", "q_pool").build()));
        assertEquals(Collections.singletonList("第 1 题的 OCR 字段映射引用了随机池中的第 3 题，请先将其设为固定必出题"),
                convertList(SurveySchemaChecker.check(schema), SurveyCheckItem::getMessage));

        // 调用，并断言：没有开启随机抽题时不限制
        style.setRandomDrawEnabled(false);
        assertEquals(Collections.emptyList(), SurveySchemaChecker.check(schema));
    }

    @Test
    public void testCheck_ocrMappingCount() {
        // 准备参数：超过 20 条
        String[] mappings = new String[42];
        for (int i = 0; i < mappings.length; i += 2) {
            mappings[i] = "name";
            mappings[i + 1] = "q_text";
        }

        // 调用，并断言
        assertTrue(checkOcr("upload", buildOcr("id_card", mappings)).contains("第 1 题的 OCR 字段映射不能超过 20 条"));
    }

    @Test
    public void testCheck_ocrChild() {
        // 准备参数：子题开启识图填表
        SurveyQuestion child = buildQuestion("q_child", "input_text")
                .setProps(MapUtil.of("ocr", buildOcr("id_card").build()));
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(
                buildQuestion("q_subform", "subform").setChildren(Collections.singletonList(child))));

        // 调用，并断言
        assertEquals(Collections.singletonList("第 1 题的子题不支持 OCR 识图填表"),
                convertList(SurveySchemaChecker.check(schema), SurveyCheckItem::getMessage));
    }

    private static MapBuilder<String, Object> buildOcr(String scene, String... mappings) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < mappings.length; i += 2) {
            list.add(MapUtil.builder("field", (Object) mappings[i]).put("targetKey", mappings[i + 1]).build());
        }
        return MapUtil.builder("enabled", (Object) true).put("scene", scene).put("mappings", list);
    }

    /**
     * 检查第 1 题的识图填表配置；其余题目覆盖各种目标题型
     */
    private static List<String> checkOcr(String type, MapBuilder<String, Object> ocr) {
        SurveySchema schema = new SurveySchema().setQuestions(Arrays.asList(
                buildQuestion("q_ocr", type).setProps(MapUtil.of("ocr", ocr.build())),
                buildQuestion("q_text", "input_text"), buildQuestion("q_textarea", "input_textarea"),
                buildQuestion("q_id_card", "input_id_card"), buildQuestion("q_number", "input_number"),
                buildQuestion("q_radio", "radio").setOptions(buildOptions("o_1", "o_2")),
                buildQuestion("q_select", "select_radio").setOptions(buildOptions("o_3", "o_4")), buildQuestion("q_date", "date"),
                buildQuestion("q_description", "description"),
                buildQuestion("q_subform", "subform").setChildren(Collections.singletonList(buildQuestion("q_child", "input_text")))));
        return convertList(SurveySchemaChecker.check(schema), SurveyCheckItem::getMessage);
    }

    private static List<SurveyOption> buildOptions(String... keys) {
        return convertList(Arrays.asList(keys), key -> new SurveyOption().setKey(key).setLabel("选项 " + key));
    }

    private static SurveyQuestion buildQuestion(String key, String type) {
        return new SurveyQuestion().setKey(key).setType(type).setTitle("题目");
    }

    private static SurveyI18nConfig buildI18n(String... locales) {
        return new SurveyI18nConfig().setDefaultLocale(locales[0]).setLocales(Arrays.asList(locales));
    }

    private static List<String> check(SurveyI18nConfig i18n) {
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(
                new SurveyQuestion().setKey("q_1").setType("input_text").setTitle("姓名"))).setI18n(i18n);
        return convertList(SurveySchemaChecker.check(schema), SurveyCheckItem::getMessage);
    }

}
