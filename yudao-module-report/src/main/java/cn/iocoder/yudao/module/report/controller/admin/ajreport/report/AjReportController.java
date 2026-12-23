package cn.iocoder.yudao.module.report.controller.admin.ajreport.report;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_REPORT_NOT_EXISTS;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.*;

/**
 * 管理后台 - AJ 报表看表入口
 *
 * 业务菜单挂载的看表页按编码打开报表时，先在这里拿到报表的类型，再用对应类型的查看器。
 * 报表的增删改查在数据报表（AjDocumentController）、大屏报表（AjDashboardController）、打印模板（AjPrintController）各自的接口里
 *
 * @author 芋道源码
 */
@Tag(name = "管理后台 - AJ 报表看表入口")
@RestController
@RequestMapping("/report/aj/report")
@Validated
public class AjReportController {

    @Resource
    private AjReportService reportService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @GetMapping("/get-by-code")
    @Operation(summary = "按编码查询 AJ 报表的基本信息", description = "看表页用：需要报表所属功能域的查看或设计权限，并在报表的可见范围内；只返回编号、编码、名称、类型、状态，其余字段为空。打印模板走自己的接口")
    @Parameter(name = "code", description = "报表编码", required = true, example = "sales_screen")
    public CommonResult<AjReportRespVO> getReportByCode(@RequestParam("code") String code) {
        // 1.1 报表不存在、是打印模板、没有所属功能域的权限、已关闭且没有设计权限：统一按不存在处理，不区分原因
        AjReportDO report = reportService.getReportByCode(code);
        if (report == null || AjReportTypeEnum.PRINT_TYPES.contains(report.getType())) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        boolean screen = AjReportTypeEnum.SCREEN_TYPES.contains(report.getType());
        boolean design = securityFrameworkService.hasPermission(screen ? AJ_DASHBOARD_DESIGN : AJ_DOCUMENT_DESIGN);
        if (!design && !securityFrameworkService.hasPermission(screen ? AJ_DASHBOARD_QUERY : AJ_DOCUMENT_QUERY)) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        if (design || CommonStatusEnum.isEnable(report.getStatus())) {
            // 1.2 可见范围：列表已经让同功能域的人知道这张报表存在，所以不在范围内时提示没有访问权限
            reportService.validateReportReadable(report);

            // 2. 只返回看表页选查看器用的字段：可见范围名单、版本号等不返回
            return success(new AjReportRespVO().setId(report.getId()).setCode(report.getCode())
                    .setName(report.getName()).setType(report.getType()).setStatus(report.getStatus()));
        }
        throw exception(AJ_REPORT_NOT_EXISTS);
    }

}
