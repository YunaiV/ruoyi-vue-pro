package cn.iocoder.yudao.module.report.controller.admin.ajreport.share;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessService;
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

// TODO @AI：这个类使用到的vo，是不是放到 share/vo/access？（先讨论）
// DONE：只给匿名访问用的 AjShareVerifyReqVO、AjShareVerifyRespVO、AjShareInfoRespVO、AjShareExcelReqVO 移到 share/vo/access；
// 大屏设计、取数请求和 Excel 详情、预览仍复用 dashboard、excel 下的 VO：匿名接口与管理端返回同一结构，复制一份会各自漂移
/**
 * 匿名访问 - AJ 报表分享
 *
 * 不需要登录：先用分享编码（和分享码）换取访问令牌，再带着请求头访问（yudao.report.ajreport.share.token-header，默认 Aj-Share-Token）。
 * 匿名请求没有租户，统一按 allowed-tenant-id 执行；任何校验失败统一返回「链接已失效」
 *
 * Excel 的三个匿名接口先用 {@link AjShareAccessService#validateAccess(String, String)} 校验令牌，
 * 报表编码取自分享记录；数据集和工作簿只用库里保存的，请求体只接受查询参数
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
    private AjReportService reportService;

    @Resource
    private AjReportProperties properties;

    @GetMapping("/get")
    @Operation(summary = "获得 AJ 分享基本信息", description = "只返回报表类型、报表名称、是否需要分享码")
    @Parameter(name = "code", description = "分享编码", required = true)
    public CommonResult<AjShareInfoRespVO> getShareInfo(@RequestParam("code") String code) {
        AjShareInfoRespVO info = TenantUtils.execute(properties.getAllowedTenantId(), () -> shareAccessService.getShareInfo(code));
        return success(info);
    }

    @PostMapping("/verify")
    @Operation(summary = "校验 AJ 分享码，换取访问令牌", description = "输错次数过多会被锁定")
    public CommonResult<AjShareVerifyRespVO> verify(@Valid @RequestBody AjShareVerifyReqVO reqVO) {
        AjShareVerifyRespVO token = TenantUtils.execute(properties.getAllowedTenantId(), () -> shareAccessService.verify(reqVO));
        return success(token);
    }

    @GetMapping("/dashboard")
    @Operation(summary = "匿名获得 AJ 大屏详情", description = "形状同管理端的大屏详情")
    public CommonResult<AjDashboardObjectVO> getDashboard(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        AjDashboardObjectVO dashboard = TenantUtils.execute(properties.getAllowedTenantId(),
                () -> shareAccessService.getDashboard(accessToken));
        return success(dashboard);
    }

    @PostMapping("/dashboard-data")
    @Operation(summary = "匿名获取 AJ 大屏单个图层的数据", description = "数据集必须是该大屏已保存组件引用的数据集")
    public CommonResult<List<Map<String, Object>>> getDashboardData(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @RequestBody AjDashboardChartReqVO reqVO) {
        List<Map<String, Object>> data = TenantUtils.execute(properties.getAllowedTenantId(),
                () -> shareAccessService.getDashboardData(accessToken, reqVO));
        return success(data);
    }

    @GetMapping("/excel")
    @Operation(summary = "匿名获得 AJ Excel 报表", description = "形状同管理端的 Excel 报表详情，不含编号、版本号、审计字段")
    public CommonResult<AjExcelRespVO> getExcel(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken) {
        AjExcelRespVO excel = TenantUtils.execute(properties.getAllowedTenantId(), () -> {
            String reportCode = validateExcelAccess(accessToken);
            AjExcelDO excelDO = excelService.getExcel(reportCode);
            if (excelDO == null) {
                return null;
            }
            AjReportDO report = reportService.getReportByCode(reportCode);
            return BeanUtils.toBean(excelDO, AjExcelRespVO.class, respVO -> {
                respVO.setId(null).setVersion(null).setCreateTime(null).setUpdateTime(null);
                if (report != null) {
                    respVO.setReportName(report.getName()).setReportType(report.getType());
                }
            });
        });
        return success(excel);
    }

    @PostMapping("/excel-preview")
    @Operation(summary = "匿名预览 AJ Excel 报表", description = "数据集与工作簿以库里保存的为准，请求体只接受查询参数")
    public CommonResult<AjExcelRespVO> previewExcel(
            @RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
            @Valid @RequestBody(required = false) AjShareExcelReqVO reqVO) {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        AjExcelRespVO preview = TenantUtils.execute(properties.getAllowedTenantId(),
                () -> excelService.previewExcelForShare(validateExcelAccess(accessToken), setParam));
        return success(preview);
    }

    // TODO @AI：excelutils 有没合适的方法；CANCEL：没有。ExcelUtils.write 是把 VO 列表写成表格，这里是已生成的文件字节；ServletUtils.writeAttachment
    // 先写内容再设响应头，大文件时响应头会丢，见 AjExcelController#exportExcel
    @PostMapping("/excel-export")
    @Operation(summary = "匿名导出 AJ Excel 报表", description = "返回文件流；数据集与工作簿以库里保存的为准")
    public void exportExcel(@RequestHeader(value = SHARE_TOKEN_HEADER_PLACEHOLDER, required = false) String accessToken,
                            @Valid @RequestBody AjShareExcelReqVO reqVO, HttpServletResponse response) throws IOException {
        AjExcelExportBO file = TenantUtils.execute(properties.getAllowedTenantId(),
                () -> excelService.exportExcelForShare(validateExcelAccess(accessToken), reqVO.getSetParam(), reqVO.getExportType()));
        // 先设置响应头再写内容：内容较大时响应会先提交，之后再设置的头不生效
        response.setContentType(file.getContentType());
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(file.getFileName()));
        response.setContentLength(file.getContent().length);
        response.getOutputStream().write(file.getContent());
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

}
