package cn.iocoder.yudao.module.report.controller.admin.ajreport.share;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareAccessService;
import com.alibaba.fastjson.JSONObject;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

// TODO @AI：这个类使用到的vo，是不是放到 share/vo/access？（先讨论）
/**
 * 匿名访问 - AJ 报表分享
 *
 * 不需要登录：先用分享编码（和分享码）换取访问令牌，再带着请求头 {@value #HEADER_SHARE_TOKEN} 访问。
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

    // TODO @AI：放到配置类里？默认是 "Aj-Share-Token"？
    /**
     * 携带访问令牌的请求头
     */
    public static final String HEADER_SHARE_TOKEN = "Aj-Share-Token";

    @Resource
    private AjShareAccessService shareAccessService;
    @Resource
    private AjExcelService excelService;

    @Resource
    private AjReportProperties properties;

    @GetMapping("/get")
    @Operation(summary = "获得 AJ 分享基本信息", description = "只返回报表类型、报表名称、是否需要分享码")
    @Parameter(name = "code", description = "分享编码", required = true)
    public CommonResult<AjShareInfoRespVO> getShareInfo(@RequestParam("code") String code) {
        // TODO @AI：先获得到结果，再 succes 返回把。
        return success(TenantUtils.execute(properties.getAllowedTenantId(), () -> shareAccessService.getShareInfo(code)));
    }

    @PostMapping("/verify")
    @Operation(summary = "校验 AJ 分享码，换取访问令牌", description = "输错次数过多会被锁定")
    public CommonResult<AjShareVerifyRespVO> verify(@Valid @RequestBody AjShareVerifyReqVO reqVO) {
        // TODO @AI：先获得到结果，再 succes 返回把。
        return success(TenantUtils.execute(properties.getAllowedTenantId(), () -> shareAccessService.verify(reqVO)));
    }

    @GetMapping("/dashboard")
    @Operation(summary = "匿名获得 AJ 大屏详情", description = "形状同管理端的大屏详情")
    public CommonResult<AjDashboardObjectVO> getDashboard(
            @RequestHeader(value = HEADER_SHARE_TOKEN, required = false) String accessToken) {
        // TODO @AI：先获得到结果，再 succes 返回把。
        return success(TenantUtils.execute(properties.getAllowedTenantId(), () -> shareAccessService.getDashboard(accessToken)));
    }

    @PostMapping("/dashboard-data")
    @Operation(summary = "匿名获取 AJ 大屏单个图层的数据", description = "数据集必须是该大屏已保存组件引用的数据集")
    public CommonResult<List<JSONObject>> getDashboardData(
            @RequestHeader(value = HEADER_SHARE_TOKEN, required = false) String accessToken,
            @RequestBody AjDashboardChartReqVO reqVO) {
        // TODO @AI：先获得到结果，再 succes 返回把。
        return success(TenantUtils.execute(properties.getAllowedTenantId(),
                () -> shareAccessService.getDashboardData(accessToken, reqVO)));
    }

    @GetMapping("/excel")
    @Operation(summary = "匿名获得 AJ Excel 报表", description = "形状同管理端的 Excel 报表详情，不含编号、版本号、审计字段")
    public CommonResult<AjExcelRespVO> getExcel(
            @RequestHeader(value = HEADER_SHARE_TOKEN, required = false) String accessToken) {
        // TODO @AI：先获得到结果，再 succes 返回把。
        return success(TenantUtils.execute(properties.getAllowedTenantId(),
                () -> excelService.getExcelForShare(validateExcelAccess(accessToken))));
    }

    @PostMapping("/excel-preview")
    @Operation(summary = "匿名预览 AJ Excel 报表", description = "数据集与工作簿以库里保存的为准，请求体只接受查询参数")
    public CommonResult<AjExcelRespVO> previewExcel(
            @RequestHeader(value = HEADER_SHARE_TOKEN, required = false) String accessToken,
            @Valid @RequestBody(required = false) AjShareExcelReqVO reqVO) {
        String setParam = reqVO == null ? null : reqVO.getSetParam();
        // TODO @AI：先获得到结果，再 succes 返回把。
        return success(TenantUtils.execute(properties.getAllowedTenantId(),
                () -> excelService.previewExcelForShare(validateExcelAccess(accessToken), setParam)));
    }

    // TODO @AI：excelutils 有没合适的方法；
    @PostMapping("/excel-export")
    @Operation(summary = "匿名导出 AJ Excel 报表", description = "返回文件流；数据集与工作簿以库里保存的为准")
    public void exportExcel(@RequestHeader(value = HEADER_SHARE_TOKEN, required = false) String accessToken,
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
