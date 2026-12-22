package cn.iocoder.yudao.module.report.controller.admin.ajreport.share;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareDocumentRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePrintReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePrintRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.document.AjDocumentService;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportRespBO;
import cn.iocoder.yudao.module.report.service.ajreport.print.AjPrintService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessService;
import com.alibaba.fastjson2.JSONObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties.SHARE_TOKEN_HEADER_PLACEHOLDER;

/**
 * 匿名访问 - AJ 报表分享
 *
 * 不需要登录：先用分享编码（和分享码）换取访问令牌，再带着请求头访问（yudao.report.ajreport.share.token-header，默认 Aj-Share-Token）。
 * 匿名请求没有可信的租户：按库里的分享记录定位租户（不采用请求头的租户编号），校验租户可用后切换到该租户，
 * 在同一租户上下文里完成详情、分享码校验、取数、导出，结束后恢复调用方的上下文；任何校验失败统一返回「链接已失效」
 *
 * 数据报表（Excel、Word、PDF）共用 document 开头的四个匿名接口：先用 {@link AjShareAccessService#validateDocumentAccess(String)} 校验令牌，
 * 报表取校验时确认的那一行，按它的编号和类型取内容、分派处理，请求不带报表编码和类型；数据集和内容只用库里保存的，请求体只接受查询参数和导出类型。
 * 各类型公开的字段不同，由各类型的处理类决定：
 * Excel 的详情、预览都带工作簿（查看器用模板里的查看设置渲染查询条件）；
 * Word 的详情只返回报表名称、类型，不返回模板原文、查询参数，预览只返回填好数据的文档，打印返回在浏览器里直接打开的 PDF；
 * PDF（套打）的详情同 Word，预览只返回按渲染白名单组装的公开快照，不返回原快照、底图原文件，导出即 PDF 文件，不支持打印
 *
 * @author 芋道源码
 */
@Tag(name = "匿名访问 - AJ 报表分享")
@RestController
@RequestMapping("/report/aj/share-access")
@Validated
@PermitAll
@TenantIgnore
public class AjShareAccessController {

    @Resource
    private AjShareAccessService shareAccessService;
    @Resource
    private AjDocumentService documentService;
    @Resource
    private AjPrintService printService;

    @GetMapping("/get")
    @Operation(summary = "查询 AJ 分享基本信息", description = "只返回报表类型、报表名称、是否需要分享码")
    @Parameter(name = "code", description = "分享编码", required = true)
    public CommonResult<AjShareInfoRespVO> getShareInfo(@RequestParam("code") String code) {
        // 1. 按分享编码定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByShareCode(code);
        // 2. 切换到该租户，获得分享基本信息
        AjShareInfoRespVO info = TenantUtils.execute(tenantId, () -> shareAccessService.getShareInfo(code));
        return success(info);
    }

    @PostMapping("/verify")
    @Operation(summary = "校验 AJ 分享码，换取访问令牌", description = "输错次数过多会被锁定")
    public CommonResult<AjShareVerifyRespVO> verify(@Valid @RequestBody AjShareVerifyReqVO reqVO) {
        // 1. 按分享编码定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByShareCode(reqVO.getCode());
        // 2. 切换到该租户，校验分享码并签发访问令牌
        AjShareVerifyRespVO token = TenantUtils.execute(tenantId, () -> shareAccessService.verifyShare(reqVO));
        return success(token);
    }

    @GetMapping("/dashboard")
    @Operation(summary = "匿名查询 AJ 大屏详情", description = "形状同管理端的大屏详情")
    public CommonResult<AjDashboardDesignRespVO> getDashboard(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后获得大屏详情
        AjDashboardDesignRespVO dashboard = TenantUtils.execute(tenantId, () -> shareAccessService.getDashboard(accessToken));
        return success(dashboard);
    }

