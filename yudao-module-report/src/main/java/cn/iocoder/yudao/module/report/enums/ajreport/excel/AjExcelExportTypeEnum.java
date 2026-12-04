package cn.iocoder.yudao.module.report.enums.ajreport.excel;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ Excel 报表的导出类型，取值是导出接口（含匿名分享）的 exportType 参数
 *
 * 与 AJ-Report 的差异：源的 ExportTypeEnum 取 gaea_template_excel、gaea_template_pdf，这里改为 excel、pdf、word，
 * 旧取值不再接受；word 是芋道新增，见 AjDocumentExcelHandler 类注释的差异 10
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjExcelExportTypeEnum implements ArrayValuable<String> {

    /**
     * xlsx
     */
    EXCEL("excel", "Excel"),
    /**
     * PDF，只转第一个工作表
     */
    PDF("pdf", "PDF"),
    /**
     * Word（docx），第一个工作表写成可编辑的表格
     */
    WORD("word", "Word");

    /**
     * 全部类型值
     */
    public static final String[] ARRAYS = Arrays.stream(values()).map(AjExcelExportTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static AjExcelExportTypeEnum of(String type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

}
