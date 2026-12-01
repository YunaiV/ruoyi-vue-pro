package cn.iocoder.yudao.module.report.service.ajreport.pdf;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.pdf.AjPdfDO;
import cn.iocoder.yudao.module.report.service.ajreport.pdf.bo.AjPdfExportBO;

/**
 * AJ PDF 报表（套打）Service 接口
 *
 * @author 芋道源码
 */
public interface AjPdfService {

    /**
     * 按报表编码读取 PDF 报表内容；不校验报表类型、不做权限判断，由调用方负责
     *
     * @param reportCode 报表编码
     * @return 内容；还没保存过内容时返回 null
     */
    AjPdfDO getPdf(String reportCode);

    /**
     * 保存 PDF 报表内容：按 reportCode 新增或更新，规则同 Word
     *
     * 保存前锁定报表行，并校验报表存在、类型是 PDF、编号与详情返回的一致（报表删除后同编码重建时拒绝旧设计器）；
     * 带版本号做乐观锁：首次保存版本号为空，之后必须带回详情里的版本号
     *
     * @param reqVO 请求
     * @return 保存后的版本号，设计器用它继续保存
     */
    Integer savePdf(AjPdfSaveReqVO reqVO);

    /**
     * 删除报表的 PDF 内容（逻辑删除），删除报表时调用
     *
     * @param reportCode 报表编码
     */
    void deletePdfByReportCode(String reportCode);

    /**
     * 复制 PDF 内容到新报表，复制报表时调用；编号、版本号、审计字段由新增重新生成
     *
     * @param sourceReportCode 源报表编码
     * @param targetReportCode 新报表编码
     */
    void copyPdf(String sourceReportCode, String targetReportCode);

    /**
     * 预览 PDF 报表：读取库里保存的快照，只保留实际输出的页面、元素，把数据集数据填进去，再用同一份快照生成 PDF
     *
     * 数据集只取输出的元素引用、且 set_codes 登记过的；查询参数为库里保存的，请求带了的按参数覆盖。取数一次，不重复取数
     *
     * @param reqVO 请求：报表编码、查询参数
     * @return 预览结果：content 为填好数据的快照，pdfData 为同次生成的 PDF（base64，只随响应返回、不入库），setParam 为本次实际使用的查询参数
     */
    AjPdfRespVO previewPdf(AjPdfPreviewReqVO reqVO);

    /**
     * 导出 PDF 报表：同预览填好数据，再用 PDFBox 在底图上叠加业务元素生成 PDF，文件名为报表编码
     *
     * @param reqVO 请求：报表编码、查询参数
     * @return PDF 文件
     */
    AjPdfExportBO exportPdf(AjPdfPreviewReqVO reqVO);

    /**
     * 导入 PDF：用 PDFBox 转成 PDF 快照（原 PDF 去掉活动内容后作为底图），同时给出去掉、改动的内容；只做转换，不保存
     *
     * @param content  PDF 文件内容
     * @param fileName 文件名；可为 null
     * @return 快照与提示
     */
    AjPdfImportRespVO importPdf(byte[] content, String fileName);

    /**
     * 匿名分享预览：同 {@link #previewPdf(AjPdfPreviewReqVO)}，按匿名分享取数（数据集只接受声明的参数）
     *
     * @param reportCode 报表编码，取自分享记录
     * @param setParam   查询参数，可为 null
     * @return 预览结果：只有报表名称、类型与生成的 PDF（pdfData），不含快照、查询参数
     */
    AjPdfRespVO previewPdfForShare(String reportCode, String setParam);

    /**
     * 匿名分享导出：同 {@link #exportPdf(AjPdfPreviewReqVO)}，按匿名分享取数
     *
     * @param reportCode 报表编码，取自分享记录
     * @param setParam   查询参数，可为 null
     * @return PDF 文件
     */
    AjPdfExportBO exportPdfForShare(String reportCode, String setParam);

}
