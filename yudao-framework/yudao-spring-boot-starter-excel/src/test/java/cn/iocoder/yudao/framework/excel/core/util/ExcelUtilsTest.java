package cn.iocoder.yudao.framework.excel.core.util;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.annotations.ExcelColumnSelect;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.framework.excel.core.function.ExcelColumnSelectFunction;
import cn.iocoder.yudao.framework.excel.core.handler.SelectSheetWriteHandler;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import lombok.Data;
import lombok.experimental.Accessors;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * {@link ExcelUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExcelUtilsTest extends BaseMockitoUnitTest {

    private static final String DICT_TYPE = "test_status";

    @Mock
    private DictDataCommonApi dictDataApi;

    @BeforeEach
    public void setUp() {
        DictFrameworkUtils.init(dictDataApi);
        DictFrameworkUtils.clearCache();
    }

    /**
     * 字段未配置 converter 的 Long 编号，需要导出为文本，避免丢失精度
     */
    @Test
    public void testWrite_class() throws Exception {
        // mock 数据
        mockDictDatas();
        // 准备参数
        MockHttpServletResponse response = new MockHttpServletResponse();
        List<TestUser> list = Arrays.asList(
                new TestUser().setId(1981234567890123456L).setAge(18).setStatus(0),
                new TestUser().setId(Long.MAX_VALUE).setAge(20).setStatus(1));

        // 调用
        ExcelUtils.write(response, "用户.xls", "数据", TestUser.class, list);
        // 断言
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            Sheet sheet = workbook.getSheet("数据");
            // 断言 Long 编号
            assertStringCell("1981234567890123456", sheet.getRow(1).getCell(0));
            assertStringCell("9223372036854775807", sheet.getRow(2).getCell(0));
            // 断言普通数值
            assertNumericCell(18, sheet.getRow(1).getCell(1));
            assertNumericCell(20, sheet.getRow(2).getCell(1));
            // 断言字典转换
            assertStringCell("开启", sheet.getRow(1).getCell(2));
            assertStringCell("关闭", sheet.getRow(2).getCell(2));
            // 断言下拉框
            assertNotNull(workbook.getSheet("字典sheet"));
            assertEquals(1, sheet.getDataValidations().size());
            // 断言列宽：19 位 Long 字符串，加上 2 个字符的留白
            assertEquals((19 + 2) * 256, sheet.getColumnWidth(0));
        }
    }

    @Test
    public void testWrite_dynamicHead() throws Exception {
        // 准备参数
        MockHttpServletResponse response = new MockHttpServletResponse();
        List<List<String>> head = Arrays.asList(Collections.singletonList("编号"), Collections.singletonList("年龄"));
        List<List<Object>> list = Arrays.asList(
                Arrays.asList(1981234567890123456L, 18),
                Arrays.asList(Long.MAX_VALUE, 20));

        // 调用
        ExcelUtils.write(response, "用户.xls", "数据", head, list);
        // 断言
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            Sheet sheet = workbook.getSheet("数据");
            assertStringCell("编号", sheet.getRow(0).getCell(0));
            // 断言 Long 编号
            assertStringCell("1981234567890123456", sheet.getRow(1).getCell(0));
            assertStringCell("9223372036854775807", sheet.getRow(2).getCell(0));
            // 断言普通数值
            assertNumericCell(18, sheet.getRow(1).getCell(1));
            assertNumericCell(20, sheet.getRow(2).getCell(1));
        }
    }

    @Test
    public void testRead_maxRowCount() throws Exception {
        // mock 数据
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        FesodSheet.write(outputStream, TestRow.class).sheet().doWrite(Arrays.asList(
                new TestRow("员工一"), new TestRow("员工二"), new TestRow("员工三")));
        MockMultipartFile file = new MockMultipartFile(
                "file", "employees.xlsx", null, outputStream.toByteArray());

        // 调用
        List<TestRow> rows = ExcelUtils.read(file, TestRow.class, 2);
        // 断言
        assertEquals(2, rows.size());
        assertEquals("员工一", rows.get(0).getName());
        assertEquals("员工二", rows.get(1).getName());
    }

    /**
     * 带下拉的导入模板下载后直接上传，不能把「字典sheet」的下拉选项解析成全空对象
     */
    @Test
    public void testRead_selectSheetTemplate() throws Exception {
        // 准备参数
        byte[] template = writeImportTemplate(Collections.emptyList());
        assertSheetNames(template, "用户列表", SelectSheetWriteHandler.DICT_SHEET_NAME);
        MockMultipartFile file = new MockMultipartFile("file", "用户导入模板.xls", null, template);

        // 调用
        List<TestImportUser> list = ExcelUtils.read(file, TestImportUser.class);
        // 断言
        assertTrue(list.isEmpty());
    }

    @Test
    public void testRead_selectSheetWithData() throws Exception {
        // 准备参数
        byte[] template = writeImportTemplate(Arrays.asList(
                new TestImportUser().setUsername("yudao").setDeptName("研发部门"),
                new TestImportUser().setUsername("yuanma").setDeptName("测试部门")));
        MockMultipartFile file = new MockMultipartFile("file", "用户导入模板.xls", null, template);

        // 调用
        List<TestImportUser> list = ExcelUtils.read(file, TestImportUser.class);
        // 断言
        assertEquals(Arrays.asList(
                new TestImportUser().setUsername("yudao").setDeptName("研发部门"),
                new TestImportUser().setUsername("yuanma").setDeptName("测试部门")), list);
    }

    /**
     * 多个业务 sheet 都要读取，只跳过「字典sheet」
     */
    @Test
    public void testRead_multiSheet() throws Exception {
        // 准备参数
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class)) {
            mockDeptFunction(springUtilMock);
            try (ExcelWriter excelWriter = FesodSheet.write(outputStream, TestImportUser.class).build()) {
                excelWriter.write(Collections.singletonList(new TestImportUser().setUsername("yudao").setDeptName("研发部门")),
                        FesodSheet.writerSheet(0, "用户一")
                                .registerWriteHandler(new SelectSheetWriteHandler(TestImportUser.class)).build());
                excelWriter.write(Collections.singletonList(new TestImportUser().setUsername("yuanma").setDeptName("测试部门")),
                        FesodSheet.writerSheet(1, "用户二").build());
            }
        }
        assertSheetNames(outputStream.toByteArray(), "用户一", "用户二", SelectSheetWriteHandler.DICT_SHEET_NAME);
        MockMultipartFile file = new MockMultipartFile("file", "用户.xlsx", null, outputStream.toByteArray());

        // 调用：读取全部
        List<TestImportUser> list = ExcelUtils.read(file, TestImportUser.class);
        // 断言：读取全部
        assertEquals(Arrays.asList(
                new TestImportUser().setUsername("yudao").setDeptName("研发部门"),
                new TestImportUser().setUsername("yuanma").setDeptName("测试部门")), list);

        // 调用：限制行数
        List<TestImportUser> limitedList = ExcelUtils.read(file, TestImportUser.class, 10);
        // 断言：限制行数
        assertEquals(list, limitedList);
    }

    @Test
    public void testRead_maxRowCount_selectSheetTemplate() throws Exception {
        // 准备参数
        byte[] template = writeImportTemplate(Collections.singletonList(
                new TestImportUser().setUsername("yudao").setDeptName("研发部门")));
        MockMultipartFile file = new MockMultipartFile("file", "用户导入模板.xls", null, template);

        // 调用
        List<TestImportUser> list = ExcelUtils.read(file, TestImportUser.class, 10);
        // 断言
        assertEquals(Collections.singletonList(new TestImportUser().setUsername("yudao").setDeptName("研发部门")), list);
    }

    @Test
    public void testRead_trimmedDictSheetName_xlsx() throws Exception {
        assertReadBusinessSheetsOnly(new XSSFWorkbook(), "用户.xlsx");
    }

    @Test
    public void testRead_trimmedDictSheetName_xls() throws Exception {
        assertReadBusinessSheetsOnly(new HSSFWorkbook(), "用户.xls");
    }

    /**
     * 业务 sheet「 字典sheet」trim 后与「字典sheet」同名，不能因为按名称匹配而读到「字典sheet」
     */
    private static void assertReadBusinessSheetsOnly(Workbook source, String filename) throws IOException {
        // 准备参数
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (Workbook workbook = source) {
            createUserSheet(workbook, " " + SelectSheetWriteHandler.DICT_SHEET_NAME, "yudao", "研发部门");
            Sheet dictSheet = workbook.createSheet(SelectSheetWriteHandler.DICT_SHEET_NAME);
            List<String> options = new TestDeptExcelColumnSelectFunction().getOptions();
            for (int i = 0; i < options.size(); i++) {
                dictSheet.createRow(i).createCell(1).setCellValue(options.get(i));
            }
            createUserSheet(workbook, "用户二", "yuanma", "测试部门");
            workbook.write(outputStream);
        }
        MockMultipartFile file = new MockMultipartFile("file", filename, null, outputStream.toByteArray());
        List<TestImportUser> expected = Arrays.asList(
                new TestImportUser().setUsername("yudao").setDeptName("研发部门"),
                new TestImportUser().setUsername("yuanma").setDeptName("测试部门"));

        // 调用：读取全部
        List<TestImportUser> list = ExcelUtils.read(file, TestImportUser.class);
        // 断言：读取全部
        assertEquals(expected, list);

        // 调用：限制行数
        List<TestImportUser> limitedList = ExcelUtils.read(file, TestImportUser.class, 10);
        // 断言：限制行数
        assertEquals(expected, limitedList);
    }

    private static void createUserSheet(Workbook workbook, String sheetName, String username, String deptName) {
        Sheet sheet = workbook.createSheet(sheetName);
        Row head = sheet.createRow(0);
        head.createCell(0).setCellValue("用户名");
        head.createCell(1).setCellValue("部门");
        Row row = sheet.createRow(1);
        row.createCell(0).setCellValue(username);
        row.createCell(1).setCellValue(deptName);
    }

    /**
     * 按导入模板的真实写法导出，会额外生成「字典sheet」作为下拉数据源
     */
    private byte[] writeImportTemplate(List<TestImportUser> list) throws IOException {
        try (MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class)) {
            mockDeptFunction(springUtilMock);
            MockHttpServletResponse response = new MockHttpServletResponse();
            ExcelUtils.write(response, "用户导入模板.xls", "用户列表", TestImportUser.class, list);
            return response.getContentAsByteArray();
        }
    }

    private void mockDeptFunction(MockedStatic<SpringUtil> springUtilMock) {
        ApplicationContext applicationContext = mock(ApplicationContext.class);
        when(applicationContext.getBeansOfType(eq(ExcelColumnSelectFunction.class)))
                .thenReturn(Collections.singletonMap("testDeptExcelColumnSelectFunction", new TestDeptExcelColumnSelectFunction()));
        springUtilMock.when(SpringUtil::getApplicationContext).thenReturn(applicationContext);
    }

    private static void assertSheetNames(byte[] excel, String... sheetNames) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(excel))) {
            assertEquals(sheetNames.length, workbook.getNumberOfSheets());
            for (int i = 0; i < sheetNames.length; i++) {
                assertEquals(sheetNames[i], workbook.getSheetName(i));
            }
        }
    }

    private void mockDictDatas() {
        List<DictDataRespDTO> dictDatas = ListUtil.of(
                randomPojo(DictDataRespDTO.class, o -> o.setDictType(DICT_TYPE).setValue("0").setLabel("开启")),
                randomPojo(DictDataRespDTO.class, o -> o.setDictType(DICT_TYPE).setValue("1").setLabel("关闭"))
        );
        when(dictDataApi.getDictDataList(eq(DICT_TYPE))).thenReturn(dictDatas);
    }

    private static void assertStringCell(String expected, Cell cell) {
        assertEquals(CellType.STRING, cell.getCellType());
        assertEquals(expected, cell.getStringCellValue());
    }

    private static void assertNumericCell(double expected, Cell cell) {
        assertEquals(CellType.NUMERIC, cell.getCellType());
        assertEquals(expected, cell.getNumericCellValue());
    }

    @Data
    @Accessors(chain = true)
    public static class TestUser {

        @ExcelProperty("编号")
        private Long id;

        @ExcelProperty("年龄")
        private Integer age;

        @ExcelProperty(value = "状态", converter = DictConvert.class)
        @DictFormat(DICT_TYPE)
        @ExcelColumnSelect(dictType = DICT_TYPE)
        private Integer status;

    }

    @Data
    @Accessors(chain = true)
    public static class TestImportUser {

        @ExcelProperty("用户名")
        private String username;

        @ExcelProperty("部门")
        @ExcelColumnSelect(functionName = TestDeptExcelColumnSelectFunction.NAME)
        private String deptName;

    }

    public static class TestDeptExcelColumnSelectFunction implements ExcelColumnSelectFunction {

        public static final String NAME = "test_dept";

        @Override
        public String getName() {
            return NAME;
        }

        @Override
        public List<String> getOptions() {
            return Arrays.asList("芋道源码", "研发部门", "测试部门", "财务部门", "运维部门");
        }

    }

    public static class TestRow {

        @ExcelProperty("姓名")
        private String name;

        public TestRow() {
        }

        public TestRow(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

    }

}
