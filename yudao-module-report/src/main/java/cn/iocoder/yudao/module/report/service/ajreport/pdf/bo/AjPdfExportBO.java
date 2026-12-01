package cn.iocoder.yudao.module.report.service.ajreport.pdf.bo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AJ PDF 报表导出的文件 BO，同 {@link cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO}
 *
 * @author 芋道源码
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjPdfExportBO {

    /**
     * 文件名
     */
    private String fileName;
    /**
     * 文件内容
     */
    private byte[] content;
    /**
     * 文件类型（Content-Type）
     */
    private String contentType;

}
