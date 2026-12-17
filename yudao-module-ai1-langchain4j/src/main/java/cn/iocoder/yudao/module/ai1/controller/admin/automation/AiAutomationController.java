package cn.iocoder.yudao.module.ai1.controller.admin.automation;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.quartz.core.util.CronUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.AiChannelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTargetTypeEnum;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationService;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 定时任务")
@RestController
@RequestMapping("/ai1/automation")
@Validated
public class AiAutomationController {

    @Resource
    private AiAutomationService automationService;

    @Resource
    private AiAgentService agentService;
    @Resource
    private AiWorkflowService workflowService;
    @Resource
    private AiChannelService channelService;

    @PostMapping("/create")
    @Operation(summary = "新增定时任务")
    @PreAuthorize("@ss.hasPermission('ai1:automation:create')")
    public CommonResult<Long> createAutomation(@Valid @RequestBody AiAutomationSaveReqVO createReqVO) {
        return success(automationService.createAutomation(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "更新定时任务")
    @PreAuthorize("@ss.hasPermission('ai1:automation:update')")
    public CommonResult<Boolean> updateAutomation(@Valid @RequestBody AiAutomationSaveReqVO updateReqVO) {
        automationService.updateAutomation(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新定时任务状态")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "status", description = "状态：0 运行中、1 已暂停", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:automation:update')")
    public CommonResult<Boolean> updateAutomationStatus(@RequestParam("id") Long id,
                                                        @RequestParam("status") @InEnum(CommonStatusEnum.class) Integer status) {
        automationService.updateAutomationStatus(id, status, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除定时任务", description = "同时删除执行记录")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:automation:delete')")
    public CommonResult<Boolean> deleteAutomation(@RequestParam("id") Long id) {
        automationService.deleteAutomation(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询定时任务")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai1:automation:query')")
    public CommonResult<AiAutomationRespVO> getAutomation(@RequestParam("id") Long id) {
        AiAutomationDO automation = automationService.getAutomation(id);
        if (automation == null || ObjUtil.notEqual(automation.getUserId(), getLoginUserId())) {
            return success(null);
        }
        return success(buildAutomationDetail(automation));
    }

    @GetMapping("/page")
    @Operation(summary = "查询定时任务分页", description = "只返回自己的定时任务")
    @PreAuthorize("@ss.hasPermission('ai1:automation:query')")
    public CommonResult<PageResult<AiAutomationRespVO>> getAutomationPage(@Validated AiAutomationPageReqVO pageReqVO) {
        PageResult<AiAutomationDO> pageResult = automationService.getAutomationPage(pageReqVO.setUserId(getLoginUserId()));
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        return success(new PageResult<>(buildAutomationDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/execute")
    @Operation(summary = "立即执行一次定时任务", description = "写入执行记录后异步执行，返回执行记录编号；暂停中的任务也可以执行")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:automation:execute')")
    public CommonResult<Long> executeAutomation(@RequestParam("id") Long id) {
        return success(automationService.executeAutomation(id, getLoginUserId()));
    }

    // ========== VO 拼装 ==========

    private AiAutomationRespVO buildAutomationDetail(AiAutomationDO automation) {
        return buildAutomationDetailList(Collections.singletonList(automation)).get(0);
    }

    /**
     * 拼装定时任务：目标名称、通知渠道名称、下次触发时间
     */
    private List<AiAutomationRespVO> buildAutomationDetailList(List<AiAutomationDO> list) {
        // 1. 批量查询目标、通知渠道
        Map<Long, AiAgentDO> agentMap = agentService.getAgentMap(convertSet(list, AiAutomationDO::getTargetId,
                automation -> AiAutomationTargetTypeEnum.isAgent(automation.getTargetType())));
        Map<Long, AiWorkflowDO> workflowMap = workflowService.getWorkflowMap(convertSet(list, AiAutomationDO::getTargetId,
                automation -> AiAutomationTargetTypeEnum.isWorkflow(automation.getTargetType())));
        Map<Long, AiChannelDO> channelMap = channelService.getChannelMap(convertSet(list, AiAutomationDO::getNotifyChannelId));

        // 2. 拼装：目标名称按目标类型取；已暂停的不计算下次触发时间
        LocalDateTime now = LocalDateTime.now();
        return BeanUtils.toBean(list, AiAutomationRespVO.class, respVO -> {
            if (AiAutomationTargetTypeEnum.isAgent(respVO.getTargetType())) {
                MapUtils.findAndThen(agentMap, respVO.getTargetId(), agent -> respVO.setTargetName(agent.getName()));
            } else {
                MapUtils.findAndThen(workflowMap, respVO.getTargetId(), workflow -> respVO.setTargetName(workflow.getName()));
            }
            MapUtils.findAndThen(channelMap, respVO.getNotifyChannelId(), channel -> respVO.setNotifyChannelName(channel.getName()));
            if (CommonStatusEnum.isEnable(respVO.getStatus())) {
                respVO.setNextExecuteTime(CronUtils.getNextTime(respVO.getCronExpression(), now));
            }
        });
    }

}
