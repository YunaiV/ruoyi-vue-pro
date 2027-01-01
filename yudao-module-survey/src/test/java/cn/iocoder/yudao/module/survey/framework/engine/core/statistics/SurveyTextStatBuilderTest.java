package cn.iocoder.yudao.module.survey.framework.engine.core.statistics;

import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO.WordItem;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SurveyTextStatBuilder} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyTextStatBuilderTest {

    private static final String QUESTION_KEY = "q_1";

    @Test
    public void testBuildWords_sentence() {
        // 调用：没有分隔符的短文本，首尾空白不计入
        List<WordItem> words = buildWords(buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXT),
                "非常满意", " 非常满意\n", "借阅图书", "周小满");
        // 断言：整句统计，次数相同时按词语排序
        assertEquals(Arrays.asList(new WordItem("非常满意", 2L), new WordItem("借阅图书", 1L),
                new WordItem("周小满", 1L)), words);
    }

    @Test
    public void testBuildWords_separator() {
        // 调用：中英文标点、空白与换行都拆分，小数点不拆分
        List<WordItem> words = buildWords(buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXTAREA),
                "环境安静，座位充足；空调太冷。", "座位充足、环境安静!空调太冷?", "座位充足/环境安静|延长开放\n增加插座　v2.5 good.");
        // 断言
        assertEquals(Arrays.asList(new WordItem("座位充足", 3L), new WordItem("环境安静", 3L),
                new WordItem("空调太冷", 2L), new WordItem("good", 1L), new WordItem("v2.5", 1L),
                new WordItem("增加插座", 1L), new WordItem("延长开放", 1L)), words);
    }

    @Test
    public void testBuildWords_filter() {
        // 准备参数：20 个字保留，21 个字忽略
        String text = String.join("", Collections.nCopies(20, "长"));

        // 调用：单字、停用词与超长文本
        List<WordItem> words = buildWords(buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXT),
                "无", "好，暂无", "暂无意见", "不知道。", "，，，", text, text + "长");
        // 断言
        assertEquals(Collections.singletonList(new WordItem(text, 1L)), words);
    }

    @Test
    public void testBuildWords_blank() {
        // 准备参数：数字填空项不统计
        SurveyQuestion question = buildQuestion(SurveyQuestionTypeEnum.HORZ_BLANK).setBlanks(Arrays.asList(
                new SurveyAxis().setKey("b_1").setLabel("姓名").setType("text"),
                new SurveyAxis().setKey("b_2").setLabel("年龄").setType("number"),
                new SurveyAxis().setKey("b_3").setLabel("爱好")));
        Map<String, Object> value = new HashMap<>();
        value.put("b_1", "周小满");
        value.put("b_2", 18);
        value.put("b_3", "跑步，阅读");

        // 调用，并断言：逐项统计，不包含填空项名称
        assertEquals(Arrays.asList("周小满", "跑步", "阅读"), convertList(buildWords(question, value), WordItem::getWord));
        assertEquals(Arrays.asList("周小满", "跑步", "阅读"), convertList(
                buildWords(question.setType(SurveyQuestionTypeEnum.MULTI_BLANK.getType()), value), WordItem::getWord));
    }

    @Test
    public void testBuildWords_allAnswers() {
        // 准备参数：60 份答卷，每份一个独有词语与一个共有词语；最早的 5 份另有「最早提交」
        SurveyTextStatBuilder builder = new SurveyTextStatBuilder(QUESTION_KEY, null, false);
        SurveySchema schema = buildSchema(buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXT));
        for (long id = 60; id >= 1; id--) {
            builder.add(buildAnswer(id, "共同诉求，词语" + (100 + id) + (id <= 5 ? "，最早提交" : "")), schema);
        }

        // 调用
        List<WordItem> words = builder.buildWords();
        // 断言：作答内容只保留 20 条，高频词统计全部答卷，最多 50 项
        assertEquals(20, builder.build().size());
        assertEquals(50, words.size());
        assertEquals(new WordItem("共同诉求", 60L), words.get(0));
        assertEquals(new WordItem("最早提交", 5L), words.get(1));
        assertEquals(new WordItem("词语101", 1L), words.get(2));
        assertEquals(new WordItem("词语148", 1L), words.get(49));
    }

    @Test
    public void testBuildWords_notText() {
        // 调用，并断言：不是文本题时没有高频词
        for (SurveyQuestionTypeEnum type : Arrays.asList(SurveyQuestionTypeEnum.INPUT_MOBILE,
                SurveyQuestionTypeEnum.INPUT_EMAIL, SurveyQuestionTypeEnum.INPUT_ID_CARD, SurveyQuestionTypeEnum.DATE,
                SurveyQuestionTypeEnum.TIME, SurveyQuestionTypeEnum.SIGNATURE)) {
            assertTrue(buildWords(buildQuestion(type), "13800138000").isEmpty(), type.getName());
        }
        assertTrue(buildWords(buildQuestion(SurveyQuestionTypeEnum.LOCATION),
                Collections.singletonMap("addr", "杭州市")).isEmpty());
        assertTrue(buildWords(buildQuestion(SurveyQuestionTypeEnum.UPLOAD),
                Collections.singletonList(Collections.singletonMap("name", "报名表"))).isEmpty());

        // 调用，并断言：网址格式的单行文本同样没有
        assertTrue(buildWords(buildQuestion(SurveyQuestionTypeEnum.INPUT_TEXT)
                .setProps(Collections.singletonMap("format", "url")), "https://www.iocoder.cn").isEmpty());
    }

    @Test
    public void testBuildWords_color() {
        // 调用
        List<WordItem> words = buildWords(buildQuestion(SurveyQuestionTypeEnum.COLOR), "#FF0000", "#00FF00", "#FF0000");
        // 断言：按整个色值统计次数
        assertEquals(Arrays.asList(new WordItem("#FF0000", 2L), new WordItem("#00FF00", 1L)), words);
    }

    private static List<WordItem> buildWords(SurveyQuestion question, Object... values) {
        SurveyTextStatBuilder builder = new SurveyTextStatBuilder(QUESTION_KEY, null, false);
        SurveySchema schema = buildSchema(question);
        for (int i = 0; i < values.length; i++) {
            builder.add(buildAnswer(i + 1L, values[i]), schema);
        }
        return builder.buildWords();
    }

    private static SurveyQuestion buildQuestion(SurveyQuestionTypeEnum type) {
        return new SurveyQuestion().setKey(QUESTION_KEY).setType(type.getType()).setTitle("建议");
    }

    private static SurveySchema buildSchema(SurveyQuestion question) {
        return new SurveySchema().setQuestions(Collections.singletonList(question));
    }

    private static SurveyAnswerDO buildAnswer(Long id, Object value) {
        return SurveyAnswerDO.builder().id(id).endTime(LocalDateTime.of(2026, 1, 10, 10, 30))
                .answers(Collections.singletonMap(QUESTION_KEY, value)).build();
    }

}
