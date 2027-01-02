package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.util.SurveySpssExportUtils.Variable;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.choice;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.map;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.option;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.question;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveySpssExportUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveySpssExportUtilsTest {

    @Test
    public void testBuildVariables_name() {
        // 准备参数：第 2 题不导出，仍占用题号；最后一题已删除
        List<SurveyMergedQuestionRespBO> questions = Arrays.asList(
                merged(question("q_1", "boolean", "判断")),
                merged(question("q_2", "input_text", "不导出")),
                merged(question("q_3", "image_hotspot", "热点").setOptions(Arrays.asList(option("a", "大厅"), option("b", "走廊")))),
                merged(question("q_4", "date_range", "周期")),
                merged(question("q_old", "input_text", "旧题")).setRemoved(true));

        // 调用
        List<Variable> variables = SurveySpssExportUtils.buildVariables(Collections.emptyList(), questions,
                Arrays.asList("q_1", "q_3", "q_4", "q_old"));
        // 断言：变量名合法且唯一
        List<String> names = convertList(variables, Variable::getName);
        assertEquals(Arrays.asList("RESPID", "Q1", "Q3_1", "Q3_2", "Q4_1", "Q4_2", "D1"), names);
        names.forEach(name -> assertTrue(name.matches("[A-Z][A-Z0-9_]{0,63}"), name));
        assertEquals(names.size(), new HashSet<>(names).size());
    }

    @Test
    public void testWriteData_dynamicOption() throws IOException {
        // 准备参数：选项 9 已下线，第 2 份答卷有文案快照
        List<SurveyQuestion> questions = Arrays.asList(
                question("q_1", "select_radio", "部门").setOptions(Collections.singletonList(option("1", "研发部"))),
                question("q_2", "checkbox", "标签").setOptions(Collections.singletonList(option("1", "常用"))));
        List<Variable> variables = SurveySpssExportUtils.buildVariables(Collections.emptyList(),
                convertList(questions, item -> merged(item).setDynamicOption(true)), null);

        // 调用
        String data = writeData(variables, questions, map("q_1", choice("1"), "q_2", choice("1")),
                map("q_1", map("keys", Collections.singletonList("9"), "labels", map("9", "市场部")),
                        "q_2", map("keys", Collections.singletonList("8"), "labels", map("8", "停用"))),
                map("q_1", choice("9")));
        String syntax = writeSyntax(variables);
        // 断言：单选追加编码，多选输出文案；同一选项的编码不变
        assertEquals("RESPID,Q1,Q2_1,Q2_UNMATCHED\r\n1,1,1,\r\n2,2,0,停用\r\n3,2,,\r\n", data);
        assertTrue(syntax.contains("VALUE LABELS Q1\r\n  1 '研发部'\r\n  2 '市场部'."), syntax);
        assertTrue(syntax.contains("VALUE LABELS Q2_1\r\n  0 '未选'\r\n  1 '已选'."), syntax);
    }

    @Test
    public void testWriteSyntax() throws IOException {
        // 准备参数：标签包含单引号、换行，且超出长度
        String longTitle = String.join("", Collections.nCopies(200, "长"));
        List<SurveyQuestion> questions = Arrays.asList(question("q_1", "input_number", "<p>What's</p>\n年龄"),
                question("q_2", "input_text", longTitle), question("q_3", "input_text", "空"));
        List<Variable> variables = SurveySpssExportUtils.buildVariables(Collections.emptyList(),
                convertList(questions, SurveySpssExportUtilsTest::merged), null);

        // 调用
        String data = writeData(variables, questions, map("q_1", new BigDecimal("-12345678.25"), "q_2", "=1+1\r\n中文"));
        String syntax = writeSyntax(variables);
        // 断言：换行转为空格，并防止公式注入
        assertEquals("RESPID,Q1,Q2,Q3\r\n1,-12345678.25,'=1+1 中文,\r\n", data);
        // 断言：格式按实际内容确定，字符串宽度为字节数
        assertTrue(syntax.contains("GET DATA\r\n  /TYPE=TXT\r\n  /FILE='data.csv'\r\n"), syntax);
        assertTrue(syntax.contains("  /FIRSTCASE=2\r\n  /VARIABLES=\r\n    RESPID A1\r\n    Q1 F12.2\r\n"
                + "    Q2 A12\r\n    Q3 A1.\r\n"), syntax);
        assertTrue(syntax.contains("VARIABLE LABELS Q1\r\n  'What''s 年龄'."), syntax);
        assertTrue(syntax.contains("VARIABLE LABELS Q2\r\n  '" + longTitle.substring(0, 80) + "'."), syntax);
        assertTrue(syntax.endsWith("EXECUTE.\r\n"), syntax);
        // 断言：单行不超过 SPSS 的 256 个字节
        for (String line : syntax.split("\r\n")) {
            assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= 256, line);
        }
    }

    private static SurveyMergedQuestionRespBO merged(SurveyQuestion question) {
        return new SurveyMergedQuestionRespBO().setQuestion(question).setRemoved(false);
    }

    @SafeVarargs
    private static String writeData(List<Variable> variables, List<SurveyQuestion> questions,
                                    Map<String, Object>... answers) throws IOException {
        StringWriter writer = new StringWriter();
        SurveySpssExportUtils.writeDataHead(writer, variables);
        for (int i = 0; i < answers.length; i++) {
            SurveySpssExportUtils.writeDataRow(writer, variables, i + 1, new SurveyAnswerRespVO().setAnswers(answers[i]),
                    convertMap(questions, SurveyQuestion::getKey));
        }
        return removeBom(writer.toString());
    }

    private static String writeSyntax(List<Variable> variables) throws IOException {
        StringWriter writer = new StringWriter();
        SurveySpssExportUtils.writeSyntax(writer, variables);
        return removeBom(writer.toString());
    }

    private static String removeBom(String text) {
        assertTrue(text.startsWith("\uFEFF"));
        return text.substring(1);
    }

}
