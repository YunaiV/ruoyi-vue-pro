package cn.iocoder.yudao.module.report.controller.admin.ajreport.share;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareExcelRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePdfReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjSharePdfRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareWordReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareWordRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjServletUtils;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.pdf.AjPdfService;
import cn.iocoder.yudao.module.report.service.ajreport.pdf.bo.AjPdfExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessService;
import cn.iocoder.yudao.module.report.service.ajreport.word.AjWordService;
import cn.iocoder.yudao.module.report.service.ajreport.word.bo.AjWordExportBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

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
 * Excel 的三个匿名接口先用 {@link AjShareAccessService#validateAccess(String, String)} 校验令牌，
 * 报表编码取自分享记录；数据集和工作簿只用库里保存的，请求体只接受查询参数
 *
 * Word 的匿名接口同 Excel，差异：详情只返回报表名称、类型，不返回模板原文、查询参数；预览只返回填好数据的文档；
 * 打印（word-print）同导出，返回在浏览器里直接打开的 PDF
 *
 * PDF（套打）的匿名接口同 Word：详情只返回报表名称、类型；预览只返回服务端生成的 PDF（pdfData），不返回快照、底图原文件；
 * 导出（pdf-export）即 PDF 文件，没有单独的打印接口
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
    private AjExcelService excelService;
    @Resource
    private AjWordService wordService;
    @Resource
    private AjPdfService pdfService;
    @Resource
    private AjReportService reportService;

    @GetMapping("/get")
    @Operation(summary = "获得 AJ 分享基本信息", description = "只返回报表类型、报表名称、是否需要分享码")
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
        AjShareVerifyRespVO token = TenantUtils.execute(tenantId, () -> shareAccessService.verify(reqVO));
        return success(token);
    }

    @GetMapping("/dashboard")
    @Operation(summary = "匿名获得 AJ 大屏详情", description = "形状同管理端的大屏详情")
    public CommonResult<AjDashboardObjectVO> getDashboard(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后获得大屏详情
        AjDashboardObjectVO dashboard = TenantUtils.execute(tenantId, () -> shareAccessService.getDashboard(accessToken));
        return success(dashboard);
    }

    @PostMapping("/dashboard-data")
    @Operation(summary = "匿名获取 AJ 大屏单个图层的数据", description = "数据集必须是该大屏已保存组件引用的数据集")
    public CommonResult<List<Map<String, Object>>> getDashboardData(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @RequestBody AjDashboardChartReqVO reqVO) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后取数
        List<Map<String, Object>> data = TenantUtils.execute(tenantId,
                () -> shareAccessService.getDashboardData(accessToken, reqVO));
        return success(data);
    }

    @PostMapping("/dashboard-data-page")
    @Operation(summary = "匿名分页获取 AJ 大屏表格组件的数据",
            description = "只支持表格组件；数据集必须是该大屏已保存组件引用的数据集；contextData 带 pageNo、pageSize")
    public CommonResult<PageResult<Map<String, Object>>> getDashboardDataPage(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @RequestBody AjDashboardChartReqVO reqVO) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后分页取数
        PageResult<Map<String, Object>> page = TenantUtils.execute(tenantId,
                () -> shareAccessService.getDashboardDataPage(accessToken, reqVO));
        return success(page);
    }

    @GetMapping("/excel")
    @Operation(summary = "匿名获得 AJ Excel 报表", description = "字段同匿名预览：不含编号、版本号、审计字段")
    public CommonResult<AjShareExcelRespVO> getExcel(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后获得 Excel 报表
        AjShareExcelRespVO excel = TenantUtils.execute(tenantId, () -> {
            String reportCode = validateExcelAccess(accessToken);
            AjExcelDO excelDO = excelService.getExcel(reportCode);
            if (excelDO == null) {
                return null;
            }
            AjReportDO report = reportService.getReportByCode(reportCode);
            return BeanUtils.toBean(excelDO, AjShareExcelRespVO.class, respVO -> {
                if (report != null) {
                    respVO.setReportName(report.getName()).setReportType(report.getType());
                }
            });
        });
        return success(excel);
    }

    @PostMapping("/excel-preview")
    @Operation(summary = "匿名预览 AJ Excel 报表", description = "数据集与工作簿以库里保存的为准，请求体只接受查询参数；字段同匿名详情")
    public CommonResult<AjShareExcelRespVO> previewExcel(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody(required = false) AjShareExcelReqVO reqVO) {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后预览
        AjExcelRespVO preview = TenantUtils.execute(tenantId,
                () -> excelService.previewExcelForShare(validateExcelAccess(accessToken), setParam));
        return success(BeanUtils.toBean(preview, AjShareExcelRespVO.class));
    }

    @PostMapping("/excel-export")
    @Operation(summary = "匿名导出 AJ Excel 报表", description = "返回文件流；数据集与工作簿以库里保存的为准")
    public void exportExcel(@RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
                            @Valid @RequestBody AjShareExcelReqVO reqVO, HttpServletResponse response) throws IOException {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后导出
        AjExcelExportBO file = TenantUtils.execute(tenantId,
                () -> excelService.exportExcelForShare(validateExcelAccess(accessToken), reqVO.getSetParam(), reqVO.getExportType()));
        // 3. 写出文件
        AjServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    @GetMapping("/word")
    @Operation(summary = "匿名获得 AJ Word 报表", description = "只返回报表名称、类型，不返回模板原文、查询参数；还没保存过内容时返回空")
    public CommonResult<AjShareWordRespVO> getWord(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后获得 Word 报表的基本信息
        AjShareWordRespVO word = TenantUtils.execute(tenantId, () -> {
            String reportCode = validateWordAccess(accessToken);
            if (wordService.getWord(reportCode) == null) {
                return null;
            }
            AjReportDO report = reportService.getReportByCode(reportCode);
            return report == null ? null : new AjShareWordRespVO().setReportName(report.getName()).setReportType(report.getType());
        });
        return success(word);
    }

    @PostMapping("/word-preview")
    @Operation(summary = "匿名预览 AJ Word 报表", description = "数据集与文档以库里保存的为准，请求体只接受查询参数；只返回填好数据的文档")
    public CommonResult<AjShareWordRespVO> previewWord(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody(required = false) AjShareWordReqVO reqVO) {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后预览
        AjWordRespVO preview = TenantUtils.execute(tenantId,
                () -> wordService.previewWordForShare(validateWordAccess(accessToken), setParam));
        return success(new AjShareWordRespVO().setReportName(preview.getReportName()).setReportType(preview.getReportType())
                .setContent(preview.getContent()));
    }

    @PostMapping("/word-export")
    @Operation(summary = "匿名导出 AJ Word 报表", description = "返回 docx 文件流，内容同匿名预览")
    public void exportWord(@RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
                           @Valid @RequestBody(required = false) AjShareWordReqVO reqVO, HttpServletResponse response) throws IOException {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后导出
        AjWordExportBO file = TenantUtils.execute(tenantId,
                () -> wordService.exportWordForShare(validateWordAccess(accessToken), setParam));
        // 3. 写出文件
        AjServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    @PostMapping("/word-print")
    @Operation(summary = "匿名打印 AJ Word 报表", description = "返回 PDF 文件流（inline），内容同匿名预览；校验、取数同匿名导出")
    public void printWord(@RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
                          @Valid @RequestBody(required = false) AjShareWordReqVO reqVO, HttpServletResponse response) throws IOException {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后排版 PDF
        AjWordExportBO file = TenantUtils.execute(tenantId,
                () -> wordService.printWordForShare(validateWordAccess(accessToken), setParam));
        // 3. 写出文件：浏览器直接打开，放进 iframe 打印
        AjServletUtils.writeInline(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    @GetMapping("/pdf")
    @Operation(summary = "匿名获得 AJ PDF 报表", description = "只返回报表名称、类型，不返回模板原文、查询参数；还没保存过内容时返回空")
    public CommonResult<AjSharePdfRespVO> getPdf(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后获得 PDF 报表的基本信息
        AjSharePdfRespVO pdf = TenantUtils.execute(tenantId, () -> {
            String reportCode = validatePdfAccess(accessToken);
            if (pdfService.getPdf(reportCode) == null) {
                return null;
            }
            AjReportDO report = reportService.getReportByCode(reportCode);
            return report == null ? null : new AjSharePdfRespVO().setReportName(report.getName()).setReportType(report.getType());
        });
        return success(pdf);
    }

    @PostMapping("/pdf-preview")
    @Operation(summary = "匿名预览 AJ PDF 报表", description = "数据集与快照以库里保存的为准，请求体只接受查询参数；只返回服务端生成的 PDF（base64），不返回快照")
    public CommonResult<AjSharePdfRespVO> previewPdf(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody(required = false) AjSharePdfReqVO reqVO) {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后预览
        AjPdfRespVO preview = TenantUtils.execute(tenantId,
                () -> pdfService.previewPdfForShare(validatePdfAccess(accessToken), setParam));
        return success(new AjSharePdfRespVO().setReportName(preview.getReportName()).setReportType(preview.getReportType())
                .setPdfData(preview.getPdfData()));
    }

    @PostMapping("/pdf-export")
    @Operation(summary = "匿名导出 AJ PDF 报表", description = "返回 PDF 文件流，内容同匿名预览；校验、取数同匿名预览")
    public void exportPdf(@RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
                          @Valid @RequestBody(required = false) AjSharePdfReqVO reqVO, HttpServletResponse response) throws IOException {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // 1. 按访问令牌定位分享所属的租户
        Long tenantId = shareAccessService.getTenantIdByAccessToken(accessToken);
        // 2. 切换到该租户，完整校验令牌后生成 PDF
        AjPdfExportBO file = TenantUtils.execute(tenantId,
                () -> pdfService.exportPdfForShare(validatePdfAccess(accessToken), setParam));
        // 3. 写出文件
        AjServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    /**
     * 校验访问令牌对应的是一个有效的 Excel 报表分享
     *
     * @return 分享记录里的报表编码；不使用请求里的任何报表编码
     */
    private String validateExcelAccess(String accessToken) {
        AjShareDO share = shareAccessService.validateAccess(accessToken, AjReportTypeEnum.EXCEL.getType());
        return share.getReportCode();
    }

    /**
     * 校验访问令牌对应的是一个有效的 Word 报表分享
     *
     * @return 分享记录里的报表编码；不使用请求里的任何报表编码
     */
    private String validateWordAccess(String accessToken) {
        AjShareDO share = shareAccessService.validateAccess(accessToken, AjReportTypeEnum.WORD.getType());
        return share.getReportCode();
    }

    /**
     * 校验访问令牌对应的是一个有效的 PDF 报表分享
     *
     * @return 分享记录里的报表编码；不使用请求里的任何报表编码
     */
    private String validatePdfAccess(String accessToken) {
        AjShareDO share = shareAccessService.validateAccess(accessToken, AjReportTypeEnum.PDF.getType());
        return share.getReportCode();
    }

}
