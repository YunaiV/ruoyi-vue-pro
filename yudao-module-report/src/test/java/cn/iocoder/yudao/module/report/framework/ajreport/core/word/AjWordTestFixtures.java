package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.io.resource.ResourceUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFont;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfFontLoader;
import cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjPdfSystemFontFinder;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.util.Units;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFAbstractNum;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFNumbering;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFStyles;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.junit.jupiter.api.Assumptions;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTAbstractNum;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTLvl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSimpleField;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STNumberFormat;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Word 报表单测的夹具
 *
 * 1. 模板 ajreport/word/sales-template.json：由 yudao-univer 的 buildStructuredDocData 生成的标准文档快照
 *    （生成脚本 output/word-batch2/node/make-fixture.cjs），含标题、多个占位符、绑定 summary.total 的 SDT、
 *    带明细行循环（sales，跨页重复表头，没有数据时显示「暂无明细数据」）的表格、页眉，以及未登记数据集的占位符
 * 2. docx：用 POI 现场生成，覆盖导入支持的元素（标题、文字格式、超链接、列表、跨行跨列合并、重复表头、底纹、图片、页眉页脚、横向纸张）
 *    以及进清单的元素（嵌套表格、页码域），每次运行重新生成
 * 3. ajreport/word/univer-reference.docx：yudao-univer exportDocxBytes 实际导出的文件（没有 settings.xml），含标题样式、
 *    内容控件、带重复表头与跨列的表格、分页符、图片、页眉页脚
 * 4. {@link #edgeDocx()}：手写 OOXML 的边界文件（两节、分栏符、不安全的超链接、软分页、空内容控件、块级内容控件、
 *    包在 w:sdt 里且含嵌套表格的行），同样没有 settings.xml
 *
 * 打印（PDF）的用例要系统里有中文字体：{@link #requireSystemFont()} 找不到时用 Assumptions 跳过（同 Excel 导出 PDF 的单测）
 *
 * 指定系统属性 ajword.sample.dir 时，{@link #writeSample(String, byte[])} 把生成的文件存到该目录，供人工查看和 yudao-univer 对照
 *
 * @author 芋道源码
 */
// TODO @AI：不用考虑这个把，不符合项目的单测风格呀；
// 现状（待确认）：core/word 下 5 个测试类，加 AjPdfWriterTest、AjDocumentWordTest、AjDocumentPdfTest，共 8 个测试类共用本夹具
// （模板快照、现场生成的 docx、边界 OOXML、字体跳过）。拆回各测试类会复制大段生成代码，需单独一轮重构，本轮未动
public final class AjWordTestFixtures {

    private AjWordTestFixtures() {
    }

    /**
     * 模板快照（每次返回新对象）
     */
    public static JSONObject template() {
        return JSON.parseObject(templateJson());
    }

    /**
     * 验收模板（ajreport/word/sales-template.json）的 JSON 原文
     */
    public static String templateJson() {
        return ResourceUtil.readUtf8Str("ajreport/word/sales-template.json");
    }

    /**
     * yudao-univer 实际导出的 docx
     */
    public static byte[] univerReferenceDocx() {
        return ResourceUtil.readBytes("ajreport/word/univer-reference.docx");
    }

    /**
     * 手写 OOXML 的边界 docx：第一节 A4 纵向、页边距 36 磅、页眉「第一节页眉」；第二节（最后一节）横向、页边距 72 磅、页眉「第二节页眉」
     */
    public static byte[] edgeDocx() throws IOException {
        String w = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";
        String document = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document " + w + "><w:body>"
                + "<w:p><w:pPr><w:sectPr><w:headerReference w:type=\"default\" r:id=\"rIdH1\"/><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
                + "<w:pgMar w:top=\"720\" w:right=\"720\" w:bottom=\"720\" w:left=\"720\" w:header=\"360\" w:footer=\"360\"/></w:sectPr></w:pPr>"
                + "<w:r><w:t>第一节</w:t></w:r><w:r><w:br w:type=\"column\"/></w:r>"
                + "<w:hyperlink r:id=\"rIdJs\"><w:r><w:t>危险链接</w:t></w:r></w:hyperlink>"
                + "<w:r><w:lastRenderedPageBreak/><w:t>软分页后</w:t></w:r>"
                + "<w:sdt><w:sdtPr><w:alias w:val=\"空控件\"/><w:tag w:val=\"empty\"/></w:sdtPr><w:sdtContent/></w:sdt></w:p>"
                + "<w:sdt><w:sdtPr><w:alias w:val=\"块级\"/></w:sdtPr><w:sdtContent><w:p><w:r><w:t>块级内容</w:t></w:r></w:p></w:sdtContent></w:sdt>"
                + "<w:tbl><w:tblGrid><w:gridCol w:w=\"2000\"/><w:gridCol w:w=\"2000\"/></w:tblGrid>"
                + "<w:sdt><w:sdtContent><w:tr><w:tc><w:p><w:r><w:t>甲</w:t></w:r></w:p></w:tc><w:tc>"
                + "<w:tbl><w:tblGrid><w:gridCol w:w=\"1000\"/></w:tblGrid><w:tr><w:tc><w:p><w:r><w:t>内层</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"
                + "<w:p/></w:tc></w:tr></w:sdtContent></w:sdt></w:tbl>"
                + "<w:p><w:r><w:t>第二节</w:t></w:r></w:p>"
                + "<w:sectPr><w:headerReference w:type=\"default\" r:id=\"rIdH2\"/><w:pgSz w:w=\"16838\" w:h=\"11906\" w:orient=\"landscape\"/>"
                + "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\"/>"
                + "<w:cols w:equalWidth=\"0\"><w:col w:w=\"6000\" w:space=\"720\"/><w:col w:w=\"7000\"/></w:cols></w:sectPr>"
                + "</w:body></w:document>";
        String hdr = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/header";
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                + "<Override PartName=\"/word/header1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml\"/>"
                + "<Override PartName=\"/word/header2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml\"/>"
                + "</Types>");
        parts.put("_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "</Relationships>");
        parts.put("word/_rels/document.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rIdH1\" Type=\"" + hdr + "\" Target=\"header1.xml\"/>"
                + "<Relationship Id=\"rIdH2\" Type=\"" + hdr + "\" Target=\"header2.xml\"/>"
                + "<Relationship Id=\"rIdJs\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink\" "
                + "Target=\"javascript:alert(1)\" TargetMode=\"External\"/>"
                + "</Relationships>");
        parts.put("word/document.xml", document);
        parts.put("word/header1.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:hdr " + w + "><w:p><w:r><w:t>第一节页眉</w:t></w:r></w:p></w:hdr>");
        parts.put("word/header2.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:hdr " + w + "><w:p><w:r><w:t>第二节页眉</w:t></w:r></w:p></w:hdr>");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    /**
     * 汇总数据集 summary 的数据行
     */
    public static List<JSONObject> summaryRows() {
        return Collections.singletonList(new JSONObject().fluentPut("year", "2024").fluentPut("owner", "王经理")
                .fluentPut("region", "华东").fluentPut("total", 600));
    }

    /**
     * 明细数据集 sales 的数据行：3 行
     */
    public static List<JSONObject> salesRows() {
        return Arrays.asList(new JSONObject().fluentPut("name", "张三").fluentPut("amount", 300),
                new JSONObject().fluentPut("name", "李四").fluentPut("amount", 200),
                new JSONObject().fluentPut("name", "王五").fluentPut("amount", 100));
    }

    /**
     * 填数的数据：summary 为汇总行，sales 为传入的明细行；key 为数据集编码
     */
    public static Map<String, List<JSONObject>> data(List<JSONObject> salesRows) {
        Map<String, List<JSONObject>> data = new HashMap<>();
        data.put("summary", summaryRows());
        data.put("sales", salesRows);
        return data;
    }

    /**
     * 表格开始 + 各行 + 表格结束；每行为各单元格的文字
     */
    public static String table(String[]... rows) {
        StringBuilder sb = new StringBuilder("\u001A");
        for (String[] row : rows) {
            sb.append('\u001B');
            for (String cell : row) {
                sb.append('\u001C').append(cell).append("\r\n\u001D");
            }
            sb.append('\u000E');
        }
        return sb.append('\u000F').toString();
    }

    /**
     * 填好数据后正文的 dataStream，同 yudao-univer fillDatasetIntoDocSnapshot 对同一模板、同一数据的结果
     * （output/word-batch2/node/ts-filled-many.json、ts-filled-empty.json）
     *
     * @param detailRows 明细行，每行为序号、姓名、金额
     */
    public static String filledStream(String[]... detailRows) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"序号", "姓名", "金额"});
        rows.addAll(Arrays.asList(detailRows));
        rows.add(new String[]{"合计", "", "600"});
        return "销售报告 2024\r负责人：王经理，地区：华东\r销售总额：600 元\r" + table(rows.toArray(new String[0][]))
                + "未登记的数据集保持原样：#{other.name}\r\n";
    }

    /**
     * 系统探测到的、真正能加载的中文字体；找不到时跳过测试，同 AjXlsPdfWriterTest#requireSystemFont
     */
    public static AjPdfSystemFontFinder requireSystemFont() {
        List<File> candidates = AjPdfSystemFontFinder.defaultFinder().find();
        for (File candidate : candidates) {
            try (PDDocument document = new PDDocument();
                 AjPdfFont ignored = AjPdfFontLoader.load(document, candidate.getPath(), Collections::emptyList)) {
                return () -> Collections.singletonList(candidate);
            } catch (ServiceException | IOException ex) {
                // 不可用，试下一个
            }
        }
        Assumptions.assumeTrue(false, "本机找不到可用的中文字体，跳过 PDF 内容测试");
        return null;
    }

    /**
     * 把结果写到系统属性 ajword.sample.dir 指定的目录，方便人工打开检查；没有配置时不写
     */
    public static void writeSample(String fileName, byte[] content) throws IOException {
        String dir = System.getProperty("ajword.sample.dir");
        if (dir == null || dir.isEmpty()) {
            return;
        }
        Path path = Paths.get(dir);
        Files.createDirectories(path);
        Files.write(path.resolve(fileName), content);
    }

    public static void writeSample(String fileName, String content) throws IOException {
        writeSample(fileName, content.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 用 POI 生成导入用的 docx
     */
    public static byte[] buildDocx() throws IOException {
        try (XWPFDocument document = new XWPFDocument()) {
            // 1. 样式：标题 1（黑体 16 磅加粗）
            XWPFStyles styles = document.createStyles();
            CTStyle heading = CTStyle.Factory.newInstance();
            heading.setType(STStyleType.PARAGRAPH);
            heading.setStyleId("Heading1");
            heading.addNewName().setVal("heading 1");
            CTRPr headingRPr = heading.addNewRPr();
            headingRPr.addNewB();
            headingRPr.addNewSz().setVal(BigInteger.valueOf(32));
            styles.addStyle(new XWPFStyle(heading, styles));

            // 2. 标题、带格式的文字、超链接、制表符、软换行
            XWPFParagraph title = document.createParagraph();
            title.setStyle("Heading1");
            title.setAlignment(ParagraphAlignment.CENTER);
            title.createRun().setText("年度销售报告");
            XWPFParagraph text = document.createParagraph();
            text.setSpacingAfter(240);
            text.setIndentationFirstLine(420);
            XWPFRun boldRed = text.createRun();
            boldRed.setText("粗体红字");
            boldRed.setBold(true);
            boldRed.setColor("C00000");
            boldRed.setFontFamily("宋体", XWPFRun.FontCharRange.eastAsia);
            boldRed.setFontSize(14);
            XWPFRun italic = text.createRun();
            italic.setText("斜体下划线");
            italic.setItalic(true);
            italic.setUnderline(UnderlinePatterns.SINGLE);
            italic.addTab();
            text.createHyperlinkRun("https://www.iocoder.cn").setText("芋道链接");
            XWPFRun softBreak = text.createRun();
            softBreak.addBreak();
            softBreak.setText("换行后的文字");

            // 3. 列表：项目符号两项
            BigInteger numId = addBulletNumbering(document);
            for (String item : new String[]{"第一项", "第二项"}) {
                XWPFParagraph paragraph = document.createParagraph();
                paragraph.setNumID(numId);
                paragraph.createRun().setText(item);
            }

            // 4. 表格：3 行 3 列；首行跨列（前两列）、重复表头、底纹；第 3 列第 2、3 行跨行；第 2 行第 1 格嵌套表格
            XWPFTable table = document.createTable(3, 3);
            setTableGrid(table, 2000, 3000, 2500);
            XWPFTableRow header = table.getRow(0);
            header.setRepeatHeader(true);
            header.getCell(0).setText("表头（跨两列）");
            header.getCell(0).setColor("D9E1F2");
            tcPr(header.getCell(0)).addNewGridSpan().setVal(BigInteger.valueOf(2));
            header.removeCell(1);
            header.getCell(1).setText("金额");
            table.getRow(1).getCell(0).setText("张三");
            table.getRow(1).getCell(1).setText("华东");
            table.getRow(1).getCell(2).setText("合并 300");
            tcPr(table.getRow(1).getCell(2)).addNewVMerge().setVal(STMerge.RESTART);
            table.getRow(2).getCell(0).setText("李四");
            table.getRow(2).getCell(1).setText("华南");
            tcPr(table.getRow(2).getCell(2)).addNewVMerge().setVal(STMerge.CONTINUE);
            XWPFTableCell nestedHost = table.getRow(1).getCell(1);
            XWPFTable nested = new XWPFTable(nestedHost.getCTTc().addNewTbl(), nestedHost, 1, 1);
            nested.getRow(0).getCell(0).setText("嵌套内容");
            nestedHost.insertTable(0, nested);
            nestedHost.addParagraph();

            // 5. 图片：2×2 的 PNG，显示为 40×30 磅
            XWPFParagraph imageParagraph = document.createParagraph();
            try {
                imageParagraph.createRun().addPicture(new java.io.ByteArrayInputStream(png()), PictureType.PNG, "dot.png",
                        Units.toEMU(40), Units.toEMU(30));
            } catch (org.apache.poi.openxml4j.exceptions.InvalidFormatException ex) {
                throw new IOException(ex);
            }

            // 6. 页眉、页脚（页脚含页码域）
            document.createHeader(HeaderFooterType.DEFAULT).createParagraph().createRun().setText("页眉文字");
            XWPFParagraph footer = document.createFooter(HeaderFooterType.DEFAULT).createParagraph();
            footer.createRun().setText("第 ");
            CTSimpleField page = footer.getCTP().addNewFldSimple();
            page.setInstr("PAGE");
            page.addNewR().addNewT().setStringValue("1");
            footer.createRun().setText(" 页");

            // 7. 页面：A4 横向，页边距 1 英寸
            CTSectPr sectPr = document.getDocument().getBody().isSetSectPr()
                    ? document.getDocument().getBody().getSectPr() : document.getDocument().getBody().addNewSectPr();
            CTPageSz pageSize = sectPr.isSetPgSz() ? sectPr.getPgSz() : sectPr.addNewPgSz();
            pageSize.setW(BigInteger.valueOf(16838));
            pageSize.setH(BigInteger.valueOf(11906));
            pageSize.setOrient(STPageOrientation.LANDSCAPE);
            CTPageMar margin = sectPr.isSetPgMar() ? sectPr.getPgMar() : sectPr.addNewPgMar();
            margin.setTop(BigInteger.valueOf(1440));
            margin.setBottom(BigInteger.valueOf(1440));
            margin.setLeft(BigInteger.valueOf(1440));
            margin.setRight(BigInteger.valueOf(1440));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.write(out);
            return out.toByteArray();
        }
    }

    /**
     * 2x2 像素的 PNG，用来验证图片的导入、写出
     */
    public static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0xC00000);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static BigInteger addBulletNumbering(XWPFDocument document) {
        CTAbstractNum abstractNum = CTAbstractNum.Factory.newInstance();
        abstractNum.setAbstractNumId(BigInteger.ONE);
        CTLvl lvl = abstractNum.addNewLvl();
        lvl.setIlvl(BigInteger.ZERO);
        lvl.addNewNumFmt().setVal(STNumberFormat.BULLET);
        lvl.addNewLvlText().setVal("●");
        XWPFNumbering numbering = document.createNumbering();
        BigInteger abstractNumId = numbering.addAbstractNum(new XWPFAbstractNum(abstractNum, numbering));
        return numbering.addNum(abstractNumId);
    }

    private static void setTableGrid(XWPFTable table, int... widths) {
        CTTblGrid grid = table.getCTTbl().getTblGrid() != null ? table.getCTTbl().getTblGrid() : table.getCTTbl().addNewTblGrid();
        while (grid.sizeOfGridColArray() > 0) {
            grid.removeGridCol(0);
        }
        for (int width : widths) {
            grid.addNewGridCol().setW(BigInteger.valueOf(width));
        }
    }

    /**
     * 单元格的 w:tcPr：已有（例如 setColor 建的）就复用，一个单元格只能有一个
     */
    private static CTTcPr tcPr(XWPFTableCell cell) {
        return cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
    }

}
