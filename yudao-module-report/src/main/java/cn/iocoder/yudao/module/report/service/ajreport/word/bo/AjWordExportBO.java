package cn.iocoder.yudao.module.report.service.ajreport.word.bo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AJ Word 报表导出的文件 BO，同 {@link cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO}
 *
 * @author 芋道源码
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjWordExportBO {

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
