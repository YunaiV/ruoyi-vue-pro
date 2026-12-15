package cn.iocoder.yudao.module.ai1.controller.admin.automation;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.log.AiAutomationLogPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.log.AiAutomationLogRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 定时任务执行记录")
@RestController
@RequestMapping("/ai1/automation/log")
@Validated
public class AiAutomationLogController {

    @Resource
    private AiAutomationLogService automationLogService;

    @GetMapping("/page")
    @Operation(summary = "查询定时任务执行记录分页")
    @PreAuthorize("@ss.hasPermission('ai1:automation:query')")
    public CommonResult<PageResult<AiAutomationLogRespVO>> getAutomationLogPage(@Validated AiAutomationLogPageReqVO pageReqVO) {
        PageResult<AiAutomationLogDO> pageResult = automationLogService.getAutomationLogPage(pageReqVO, getLoginUserId());
        return success(BeanUtils.toBean(pageResult, AiAutomationLogRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "查询定时任务执行记录")
    @Parameter(name = "id", description = "执行记录编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('ai1:automation:query')")
    public CommonResult<AiAutomationLogRespVO> getAutomationLog(@RequestParam("id") Long id) {
        AiAutomationLogDO automationLog = automationLogService.getAutomationLog(id, getLoginUserId());
        return success(BeanUtils.toBean(automationLog, AiAutomationLogRespVO.class));
    }

}
