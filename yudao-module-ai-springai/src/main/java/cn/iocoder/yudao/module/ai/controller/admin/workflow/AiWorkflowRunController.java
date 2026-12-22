package cn.iocoder.yudao.module.ai.controller.admin.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowNodeDebugReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowNodeDebugRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowNodeRunRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowRunConfirmReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowRunCreateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowRunDebugReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowRunRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai.service.workflow.AiWorkflowService;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 工作流运行")
@RestController
@RequestMapping("/ai/workflow/run")
@Validated
public class AiWorkflowRunController {

    @Resource
    private AiWorkflowRunService workflowRunService;
    @Resource
    private AiWorkflowService workflowService;

    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @PostMapping("/debug")
    @Operation(summary = "调试 AI 工作流", description = "草稿调试：运行请求中的当前画布图（可以是未保存的修改），立即返回运行编号；只能调试自己的工作流")
    @PreAuthorize("@ss.hasPermission('ai:workflow:test')")
    public CommonResult<Long> debugWorkflow(@Valid @RequestBody AiWorkflowRunDebugReqVO reqVO) {
        return success(workflowRunService.debugWorkflow(reqVO.getWorkflowId(), reqVO.getGraph(), reqVO.getInputs(),
                getLoginUserId()));
    }

    @PostMapping("/debug-node")
    @Operation(summary = "单节点试跑", description = "用手填的上游输出执行当前画布里的一个节点（可以是未保存的修改），同步返回输入、输出或失败原因；"
            + "不创建运行记录，只能试跑自己的工作流")
    @PreAuthorize("@ss.hasPermission('ai:workflow:test')")
    public CommonResult<AiWorkflowNodeDebugRespVO> debugWorkflowNode(@Valid @RequestBody AiWorkflowNodeDebugReqVO reqVO) {
        return success(workflowRunService.debugWorkflowNode(reqVO, getLoginUserId()));
    }

    @PostMapping("/create")
    @Operation(summary = "运行 AI 工作流", description = "正式运行：运行线上版本的图，立即返回运行编号；可以运行自己的、已公开的工作流")
    @PreAuthorize("@ss.hasPermission('ai:workflow:test')")
    public CommonResult<Long> createWorkflowRun(@Valid @RequestBody AiWorkflowRunCreateReqVO reqVO) {
        return success(workflowRunService.executeWorkflow(reqVO.getWorkflowId(), reqVO.getInputs(), getLoginUserId()));
    }

