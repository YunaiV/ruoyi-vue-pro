package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerImportUtils.ImportRow;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerImportUtils.ImportSheet;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.ANSWER_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.IMPORT_FILE_INVALID;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.map;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.option;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.question;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyAnswerImportUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyAnswerImportUtilsTest {

    @Test
    public void testGetHeadQuestionMap() {
        // 准备参数：附件、矩阵、签名不支持导入，但仍占用题号；图文说明不占用题号
        SurveySchema schema = new SurveySchema().setQuestions(Arrays.asList(
                question("q_1", "radio", "<p>性别</p>").setOptions(Collections.singletonList(option("m", "先生"))),
                question("q_2", "upload", "附件"),
                question("q_3", "matrix_radio", "矩阵"),
                question("q_4", "description", "图文说明"),
                question("q_5", "signature", "签名"),
                question("q_6", "input_text", "姓名")));

        // 调用
        Map<String, SurveyQuestion> questionMap = SurveyAnswerImportUtils.getHeadQuestionMap(schema);
        // 断言
        assertEquals(Arrays.asList("1. 性别", "5. 姓名"), new ArrayList<>(questionMap.keySet()));
        assertEquals("q_6", questionMap.get("5. 姓名").getKey());
    }

    @Test
    public void testBuildHintRow() {
        // 准备参数
        Map<String, SurveyQuestion> questionMap = new LinkedHashMap<>();
        questionMap.put("1. 渠道", buildChoiceQuestion("checkbox").setRequired(true));
        questionMap.put("2. 生日", question("q_date", "date", "生日"));

        // 调用
        List<Object> hints = SurveyAnswerImportUtils.buildHintRow(questionMap);
        // 断言
        assertEquals(3, hints.size());
        assertTrue(hints.get(0).toString().startsWith("【填写说明】必填；多选，用逗号分隔：红、红，黄、蓝"), hints.get(0).toString());
        assertTrue(hints.get(0).toString().endsWith("例如 其他：补充内容"), hints.get(0).toString());
        assertEquals("【填写说明】选填；日期格式 yyyy-MM-dd，例如 2026-01-31", hints.get(1));
        // 断言：最后一列为提交时间
        assertTrue(hints.get(2).toString().startsWith("【填写说明】选填；原提交时间"), hints.get(2).toString());
        assertEquals(Arrays.asList("1. 渠道", "2. 生日", "提交时间"),
                convertList(SurveyAnswerImportUtils.buildHeads(questionMap), head -> head.get(0)));
    }

    @Test
    public void testReadRows_success() throws IOException {
        // 准备参数：同时使用 .xlsx 与 .xls；第 3 行为空行，日期、数值、布尔均为原生单元格
        for (Workbook workbook : Arrays.asList(new XSSFWorkbook(), new HSSFWorkbook())) {
            Row head = workbook.createSheet("答卷").createRow(0);
            head.createCell(0).setCellValue("1. 手机");
            Row hint = workbook.getSheetAt(0).createRow(1);
            hint.createCell(0).setCellValue("【填写说明】选填；填写 11 位手机号");
            workbook.getSheetAt(0).createRow(2).createCell(0).setCellValue("  ");
            Row data = workbook.getSheetAt(0).createRow(3);
            data.createCell(0).setCellValue(13800138000D);
            CellStyle style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));
            data.createCell(1).setCellValue(LocalDateTime.of(2026, 1, 31, 0, 0));
            data.getCell(1).setCellStyle(style);
            data.createCell(2).setCellValue(true);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            workbook.close();

            // 调用
            List<ImportRow> rows = SurveyAnswerImportUtils.readRows(outputStream.toByteArray());
            // 断言：跳过填写说明与空行，行号与 Excel 一致
            assertEquals(2, rows.size());
            assertEquals(1, rows.get(0).getRowNum());
            assertEquals(4, rows.get(1).getRowNum());
            Map<Integer, Object> cells = rows.get(1).getCells();
            assertEquals("13800138000", SurveyAnswerImportUtils.parseAnswer(question("q", "input_mobile", "手机"), cells.get(0)));
            assertEquals("2026-01-31", SurveyAnswerImportUtils.parseAnswer(question("q", "date", "日期"), cells.get(1)));
            assertEquals(map("keys", Collections.singletonList("true")), SurveyAnswerImportUtils.parseAnswer(
                    question("q", "boolean", "判断").setOptions(Arrays.asList(option("true", "是"), option("false", "否"))),
                    cells.get(2)));
        }
    }

    @Test
    public void testParseSheet_maxRowCount() {
        // 准备参数
        SurveySchema schema = buildSchema(question("q_1", "input_text", "姓名"));

        // 调用，并断言：500 行可以导入
        assertEquals(500, parseSheet(schema, buildExcel(500, true)).getRows().size());
        assertEquals(500, parseSheet(schema, buildExcel(500, false)).getRows().size());

        // 调用，并断言异常：超过 500 行、没有数据、不是 Excel
        assertServiceException(() -> parseSheet(schema, buildExcel(501, true)),
                IMPORT_FILE_INVALID, "单次最多导入 500 行，请拆分后分批导入");
        assertServiceException(() -> parseSheet(schema, buildExcel(501, false)),
                IMPORT_FILE_INVALID, "单次最多导入 500 行，请拆分后分批导入");
        assertServiceException(() -> parseSheet(schema, buildExcel(0, true)),
                IMPORT_FILE_INVALID, "没有可导入的数据");
        assertServiceException(() -> SurveyAnswerImportUtils.readRows("PK\u0003\u0004已损坏".getBytes(StandardCharsets.UTF_8)),
                IMPORT_FILE_INVALID, "请使用下载的模板，并保存为 Excel 格式");
    }

    @Test
    public void testParseSheet_template() {
        // 准备参数：有两道标题相同的题目
        SurveySchema schema = buildSchema(question("q_1", "input_text", "姓名"), question("q_2", "input_text", "备注"),
                question("q_3", "input_text", "备注"), question("q_4", "upload", "附件"));

        // 调用，并断言：支持表头、题目 Key 与唯一的标题；顺序可调整，空列忽略，不支持导入的题目返回提示
        ImportSheet sheet = parseSheet(schema, buildRow("3. 备注", " ", "q_2", "姓名", "4. 附件", "提交时间"), buildRow("备注"));
        assertEquals(map("0", "q_3", "2", "q_2", "3", "q_1"), getColumnKeys(sheet));
        assertEquals(5, sheet.getEndTimeIndex());
        assertEquals(Collections.singleton("4. 附件"), sheet.getIgnoredHeads());
        assertEquals(1, sheet.getRows().size());

        // 调用，并断言异常：标题不唯一、题目不存在、重复、没有题目列
        assertHeadInvalid(schema, "表头「备注」与当前线上版本的题目不一致，请重新下载模板", "备注");
        assertHeadInvalid(schema, "表头「1. 旧题」与当前线上版本的题目不一致，请重新下载模板", "1. 旧题");
        assertHeadInvalid(schema, "表头「q_1」重复", "1. 姓名", "q_1");
        assertHeadInvalid(schema, "表头「提交时间」重复", "1. 姓名", "提交时间", "提交时间");
        assertHeadInvalid(schema, "没有可导入的题目列", "提交时间");
    }

    @Test
    public void testParseSheet_sameTitleAsBaseColumn() {
        // 准备参数：题目标题与固定列同名
        SurveySchema schema = buildSchema(question("q_1", "input_text", "提交时间"), question("q_2", "input_text", "部门"));

        // 调用，并断言：模板中的固定列不会识别为题目
        ImportSheet sheet = parseSheet(schema, buildRow("1. 提交时间", "2. 部门", "提交时间"), buildRow("上午", "研发", ""));
        assertEquals(map("0", "q_1", "1", "q_2"), getColumnKeys(sheet));
        assertEquals(2, sheet.getEndTimeIndex());

        // 调用，并断言：没有带题号的同名列时，按标题匹配题目
        sheet = parseSheet(schema, buildRow("提交时间", "部门"), buildRow("上午", "研发"));
        assertEquals(map("0", "q_1", "1", "q_2"), getColumnKeys(sheet));
        assertNull(sheet.getEndTimeIndex());
    }

    @Test
    public void testParseSheet_exported() {
        // 准备参数：标题超过模板的截断长度
        String longTitle = String.join("", Collections.nCopies(210, "长"));
        SurveySchema schema = buildSchema(question("q_1", "input_text", longTitle), question("q_2", "date_range", "周期"),
                question("q_3", "nps", "推荐"), question("q_4", "matrix_scale", "矩阵"), question("q_5", "input_text", "部门"));
        Object[] heads = {"答卷编号", "问卷版本", "状态", "渠道", "提交人", "部门", "微信 OpenID", "提交时间", "IP 归属地", "测评总分",
                "1. " + longTitle, "2. 周期", "2. 周期", "3. 推荐", "3. 推荐", "4. 矩阵", "4. 矩阵", "旧题（已删除）q_old"};
        Object[] subHeads = heads.clone();
        subHeads[11] = "开始";
        subHeads[12] = "结束";
        subHeads[13] = "分值";
        subHeads[14] = "补充说明";
        subHeads[15] = "服务";
        subHeads[16] = "环境";
        Object[] first = {"1", BigDecimal.ONE, "有效", "默认渠道", "芋艿", "研发部", "o1", "2026-01-10 10:30:15", "浙江省", "",
                "'=1+1", "2026-01-01", "2026-01-03", BigDecimal.TEN, "服务好", "5", "4", "旧答案"};
        Object[] second = {"2", BigDecimal.ONE, "有效", "默认渠道", "芋艿", "研发部", "", "2026-01-10 10:30:15", "浙江省", "",
                "'引号", "", "", BigDecimal.ONE, "", "", "", ""};

        // 调用
        ImportSheet sheet = parseSheet(schema, buildRow(heads), buildRow(subHeads), buildRow(first), buildRow(second));
        // 断言：忽略固定列，矩阵与已删除的题目返回提示
        assertEquals(map("10", "q_1", "11", "q_2", "13", "q_3"), getColumnKeys(sheet));
        assertEquals(7, sheet.getEndTimeIndex());
        assertEquals(new LinkedHashSet<>(Arrays.asList("4. 矩阵", "旧题（已删除）q_old")), sheet.getIgnoredHeads());
        // 断言：拆开的列合并，并去掉导出时添加的单引号
        assertEquals(2, sheet.getRows().size());
        assertEquals(map("q_1", "=1+1", "q_2", map("start", "2026-01-01", "end", "2026-01-03"),
                "q_3", map("value", BigDecimal.TEN, "reason", "服务好")),
                SurveyAnswerImportUtils.parseAnswers(sheet.getColumnMap(), sheet.getRows().get(0)));
        assertEquals(map("q_1", "'引号", "q_3", BigDecimal.ONE),
                SurveyAnswerImportUtils.parseAnswers(sheet.getColumnMap(), sheet.getRows().get(1)));
    }

    @Test
    public void testParseSheet_exportedResaved() {
        // 准备参数：用 Excel 重新保存后，合并单元格只有第一格有内容
        SurveySchema schema = buildSchema(question("q_1", "input_text", "姓名"), question("q_2", "date_range", "周期"));

        // 调用
        ImportSheet sheet = parseSheet(schema, buildRow("状态", "1. 姓名", "2. 周期", null),
                buildRow(null, null, "开始", "结束"), buildRow("有效", "芋艿", "2026-01-01", "2026-01-03"));
        // 断言
        assertEquals(1, sheet.getRows().size());
        assertEquals(map("q_1", "芋艿", "q_2", map("start", "2026-01-01", "end", "2026-01-03")),
                SurveyAnswerImportUtils.parseAnswers(sheet.getColumnMap(), sheet.getRows().get(0)));

        // 调用，并断言：空表头下有内容的普通数据行，不会当作第二级表头
        sheet = parseSheet(schema, buildRow("1. 姓名", null), buildRow("芋艿", "备忘"));
        assertEquals(1, sheet.getRows().size());
    }

    @Test
    public void testParseSheet_exportedExpandMultiple() {
        // 准备参数
        SurveySchema schema = buildSchema(buildChoiceQuestion("checkbox"));

        // 调用，并断言异常
        assertServiceException(() -> parseSheet(schema, buildRow("状态", "1. 颜色", "1. 颜色"),
                buildRow("状态", "红", "蓝"), buildRow("有效", BigDecimal.ONE, BigDecimal.ZERO)),
                IMPORT_FILE_INVALID, "表头「1. 颜色」已按选项展开，无法导入；请在导出时关闭「多选题展开」后重新导出");
    }

    @Test
    public void testParseEndTime() {
        // 调用，并断言：支持三种文本格式与日期单元格
        LocalDateTime time = LocalDateTime.of(2026, 1, 5, 9, 30);
        assertEquals(time.plusSeconds(15), parseEndTime("2026-01-05 09:30:15"));
        assertEquals(time, parseEndTime("2026-01-05 09:30"));
        assertEquals(LocalDateTime.of(2026, 1, 5, 0, 0), parseEndTime("2026-01-05"));
        assertEquals(time, parseEndTime(time));

        // 调用，并断言：没有该列、没有填写
        assertNull(SurveyAnswerImportUtils.parseEndTime(null, buildRow("2026-01-05")));
        assertNull(parseEndTime(" "));

        // 调用，并断言异常：格式不正确、日期不存在、晚于当前时间
        for (String text : Arrays.asList("昨天", "2026-02-30", "2026-01-05 25:00")) {
            assertServiceException(() -> parseEndTime(text), ANSWER_INVALID, "「提交时间」格式不正确，请按 2026-01-31 09:30:00 填写");
        }
        assertServiceException(() -> parseEndTime(LocalDateTime.now().plusMinutes(5)),
                ANSWER_INVALID, "「提交时间」不能晚于当前时间");
    }

    @Test
    public void testBuildClientAnswerId() {
        // 准备参数
        byte[] content = "a".getBytes(StandardCharsets.UTF_8);

        // 调用，并断言：内容与行号相同时固定不变，最大行号不超出字段长度
        assertEquals("imp:ca978112ca1bbdcafac231b3:3", SurveyAnswerImportUtils.buildClientAnswerId(content, 3));
        assertNotEquals(SurveyAnswerImportUtils.buildClientAnswerId(content, 3),
                SurveyAnswerImportUtils.buildClientAnswerId("b".getBytes(StandardCharsets.UTF_8), 3));
        assertEquals(36, SurveyAnswerImportUtils.buildClientAnswerId(content, 1048576).length());
    }

    @Test
    public void testParseAnswers() {
        // 准备参数
        Map<Integer, SurveyQuestion> columnMap = new LinkedHashMap<>();
        columnMap.put(0, question("q_1", "input_text", "姓名"));
        columnMap.put(1, question("q_2", "input_text", "备注"));
        columnMap.put(2, question("q_3", "nps", "推荐"));

        // 调用，并断言：空单元格视为未作答
        assertEquals(map("q_1", "芋艿", "q_3", BigDecimal.TEN),
                SurveyAnswerImportUtils.parseAnswers(columnMap, buildRow(" 芋艿 ", "  ", BigDecimal.TEN)));
    }

    @Test
    public void testParseAnswer_choice() {
        // 准备参数
        SurveyQuestion radio = buildChoiceQuestion("radio");
        SurveyQuestion checkbox = buildChoiceQuestion("checkbox");

        // 调用，并断言：单选支持文案、选项 Key 与补充内容
        assertEquals(map("keys", Collections.singletonList("b")), SurveyAnswerImportUtils.parseAnswer(radio, "蓝"));
        assertEquals(map("keys", Collections.singletonList("b")), SurveyAnswerImportUtils.parseAnswer(radio, "b"));
        assertEquals(map("keys", Collections.singletonList("o"), "texts", map("o", "绿，紫")),
                SurveyAnswerImportUtils.parseAnswer(radio, "其他：绿，紫"));

        // 调用，并断言：多选支持多种分隔符，文案自身可以包含分隔符
        assertEquals(map("keys", Arrays.asList("r", "b")), SurveyAnswerImportUtils.parseAnswer(checkbox, "红, 蓝"));
        assertEquals(map("keys", Arrays.asList("ry", "b")), SurveyAnswerImportUtils.parseAnswer(checkbox, "红，黄；蓝"));
        assertEquals(map("keys", Arrays.asList("b", "o", "r"), "texts", map("o", "绿")),
                SurveyAnswerImportUtils.parseAnswer(checkbox, "蓝\n其他：绿\n红"));

        // 调用，并断言：重复的选项只保留一个
        assertEquals(map("keys", Collections.singletonList("r")), SurveyAnswerImportUtils.parseAnswer(checkbox, "红、红"));

        // 调用，并断言异常
        assertServiceException(() -> SurveyAnswerImportUtils.parseAnswer(checkbox, "蓝，红色"),
                ANSWER_INVALID, "「颜色」的选项「红色」不存在");
        assertServiceException(() -> SurveyAnswerImportUtils.parseAnswer(radio, "蓝：补充"),
                ANSWER_INVALID, "「颜色」的选项「蓝：补充」不存在");
    }

    @Test
    public void testParseAnswer_sort() {
        // 调用，并断言
        assertEquals(Arrays.asList("b", "r"), SurveyAnswerImportUtils.parseAnswer(buildChoiceQuestion("sort"), "蓝 > 红"));
    }

    @Test
    public void testParseAnswer_number() {
        // 调用，并断言：无法识别的内容原样返回
        assertEquals(new BigDecimal("3.5"), SurveyAnswerImportUtils.parseAnswer(question("q", "input_number", "数量"), "3.5"));
        assertEquals(new BigDecimal("8"), SurveyAnswerImportUtils.parseAnswer(question("q", "slider", "滑块"), new BigDecimal("8")));
        assertEquals("很多", SurveyAnswerImportUtils.parseAnswer(question("q", "scale", "量表"), "很多"));

        // 调用，并断言：评分、NPS 可带补充说明
        assertEquals(new BigDecimal("5"), SurveyAnswerImportUtils.parseAnswer(question("q", "rate", "评分"), "5 分"));
        assertEquals(map("value", new BigDecimal("9"), "reason", "服务好"),
                SurveyAnswerImportUtils.parseAnswer(question("q", "nps", "推荐"), "9（服务好）"));

        // 调用，并断言：文本题的长数字不使用科学计数法
        assertEquals("13800138000", SurveyAnswerImportUtils.parseAnswer(
                question("q", "input_mobile", "手机"), new BigDecimal("1.3800138E+10")));
    }

    @Test
    public void testParseAnswer_date() {
        // 准备参数
        SurveyQuestion date = question("q", "date", "日期");
        SurveyQuestion time = question("q", "time", "时间");
        SurveyQuestion dateRange = question("q", "date_range", "周期");

        // 调用，并断言：日期
        for (String text : Arrays.asList("2026-01-05", "2026/1/5", "2026.1.5", "2026年1月5日")) {
            assertEquals("2026-01-05", SurveyAnswerImportUtils.parseAnswer(date, text));
        }
        assertEquals("昨天", SurveyAnswerImportUtils.parseAnswer(date, "昨天"));

        // 调用，并断言：时间
        assertEquals("09:30", SurveyAnswerImportUtils.parseAnswer(time, "9:30"));
        assertEquals("09:30", SurveyAnswerImportUtils.parseAnswer(time, LocalDateTime.of(2026, 1, 1, 9, 30)));

        // 调用，并断言：日期区间
        assertEquals(map("start", "2026-01-01", "end", "2026-01-31"),
                SurveyAnswerImportUtils.parseAnswer(dateRange, "2026-01-01 ~ 2026/1/31"));

        // 调用，并断言异常：缺少结束日期
        assertServiceException(() -> SurveyAnswerImportUtils.parseAnswer(dateRange, "2026-01-01"),
                ANSWER_INVALID, "「周期」格式不正确，请按 2026-01-01 ~ 2026-01-31 填写");
    }

    @Test
    public void testParseAnswer_dateGranularity() {
        // 准备参数
        SurveyQuestion year = question("q", "date", "年份").setProps(map("granularity", "year"));
        SurveyQuestion month = question("q", "date", "月份").setProps(map("granularity", "month"));
        SurveyQuestion datetime = question("q", "date", "时间").setProps(map("granularity", "datetime"));
        LocalDateTime time = LocalDateTime.of(2026, 1, 5, 9, 30);

        // 调用，并断言：年、年月
        assertEquals("2026", SurveyAnswerImportUtils.parseAnswer(year, new BigDecimal("2026")));
        assertEquals("2026", SurveyAnswerImportUtils.parseAnswer(year, "2026年"));
        assertEquals("2026", SurveyAnswerImportUtils.parseAnswer(year, time));
        for (String text : Arrays.asList("2026-1", "2026/01", "2026年1月", "2026-01-05")) {
            assertEquals("2026-01", SurveyAnswerImportUtils.parseAnswer(month, text));
        }
        assertEquals("2026-01", SurveyAnswerImportUtils.parseAnswer(month, time));

        // 调用，并断言：日期时间，补齐缺少的时间与秒
        assertEquals("2026-01-05 09:30:00", SurveyAnswerImportUtils.parseAnswer(datetime, time));
        assertEquals("2026-01-05 09:30:00", SurveyAnswerImportUtils.parseAnswer(datetime, "2026/1/5 9:30"));
        assertEquals("2026-01-05 09:30:15", SurveyAnswerImportUtils.parseAnswer(datetime, "2026年1月5日 09:30:15"));
        assertEquals("2026-01-05 00:00:00", SurveyAnswerImportUtils.parseAnswer(datetime, "2026-01-05"));

        // 调用，并断言：无法识别时原样返回
        assertEquals("2026-01-05 上午", SurveyAnswerImportUtils.parseAnswer(datetime, "2026-01-05 上午"));
        assertEquals("去年", SurveyAnswerImportUtils.parseAnswer(year, "去年"));

        // 调用，并断言：填写说明
        assertEquals("【填写说明】选填；日期格式 yyyy-MM，例如 2026-01",
                SurveyAnswerImportUtils.buildHintRow(Collections.singletonMap("1. 月份", month)).get(0));
    }

    @Test
    public void testParseAnswer_color() {
        // 准备参数
        SurveyQuestion color = question("q", "color", "颜色");

        // 调用，并断言：内容由归一化统一写法
        assertEquals("#FF0000", SurveyAnswerImportUtils.parseAnswer(color, "#FF0000"));

        // 调用，并断言：填写说明
        assertEquals("【填写说明】选填；填写 # 开头的 6 位十六进制色值，例如 #FF0000",
                SurveyAnswerImportUtils.buildHintRow(Collections.singletonMap("1. 颜色", color)).get(0));
    }

    @Test
    public void testParseAnswer_imageHotspot() {
        // 准备参数
        SurveyQuestion radio = question("q", "image_hotspot", "区域")
                .setOptions(Arrays.asList(option("a", "大厅"), option("b", "走廊")));
        SurveyQuestion checkbox = question("q", "image_hotspot", "区域").setProps(map("multiple", true))
                .setOptions(Arrays.asList(option("a", "大厅"), option("b", "走廊")));

        // 调用，并断言：按热区名称识别
        assertEquals(map("keys", Collections.singletonList("b")), SurveyAnswerImportUtils.parseAnswer(radio, "走廊"));
        assertEquals(map("keys", Arrays.asList("a", "b")), SurveyAnswerImportUtils.parseAnswer(checkbox, "大厅，走廊"));

        // 调用，并断言异常：热区不存在
        assertServiceException(() -> SurveyAnswerImportUtils.parseAnswer(radio, "餐厅"),
                ANSWER_INVALID, "「区域」的选项「餐厅」不存在");

        // 调用，并断言：填写说明由题目的多选开关决定
        assertEquals("【填写说明】选填；单选，填写选项文案：大厅、走廊",
                SurveyAnswerImportUtils.buildHintRow(Collections.singletonMap("1. 区域", radio)).get(0));
        assertEquals("【填写说明】选填；多选，用逗号分隔：大厅、走廊",
                SurveyAnswerImportUtils.buildHintRow(Collections.singletonMap("1. 区域", checkbox)).get(0));
    }

    private static SurveyQuestion buildChoiceQuestion(String type) {
        SurveyOption other = option("o", "其他").setOther(true);
        return question("q", type, "颜色").setOptions(Arrays.asList(
                option("r", "红"), option("ry", "红，黄"), option("b", "蓝"), other));
    }

    private static SurveySchema buildSchema(SurveyQuestion... questions) {
        return new SurveySchema().setQuestions(Arrays.asList(questions));
    }

    private static ImportSheet parseSheet(SurveySchema schema, byte[] content) {
        return SurveyAnswerImportUtils.parseSheet(schema, SurveyAnswerImportUtils.readRows(content));
    }

    private static ImportSheet parseSheet(SurveySchema schema, ImportRow... rows) {
        return SurveyAnswerImportUtils.parseSheet(schema, Arrays.asList(rows));
    }

    private static LocalDateTime parseEndTime(Object cell) {
        return SurveyAnswerImportUtils.parseEndTime(0, buildRow(cell));
    }

    private static void assertHeadInvalid(SurveySchema schema, String message, Object... heads) {
        assertServiceException(() -> parseSheet(schema, buildRow(heads), buildRow("内容")), IMPORT_FILE_INVALID, message);
    }

    /**
     * 获得每一列对应的题目 Key，Key 为列下标
     */
    private static Map<String, Object> getColumnKeys(ImportSheet sheet) {
        Map<String, Object> keys = new LinkedHashMap<>();
        sheet.getColumnMap().forEach((index, question) -> keys.put(String.valueOf(index), question.getKey()));
        return keys;
    }

    private static ImportRow buildRow(Object... cells) {
        Map<Integer, Object> cellMap = new LinkedHashMap<>();
        for (int i = 0; i < cells.length; i++) {
            cellMap.put(i, cells[i]);
        }
        return new ImportRow(1, cellMap);
    }

    private static byte[] buildExcel(int count, boolean hint) {
        List<List<Object>> rows = new ArrayList<>();
        if (hint) {
            rows.add(Collections.singletonList("【填写说明】选填；填写文本"));
        }
        rows.addAll(Collections.nCopies(count, Collections.singletonList("芋艿")));
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ExcelUtils.write(outputStream, "答卷", Collections.singletonList(Collections.singletonList("1. 姓名")), rows);
        return outputStream.toByteArray();
    }

}
