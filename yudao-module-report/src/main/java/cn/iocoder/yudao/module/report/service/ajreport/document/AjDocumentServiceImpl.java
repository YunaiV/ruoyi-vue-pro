package cn.iocoder.yudao.module.report.service.ajreport.document;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportRespBO;
import cn.iocoder.yudao.module.report.service.ajreport.document.handler.AjDocumentHandler;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ 数据报表（Excel、Word、PDF）Service 实现类
 *
 * 三种格式对外只有这一个入口，公共部分在本类：
 * 1. 基本信息的增删改查交给 AjReportService，类型限定为 Excel、Word、PDF
 * 2. 登录入口按编码找到报表后，先用元数据校验是数据报表、状态、可见范围，再按这一行的编号和类型取内容；
 *    没有设计权限的人只取登记过的数据集、只接受数据集声明的参数
 * 3. 保存核对请求里的报表编号（报表删除后同编码重建时，旧设计器被拒绝），再按版本号条件更新；与修改基本信息共用一个版本号
 * 4. 匿名分享由调用方校验令牌，按校验时确认的报表编号和类型取内容，不按编码再查：报表在校验之后被删除（哪怕同编码已重建）
 *    按链接失效处理；数据集只取登记过的，取数按匿名，返回的内容只含可以公开的部分
 * 类型相关的校验、展开、填数、导入导出在各类型的 {@link AjDocumentHandler} 里：有报表的入口按库里报表的类型找处理类，
 * 调用方不指定类型；只有导入（纯文件转换，没有目标报表）按传入的类型找
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjDocumentServiceImpl implements AjDocumentService {

    @Resource
    private AjReportService reportService;

    /**
     * 各类型的处理类：Excel、Word、PDF 各一个
     */
    @Resource
    private List<AjDocumentHandler> handlers;

    // ========== 基本信息 ==========

    @Override
    public Long createDocument(AjReportSaveReqVO createReqVO) {
        return reportService.createReport(createReqVO, AjReportTypeEnum.DOCUMENT_TYPES);
    }

    @Override
    public void updateDocument(AjReportSaveReqVO updateReqVO) {
        reportService.updateReport(updateReqVO, AjReportTypeEnum.DOCUMENT_TYPES);
    }

    @Override
    public void deleteDocument(Long id) {
        reportService.deleteReport(id, AjReportTypeEnum.DOCUMENT_TYPES);
    }

    @Override
    public void deleteDocumentList(List<Long> ids) {
        reportService.deleteReportList(ids, AjReportTypeEnum.DOCUMENT_TYPES);
    }

    @Override
    public Long copyDocument(AjReportCopyReqVO copyReqVO) {
        return reportService.copyReport(copyReqVO, AjReportTypeEnum.DOCUMENT_TYPES);
    }

    @Override
    public AjReportRespVO getDocument(Long id) {
        // 1. 只在数据报表里找：不存在、是大屏或打印模板时返回 null
        AjReportDO report = reportService.getReport(id, AjReportTypeEnum.DOCUMENT_TYPES);
        if (report == null) {
            return null;
        }
        // 2. 校验当前用户在可见范围内
        reportService.validateReportReadable(report);

        // 3. 返回基本信息、可见范围
        return BeanUtils.toBean(report, AjReportRespVO.class);
    }

    @Override
    public PageResult<AjReportRespVO> getDocumentPage(AjReportPageReqVO pageReqVO) {
        PageResult<AjReportDO> pageResult = reportService.getReportPage(pageReqVO, AjReportTypeEnum.DOCUMENT_TYPES);
        return BeanUtils.toBean(pageResult, AjReportRespVO.class);
    }

    // ========== 设计、预览、导入、导出、打印 ==========

    @Override
    public AjDocumentDesignRespVO getDocumentDesign(String reportCode) {
        // 1. 报表不存在、不是数据报表时返回 null；存在时校验状态、可见范围，再按编号和类型取内容
        AjReportDO meta = reportService.getReportByCode(reportCode);
        if (meta == null || !AjReportTypeEnum.DOCUMENT_TYPES.contains(meta.getType())) {
            return null;
        }
        reportService.validateReportViewable(meta);
        AjReportDO report = reportService.getReportWithContent(meta.getId(), meta.getType());
        if (report == null) {
            return null;
        }

        // 2. 始终带报表编号、类型和版本号，设计器保存时带回报表编号和版本号；还没保存过内容时内容、数据集为空
        return BeanUtils.toBean(report, AjDocumentDesignRespVO.class, respVO -> respVO.setReportId(report.getId())
                .setReportCode(report.getCode()).setReportName(report.getName()).setReportType(report.getType()));
    }

    @Override
    @LogRecord(type = AJ_DOCUMENT_TYPE, subType = AJ_DOCUMENT_DESIGN_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DOCUMENT_DESIGN_SUCCESS)
    public Integer designDocument(AjDocumentDesignReqVO reqVO) {
        // 1. 校验报表存在、是数据报表、编号与设计器打开时的一致、当前用户在可见范围内
        AjReportDO meta = getDocumentMeta(reqVO.getReportCode());
        if (ObjUtil.notEqual(meta.getId(), reqVO.getReportId())) { // 打开设计器后，报表被删除并同编码重建：旧页面带的是旧报表的编号；没带编号的同样拒绝
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        reportService.validateReportReadable(meta);
        // 2. 按库里报表的类型校验内容、查询参数，不看调用方是哪个设计器。校验强度同各类型原有的：Excel 认工作簿快照的格式标记，
        //    Word、PDF 只要求是严格 JSON 对象；页面另按设计详情返回的类型判断是不是本设计器的报表
        getHandler(meta.getType()).validateDesign(reqVO);

        // 3. 按版本号条件更新：版本号不一致时报冲突；成功时返回加一后的版本号，设计器下次保存带回
        Integer newVersion = reportService.updateReportContent(meta.getId(), meta.getType(), reqVO.getVersion(),
                new AjReportDO().setContent(reqVO.getContent()).setSetCodes(reqVO.getSetCodes()).setSetParam(reqVO.getSetParam()));

        // 4. 记录操作日志上下文
        LogRecordContext.putVariable("report", meta);
        return newVersion;
    }

    @Override
    public AjDocumentDesignRespVO previewDocument(AjDocumentPreviewReqVO reqVO) {
        // 1. 校验报表存在、是数据报表；没有设计权限的只能看开启的报表；当前用户在可见范围内
        AjReportDO meta = getDocumentMeta(reqVO.getReportCode());
        boolean design = reportService.validateReportViewable(meta);

        // 2. 按库里报表的类型填数：没有设计权限的只取登记过的数据集、只接受数据集声明的参数
        return getHandler(meta.getType()).preview(getDocumentContent(meta), reqVO.getSetParam(), !design, false);
    }

    @Override
    public AjDocumentImportRespVO importDocument(String type, byte[] content, String fileName) {
        return getHandler(type).importFile(content, fileName);
    }

    @Override
    @LogRecord(type = AJ_DOCUMENT_TYPE, subType = AJ_DOCUMENT_EXPORT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DOCUMENT_EXPORT_SUCCESS)
    public AjDocumentExportRespBO exportDocument(AjDocumentPreviewReqVO reqVO) {
        // 1. 校验报表存在、是数据报表；没有设计权限的只能看开启的报表；当前用户在可见范围内
        AjReportDO meta = getDocumentMeta(reqVO.getReportCode());
        boolean design = reportService.validateReportViewable(meta);

        // 2. 按库里报表的类型填数、生成文件：取数限制同预览
        AjDocumentExportRespBO file = getHandler(meta.getType()).export(getDocumentContent(meta), reqVO.getSetParam(),
                reqVO.getExportType(), !design, false);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", meta);
        LogRecordContext.putVariable("fileName", file.getFileName());
        return file;
    }

    @Override
    @LogRecord(type = AJ_DOCUMENT_TYPE, subType = AJ_DOCUMENT_PRINT_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_DOCUMENT_PRINT_SUCCESS)
    public AjDocumentExportRespBO printDocument(AjDocumentPreviewReqVO reqVO) {
        // 1. 校验报表存在、是数据报表；没有设计权限的只能看开启的报表；当前用户在可见范围内
        AjReportDO meta = getDocumentMeta(reqVO.getReportCode());
        boolean design = reportService.validateReportViewable(meta);

        // 2. 按库里报表的类型填数、排版成 PDF：取数限制同预览；不支持打印的类型由处理类报错
        AjDocumentExportRespBO file = getHandler(meta.getType()).print(getDocumentContent(meta), reqVO.getSetParam(), !design, false);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", meta);
        return file;
    }

    // ========== 匿名分享 ==========

    @Override
    public AjDocumentDesignRespVO getDocumentForShare(Long reportId, String type) {
        AjReportDO report = reportService.getReportWithContent(reportId, type);
        return report == null || report.getContent() == null ? null : getHandler(type).getShareDetail(report);
    }

    @Override
    public AjDocumentDesignRespVO previewDocumentForShare(Long reportId, String type, String setParam) {
        return getHandler(type).preview(getShareContent(reportId, type), setParam, true, true);
    }

    @Override
    public AjDocumentExportRespBO exportDocumentForShare(Long reportId, String type, String setParam, String exportType) {
        return getHandler(type).export(getShareContent(reportId, type), setParam, exportType, true, true);
    }

    @Override
    public AjDocumentExportRespBO printDocumentForShare(Long reportId, String type, String setParam) {
        return getHandler(type).print(getShareContent(reportId, type), setParam, true, true);
    }

    // ========== 公共：加载、校验、分派 ==========

    /**
     * 按编码取报表的元数据，并校验存在、是数据报表。只读元数据：大屏、打印模板的编码按不存在处理，不会去读它们的内容
     */
    private AjReportDO getDocumentMeta(String reportCode) {
        AjReportDO meta = reportService.getReportByCode(reportCode);
        if (meta == null || !AjReportTypeEnum.DOCUMENT_TYPES.contains(meta.getType())) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        return meta;
    }

    /**
     * 按已校验的那一行的编号和类型取内容：校验之后报表被删除（哪怕同编码已重建）就取不到，按报表不存在处理
     */
    private AjReportDO getDocumentContent(AjReportDO meta) {
        AjReportDO report = reportService.getReportWithContent(meta.getId(), meta.getType());
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        return report;
    }

    /**
     * 匿名分享按编号和类型取内容：报表已不存在时按链接失效处理
     */
    private AjReportDO getShareContent(Long reportId, String type) {
        AjReportDO report = reportService.getReportWithContent(reportId, type);
        if (report == null) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return report;
    }

    /**
     * 按报表类型找处理类：有报表的入口传的是库里报表的类型；导入传的是请求的类型，不是 Excel、Word、PDF 时报错
     */
    private AjDocumentHandler getHandler(String type) {
        AjDocumentHandler handler = CollUtil.findOne(handlers, item -> item.getType().equals(type));
        if (handler == null) {
            throw exception(AJ_REPORT_TYPE_NOT_SUPPORTED, type);
        }
        return handler;
    }

}
