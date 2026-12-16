package cn.iocoder.yudao.module.ai1.controller.admin.workflow;

import cn.hutool.core.util.NumberUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.version.AiWorkflowVersionRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai1.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 工作流版本")
@RestController
@RequestMapping("/ai1/workflow/version")
@Validated
public class AiWorkflowVersionController {

    @Resource
    private AiWorkflowService workflowService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @GetMapping("/list")
    @Operation(summary = "获得 AI 工作流的版本列表", description = "按版本号倒序，含发布时的图快照；只有所有者、管理员可以查看")
    @Parameter(name = "workflowId", description = "工作流编号", required = true, example = "12")
    @PreAuthorize("@ss.hasAnyPermissions('ai1:workflow:query', 'ai1:workflow:manage')")
    public CommonResult<List<AiWorkflowVersionRespVO>> getWorkflowVersionList(@RequestParam("workflowId") Long workflowId) {
        validateWorkflowManageable(workflowId);
        // TODO @AI：按照 agents md 规范，应该 workflowService.getWorkflowVersionList(workflowId)) 先出变量；
        return success(buildWorkflowVersionList(workflowService.getWorkflowVersionList(workflowId)));
    }

    @PutMapping("/restore")
    @Operation(summary = "把 AI 工作流版本恢复为草稿", description = "用版本的图覆盖草稿，线上版本不变；只能恢复自己的工作流")
    @Parameter(name = "id", description = "版本编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:update')")
    public CommonResult<Boolean> restoreWorkflowVersion(@RequestParam("id") Long id) {
        workflowService.restoreWorkflowVersion(id, getLoginUserId());
        return success(true);
    }

    // TODO @AI：需要有 ==== 这种么？

    /**
     * 校验当前用户可以查看工作流的版本：所有者，或者拥有工作流管理权限
     */
    private void validateWorkflowManageable(Long workflowId) {
        if (securityFrameworkService.hasPermission(AiPermissionConstants.WORKFLOW_MANAGE)) {
            workflowService.validateWorkflowExists(workflowId);
            return;
        }
        workflowService.validateWorkflowOwner(workflowId, getLoginUserId());
    }

    /**
     * 拼接关联数据：发布人昵称
     */
    private List<AiWorkflowVersionRespVO> buildWorkflowVersionList(List<AiWorkflowVersionDO> list) {
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list,
                version -> Long.valueOf(version.getCreator()), version -> NumberUtil.isLong(version.getCreator())));
        return BeanUtils.toBean(list, AiWorkflowVersionRespVO.class, respVO -> {
            if (NumberUtil.isLong(respVO.getCreator())) {
                MapUtils.findAndThen(userMap, Long.valueOf(respVO.getCreator()),
                        user -> respVO.setCreatorNickname(user.getNickname()));
            }
        });
    }

}
