package cn.iocoder.yudao.module.report.service.ajreport.document;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportRespBO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AJ 数据报表（Excel、Word、PDF）Service 接口
 *
 * @author 芋道源码
 */
public interface AjDocumentService {

    // ========== 基本信息 ==========

    /**
     * 新增数据报表：只有基本信息、可见范围，设计内容在设计器里保存
     *
     * @param createReqVO 创建信息，类型只能是 Excel、Word、PDF
     * @return 报表编号
     */
    Long createDocument(@Valid AjReportSaveReqVO createReqVO);

    /**
     * 更新数据报表的基本信息、可见范围：必须带版本号，编码、类型不可修改
     *
     * @param updateReqVO 更新信息
     */
    void updateDocument(@Valid AjReportSaveReqVO updateReqVO);

    /**
     * 删除数据报表：逻辑删除，同时撤销它的全部分享
     *
     * @param id 报表编号
     */
    void deleteDocument(Long id);

    /**
     * 批量删除数据报表：逐张校验、删除
     *
     * @param ids 报表编号数组
     */
    void deleteDocumentList(List<Long> ids);

    /**
     * 复制数据报表：基本信息、可见范围、设计内容一起复制，分享不复制
     *
     * @param copyReqVO 源报表编号，新的名称、编码
     * @return 新报表的编号
     */
    Long copyDocument(@Valid AjReportCopyReqVO copyReqVO);

    /**
     * 查询数据报表的基本信息、可见范围，不含设计内容；校验可见范围
     *
     * @param id 报表编号
     * @return 报表；不存在返回 null
     */
    AjReportRespVO getDocument(Long id);

    /**
     * 查询数据报表分页：不按可见范围过滤，只含列表展示的字段
     *
     * @param pageReqVO 分页查询
     * @return 数据报表分页
     */
    PageResult<AjReportRespVO> getDocumentPage(AjReportPageReqVO pageReqVO);

    // ========== 设计、预览、导入、导出、打印 ==========

    /**
     * 查询数据报表的设计内容（设计器、查看器用）：始终带报表编号、类型和版本号；还没保存过内容时内容、数据集为空
     *
     * @param reportCode 报表编码
     * @return 设计内容；报表不存在、不是数据报表时返回 null
     */
    AjDocumentDesignRespVO getDocumentDesign(String reportCode);

    /**
     * 保存数据报表的设计内容：核对报表编号与设计器打开时的一致，内容按库里报表的类型校验，按版本号条件更新
     *
     * @param reqVO 设计内容，带打开设计器时的报表编号、版本号
     * @return 保存后的版本号，设计器下次保存时带回
     */
    Integer designDocument(AjDocumentDesignReqVO reqVO);

    /**
     * 预览数据报表：用数据集填充已保存的设计内容
     *
     * @param reqVO 报表编码、查询参数
     * @return 填好数据的内容；PDF 报表由浏览器按返回的快照生成 PDF
     */
    AjDocumentDesignRespVO previewDocument(AjDocumentPreviewReqVO reqVO);

    /**
     * 导入文件：只把文件转成指定类型的快照返回，不写库、不指定目标报表
     *
     * @param type     要转成哪种报表的内容，只能是 Excel、Word、PDF，见 AjReportTypeEnum
     * @param content  文件内容
     * @param fileName 文件名，可为空
     * @return 转换后的快照
     */
    AjDocumentImportRespVO importDocument(String type, byte[] content, String fileName);

    /**
     * 导出数据报表：内容同预览。导出的文件格式（reqVO 的 exportType）与报表类型是两回事：
     * Excel 报表可以导出 xlsx、PDF、docx，Word、PDF 报表只导出本格式
     *
     * @param reqVO 报表编码、查询参数、导出格式
     * @return 导出的文件
     */
    AjDocumentExportRespBO exportDocument(AjDocumentPreviewReqVO reqVO);

    /**
     * 打印数据报表：把填好数据的内容排版成浏览器里直接打开的 PDF；目前只有 Word 报表支持
     *
     * @param reqVO 报表编码、查询参数
     * @return 打印用的 PDF 文件
     */
    AjDocumentExportRespBO printDocument(AjDocumentPreviewReqVO reqVO);

    // ========== 匿名分享 ==========

    /**
     * 匿名分享查询数据报表：Excel 带工作簿模板，Word、PDF 只有报表名称、类型
     *
     * @param reportId 报表编号，取自调用方校验分享令牌时确认的那张报表
     * @param type     报表类型，见 AjReportTypeEnum
     * @return 报表已不存在、还没保存过内容时返回 null
     */
    AjDocumentDesignRespVO getDocumentForShare(Long reportId, String type);

    /**
     * 匿名分享预览数据报表：同 {@link #previewDocument(AjDocumentPreviewReqVO)}，按匿名取数
     *
     * @param reportId 报表编号，取自调用方校验分享令牌时确认的那张报表
     * @param type     报表类型，见 AjReportTypeEnum
     * @param setParam 查询参数，可为空
     * @return 填好数据的内容
     */
    AjDocumentDesignRespVO previewDocumentForShare(Long reportId, String type, String setParam);

    /**
     * 匿名分享导出数据报表：同 {@link #exportDocument(AjDocumentPreviewReqVO)}，按匿名取数
     *
     * @param reportId   报表编号，取自调用方校验分享令牌时确认的那张报表
     * @param type       报表类型，见 AjReportTypeEnum
     * @param setParam   查询参数，可为空
     * @param exportType 导出的文件格式；只导出本格式的类型可不传
     * @return 导出的文件
     */
    AjDocumentExportRespBO exportDocumentForShare(Long reportId, String type, String setParam, String exportType);

    /**
     * 匿名分享打印数据报表：同 {@link #printDocument(AjDocumentPreviewReqVO)}，按匿名取数
     *
     * @param reportId 报表编号，取自调用方校验分享令牌时确认的那张报表
     * @param type     报表类型，见 AjReportTypeEnum
     * @param setParam 查询参数，可为空
     * @return 打印用的 PDF 文件
     */
    AjDocumentExportRespBO printDocumentForShare(Long reportId, String type, String setParam);

}
