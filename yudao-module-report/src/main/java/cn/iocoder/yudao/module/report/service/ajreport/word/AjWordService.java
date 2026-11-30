package cn.iocoder.yudao.module.report.service.ajreport.word;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import cn.iocoder.yudao.module.report.service.ajreport.word.bo.AjWordExportBO;

/**
 * AJ Word 报表 Service 接口
 *
 * @author 芋道源码
 */
public interface AjWordService {

    /**
     * 按报表编码读取 Word 报表内容；不校验报表类型、不做权限判断，由调用方负责
     *
     * @param reportCode 报表编码
     * @return 内容；还没保存过内容时返回 null
     */
    AjWordDO getWord(String reportCode);

    /**
     * 保存 Word 报表内容：按 reportCode 新增或更新
     *
     * 保存前锁定报表行，并校验报表存在、类型是 Word、编号与详情返回的一致（报表删除后同编码重建时拒绝旧设计器）；
     * 带版本号做乐观锁：首次保存版本号为空，之后必须带回详情里的版本号
     *
     * @param reqVO 请求
     * @return 保存后的版本号，设计器用它继续保存
     */
    Integer saveWord(AjWordSaveReqVO reqVO);

    /**
     * 删除报表的 Word 内容（逻辑删除），删除报表时调用
     *
     * @param reportCode 报表编码
     */
    void deleteWordByReportCode(String reportCode);

    /**
     * 复制 Word 内容到新报表，复制报表时调用；编号、版本号、审计字段由新增重新生成
     *
     * @param sourceReportCode 源报表编码
     * @param targetReportCode 新报表编码
     */
    void copyWord(String sourceReportCode, String targetReportCode);

    /**
     * 预览 Word 报表：读取库里保存的文档，把数据集数据填进去，返回填好数据的 Univer 文档快照
     *
     * 数据集只取文档引用、且 set_codes 登记过的；查询参数为库里保存的，请求带了的按参数覆盖。导出用同一份快照写出 docx
     *
     * @param reqVO 请求：报表编码、查询参数
     * @return 预览结果：content 为填好数据的快照，setParam 为本次实际使用的查询参数
     */
    AjWordRespVO previewWord(AjWordPreviewReqVO reqVO);

    /**
     * 导出 Word 报表：同预览填好数据，再用 POI 写成 docx，文件名为报表编码
     *
     * @param reqVO 请求：报表编码、查询参数
     * @return 文件
     */
    AjWordExportBO exportWord(AjWordPreviewReqVO reqVO);

    /**
     * 打印 Word 报表：同预览填好数据，再用 PDFBox 排版成 PDF（中文字体同 Excel 导出 PDF），文件名为报表编码
     *
     * @param reqVO 请求：报表编码、查询参数
     * @return PDF 文件
     */
    AjWordExportBO printWord(AjWordPreviewReqVO reqVO);

    /**
     * 导入 docx：用 POI 转成 Univer 文档快照，同时给出不保留、降级的元素；只做转换，不保存
     *
     * @param content  docx 文件内容
     * @param fileName 文件名，作为文档标题；可为 null
     * @return 快照与清单
     */
    AjWordImportRespVO importWord(byte[] content, String fileName);

    /**
     * 匿名分享预览：同 {@link #previewWord(AjWordPreviewReqVO)}，按匿名分享取数（数据集只接受声明的参数）
     *
     * @param reportCode 报表编码，取自分享记录
     * @param setParam   查询参数，可为 null
     * @return 预览结果
     */
    AjWordRespVO previewWordForShare(String reportCode, String setParam);

    /**
     * 匿名分享导出：同 {@link #exportWord(AjWordPreviewReqVO)}，按匿名分享取数
     *
     * @param reportCode 报表编码，取自分享记录
     * @param setParam   查询参数，可为 null
     * @return 文件
     */
    AjWordExportBO exportWordForShare(String reportCode, String setParam);

    /**
     * 匿名分享打印：同 {@link #printWord(AjWordPreviewReqVO)}，按匿名分享取数
     *
     * @param reportCode 报表编码，取自分享记录
     * @param setParam   查询参数，可为 null
     * @return PDF 文件
     */
    AjWordExportBO printWordForShare(String reportCode, String setParam);

}
