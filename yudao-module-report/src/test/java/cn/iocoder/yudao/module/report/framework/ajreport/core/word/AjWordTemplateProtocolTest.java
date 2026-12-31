package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import cn.hutool.core.io.resource.ResourceUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.xmlbeans.XmlObject;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTc;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures.writeSample;
import static org.junit.jupiter.api.Assertions.*;

// TODO @AI：对应的哪个类的测试？还是纯粹的测试噢？
// 答（待确认）：没有单一被测类，是 yudao-univer Word 模板协议的黄金样本测试，每个样本都串起 AjWordSnapshotFiller 填数 +
// AjWordDocxWriter 导出再读回 docx 断言。若要按「一个类一个 Test」，可并入 AjWordDocxWriterTest 作 @Nested ProtocolTest
// （同 AjExcelChartUtilTest 的处理），本轮未动
/**
 * yudao-univer 公开的 Word 模板协议黄金样本（ajreport/word/word-template-protocol-v1.json，原样复制自
 * yudao-univer packages/docs/fixtures，1.6.211）：按 expectedAssertions 校验 {@link AjWordSnapshotFiller} 填数、
 * {@link AjWordDocxWriter} 导出的真实 docx 的表格行、单元格文字与 w:tblHeader
 *
 * 样本的 data 是 yudao-univer 的通用 runtime 输入，AJ 的数据是「数据集编码 → 数据行（对象）列表」，按宿主现有的等价方式传入：
 * 数组原样作为数据行；对象作为只有一行的数据集（正文 ${contract.no} 取第一行，同 yudao-univer 按对象路径取值）；
 * 字符串等根级标量不是数据集，不传入，单独记录（AJ 不支持根级标量字段，正文里的 ${字段} 原样保留）
 *
 * @author HUIHUI
 */
public class AjWordTemplateProtocolTest {

    /**
     * XPath 使用的 Word 命名空间声明
     */
    private static final String W = "declare namespace w='http://schemas.openxmlformats.org/wordprocessingml/2006/main' ";

    /**
     * 根级标量字段：AJ 没有对应的数据集，正文里原样保留的占位符，key 为样本编号
     */
    private static final Map<String, String> ROOT_SCALAR_BODY = Collections.singletonMap(
            "explicit-listkey-zero-rows-remove", "备注：${remark}");

    @TestFactory
    public List<DynamicTest> testGoldenCases() {
        JSONObject fixture = JSON.parseObject(ResourceUtil.readUtf8Str("ajreport/word/word-template-protocol-v1.json"));
        assertEquals("yudao-word-template-protocol", fixture.getString("protocol"));
        List<DynamicTest> tests = new ArrayList<>();
        for (Object item : fixture.getJSONArray("cases")) {
            final JSONObject testCase = (JSONObject) item;
            tests.add(DynamicTest.dynamicTest(testCase.getString("id"), () -> assertCase(testCase)));
        }
        assertEquals(7, tests.size());
        return tests;
    }

