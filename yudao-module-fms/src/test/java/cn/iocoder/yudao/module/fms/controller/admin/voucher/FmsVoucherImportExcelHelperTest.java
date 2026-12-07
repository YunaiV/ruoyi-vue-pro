package cn.iocoder.yudao.module.fms.controller.admin.voucher;

import cn.iocoder.yudao.module.fms.controller.admin.voucher.vo.FmsVoucherImportExcelVO;
import cn.iocoder.yudao.module.fms.controller.admin.voucher.vo.FmsVoucherImportTemplateVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsAuxiliaryTypeDO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsVoucherWordDO;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link FmsVoucherImportExcelHelper} 的单元测试类
 *
 * @author 芋道源码
 */
public class FmsVoucherImportExcelHelperTest {

    /**
     * 写成数值单元格的列，其余列写成文本单元格
     */
    private static final Set<String> NUMERIC_HEADERS = new HashSet<>(Arrays.asList(
            "凭证号", "附件数", "借方金额", "数量"));

    @Test
    public void testRead() throws IOException {
        // 准备参数：一行导入数据，各列取不同的值，「客户」是辅助核算类别的动态列
        Map<String, String> sourceValues = new LinkedHashMap<>();
        sourceValues.put("日期", "2026-08-15");
        sourceValues.put("凭证字", "记");
        sourceValues.put("凭证号", "3");
        sourceValues.put("附件数", "2");
        sourceValues.put("摘要", "支付办公费");
        sourceValues.put("科目编码", "660201");
        sourceValues.put("科目名称", "办公费");
        sourceValues.put("借方金额", "1234.5");
        sourceValues.put("贷方金额", "67.89");
        sourceValues.put("客户", "KH001");
        sourceValues.put("数量", "2.5");
        sourceValues.put("单价", "493.8");
        // 准备参数：用导入模板生成工作簿，再把示例行换成这行数据
        List<FmsAuxiliaryTypeDO> auxiliaryTypes = Collections.singletonList(
                new FmsAuxiliaryTypeDO().setId(31L).setName("客户"));
        byte[] template = FmsVoucherImportExcelHelper.writeTemplate(new FmsVoucherImportTemplateVO(
                Collections.singletonList(new FmsVoucherWordDO().setName("记")), Collections.emptyList(),
                auxiliaryTypes, Collections.emptyList()));
        MockMultipartFile file = new MockMultipartFile("file", writeDataRow(template, sourceValues));

        // 调用
        List<FmsVoucherImportExcelVO> rows = FmsVoucherImportExcelHelper.read(file, auxiliaryTypes);
        // 断言：固定列
        assertEquals(1, rows.size());
        FmsVoucherImportExcelVO row = rows.get(0);
        assertEquals(2, row.getRowNumber());
        assertEquals(LocalDateTime.of(2026, 8, 15, 0, 0), row.getVoucherTime());
        assertEquals("记", row.getVoucherWordName());
        assertEquals(3, row.getVoucherNumber());
        assertEquals(2, row.getAttachmentCount());
        assertEquals("支付办公费", row.getDigest());
        assertEquals("660201", row.getSubjectCode());
        assertEquals("办公费", row.getSubjectName());
        assertEquals(new BigDecimal("1234.5"), row.getDebitAmount());
        assertEquals(new BigDecimal("67.89"), row.getCreditAmount());
        assertEquals(new BigDecimal("2.5"), row.getQuantity());
        assertEquals(new BigDecimal("493.8"), row.getUnitPrice());
        // 断言：辅助核算动态列和原始单元格文本
        assertEquals(Collections.singletonMap(31L, "KH001"), row.getAuxiliaryCodes());
        assertEquals(sourceValues, row.getSourceValues());
    }

    /**
     * 把模板的示例行换成一行数据，按表头名称找列
     */
    private static byte[] writeDataRow(byte[] template, Map<String, String> values) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(template));
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.getSheetAt(0);
            Row dataRow = sheet.createRow(1);
            for (Cell headerCell : sheet.getRow(0)) {
                String header = headerCell.getStringCellValue();
                Cell cell = dataRow.createCell(headerCell.getColumnIndex());
                if (NUMERIC_HEADERS.contains(header)) {
                    cell.setCellValue(Double.parseDouble(values.get(header)));
                } else {
                    cell.setCellValue(values.get(header));
                }
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

}
