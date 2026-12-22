package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTAnchor;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDrawing;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGridCol;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjXlsDocxWriter} 的单元测试：工作簿 JSON 经 {@link AjXlsExportUtil#buildDocxWorkbook} 写成 docx 后，用 POI 读回断言
 *
 * @author 芋道源码
 */
public class AjXlsDocxWriterTest {

    private static List<JSONObject> parse(String json) {
        return new ArrayList<>(JSON.parseArray(json).toJavaList(JSONObject.class));
    }

    private static XWPFDocument toDocx(List<JSONObject> sheets) throws IOException {
        try (XSSFWorkbook workbook = AjXlsExportUtil.buildDocxWorkbook(sheets, null)) {
            return new XWPFDocument(new ByteArrayInputStream(AjXlsDocxWriter.write(workbook)));
        }
    }

    /**
     * 标题合并 A1:C1（加粗、16 号、红字、背景色、居中）；第 2 行：带换行、顶端对齐、红色细边框的文本，数字与公式（没有指定对齐）；
     * A3:A4 跨行合并；B3 是富文本；第 5 行隐藏；第 2 个工作表不写
     */
    private static final String WORKBOOK = "[{\"name\":\"销售报表\",\"status\":1,\"config\":{"
            + "\"columnlen\":{\"0\":100,\"1\":80,\"2\":60},\"rowlen\":{\"0\":30},\"rowhidden\":{\"4\":0},"
            + "\"borderInfo\":[{\"rangeType\":\"cell\",\"value\":{\"row_index\":1,\"col_index\":0,"
            + "\"l\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"},\"r\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"},"
            + "\"t\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"},\"b\":{\"style\":1,\"color\":\"rgb(255, 0, 0)\"}}}]},"
            + "\"celldata\":["
            + "{\"r\":0,\"c\":0,\"v\":{\"v\":\"销售报表\",\"m\":\"销售报表\",\"bl\":1,\"fs\":16,\"ht\":0,\"bg\":\"#ffcc00\",\"fc\":\"rgb(255, 0, 0)\","
            + "\"mc\":{\"r\":0,\"c\":0,\"rs\":1,\"cs\":3}}},"
            + "{\"r\":0,\"c\":1,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},{\"r\":0,\"c\":2,\"v\":{\"mc\":{\"r\":0,\"c\":0}}},"
            + "{\"r\":1,\"c\":0,\"v\":{\"v\":\"部门\\n华东\",\"m\":\"部门\\n华东\",\"vt\":1,\"ff\":1}},"
            + "{\"r\":1,\"c\":1,\"v\":{\"v\":1234.5,\"m\":\"1,234.50\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            + "{\"r\":1,\"c\":2,\"v\":{\"v\":0,\"f\":\"=B2*2\",\"ct\":{\"fa\":\"#,##0.00\",\"t\":\"n\"}}},"
            + "{\"r\":2,\"c\":0,\"v\":{\"v\":\"跨行\",\"m\":\"跨行\",\"mc\":{\"r\":2,\"c\":0,\"rs\":2,\"cs\":1}}},"
            + "{\"r\":3,\"c\":0,\"v\":{\"mc\":{\"r\":2,\"c\":0}}},"
            + "{\"r\":2,\"c\":1,\"v\":{\"ct\":{\"fa\":\"General\",\"t\":\"inlineStr\",\"s\":[{\"v\":\"红\",\"fc\":\"#ff0000\"},{\"v\":\"黑\",\"bl\":1}]}}},"
            + "{\"r\":3,\"c\":1,\"v\":{\"v\":\"b\",\"m\":\"b\"}},"
            + "{\"r\":4,\"c\":0,\"v\":{\"v\":\"隐藏行\",\"m\":\"隐藏行\"}}"
            + "]},{\"name\":\"第二页\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"不写\",\"m\":\"不写\"}}]}]";

    @Test
    public void testWrite_tableTextStylesMergesAndHiddenRows() throws IOException {
        try (XWPFDocument document = toDocx(parse(WORKBOOK))) {
            // 1. 只写第一个工作表，隐藏的第 5 行不写：4 行 3 列
            assertEquals(1, document.getTables().size());
            XWPFTable table = document.getTables().get(0);
            assertEquals(4, table.getNumberOfRows());
            assertEquals(3, table.getCTTbl().getTblGrid().sizeOfGridColArray());
            String all = table.getText();
            assertFalse(all.contains("隐藏行"), all);
            assertFalse(all.contains("不写"), all);
            // 列宽按工作簿的列宽、表格固定布局、总宽等于各列之和
            List<CTTblGridCol> gridCols = table.getCTTbl().getTblGrid().getGridColList();
            long w0 = twips(gridCols.get(0).getW());
            long w1 = twips(gridCols.get(1).getW());
            long w2 = twips(gridCols.get(2).getW());
            assertTrue(w0 > w1 && w1 > w2, w0 + "," + w1 + "," + w2);
            assertEquals(w0 + w1 + w2, twips(table.getCTTbl().getTblPr().getTblW().getW()));
            assertEquals(STTblLayoutType.FIXED, table.getCTTbl().getTblPr().getTblLayout().getType());

            // 2. 标题：跨 3 列、内容与样式、行高 30 磅为最小值
            XWPFTableRow title = table.getRow(0);
            assertEquals(1, title.getTableCells().size());
            XWPFTableCell titleCell = title.getCell(0);
            assertEquals(BigInteger.valueOf(3), titleCell.getCTTc().getTcPr().getGridSpan().getVal());
            assertEquals("销售报表", titleCell.getText());
            assertEquals("FFCC00", titleCell.getColor());
            XWPFParagraph titleParagraph = titleCell.getParagraphs().get(0);
            assertEquals(ParagraphAlignment.CENTER, titleParagraph.getAlignment());
            XWPFRun titleRun = titleParagraph.getRuns().get(0);
            assertTrue(titleRun.isBold());
            assertEquals(16d, titleRun.getFontSizeAsDouble().doubleValue());
            assertEquals("FF0000", titleRun.getColor());
            assertEquals(600, title.getHeight());
            assertEquals(TableRowHeightRule.AT_LEAST, title.getHeightRule());
            assertTrue(title.isCantSplitRow());

            // 3. 第 2 行：换行、顶端对齐、中文字体、边框；数字与公式结果按值格式显示，没有指定对齐时靠右
            XWPFTableRow row1 = table.getRow(1);
            XWPFTableCell dept = row1.getCell(0);
            assertEquals("部门\n华东", dept.getText());
            assertEquals(XWPFTableCell.XWPFVertAlign.TOP, dept.getVerticalAlignment());
            assertEquals("宋体", dept.getParagraphs().get(0).getRuns().get(0).getFontFamily(XWPFRun.FontCharRange.eastAsia));
            assertEquals(10d, dept.getParagraphs().get(0).getRuns().get(0).getFontSizeAsDouble().doubleValue()); // 没有 fs 时同 PDF 为 10 号
            CTTcBorders borders = dept.getCTTc().getTcPr().getTcBorders();
            assertEquals(STBorder.SINGLE, borders.getTop().getVal());
            assertEquals("FF0000", borders.getLeft().xgetColor().getStringValue());
            assertEquals(STBorder.NIL, row1.getCell(1).getCTTc().getTcPr().getTcBorders().getTop().getVal());
            assertEquals("1,234.50", row1.getCell(1).getText());
            assertEquals(ParagraphAlignment.RIGHT, row1.getCell(1).getParagraphs().get(0).getAlignment());
            assertEquals("2,469.00", row1.getCell(2).getText());

            // 4. A3:A4 跨行：第 3 行是起始格，第 4 行是续格且没有内容
            XWPFTableCell restart = table.getRow(2).getCell(0);
            XWPFTableCell continued = table.getRow(3).getCell(0);
            assertEquals(STMerge.RESTART, restart.getCTTc().getTcPr().getVMerge().getVal());
            assertEquals("跨行", restart.getText());
            assertEquals(STMerge.CONTINUE, continued.getCTTc().getTcPr().getVMerge().getVal());
            assertEquals("", continued.getText());

            // 5. 富文本：各段保留自己的字体
            List<XWPFRun> runs = table.getRow(2).getCell(1).getParagraphs().get(0).getRuns();
            assertEquals(2, runs.size());
            assertEquals("红", runs.get(0).text());
            assertEquals("FF0000", runs.get(0).getColor());
            assertEquals("黑", runs.get(1).text());
            assertTrue(runs.get(1).isBold());

            // 6. 纸张：A4 纵向，页边距 36 磅
            CTSectPr sectPr = document.getDocument().getBody().getSectPr();
            assertEquals(11906, twips(sectPr.getPgSz().getW()));
            assertEquals(16838, twips(sectPr.getPgSz().getH()));
            assertFalse(sectPr.getPgSz().isSetOrient());
            assertEquals(720, twips(sectPr.getPgMar().getLeft()));
        }
    }

    @Test
    public void testWrite_landscape_wideColumnsScaledToPageWidth() throws IOException {
        // 20 列各 200 像素，超过 A4 横向的可用宽度，按比例缩到一页宽
        StringBuilder columnLen = new StringBuilder();
        StringBuilder cells = new StringBuilder();
        for (int c = 0; c < 20; c++) {
            columnLen.append(c == 0 ? "" : ",").append("\"").append(c).append("\":200");
            cells.append(c == 0 ? "" : ",").append("{\"r\":0,\"c\":").append(c).append(",\"v\":{\"v\":\"列").append(c).append("\"}}");
        }
        String json = "[{\"name\":\"宽表\",\"ajViewConfig\":{\"pageOrientation\":\"landscape\"},\"config\":{\"columnlen\":{"
                + columnLen + "}},\"celldata\":[" + cells + "]}]";

        try (XWPFDocument document = toDocx(parse(json))) {
            CTPageSz pageSize = document.getDocument().getBody().getSectPr().getPgSz();
            assertEquals(STPageOrientation.LANDSCAPE, pageSize.getOrient());
            assertEquals(16838, twips(pageSize.getW()));
            assertEquals(11906, twips(pageSize.getH()));
            XWPFTable table = document.getTables().get(0);
            long width = twips(table.getCTTbl().getTblPr().getTblW().getW());
            assertTrue(width <= 16838 - 2 * 720, String.valueOf(width));
            assertTrue(width > 16838 - 2 * 720 - 20, String.valueOf(width));
            assertEquals(20, table.getRow(0).getTableCells().size());
            assertEquals("列19", table.getRow(0).getCell(19).getText());
        }
    }

    @Test
    public void testWrite_image_floatingInAnchorCell_withCrop() throws IOException {
        // PNG 原图 40×20，裁剪后显示 20×10：可见区域左上角 left 84 + 10 落在 B 列（74 起）内，top 25 + 5 落在第 2 行（20 起）内
        String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(png(40, 20));
        String json = "[{\"name\":\"图片\",\"celldata\":[{\"r\":0,\"c\":0,\"v\":{\"v\":\"标题\",\"m\":\"标题\"}}],\"images\":{\"img\":"
                + "{\"type\":\"3\",\"src\":\"" + dataUrl + "\",\"default\":{\"left\":84,\"top\":25,\"width\":40,\"height\":20},"
                + "\"crop\":{\"width\":20,\"height\":10,\"offsetLeft\":10,\"offsetTop\":5}}}}]";

        try (XWPFDocument document = toDocx(parse(json))) {
            // 1. 图片在文档里，表格范围扩到图片覆盖的单元格
            assertEquals(1, document.getAllPictures().size());
            assertEquals(PictureType.PNG, document.getAllPictures().get(0).getPictureTypeEnum());
            XWPFTable table = document.getTables().get(0);
            assertTrue(table.getNumberOfRows() >= 2);
            assertTrue(table.getRow(1).getTableCells().size() >= 2);
            // 2. 浮动在 B2 里：相对单元格定位、大小为可见区域、裁剪比例保留
            XWPFRun run = table.getRow(1).getCell(1).getParagraphs().get(0).getRuns().get(0);
            CTDrawing drawing = run.getCTR().getDrawingArray(0);
            assertEquals(0, drawing.sizeOfInlineArray());
            CTAnchor anchor = drawing.getAnchorArray(0);
            assertTrue(anchor.getLayoutInCell());
            assertTrue(anchor.isSetWrapNone());
            assertTrue(anchor.getPositionH().getPosOffset() > 0);
            assertTrue(anchor.getPositionV().getPosOffset() > 0);
            assertEquals(20L * Units.EMU_PER_PIXEL, anchor.getExtent().getCx());
            assertEquals(10L * Units.EMU_PER_PIXEL, anchor.getExtent().getCy());
            assertEquals(1, run.getEmbeddedPictures().size());
            assertEquals(25_000, run.getEmbeddedPictures().get(0).getCTPicture().getBlipFill().getSrcRect().getL());
        }
    }

    @Test
    public void testWrite_emptyWorkbook_blankA4() throws IOException {
        try (XWPFDocument document = toDocx(Collections.emptyList())) {
            assertTrue(document.getTables().isEmpty());
            assertEquals(11906, twips(document.getDocument().getBody().getSectPr().getPgSz().getW()));
        }
    }

    private static long twips(Object value) {
        return Long.parseLong(String.valueOf(value));
    }

    private static byte[] png(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

}
