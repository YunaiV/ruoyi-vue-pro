package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerExportUtils.Attachment;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerExportUtils.AttachmentCollector;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerExportUtils.BaseColumn;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerExportUtils.QuestionColumn;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyAnswerExportUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyAnswerExportUtilsTest {

    private static final String URL_PREFIX = "http://127.0.0.1:48080/admin-api/infra/file/4/get/";

    @Test
    public void testWriteCsv_success() throws IOException {
        // 准备参数
        List<List<String>> heads = Arrays.asList(Arrays.asList("状态", "状态"),
                Arrays.asList("1. 评价", "服务,态度"), Arrays.asList("2. 建议", "2. 建议"));
        List<List<Object>> rows = Arrays.asList(
                Arrays.asList("有效", new BigDecimal("5.00"), "他说\"好\""),
                Arrays.asList("", new BigDecimal("-1.5"), "第一行\r\n第二行"));
        StringWriter writer = new StringWriter();

        // 调用：数据行分两批写入
        SurveyAnswerExportUtils.writeCsvHeads(writer, heads);
        SurveyAnswerExportUtils.writeCsvRows(writer, rows);
        SurveyAnswerExportUtils.writeCsvRows(writer, Collections.singletonList(Arrays.asList(null, "", "结束")));
        // 断言：以 UTF-8 BOM 开头
        byte[] bytes = writer.toString().getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, Arrays.copyOf(bytes, 3));
        // 断言：两级表头相同取一级，不同则拼接；逗号、引号、换行按 RFC 4180 转义
        assertEquals("状态,\"1. 评价 - 服务,态度\",2. 建议\r\n"
                        + "有效,5,\"他说\"\"好\"\"\"\r\n"
                        + ",-1.5,\"第一行\r\n第二行\"\r\n"
                        + ",,结束\r\n",
                new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8));
    }

    @Test
    public void testBuildBaseColumns_columnKeys() {
        // 准备参数
        SurveyDO survey = SurveyDO.builder().id(SURVEY_ID).build();
        List<String> columnKeys = Arrays.asList("$status", "$id", "$channel", "$user", "$dept", "$startTime",
                "$userIp", "$ipRegion", "$userAgent", "$os", "$browser", "$extValue", "q_1");

        // 调用，并断言：实名问卷只输出指定的列，顺序固定
        assertEquals(Arrays.asList("$id", "$status", "$channel", "$user", "$dept", "$startTime", "$userIp",
                "$ipRegion", "$userAgent", "$os", "$browser", "$extValue"), convertList(SurveyAnswerExportUtils.buildBaseColumns(
                survey, false, true, columnKeys), BaseColumn::getKey));

        // 调用，并断言：匿名问卷指定了身份列也不输出
        assertEquals(Collections.singletonList("$status"), convertList(SurveyAnswerExportUtils.buildBaseColumns(
                survey, true, true, columnKeys), BaseColumn::getKey));

        // 调用，并断言：没有指定时输出全部
        assertEquals(18, SurveyAnswerExportUtils.buildBaseColumns(survey, false, true, null).size());
        assertEquals(7, SurveyAnswerExportUtils.buildBaseColumns(
                survey, true, true, Collections.emptyList()).size());
    }

    @Test
    public void testBuildBaseColumns_collectSetting() {
        // 准备参数
        SurveyDO survey = SurveyDO.builder().id(SURVEY_ID).build();
        SurveyDO enabledSurvey = SurveyDO.builder().id(SURVEY_ID).collect(new SurveyDO.Collect().setAuditEnabled(true)
                .setSwitchScreenMonitorEnabled(true).setCheckInEnabled(true)).build();
        List<String> columnKeys = Arrays.asList("$auditStatus", "$switchScreenCount", "$checkInCode", "$checkInTime");
        SurveyAnswerRespVO answer = new SurveyAnswerRespVO();
        answer.setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()).setSwitchScreenCount(2)
                .setCheckInCode("CK22222222").setCheckInTime(LocalDateTime.of(2026, 1, 10, 10, 30));

        // 调用，并断言：没有开启设置时，指定了才输出
        assertTrue(Collections.disjoint(columnKeys, convertList(
                SurveyAnswerExportUtils.buildBaseColumns(survey, false, true, null), BaseColumn::getKey)));
        List<BaseColumn> columns = SurveyAnswerExportUtils.buildBaseColumns(survey, false, true, columnKeys);
        assertEquals(Arrays.asList("审核状态", "切屏次数", "核销码", "核销时间"), convertList(columns, BaseColumn::getTitle));
        assertEquals(Arrays.asList("通过", new BigDecimal(2), "CK22222222", "2026-01-10 10:30:00"),
                convertList(columns, column -> column.getValueFunction().apply(answer)));

        // 调用，并断言：开启设置后，默认输出
        assertTrue(convertList(SurveyAnswerExportUtils.buildBaseColumns(enabledSurvey, false, true, null),
                BaseColumn::getKey).containsAll(columnKeys));

        // 调用，并断言：匿名问卷不输出核销信息
        assertEquals(Arrays.asList("$auditStatus", "$switchScreenCount"), convertList(
                SurveyAnswerExportUtils.buildBaseColumns(enabledSurvey, true, true, columnKeys), BaseColumn::getKey));
    }

    @Test
    public void testBuildBaseColumns_clientInfo() {
        // 准备参数
        SurveyAnswerRespVO answer = new SurveyAnswerRespVO();
        answer.setIpRegion("湖北省 襄阳市").setOs("Windows").setBrowser("Chrome");

        // 调用
        List<BaseColumn> columns = SurveyAnswerExportUtils.buildBaseColumns(SurveyDO.builder().id(SURVEY_ID).build(),
                false, false, Arrays.asList("$ipRegion", "$os", "$browser"));
        // 断言
        assertEquals(Arrays.asList("IP 归属地", "操作系统", "浏览器"), convertList(columns, BaseColumn::getTitle));
        assertEquals(Arrays.asList("湖北省 襄阳市", "Windows", "Chrome"),
                convertList(columns, column -> column.getValueFunction().apply(answer)));
    }

    @Test
    public void testBuildQuestionColumns_columnKeys() {
        // 调用
        List<QuestionColumn> columns = SurveyAnswerExportUtils.buildQuestionColumns(
                buildMergedQuestions(), false, Arrays.asList("q_3", "$id"));
        // 断言：题号与问卷一致，不因隐藏前面的题目而变化
        assertEquals(1, columns.size());
        assertEquals("3. 矩阵单选", columns.get(0).getHeads().get(0));
    }

    @Test
    public void testBuildQuestionColumns_scoreInput() {
        // 准备参数：q_1 当前开启追问，q_2 仅历史版本开启，q_3 只有释义
        SurveyQuestion rate = new SurveyQuestion().setKey("q_1").setType("rate").setTitle("评分")
                .setProps(map("scoreConfigs", map("1", map("explain", "差", "showInput", true))));
        SurveyQuestion nps = new SurveyQuestion().setKey("q_2").setType("nps").setTitle("推荐");
        SurveyQuestion plain = new SurveyQuestion().setKey("q_3").setType("rate").setTitle("环境")
                .setProps(map("scoreConfigs", map("1", map("explain", "差", "showInput", false))));
        List<SurveyMergedQuestionRespBO> questions = Arrays.asList(
                new SurveyMergedQuestionRespBO().setQuestion(rate).setRemoved(false),
                new SurveyMergedQuestionRespBO().setQuestion(nps).setRemoved(false).setHistoryScoreInput(true),
                new SurveyMergedQuestionRespBO().setQuestion(plain).setRemoved(false));

        // 调用
        List<QuestionColumn> columns = SurveyAnswerExportUtils.buildQuestionColumns(questions, false, null);
        // 断言：开启追问的拆成分值与补充说明两列，未开启的保持单列
        assertEquals(Arrays.asList(Arrays.asList("1. 评分", "分值"), Arrays.asList("1. 评分", "补充说明"),
                Arrays.asList("2. 推荐", "分值"), Arrays.asList("2. 推荐", "补充说明"),
                Arrays.asList("3. 环境", "3. 环境")), convertList(columns, QuestionColumn::getHeads));

        // 调用，并断言：分值始终为数值；没有补充说明或没有作答时留空
        Map<String, SurveyQuestion> questionMap = new HashMap<>();
        questions.forEach(merged -> questionMap.put(merged.getQuestion().getKey(), merged.getQuestion()));
        SurveyAnswerRespVO answer = new SurveyAnswerRespVO().setAnswers(map("q_1",
                map("value", new BigDecimal("1"), "reason", "座位偏少"), "q_2", new BigDecimal("9")));
        assertEquals(Arrays.asList(new BigDecimal("1"), "座位偏少", new BigDecimal("9"), "", ""),
                SurveyAnswerExportUtils.buildRow(answer, Collections.emptyList(), columns, questionMap, Collections.emptyMap()));
    }

    @Test
    public void testBuildRow_score() {
        // 单选：有分值时为数值；没有分值时为文案，并保留补充文本
        assertRow(false, true, map("q_1", choice("a")), new BigDecimal("2.5"), "", "", "");
        assertRow(false, true, map("q_1", map("keys", Collections.singletonList("o"), "texts", map("o", "补充"))),
                "其他：补充", "", "", "");
        // 多选合并：分值与文案混排；只选中一项时为数值
        assertRow(false, true, map("q_2", map("keys", Arrays.asList("a", "o"), "texts", map("o", "补充"))),
                "", "3，其他：补充", "", "");
        assertRow(false, true, map("q_2", choice("a")), "", new BigDecimal("3"), "", "");
        // 矩阵单选、矩阵多选：按列的分值，没有分值时为列文案
        assertRow(false, true, map("q_3", map("r1", "c1")), "", "", new BigDecimal("-1"), "");
        assertRow(false, true, map("q_3", map("r1", "c2")), "", "", "不满意", "");
        assertRow(false, true, map("q_4", map("r1", Arrays.asList("c1", "c2"))), "", "", "", "4，不满意");
        // 不按分值导出：全部为文案
        assertRow(false, false, map("q_1", choice("a"), "q_2", choice("a", "b"), "q_3", map("r1", "c1"),
                "q_4", map("r1", Arrays.asList("c1", "c2"))), "甲", "甲，乙", "满意", "满意，不满意");
    }

    @Test
    public void testBuildRow_scoreExpandMultiple() {
        // 多选拆列：选中为分值，没有分值时为 1，未选为 0；补充文本单独一列
        assertRow(true, true, map("q_2", map("keys", Arrays.asList("a", "o"), "texts", map("o", "补充"))),
                "", new BigDecimal("3"), BigDecimal.ZERO, BigDecimal.ONE, "补充", "", "");
        // 没有作答时留空
        assertRow(true, true, map(), "", "", "", "", "", "", "");
        // 不按分值导出：选中为 1
        assertRow(true, false, map("q_2", choice("a")),
                "", BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, "", "", "");
    }

    @Test
    public void testBuildRow_colorAndHotspot() {
        // 准备参数：颜色、单选热点与多选热点
        List<SurveyOption> options = Arrays.asList(new SurveyOption().setKey("a").setLabel("大厅"),
                new SurveyOption().setKey("b").setLabel("走廊"));
        List<SurveyQuestion> questions = Arrays.asList(
                new SurveyQuestion().setKey("q_1").setType("color").setTitle("颜色"),
                new SurveyQuestion().setKey("q_2").setType("image_hotspot").setTitle("单选热点").setOptions(options),
                new SurveyQuestion().setKey("q_3").setType("image_hotspot").setTitle("多选热点").setOptions(options)
                        .setProps(map("multiple", true)));
        Map<String, SurveyQuestion> questionMap = new HashMap<>();
        questions.forEach(question -> questionMap.put(question.getKey(), question));
        List<SurveyMergedQuestionRespBO> mergedQuestions = convertList(questions,
                question -> new SurveyMergedQuestionRespBO().setQuestion(question).setRemoved(false));
        SurveyAnswerRespVO answer = new SurveyAnswerRespVO().setAnswers(
                map("q_1", "#FF0000", "q_2", choice("b"), "q_3", choice("a", "b")));

        // 调用，并断言：颜色导出色值，热点导出热区名称
        assertEquals(Arrays.asList("#FF0000", "走廊", "大厅，走廊"),
                SurveyAnswerExportUtils.buildRow(answer, Collections.emptyList(), SurveyAnswerExportUtils
                        .buildQuestionColumns(mergedQuestions, false, null), questionMap, Collections.emptyMap()));

        // 调用，并断言：多选拆列时，只有多选热点按热区拆开
        assertEquals(Arrays.asList("#FF0000", "走廊", BigDecimal.ZERO, BigDecimal.ONE),
                SurveyAnswerExportUtils.buildRow(answer.setAnswers(
                        map("q_1", "#FF0000", "q_2", choice("b"), "q_3", choice("b"))), Collections.emptyList(),
                        SurveyAnswerExportUtils.buildQuestionColumns(mergedQuestions, true, null), questionMap,
                        Collections.emptyMap()));
    }

    @Test
    public void testGetOptionScoreMap_disabled() {
        // 准备参数
        SurveySchema schema = buildScoreSchema();

        // 调用，并断言：全对得分的题目没有选项分值
        assertEquals(new HashSet<>(Arrays.asList("q_1", "q_2", "q_3", "q_4")),
                SurveyAnswerExportUtils.getOptionScoreMap(schema).keySet());

        // 调用，并断言：没有开启测评时，不使用残留的分值
        schema.getEvaluation().setEnabled(false);
        assertTrue(SurveyAnswerExportUtils.getOptionScoreMap(schema).isEmpty());
        assertTrue(SurveyAnswerExportUtils.getOptionScoreMap(schema.setEvaluation(null)).isEmpty());
    }

    @Test
    public void testCollect_defaultName() {
        // 调用，并断言：没有模板时使用默认命名
        assertEquals(Arrays.asList("答卷1024/第1题_简历.pdf", "答卷1024/第1题_2_简历.pdf"),
                collect(null, false, "附件", "芋艿", "简历.pdf", "简历.pdf"));
        assertEquals(Collections.singletonList("答卷1/第1题_1.pdf"), collect(" ", true, "附件", "芋艿", "简历.pdf"));
    }

    @Test
    public void testCollect_template() {
        // 全部变量
        assertEquals(Collections.singletonList("1024/报名表_芋艿_20260110_张三.简历.pdf"),
                collect("{serialNo}/{questionTitle}_{userName}_{submitDate}_{sourceName}", false,
                        "<p>报名/表</p>", "芋艿", "张三.简历.pdf"));
        // 重名时在扩展名前追加序号
        assertEquals(Arrays.asList("芋艿.pdf", "芋艿_2.pdf", "芋艿_3.pdf"),
                collect("{userName}", false, "附件", "芋艿", "a.pdf", "b.pdf", "c.pdf"));
        // 模板已包含扩展名时不重复追加；没有原始文件名时，取附件地址的扩展名
        assertEquals(Collections.singletonList("简历.pdf"),
                collect("{sourceName}.PDF", false, "附件", "芋艿", "简历.pdf"));
        assertEquals(Collections.singletonList("1.pdf"), collect("{sourceName}", false, "附件", "芋艿", ""));
        // 题目标题为空时使用题号，提交人为空时置空；未知变量原样保留
        assertEquals(Collections.singletonList("第1题__{other}.pdf"),
                collect("{questionTitle}_{userName}_{other}", false, "", null, "a.pdf"));
        // 变量值中的占位符、特殊字符不会被再次解析
        assertEquals(Collections.singletonList("{serialNo}$1.pdf"),
                collect("{sourceName}", false, "附件", "芋艿", "{serialNo}$1.pdf"));
        // 不占用失败清单的文件名
        assertEquals(Collections.singletonList("未能导出的附件_2.txt"),
                collect("{sourceName}", false, "附件", "芋艿", "未能导出的附件.txt"));
    }

    @Test
    public void testCollect_templateAnonymous() {
        // 调用，并断言：不输出答卷编号、提交人与原始文件名，扩展名也只取附件地址的
        assertEquals(Arrays.asList("1/附件__1.pdf", "1/附件__2.pdf"),
                collect("{serialNo}/{questionTitle}_{userName}_{sourceName}", true,
                        "附件", "芋艿", "张三的简历.pdf", "简历.张三"));
    }

    @Test
    public void testCollect_templateUnsafePath() {
        // 前导斜杠、上级目录、当前目录、空目录、盘符与反斜杠
        assertEquals(Collections.singletonList("a/b/简历.pdf"),
                collect("/../a/./ .. //b/{sourceName}", false, "附件", "芋艿", "简历.pdf"));
        assertEquals(Collections.singletonList("C/Windows/简历.pdf"),
                collect("C:\\..\\Windows\\{sourceName}", false, "附件", "芋艿", "简历.pdf"));
        // 变量值不能产生新的目录
        assertEquals(Collections.singletonList("....etcpasswd/passwd.pdf"),
                collect("{userName}/{sourceName}", false, "附件", "../../etc/passwd", "../../passwd.pdf"));
        // 文件名为空或只有上级目录时，使用附件序号
        assertEquals(Collections.singletonList("1024/1.pdf"),
                collect("{serialNo}/..", false, "附件", "芋艿", "简历.pdf"));
        assertEquals(Collections.singletonList("1024/1.pdf"),
                collect("{serialNo}/", false, "附件", "芋艿", "简历.pdf"));
        // 控制字符、非法字符
        assertEquals(Collections.singletonList("ab.pdf"),
                collect("a\u0000*?\"<>|\nb", false, "附件", "芋艿", "简历.pdf"));
    }

    @Test
    public void testCollect_templateMaxLength() {
        // 准备参数：在长度上限处截断一个表情，不能留下半个字符，否则压缩包写入失败
        String title = StrUtil.repeat('长', 49) + "😀😀";

        // 调用
        String entryName = collect("{questionTitle}/{questionTitle}/{questionTitle}/{sourceName}{sourceName}", false,
                title, "芋艿", StrUtil.repeat('名', 200) + ".pdf").get(0);
        // 断言
        String folder = StrUtil.repeat('长', 49) + "/";
        assertEquals(folder + folder + StrUtil.repeat('名', 96) + ".pdf", entryName);
    }

    /**
     * 构建一行数据，并断言各题目列的值
     */
    private static void assertRow(boolean expandMultiple, boolean exportScore, Map<String, Object> answers,
                                  Object... expected) {
        SurveySchema schema = buildScoreSchema();
        Map<String, SurveyQuestion> questionMap = new HashMap<>();
        schema.getQuestions().forEach(question -> questionMap.put(question.getKey(), question));
        List<Object> row = SurveyAnswerExportUtils.buildRow(new SurveyAnswerRespVO().setAnswers(answers),
                Collections.emptyList(), SurveyAnswerExportUtils.buildQuestionColumns(
                        buildMergedQuestions(), expandMultiple, null), questionMap,
                exportScore ? SurveyAnswerExportUtils.getOptionScoreMap(schema) : Collections.emptyMap());
        assertEquals(Arrays.asList(expected), row, answers.toString());
    }

    private static List<SurveyMergedQuestionRespBO> buildMergedQuestions() {
        return convertList(buildScoreSchema().getQuestions(),
                question -> new SurveyMergedQuestionRespBO().setQuestion(question).setRemoved(false));
    }

    /**
     * 选项 a、列 c1 有分值，其余没有分值
     */
    private static SurveySchema buildScoreSchema() {
        List<SurveyOption> options = Arrays.asList(new SurveyOption().setKey("a").setLabel("甲"),
                new SurveyOption().setKey("b").setLabel("乙"), new SurveyOption().setKey("o").setLabel("其他").setOther(true));
        List<SurveyAxis> rows = Collections.singletonList(new SurveyAxis().setKey("r1").setLabel("食堂"));
        List<SurveyAxis> cols = Arrays.asList(new SurveyAxis().setKey("c1").setLabel("满意"),
                new SurveyAxis().setKey("c2").setLabel("不满意"));
        return new SurveySchema().setQuestions(Arrays.asList(
                new SurveyQuestion().setKey("q_1").setType("select_radio").setTitle("单选").setOptions(options),
                new SurveyQuestion().setKey("q_2").setType("checkbox").setTitle("多选").setOptions(options),
                new SurveyQuestion().setKey("q_3").setType("matrix_radio").setTitle("矩阵单选").setRows(rows).setCols(cols),
                new SurveyQuestion().setKey("q_4").setType("matrix_checkbox").setTitle("矩阵多选").setRows(rows).setCols(cols)))
                .setEvaluation(new SurveyEvaluationConfig().setEnabled(true).setItems(Arrays.asList(
                        buildScoreItem("q_1", SurveyScoreEngine.MODE_OPTION_SUM, "a", "2.5"),
                        buildScoreItem("q_2", SurveyScoreEngine.MODE_OPTION_SUM, "a", "3"),
                        buildScoreItem("q_3", SurveyScoreEngine.MODE_MATRIX_ROW, "c1", "-1"),
                        buildScoreItem("q_4", SurveyScoreEngine.MODE_MATRIX_ROW, "c1", "4"),
                        buildScoreItem("q_5", SurveyScoreEngine.MODE_ALL_CORRECT, "a", "5"))));
    }

    private static SurveyEvaluationItem buildScoreItem(String questionKey, String mode, String key, String score) {
        return new SurveyEvaluationItem().setQuestionKey(questionKey).setMode(mode)
                .setScores(Collections.singletonMap(key, new BigDecimal(score)));
    }

    /**
     * 收集一份答卷的附件，返回压缩包内的路径
     */
    private static List<String> collect(String nameTemplate, boolean anonymous, String title, String userName,
                                        String... filenames) {
        SurveyQuestion question = new SurveyQuestion().setKey("q_1").setType("upload").setTitle(title);
        AttachmentCollector collector = new AttachmentCollector(SURVEY_ID,
                Collections.singletonMap("q_1", "第1题"), anonymous, nameTemplate);
        collector.collect(new SurveyAnswerRespVO().setId(1024L).setUserName(userName).setEndTime(SUBMIT_TIME)
                        .setAnswers(map("q_1", convertList(Arrays.asList(filenames),
                                filename -> map("name", filename, "url", URL_PREFIX + "a.pdf")))),
                Collections.singletonMap("q_1", question));
        return convertList(collector.getAttachments(), Attachment::getEntryName);
    }

}
