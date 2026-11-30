package cn.iocoder.yudao.module.report.service.ajreport.excel.bo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AJ Excel 报表导出的结果：文件内容和文件名
 *
 * @author 芋道源码
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjExcelExportBO {

    /**
     * 文件名，如 {reportCode}.xlsx、{reportCode}.pdf、{reportCode}.docx
     */
    private String fileName;
    /**
     * 文件内容
     */
    private byte[] content;
    /**
     * 文件的 Content-Type
     */
    private String contentType;

}