    @PostMapping("/dashboard-data")
    @Operation(summary = "匿名查询 AJ 大屏单个图层的数据", description = "数据集必须是该大屏已保存组件引用的数据集")
    public CommonResult<List<Map<String, Object>>> getDashboardData(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody AjDashboardGetDataReqVO reqVO) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后取数
        List<Map<String, Object>> data = TenantUtils.execute(tenantId,
                () -> shareAccessService.getDashboardData(accessToken, reqVO));
        return success(data);
    }

    @PostMapping("/dashboard-data-page")
    @Operation(summary = "匿名查询 AJ 大屏表格组件的数据分页",
            description = "只支持表格组件；数据集必须是该大屏已保存组件引用的数据集；contextData 带 pageNo、pageSize")
    public CommonResult<PageResult<Map<String, Object>>> getDashboardDataPage(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody AjDashboardGetDataReqVO reqVO) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后分页取数
        PageResult<Map<String, Object>> page = TenantUtils.execute(tenantId,
                () -> shareAccessService.getDashboardDataPage(accessToken, reqVO));
        return success(page);
    }

    @GetMapping("/document")
    @Operation(summary = "匿名查询 AJ 数据报表",
            description = "Excel 报表带工作簿模板、查询参数、数据集编码；Word、PDF 报表只返回报表名称、类型，不返回模板原文、查询参数；还没保存过内容时返回空")
    public CommonResult<AjShareDocumentRespVO> getDocument(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后获得数据报表
        AjDocumentDesignRespVO document = TenantUtils.execute(tenantId, () -> {
            AjReportDO report = shareAccessService.validateDocumentAccess(accessToken);
            return documentService.getDocumentForShare(report.getId(), report.getType());
        });
        return success(buildShareDocumentRespVO(document));
    }

    @PostMapping("/document-preview")
    @Operation(summary = "匿名预览 AJ 数据报表",
            description = "数据集与内容以库里保存的为准，请求体只接受查询参数。Excel 报表字段同匿名详情；Word 报表只返回填好数据的文档；"
                    + "PDF 报表只返回按渲染白名单组装的公开快照，由浏览器生成 PDF；模板表达不了公开快照时报错")
    public CommonResult<AjShareDocumentRespVO> previewDocument(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody(required = false) AjShareDocumentReqVO reqVO) {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后预览
        AjDocumentDesignRespVO preview = TenantUtils.execute(tenantId, () -> {
            AjReportDO report = shareAccessService.validateDocumentAccess(accessToken);
            return documentService.previewDocumentForShare(report.getId(), report.getType(), setParam);
        });
        return success(buildShareDocumentRespVO(preview));
    }

    @PostMapping("/document-export")
    @Operation(summary = "匿名导出 AJ 数据报表",
            description = "返回文件流，内容同匿名预览。Excel 报表按 exportType 导出 xlsx、PDF、Word（docx）；Word 报表导出 docx，PDF 报表导出 PDF")
    public void exportDocument(@RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
                               @Valid @RequestBody(required = false) AjShareDocumentReqVO reqVO, HttpServletResponse response) throws IOException {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        String exportType = reqVO == null ? null : reqVO.getExportType();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后导出
        AjDocumentExportRespBO file = TenantUtils.execute(tenantId, () -> {
            AjReportDO report = shareAccessService.validateDocumentAccess(accessToken);
            return documentService.exportDocumentForShare(report.getId(), report.getType(), setParam, exportType);
        });
        // 3. 写出文件
        ServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    @PostMapping("/document-print")
    @Operation(summary = "匿名打印 AJ 数据报表", description = "返回 PDF 文件流（inline），内容同匿名预览；校验、取数同匿名导出。目前只有 Word 报表支持")
    public void printDocument(@RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
                              @Valid @RequestBody(required = false) AjShareDocumentReqVO reqVO, HttpServletResponse response) throws IOException {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后排版 PDF
        AjDocumentExportRespBO file = TenantUtils.execute(tenantId, () -> {
            AjReportDO report = shareAccessService.validateDocumentAccess(accessToken);
            return documentService.printDocumentForShare(report.getId(), report.getType(), setParam);
        });
        // 3. 写出文件：浏览器直接打开，放进 iframe 打印
        ServletUtils.writeInline(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    @GetMapping("/print")
    @Operation(summary = "匿名查询 AJ 打印模板", description = "只读预览用：返回模板名称和保存的版式；不接收业务数据，不能编辑")
    public CommonResult<AjSharePrintRespVO> getPrint(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后获得打印模板
        AjSharePrintRespVO print = TenantUtils.execute(tenantId, () -> {
            AjPrintRespVO template = printService.getPrintForShare(validatePrintAccess(accessToken));
            if (template == null) {
                return null;
            }
            return new AjSharePrintRespVO().setReportName(template.getName())
                    .setReportType(AjReportTypeEnum.PRINT.getType()).setContent(template.getContent())
                    .setDataSetBound(StrUtil.isNotBlank(template.getSetCode()));
        });
        return success(print);
    }

    @PostMapping("/print-data")
    @Operation(summary = "匿名按打印模板关联的数据集取数", description = "数据集只取库里保存的关联，查询参数只取该数据集声明过的；没有关联数据集时返回空列表")
    public CommonResult<List<JSONObject>> getPrintData(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody(required = false) AjSharePrintReqVO reqVO) {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后取数
        return success(TenantUtils.execute(tenantId,
                () -> printService.getPrintDataForShare(validatePrintAccess(accessToken), setParam)));
    }

    /**
     * 转成匿名响应：只带可以公开的字段。PDF 报表只取报表名称、类型和公开快照（服务层已按渲染白名单组装），逐个字段赋值，
     * 不按同名字段拷贝：下游对象即使带了查询参数、数据集编码也不会传出去；其余按共用响应的字段拷贝
     */
    private static AjShareDocumentRespVO buildShareDocumentRespVO(AjDocumentDesignRespVO document) {
        if (document != null && AjReportTypeEnum.PDF.getType().equals(document.getReportType())) {
            return new AjShareDocumentRespVO().setReportName(document.getReportName())
                    .setReportType(document.getReportType()).setContent(document.getContent());
        }
        return BeanUtils.toBean(document, AjShareDocumentRespVO.class);
    }

    /**
     * 校验访问令牌对应的是一个有效的打印模板分享
     *
     * @return 校验时确认的报表编号：下游按它取内容，不使用请求里的任何编码，也不按分享记录里的编码再查
     */
    private Long validatePrintAccess(String accessToken) {
        return shareAccessService.validateAccess(accessToken, AjReportTypeEnum.PRINT.getType()).getId();
    }

}
