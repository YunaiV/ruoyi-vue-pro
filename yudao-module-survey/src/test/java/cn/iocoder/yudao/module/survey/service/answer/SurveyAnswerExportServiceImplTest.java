package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ZipUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyAnswerExportServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyAnswerExportServiceImplTest extends BaseMockitoUnitTest {

    private static final Long USER_ID = 1L;
    private static final String URL_PREFIX = "http://127.0.0.1:48080/admin-api/infra/file/4/get/20260110/";

    @InjectMocks
    private SurveyAnswerExportServiceImpl exportService;

    @Mock
    private SurveyAnswerMapper answerMapper;
    @Mock
    private SurveyPermissionService permissionService;
    @Mock
    private SurveyVersionService versionService;
    @Mock
    private SurveyMergedQuestionService mergedQuestionService;
    @Mock
    private SurveyAnswerService answerService;
    @Mock
    private FileApi fileApi;

    /**
     * 导出的文件，用例结束后删除
     */
    private File exportFile;

    @BeforeEach
    public void setUp() {
        lenient().when(permissionService.validatePermission(eq(SURVEY_ID), eq(USER_ID), eq(SurveyPermissionLevelEnum.READ)))
                .thenReturn(SurveyDO.builder().id(SURVEY_ID).title("员工/调研").build());
        lenient().when(versionService.getSchema(any(), any())).thenAnswer(
                invocation -> buildSchema(invocation.getArgument(1)));
        lenient().when(mergedQuestionService.getMergedQuestionMap(eq(SURVEY_ID))).thenReturn(
                SurveyMergedQuestionServiceImpl.mergeQuestionMap(buildVersions(false), SurveyAnswerTestData::buildSchema));
        lenient().when(mergedQuestionService.getSchemaList(eq(SURVEY_ID))).thenReturn(
                Arrays.<SurveySchema>asList(buildSchema(VERSION), buildSchema(OLD_VERSION)));
    }

    @AfterEach
    public void tearDown() {
        FileUtil.del(exportFile);
    }

    @Test
    public void testExportAnswerExcel_success() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m"), "q_2", map("keys", Arrays.asList("p", "o"),
                        "texts", map("o", "服务")), "q_3", 9, "q_4", "=cmd|' /C calc'!A0",
                "q_5", map("r1", 5), "q_7", map("a", 60, "b", 40), "q_9", map("start", "2026-01-01", "end", "2026-01-03"),
                "q_11", map("r1", "c1"), "q_12", new BigDecimal("-31.5")),
                buildRespVO(2L, OLD_VERSION, "q_1", choice("m"), "q_old", choice("o1")));

        // 调用
        SurveyExportFileRespBO exportFileBO = exportService.exportAnswerExcel(buildReqVO(false), USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertTrue(exportFileBO.getFilename().startsWith("员工调研_答卷_"));
        assertTrue(exportFileBO.getFilename().endsWith(".xlsx"));
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals(3, sheet.getLastRowNum()); // 两级表头 + 2 份答卷
            Map<String, Integer> columns = getColumns(sheet);
            Row row = sheet.getRow(2);
            // 断言：选项文案按答卷所属版本翻译
            assertEquals("男", getText(row, columns, "1. 性别", "1. 性别"));
            assertEquals("先生", getText(sheet.getRow(3), columns, "1. 性别", "1. 性别"));
            assertEquals("价格，其他：服务", getText(row, columns, "2. 关注点", "2. 关注点"));
            // 断言：公式注入防护，且不是公式单元格
            assertEquals("'=cmd|' /C calc'!A0", getText(row, columns, "4. 建议", "4. 建议"));
            // 断言：数字列写数值，负数不加引号
            Cell age = row.getCell(columns.get("12. 年龄|12. 年龄"));
            assertEquals(CellType.NUMERIC, age.getCellType());
            assertEquals(-31.5, age.getNumericCellValue());
            assertEquals(9, row.getCell(columns.get("3. 推荐意愿|3. 推荐意愿")).getNumericCellValue());
            // 断言：矩阵、比重、日期区间拆成多列
            assertEquals(5, row.getCell(columns.get("5. 评价|服务")).getNumericCellValue());
            assertEquals("", getText(row, columns, "5. 评价", "环境"));
            assertEquals(40, row.getCell(columns.get("7. 比重|乙")).getNumericCellValue());
            assertEquals("2026-01-03", getText(row, columns, "9. 日期", "结束"));
            assertEquals("满意", getText(row, columns, "11. 满意度", "食堂"));
            // 断言：已删除的题目完整出列
            assertEquals("旧选项", getText(sheet.getRow(3), columns, "旧题（已删除）q_old", "旧题（已删除）q_old"));
            // 断言：固定列
            assertEquals("1", getText(row, columns, "答卷编号", "答卷编号"));
            assertEquals("芋艿", getText(row, columns, "提交人", "提交人"));
            assertEquals("2026-01-10 10:30:15", getText(row, columns, "提交时间", "提交时间"));
            assertEquals("默认渠道", getText(row, columns, "渠道", "渠道"));
        }
    }

    @Test
    public void testExportAnswerExcel_expandMultiple() throws IOException {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_2", map("keys", Arrays.asList("p", "o"),
                "texts", map("o", "+服务"))), buildRespVO(2L, VERSION));

        // 调用
        exportFile = exportService.exportAnswerExcel(buildReqVO(true), USER_ID).getFile();
        // 断言：选中为 1，未选为 0，未作答留空
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            assertFalse(columns.containsKey("2. 关注点|2. 关注点"));
            assertEquals(1, sheet.getRow(2).getCell(columns.get("2. 关注点|价格")).getNumericCellValue());
            assertEquals(0, sheet.getRow(2).getCell(columns.get("2. 关注点|质量")).getNumericCellValue());
            assertEquals("'+服务", getText(sheet.getRow(2), columns, "2. 关注点", "补充文本"));
            assertEquals("", getText(sheet.getRow(3), columns, "2. 关注点", "价格"));
        }
    }

    @Test
    public void testExportAnswerExcel_expandMultipleHistory() throws IOException {
        // mock 数据：q_2 在旧版本是单选；最新版本改为多选，删除选项 p，并取消选项 o 的补充文本
        SurveySchema oldSchema = buildSchema(VERSION);
        getQuestion(oldSchema, "q_2").setType("radio");
        SurveySchema latestSchema = buildSchema(VERSION);
        SurveyQuestion latestQuestion = getQuestion(latestSchema, "q_2");
        List<SurveyOption> options = new ArrayList<>(latestQuestion.getOptions());
        options.removeIf(option -> "p".equals(option.getKey()));
        latestQuestion.setOptions(options);
        getOption(latestQuestion, "o").setOther(false);
        Map<String, SurveyMergedQuestionBO> questionMap = SurveyMergedQuestionServiceImpl.mergeQuestionMap(buildVersions(false),
                version -> VERSION.equals(version) ? latestSchema : oldSchema);
        mockAnswerList(buildRespVO(1L, OLD_VERSION, "q_2", choice("p")),
                buildRespVO(2L, OLD_VERSION, "q_2", map("keys", Collections.singletonList("o"),
                        "texts", map("o", "服务"))));
        // mock 方法
        lenient().when(mergedQuestionService.getMergedQuestionMap(eq(SURVEY_ID))).thenReturn(questionMap);
        lenient().when(mergedQuestionService.getSchemaList(eq(SURVEY_ID)))
                .thenReturn(Arrays.<SurveySchema>asList(latestSchema, oldSchema));
        lenient().when(versionService.getSchema(any(), eq(VERSION))).thenReturn(latestSchema);
        lenient().when(versionService.getSchema(any(), eq(OLD_VERSION))).thenReturn(oldSchema);

        // 调用
        exportFile = exportService.exportAnswerExcel(buildReqVO(true), USER_ID).getFile();
        // 断言：已删除的选项与已取消的补充文本都保留
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            assertTrue(columns.containsKey("2. 关注点|价格（已删除）"));
            int removedColumn = columns.get("2. 关注点|价格（已删除）");
            assertEquals(1, sheet.getRow(2).getCell(removedColumn).getNumericCellValue());
            assertEquals(0, sheet.getRow(3).getCell(removedColumn).getNumericCellValue());
            assertEquals(1, sheet.getRow(3).getCell(columns.get("2. 关注点|其他")).getNumericCellValue());
            assertEquals("", getText(sheet.getRow(2), columns, "2. 关注点", "补充文本"));
            assertEquals("服务", getText(sheet.getRow(3), columns, "2. 关注点", "补充文本"));
        }
        // 断言：最新版本的选项属性没有被历史版本改写
        SurveyMergedQuestionBO merged = questionMap.get("q_2");
        assertTrue(merged.getHistoryOther());
        assertFalse(getOption(merged.getQuestion(), "o").getOther());
    }

    @Test
    public void testExportAnswerExcel_anonymous() throws IOException {
        // mock 数据
        when(mergedQuestionService.isAnonymousSurvey(eq(SURVEY_ID))).thenReturn(true);
        mockAnswerList(buildRespVO(1L, VERSION, "q_1", choice("m")));

        // 调用
        exportFile = exportService.exportAnswerExcel(buildReqVO(false), USER_ID).getFile();
        // 断言：不含能定位到人的列，时间只到天
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<String, Integer> columns = getColumns(sheet);
            for (String title : Arrays.asList("答卷编号", "渠道", "提交人", "部门", "开始时间", "IP", "浏览器标识",
                    "外部参数")) {
                assertFalse(columns.containsKey(title + "|" + title), title);
            }
            assertEquals("2026-01-10", getText(sheet.getRow(2), columns, "提交时间", "提交时间"));
        }
    }

    @Test
    public void testExportAnswerExcel_batch() throws IOException {
        // mock 数据：跨 3 个批次
        List<SurveyAnswerRespVO> answerList = new ArrayList<>();
        for (long i = 1; i <= 1001; i++) {
            answerList.add(buildRespVO(i, VERSION, "q_12", (int) i));
        }
        mockAnswerList(answerList.toArray(new SurveyAnswerRespVO[0]));

        // 调用
        exportFile = exportService.exportAnswerExcel(buildReqVO(false), USER_ID).getFile();
        // 断言：不重不漏，顺序不变
        verify(answerService, times(3)).getAnswerList(any());
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            Sheet sheet = workbook.getSheetAt(0);
            int column = getColumns(sheet).get("12. 年龄|12. 年龄");
            assertEquals(1002, sheet.getLastRowNum());
            for (int i = 1; i <= 1001; i++) {
                assertEquals(i, sheet.getRow(i + 1).getCell(column).getNumericCellValue());
            }
        }
    }

    @Test
    public void testExportAnswerExcel_empty() throws IOException {
        // mock 数据
        mockAnswerList();

        // 调用
        exportFile = exportService.exportAnswerExcel(buildReqVO(false), USER_ID).getFile();
        // 断言：只有表头
        try (Workbook workbook = WorkbookFactory.create(exportFile, null, true)) {
            assertEquals(1, workbook.getSheetAt(0).getLastRowNum());
        }
    }

    @Test
    public void testExportAnswerExcel_tooLarge() {
        // mock 方法
        when(answerService.getAnswerIdList(any(), anyInt())).thenReturn(Collections.nCopies(100001, 1L));

        // 调用，并断言异常
        assertServiceException(() -> exportService.exportAnswerExcel(buildReqVO(false), USER_ID), EXPORT_TOO_LARGE);
        verify(answerService, never()).getAnswerList(any());
    }

    @Test
    public void testExportAnswerExcel_noPermission() {
        // mock 方法
        when(permissionService.validatePermission(eq(SURVEY_ID), eq(USER_ID), eq(SurveyPermissionLevelEnum.READ)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> exportService.exportAnswerExcel(buildReqVO(false), USER_ID),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> exportService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                SURVEY_NO_PERMISSION);
        verifyNoInteractions(answerService, fileApi);
    }

    @Test
    public void testExportAnswerAttachment_success() throws IOException {
        // mock 数据：重名、文件名含上级目录、文件名过长、地址不是 http(s)、读取失败的文件
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Arrays.asList(
                file("简历.pdf", URL_PREFIX + "a.pdf?token=1"), file("简历.pdf", URL_PREFIX + "b.pdf"),
                file("../../etc/passwd", URL_PREFIX + "c.txt"),
                file(StrUtil.repeat('长', 70000) + ".txt", URL_PREFIX + "g.txt"),
                file("协议.pdf", "file:///etc/d.pdf"), file("相对.pdf", "/admin-api/infra/file/4/get/e.pdf"),
                file("空.pdf", null), file("丢失.pdf", URL_PREFIX + "f.pdf"))));
        // mock 方法
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return url.endsWith("f.pdf") ? null : FileUtil.getName(url).getBytes(StandardCharsets.UTF_8);
        });

        // 调用
        SurveyExportFileRespBO exportFileBO = exportService.exportAnswerAttachment(SURVEY_ID, null, USER_ID);
        exportFile = exportFileBO.getFile();
        // 断言
        assertTrue(exportFileBO.getFilename().endsWith(".zip"));
        assertEquals(Arrays.asList("答卷1/第13题_简历.pdf", "答卷1/第13题_2_简历.pdf", "答卷1/第13题_passwd",
                "答卷1/第13题_" + StrUtil.repeat('长', 96) + ".txt", "未能导出的附件.txt"), getEntryNames());
        assertEquals("a.pdf", readEntry("答卷1/第13题_简历.pdf"));
        assertEquals("b.pdf", readEntry("答卷1/第13题_2_简历.pdf"));
        assertEquals("答卷1/第13题_丢失.pdf", readEntry("未能导出的附件.txt"));
        verify(fileApi, times(5)).getFileContentByUrl(any(), anyLong());
        verify(fileApi, times(5)).getFileContentByUrl(startsWith(URL_PREFIX), anyLong());
    }

    @Test
    public void testExportAnswerAttachment_anonymous() throws IOException {
        // mock 数据
        when(mergedQuestionService.isAnonymousSurvey(eq(SURVEY_ID))).thenReturn(true);
        when(answerMapper.selectSimpleListByIds(any())).thenReturn(Arrays.asList(
                new SurveyAnswerDO().setId(77L).setSurveyId(SURVEY_ID),
                new SurveyAnswerDO().setId(88L).setSurveyId(2048L)));
        mockAnswerList(buildRespVO(77L, VERSION, "q_13", Collections.singletonList(
                file("张三的简历.pdf", URL_PREFIX + "a.pdf"))));
        // mock 方法
        when(fileApi.getFileContentByUrl(any(), anyLong())).thenReturn(new byte[]{1});

        // 调用
        exportFile = exportService.exportAnswerAttachment(SURVEY_ID, Arrays.asList(77L, 88L), USER_ID).getFile();
        // 断言：不含答卷编号与原始文件名，其它问卷的答卷被忽略
        assertEquals(Collections.singletonList("答卷1/第13题_1.pdf"), getEntryNames());
        verify(answerService).getAnswerList(eq(Collections.singletonList(77L)));
    }

    @Test
    public void testExportAnswerAttachment_empty() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_13", Collections.singletonList(
                file("丢失.pdf", URL_PREFIX + "f.pdf"))));

        // 调用，并断言异常：文件全部读取失败
        assertServiceException(() -> exportService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_ATTACHMENT_EMPTY);
    }

    @Test
    public void testExportAnswerAttachment_tooMany() {
        // mock 数据
        mockAnswerList(buildRespVO(1L, VERSION, "q_13",
                Collections.nCopies(501, file("a.pdf", URL_PREFIX + "a.pdf"))));

        // 调用，并断言异常
        assertServiceException(() -> exportService.exportAnswerAttachment(SURVEY_ID, null, USER_ID),
                EXPORT_TOO_LARGE);
        verifyNoInteractions(fileApi);
    }

    private void mockAnswerList(SurveyAnswerRespVO... answerList) {
        Map<Long, SurveyAnswerRespVO> answerMap = new LinkedHashMap<>();
        Arrays.asList(answerList).forEach(answer -> answerMap.put(answer.getId(), answer));
        lenient().when(answerService.getAnswerIdList(any(), anyInt()))
                .thenReturn(new ArrayList<>(answerMap.keySet()));
        lenient().when(answerService.getAnswerList(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return convertList(ids, answerMap::get);
        });
    }

    private static SurveyQuestion getQuestion(SurveySchema schema, String key) {
        return CollUtil.findOne(schema.getQuestions(), question -> key.equals(question.getKey()));
    }

    private static SurveyOption getOption(SurveyQuestion question, String key) {
        return CollUtil.findOne(question.getOptions(), option -> key.equals(option.getKey()));
    }

    private static SurveyAnswerRespVO buildRespVO(Long id, Integer version, Object... answers) {
        return new SurveyAnswerRespVO().setId(id).setVersion(version).setChannelCode("default")
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus())
                .setAnswers(map(answers)).setUserName("芋艿").setDeptName("研发部")
                .setStartTime(SUBMIT_TIME).setEndTime(SUBMIT_TIME).setDuration(120);
    }

    private static SurveyAnswerExportReqVO buildReqVO(boolean expandMultiple) {
        SurveyAnswerExportReqVO reqVO = new SurveyAnswerExportReqVO().setExpandMultiple(expandMultiple);
        reqVO.setSurveyId(SURVEY_ID);
        return reqVO;
    }

    private static Map<String, Object> file(String name, String url) {
        return map("name", name, "url", url, "size", 1);
    }

    /**
     * 读取两级表头，Key 为「一级|二级」；合并单元格的空白由左侧补齐
     */
    private static Map<String, Integer> getColumns(Sheet sheet) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        String title = "";
        for (int i = 0; i < sheet.getRow(0).getLastCellNum(); i++) {
            String current = getText(sheet.getRow(0), i);
            title = current.isEmpty() ? title : current;
            String subTitle = getText(sheet.getRow(1), i);
            columns.put(title + "|" + (subTitle.isEmpty() ? title : subTitle), i);
        }
        return columns;
    }

    private static String getText(Row row, Map<String, Integer> columns, String title, String subTitle) {
        Integer index = columns.get(title + "|" + subTitle);
        assertNotNull(index, () -> title + "|" + subTitle + " 不在表头 " + columns.keySet());
        return getText(row, index);
    }

    private static String getText(Row row, int index) {
        Cell cell = row.getCell(index);
        return cell != null ? cell.getStringCellValue() : "";
    }

    private List<String> getEntryNames() throws IOException {
        try (ZipFile zipFile = new ZipFile(exportFile)) {
            return convertList(Collections.list(zipFile.entries()), ZipEntry::getName);
        }
    }

    private String readEntry(String name) {
        return new String(ZipUtil.unzipFileBytes(exportFile, StandardCharsets.UTF_8, name), StandardCharsets.UTF_8);
    }

}
