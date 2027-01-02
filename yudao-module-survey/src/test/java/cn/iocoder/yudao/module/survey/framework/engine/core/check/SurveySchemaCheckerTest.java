package cn.iocoder.yudao.module.survey.framework.engine.core.check;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyI18nConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLocaleTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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

    private static SurveyI18nConfig buildI18n(String... locales) {
        return new SurveyI18nConfig().setDefaultLocale(locales[0]).setLocales(Arrays.asList(locales));
    }

    private static List<String> check(SurveyI18nConfig i18n) {
        SurveySchema schema = new SurveySchema().setQuestions(Collections.singletonList(
                new SurveyQuestion().setKey("q_1").setType("input_text").setTitle("姓名"))).setI18n(i18n);
        return convertList(SurveySchemaChecker.check(schema), SurveyCheckItem::getMessage);
    }

}