    @PostMapping("/stop")
    @Operation(summary = "停止 AI 工作流运行", description = "运行中、等待确认的运行都可以停止")
    @Parameter(name = "id", description = "运行编号", required = true, example = "10086")
    @PreAuthorize("@ss.hasPermission('ai:workflow:test')")
    public CommonResult<Boolean> stopWorkflowRun(@RequestParam("id") Long id) {
        validateWorkflowRunAccessible(id);
        workflowRunService.stopWorkflowRun(id);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "提交 AI 工作流人工确认", description = "第一个有效提交生效并从挂起处继续执行，之后的提交提示已被处理")
    @PreAuthorize("@ss.hasPermission('ai:workflow:confirm')")
    public CommonResult<Boolean> confirmWorkflowRun(@Valid @RequestBody AiWorkflowRunConfirmReqVO reqVO) {
        validateWorkflowRunAccessible(reqVO.getRunId());
        workflowRunService.confirmWorkflowRun(reqVO, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询 AI 工作流运行", description = "轮询用：运行与节点摘要，不含图与节点输入输出")
    @Parameter(name = "id", description = "运行编号", required = true, example = "10086")
    @PreAuthorize("@ss.hasAnyPermissions('ai:workflow:query', 'ai:workflow:manage')")
    public CommonResult<AiWorkflowRunRespVO> getWorkflowRun(@RequestParam("id") Long id) {
        AiWorkflowRunDO run = validateWorkflowRunAccessible(id);
        AiWorkflowRunRespVO respVO = buildWorkflowRunList(Collections.singletonList(run)).get(0);
        List<AiWorkflowNodeRunDO> nodeRuns = workflowRunService.getWorkflowNodeRunSummaryList(id);
        respVO.setNodes(BeanUtils.toBean(nodeRuns, AiWorkflowRunRespVO.Node.class));
        return success(respVO);
    }

    @GetMapping("/get-graph")
    @Operation(summary = "查询 AI 工作流运行的图", description = "返回本次运行使用的图 JSON 字符串：草稿调试为调试时的画布，正式运行为对应版本的图")
    @Parameter(name = "id", description = "运行编号", required = true, example = "10086")
    @PreAuthorize("@ss.hasAnyPermissions('ai:workflow:query', 'ai:workflow:manage')")
    public CommonResult<String> getWorkflowRunGraph(@RequestParam("id") Long id) {
        return success(workflowRunService.getWorkflowRunGraph(validateWorkflowRunAccessible(id)));
    }

    @GetMapping("/get-node")
    @Operation(summary = "查询 AI 工作流节点运行", description = "节点的输入、输出快照；节点名称、类型取自本次运行的图")
    @Parameter(name = "runId", description = "运行编号", required = true, example = "10086")
    @Parameter(name = "nodeKey", description = "节点编号", required = true, example = "llm_1")
    @Parameter(name = "iterationIndex", description = "循环轮次，从 0 开始；循环外为 -1，缺省为 -1", example = "0")
    @PreAuthorize("@ss.hasAnyPermissions('ai:workflow:query', 'ai:workflow:manage')")
    public CommonResult<AiWorkflowNodeRunRespVO> getWorkflowNodeRun(@RequestParam("runId") Long runId,
                                                                   @RequestParam("nodeKey") String nodeKey,
                                                                   @RequestParam(value = "iterationIndex", required = false) Integer iterationIndex) {
        AiWorkflowRunDO run = validateWorkflowRunAccessible(runId);
        AiWorkflowNodeRunDO nodeRun = workflowRunService.getWorkflowNodeRun(runId, nodeKey, iterationIndex);
        AiWorkflowNodeRunRespVO respVO = BeanUtils.toBean(nodeRun, AiWorkflowNodeRunRespVO.class);
        // 节点名称、类型：从本次运行的图中取
        AiWorkflowRunGraph.Node node = AiWorkflowGraphParser.findNode(workflowRunService.getWorkflowRunGraph(run), nodeKey);
        if (node != null) {
            respVO.setNodeType(node.getType()).setNodeName(node.getName());
        }
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "查询 AI 工作流运行分页", description = "不含图、入参、输出。管理员可查全部；"
            + "指定自己的工作流时返回该工作流的全部运行；其它情况只返回自己触发的运行")
    @PreAuthorize("@ss.hasAnyPermissions('ai:workflow:query', 'ai:workflow:manage')")
    public CommonResult<PageResult<AiWorkflowRunRespVO>> getWorkflowRunPage(@Validated AiWorkflowRunPageReqVO pageReqVO) {
        pageReqVO.setUserId(isWorkflowRunPageUnlimited(pageReqVO.getWorkflowId()) ? null : getLoginUserId());
        PageResult<AiWorkflowRunDO> pageResult = workflowRunService.getWorkflowRunPage(pageReqVO);
        return success(new PageResult<>(buildWorkflowRunList(pageResult.getList()), pageResult.getTotal()));
    }

    /**
     * 获得运行，并校验当前用户可以访问：触发用户本人、工作流的所有者，或者拥有工作流管理权限
     */
    private AiWorkflowRunDO validateWorkflowRunAccessible(Long id) {
        return workflowRunService.validateWorkflowRunAccessible(id, getLoginUserId(),
                securityFrameworkService.hasPermission(AiPermissionConstants.WORKFLOW_MANAGE));
    }

    /**
     * 判断运行分页是否不限制触发用户：拥有工作流管理权限，或者指定了自己的工作流
     */
    private boolean isWorkflowRunPageUnlimited(Long workflowId) {
        if (securityFrameworkService.hasPermission(AiPermissionConstants.WORKFLOW_MANAGE)) {
            return true;
        }
        if (workflowId == null) {
            return false;
        }
        AiWorkflowDO workflow = workflowService.getWorkflow(workflowId);
        return workflow != null && ObjUtil.equal(workflow.getUserId(), getLoginUserId());
    }

    /**
     * 拼接关联数据：工作流名称
     */
    private List<AiWorkflowRunRespVO> buildWorkflowRunList(List<AiWorkflowRunDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, AiWorkflowDO> workflowMap = workflowService.getWorkflowMap(convertSet(list, AiWorkflowRunDO::getWorkflowId));
        return BeanUtils.toBean(list, AiWorkflowRunRespVO.class, respVO -> MapUtils.findAndThen(workflowMap,
                respVO.getWorkflowId(), workflow -> respVO.setWorkflowName(workflow.getName())));
    }

}
