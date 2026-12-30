package cn.iocoder.yudao.module.exam.service.bank;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document.ExamBankDocumentSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankDocumentMapper;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * {@link ExamBankDocumentServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(ExamBankDocumentServiceImpl.class)
public class ExamBankDocumentServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 101L;
    private static final Long BANK_ID_A = 1L;
    private static final Long BANK_ID_B = 2L;

    @Resource
    private ExamBankDocumentServiceImpl bankDocumentService;

    @Resource
    private ExamBankDocumentMapper bankDocumentMapper;

    @MockitoBean
    private ExamBankService bankService;

    @BeforeEach
    public void setUp() {
        // mock 方法：题库 A、B 存在
        when(bankService.getBank(BANK_ID_A)).thenReturn(new ExamBankDO().setId(BANK_ID_A));
        when(bankService.getBank(BANK_ID_B)).thenReturn(new ExamBankDO().setId(BANK_ID_B));
    }

    @Test
    public void testCreateDocument_success() {
        // 准备参数
        ExamBankDocumentSaveReqVO createReqVO = buildSaveReqVO();

        // 调用
        Long id = bankDocumentService.createDocument(createReqVO);
        // 断言
        ExamBankDocumentDO document = bankDocumentMapper.selectById(id);
        assertPojoEquals(createReqVO, document, "id");
    }

    @Test
    public void testCreateDocument_bankNotExists() {
        // 准备参数
        ExamBankDocumentSaveReqVO createReqVO = buildSaveReqVO().setBankId(999L);

        // 调用，并断言异常
        assertServiceException(() -> bankDocumentService.createDocument(createReqVO), BANK_NOT_EXISTS);
    }

    @Test
    public void testSaveReqVO_fileUrl() {
        // 调用，并断言：附件地址允许为空，或 http、https 地址
        for (String fileUrl : Arrays.asList(null, "", "http://127.0.0.1:48080/get/手册.pdf", "https://a.cn/b.pdf")) {
            assertDoesNotThrow(() -> ValidationUtils.validate(buildSaveReqVO().setFileUrl(fileUrl)));
        }

        // 调用，并断言异常：不是合法地址，或协议不安全
        for (String fileUrl : Arrays.asList("manual.pdf", "javascript:alert(1)", "file:///etc/passwd")) {
            assertThrows(ConstraintViolationException.class,
                    () -> ValidationUtils.validate(buildSaveReqVO().setFileUrl(fileUrl)));
        }
    }

    @Test
    public void testUpdateDocument_success() {
        // mock 数据
        ExamBankDocumentDO document = createDocument(BANK_ID_A, "旧标题", "旧正文");
        // 准备参数：移动到题库 B，并清空附件与正文
        ExamBankDocumentSaveReqVO updateReqVO = buildSaveReqVO().setId(document.getId()).setBankId(BANK_ID_B)
                .setFileUrl(null).setFileName(null).setContent(null)
                .setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        bankDocumentService.updateDocument(updateReqVO);
        // 断言
        ExamBankDocumentDO updated = bankDocumentMapper.selectById(document.getId());
        assertPojoEquals(updateReqVO, updated);
        assertNull(updated.getFileUrl());
        assertNull(updated.getContent());
    }

    @Test
    public void testUpdateDocument_notExists() {
        // 准备参数
        ExamBankDocumentSaveReqVO updateReqVO = buildSaveReqVO().setId(999L);

        // 调用，并断言异常
        assertServiceException(() -> bankDocumentService.updateDocument(updateReqVO), BANK_DOCUMENT_NOT_EXISTS);
    }

    @Test
    public void testDeleteDocument() {
        // mock 数据
        ExamBankDocumentDO document = createDocument(BANK_ID_A, "消防手册", "正文");

        // 调用
        bankDocumentService.deleteDocument(document.getId());
        // 断言
        assertNull(bankDocumentService.getDocument(document.getId()));

        // 调用，并断言异常：重复删除
        assertServiceException(() -> bankDocumentService.deleteDocument(document.getId()), BANK_DOCUMENT_NOT_EXISTS);
    }

    @Test
    public void testGetDocumentPage() {
        // mock 数据：标题命中、正文命中、其它题库正文命中、停用、没有命中
        ExamBankDocumentDO titleDocument = createDocument(BANK_ID_A, "灭火器手册", "使用说明");
        ExamBankDocumentDO contentDocument = createDocument(BANK_ID_A, "消防规范", "每月检查灭火器的压力");
        ExamBankDocumentDO otherBankDocument = createDocument(BANK_ID_B, "车间制度", "车间配备灭火器");
        ExamBankDocumentDO disableDocument = createDocument(BANK_ID_A, "旧版灭火器手册", "");
        bankDocumentMapper.updateById(new ExamBankDocumentDO().setId(disableDocument.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        createDocument(BANK_ID_A, "用电安全", null);

        // 调用，并断言：跨题库检索，按编号倒序
        assertPageIds(new ExamBankDocumentPageReqVO().setKeyword("灭火器"),
                disableDocument, otherBankDocument, contentDocument, titleDocument);

        // 调用，并断言：单题库检索；标题与正文是“或”的关系，不影响题库、状态条件
        assertPageIds(new ExamBankDocumentPageReqVO().setBankId(BANK_ID_A).setKeyword("灭火器")
                .setStatus(CommonStatusEnum.ENABLE.getStatus()), contentDocument, titleDocument);

        // 调用，并断言：没有关键词
        assertEquals(5L, bankDocumentService.getDocumentPage(new ExamBankDocumentPageReqVO()).getTotal());
        assertEquals(4L, bankDocumentService.getDocumentPage(
                new ExamBankDocumentPageReqVO().setBankId(BANK_ID_A).setKeyword(" ")).getTotal());
    }

    @Test
    public void testGetDocumentPage_sort() {
        // mock 数据
        ExamBankDocumentDO document1 = createDocument(BANK_ID_A, "资料 1", "");
        ExamBankDocumentDO document2 = createDocument(BANK_ID_A, "资料 2", "");
        ExamBankDocumentDO document3 = createDocument(BANK_ID_A, "资料 3", "");
        bankDocumentMapper.updateById(new ExamBankDocumentDO().setId(document3.getId()).setSort(9));

        // 调用，并断言：先按显示顺序，再按编号倒序
        assertPageIds(new ExamBankDocumentPageReqVO().setBankId(BANK_ID_A), document2, document1, document3);
    }

    @Test
    public void testGetPracticeDocumentList_success() {
        // mock 数据：启用、停用、其它题库
        ExamBankDocumentDO document = createDocument(BANK_ID_A, "消防规范", "每月检查灭火器的压力");
        ExamBankDocumentDO disableDocument = createDocument(BANK_ID_A, "灭火器手册", "");
        bankDocumentMapper.updateById(new ExamBankDocumentDO().setId(disableDocument.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        createDocument(BANK_ID_B, "灭火器手册", "");

        // 调用，并断言：只返回本题库启用的参考资料
        assertEquals(Collections.singletonList(document.getId()), convertList(
                bankDocumentService.getPracticeDocumentList(BANK_ID_A, "灭火器", USER_ID), ExamBankDocumentDO::getId));
        assertEquals(Collections.singletonList(document.getId()), convertList(
                bankDocumentService.getPracticeDocumentList(BANK_ID_A, null, USER_ID), ExamBankDocumentDO::getId));

        // 调用，并断言：没有命中
        assertTrue(bankDocumentService.getPracticeDocumentList(BANK_ID_A, "用电", USER_ID).isEmpty());
    }

    @Test
    public void testGetPracticeDocumentList_bankNotOpen() {
        // mock 数据
        createDocument(BANK_ID_A, "消防规范", "正文");
        // mock 方法：题库未对用户开放刷题
        when(bankService.validateBankPractice(BANK_ID_A, USER_ID)).thenThrow(exception(PRACTICE_BANK_NOT_OPEN));

        // 调用，并断言异常
        assertServiceException(() -> bankDocumentService.getPracticeDocumentList(BANK_ID_A, null, USER_ID),
                PRACTICE_BANK_NOT_OPEN);
    }

    @Test
    public void testGetDocumentCountMap() {
        // mock 数据：题库 A 启用 1 份、停用 1 份、删除 1 份
        createDocument(BANK_ID_A, "资料 1", "");
        ExamBankDocumentDO disableDocument = createDocument(BANK_ID_A, "资料 2", "");
        bankDocumentMapper.updateById(new ExamBankDocumentDO().setId(disableDocument.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        ExamBankDocumentDO deletedDocument = createDocument(BANK_ID_A, "资料 3", "");
        bankDocumentMapper.deleteById(deletedDocument.getId());

        // 调用
        Map<Long, Long> countMap = bankDocumentService.getDocumentCountMapByBankIds(
                Arrays.asList(BANK_ID_A, BANK_ID_B));
        Map<Long, Long> enableCountMap = bankDocumentService.getEnableDocumentCountMapByBankIds(
                Arrays.asList(BANK_ID_A, BANK_ID_B));
        // 断言
        assertEquals(Collections.singletonMap(BANK_ID_A, 2L), countMap);
        assertEquals(Collections.singletonMap(BANK_ID_A, 1L), enableCountMap);
        assertEquals(2L, bankDocumentService.getDocumentCountByBankId(BANK_ID_A));
        assertTrue(bankDocumentService.getDocumentCountMapByBankIds(Collections.emptyList()).isEmpty());
        assertTrue(bankDocumentService.getEnableDocumentCountMapByBankIds(null).isEmpty());
    }

    @Test
    public void testExtractDocumentText_text() {
        // 准备参数：带字节顺序标记的 UTF-8、GBK、UTF-16
        String text = "消防安全\r\n\r\n\r\n\r\n灭火器";

        // 调用，并断言：统一换行，合并多余空行
        assertEquals("消防安全\n\n灭火器", bankDocumentService.extractDocumentText(
                "手册.txt", ("\uFEFF" + text).getBytes(StandardCharsets.UTF_8)));
        assertEquals("消防安全\n\n灭火器", bankDocumentService.extractDocumentText(
                "手册.TXT", text.getBytes(Charset.forName("GBK"))));
        assertEquals("消防安全\n\n灭火器", bankDocumentService.extractDocumentText(
                "手册.md", text.getBytes(StandardCharsets.UTF_16)));
    }

    @Test
    public void testExtractDocumentText_pdf() throws IOException {
        // 准备参数：2 页的 PDF
        byte[] bytes = buildPdf("Fire extinguisher", "Safety manual");

        // 调用
        String text = bankDocumentService.extractDocumentText("manual.pdf", bytes);
        // 断言
        assertTrue(text.contains("Fire extinguisher"));
        assertTrue(text.contains("Safety manual"));
    }

    @Test
    public void testExtractDocumentText_docx() throws IOException {
        // 准备参数：包含段落与表格
        byte[] bytes;
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.createParagraph().createRun().setText("灭火器检查规范");
            document.createTable(1, 1).getRow(0).getCell(0).setText("每月检查一次");
            document.write(out);
            bytes = out.toByteArray();
        }

        // 调用
        String text = bankDocumentService.extractDocumentText("规范.docx", bytes);
        // 断言
        assertTrue(text.contains("灭火器检查规范"));
        assertTrue(text.contains("每月检查一次"));
    }

    @Test
    public void testExtractDocumentText_maxLength() {
        // 准备参数：超过正文的最大长度，边界正好在表情中间
        StringBuilder text = new StringBuilder("a");
        for (int i = 0; i < ExamBankDocumentDO.CONTENT_MAX_LENGTH; i++) {
            text.append("😀");
        }

        // 调用
        String result = bankDocumentService.extractDocumentText(
                "manual.txt", text.toString().getBytes(StandardCharsets.UTF_8));
        // 断言：不保留半个表情
        assertEquals(ExamBankDocumentDO.CONTENT_MAX_LENGTH - 1, result.length());
        assertTrue(result.endsWith("😀"));
    }

    @Test
    public void testExtractDocumentText_invalid() throws IOException {
        // 准备参数
        byte[] bytes = "正文".getBytes(StandardCharsets.UTF_8);
        byte[] emptyPdf = buildPdf("");

        // 调用，并断言异常：类型不支持
        assertServiceException(() -> bankDocumentService.extractDocumentText("手册.doc", bytes),
                BANK_DOCUMENT_FILE_TYPE_INVALID, "txt、md、pdf、docx");
        assertServiceException(() -> bankDocumentService.extractDocumentText(null, bytes),
                BANK_DOCUMENT_FILE_TYPE_INVALID, "txt、md、pdf、docx");

        // 调用，并断言异常：文件过大
        assertServiceException(() -> bankDocumentService.extractDocumentText(
                "手册.txt", new byte[10 * 1024 * 1024 + 1]), BANK_DOCUMENT_FILE_SIZE_EXCEED, 10);

        // 调用，并断言异常：扩展名与内容不符
        assertServiceException(() -> bankDocumentService.extractDocumentText("手册.pdf", bytes),
                BANK_DOCUMENT_FILE_INVALID);
        assertServiceException(() -> bankDocumentService.extractDocumentText("手册.docx", bytes),
                BANK_DOCUMENT_FILE_INVALID);

        // 调用，并断言异常：没有文字
        assertServiceException(() -> bankDocumentService.extractDocumentText("扫描件.pdf", emptyPdf),
                BANK_DOCUMENT_TEXT_EMPTY);
    }

    private ExamBankDocumentSaveReqVO buildSaveReqVO() {
        return new ExamBankDocumentSaveReqVO().setBankId(BANK_ID_A).setTitle("消防安全手册")
                .setFileUrl("https://www.iocoder.cn/fire.pdf").setFileName("消防安全手册.pdf")
                .setContent("灭火器应当放置在明显的位置").setSort(1)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setRemark("2026 版");
    }

    private ExamBankDocumentDO createDocument(Long bankId, String title, String content) {
        ExamBankDocumentDO document = new ExamBankDocumentDO().setBankId(bankId).setTitle(title).setContent(content)
                .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankDocumentMapper.insert(document);
        return document;
    }

    private void assertPageIds(ExamBankDocumentPageReqVO pageReqVO, ExamBankDocumentDO... documents) {
        PageResult<ExamBankDocumentDO> pageResult = bankDocumentService.getDocumentPage(pageReqVO);
        List<Long> ids = convertList(Arrays.asList(documents), ExamBankDocumentDO::getId);
        assertEquals(ids.size(), pageResult.getTotal());
        assertEquals(ids, convertList(pageResult.getList(), ExamBankDocumentDO::getId));
    }

    private static byte[] buildPdf(String... pageTexts) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String pageText : pageTexts) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(50, 700);
                    content.showText(pageText);
                    content.endText();
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }

}