    private static void assertCase(JSONObject testCase) throws Exception {
        // 准备参数：样本数据按 AJ 的数据集传入，根级标量单独记录
        String id = testCase.getString("id");
        JSONObject expected = testCase.getJSONObject("expectedAssertions");
        Map<String, List<JSONObject>> data = new HashMap<>();
        Set<String> rootScalars = new TreeSet<>();
        for (Map.Entry<String, Object> entry : testCase.getJSONObject("data").entrySet()) {
            if (entry.getValue() instanceof JSONArray) {
                data.put(entry.getKey(), ((JSONArray) entry.getValue()).toJavaList(JSONObject.class));
            } else if (entry.getValue() instanceof JSONObject) {
                data.put(entry.getKey(), Collections.singletonList((JSONObject) entry.getValue()));
            } else {
                rootScalars.add(entry.getKey());
            }
        }
        assertEquals(ROOT_SCALAR_BODY.containsKey(id) ? Collections.singleton("remark") : Collections.emptySet(), rootScalars);

        // 调用：填数、导出 docx
        JSONObject filled = AjWordSnapshotFiller.fill(JSON.parseObject(testCase.getJSONObject("inputSnapshot").toJSONString()), data);
        byte[] docx = AjWordDocxWriter.write(filled, null);
        writeSample("protocol-" + id + ".json", filled.toJSONString());
        writeSample("protocol-" + id + ".docx", docx);

        // 断言：快照的表格行数、第一行的跨页重复表头标记；段落与 \r 一一对应
        JSONArray tableRows = filled.getJSONObject("tableSource").getJSONObject(expected.getString("tableId")).getJSONArray("tableRows");
        assertEquals(expected.getIntValue("tableRowCount"), tableRows.size(), id);
        assertEquals(expected.getIntValue("firstRowRepeatHeaderFlag"), tableRows.getJSONObject(0).getIntValue("repeatHeaderRow"), id);
        String stream = filled.getJSONObject("body").getString("dataStream");
        assertEquals(stream.length() - stream.replace("\r", "").length(), filled.getJSONObject("body").getJSONArray("paragraphs").size(), id);

        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            // 断言：docx 只有一个表格，行、单元格文字同 cellTexts
            assertEquals(1, document.getTables().size(), id);
            XWPFTable table = document.getTables().get(0);
            List<List<String>> cellTexts = new ArrayList<>();
            List<Integer> headerRows = new ArrayList<>();
            for (int r = 0; r < table.getRows().size(); r++) {
                XWPFTableRow row = table.getRows().get(r);
                List<String> cells = new ArrayList<>();
                for (CTTc cell : row.getCtRow().getTcList()) {
                    cells.add(text(cell));
                }
                cellTexts.add(cells);
                if (hasTblHeader(row.getCtRow())) {
                    headerRows.add(r);
                }
            }
            assertEquals(JSON.toJSONString(expected.getJSONArray("cellTexts")), JSON.toJSONString(cellTexts), id);
            // 断言：w:tblHeader 只在表头行（明细行上面的行，明细行是第一行时没有）
            assertEquals(expected.getBooleanValue("docxHasTblHeader") ? Collections.singletonList(0) : Collections.emptyList(),
                    headerRows, id);

            // 断言：表格外的段落同 yudao-univer 的结果；根级标量字段原样保留
            List<String> paragraphs = new ArrayList<>();
            for (XWPFParagraph paragraph : document.getParagraphs()) {
                paragraphs.add(text(paragraph.getCTP()));
            }
            List<String> expectedParagraphs = bodyParagraphs(testCase.getJSONObject("expectedSnapshot"));
            if (ROOT_SCALAR_BODY.containsKey(id)) {
                assertTrue(expectedParagraphs.remove("备注：无明细附件"), id);
                assertTrue(paragraphs.remove(ROOT_SCALAR_BODY.get(id)), id + " " + paragraphs);
            }
            assertEquals(expectedParagraphs, paragraphs, id);
        }
    }

    /**
     * 期望快照里表格外的段落文字（去掉 SDT 区间外的控制字符），同 docx 的 w:body/w:p
     */
    private static List<String> bodyParagraphs(JSONObject snapshot) {
        String stream = snapshot.getJSONObject("body").getString("dataStream");
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;
        for (int i = 0; i < stream.length(); i++) {
            char c = stream.charAt(i);
            if (c == AjWordDocBody.TABLE_START) {
                depth++;
            } else if (c == AjWordDocBody.TABLE_END) {
                depth--;
            } else if (depth == 0 && c == AjWordDocBody.PARAGRAPH) {
                result.add(current.toString());
                current.setLength(0);
            } else if (depth == 0 && c >= ' ') {
                current.append(c);
            }
        }
        return result;
    }

    private static String text(XmlObject element) {
        StringBuilder sb = new StringBuilder();
        for (XmlObject t : element.selectPath(W + ".//w:t")) {
            sb.append(((org.openxmlformats.schemas.wordprocessingml.x2006.main.CTText) t).getStringValue());
        }
        return sb.toString();
    }

    private static boolean hasTblHeader(CTRow row) {
        return row.getTrPr() != null && row.getTrPr().selectPath(W + "./w:tblHeader").length > 0;
    }

}
