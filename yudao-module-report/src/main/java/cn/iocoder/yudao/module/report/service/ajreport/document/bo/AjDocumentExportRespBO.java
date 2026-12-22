package cn.iocoder.yudao.module.report.service.ajreport.document.bo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AJ 数据报表导出、打印的结果：文件内容和文件名
 *
 * @author 芋道源码
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjDocumentExportRespBO {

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
     *
     * 枚举 {@link cn.iocoder.yudao.framework.common.enums.ContentTypeEnum} 的 type
     */
    private String contentType;

}
