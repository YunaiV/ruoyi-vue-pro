package cn.iocoder.yudao.module.ai1.controller.admin.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowNodeRunRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunCreateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunDebugReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 工作流运行")
@RestController
@RequestMapping("/ai1/workflow/run")
@Validated
public class AiWorkflowRunController {

    @Resource
    private AiWorkflowRunService workflowRunService;
    @Resource
    private AiWorkflowService workflowService;

    @PostMapping("/debug")
    @Operation(summary = "调试 AI 工作流", description = "运行请求中的当前画布图（可以是未保存的修改），立即返回运行编号")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:test')")
    public CommonResult<Long> debugWorkflow(@Valid @RequestBody AiWorkflowRunDebugReqVO reqVO) {
        return success(workflowRunService.debugWorkflow(reqVO.getWorkflowId(), reqVO.getGraph(), reqVO.getInputs(),
                getLoginUserId()));
    }

    @PostMapping("/create")
    @Operation(summary = "运行 AI 工作流", description = "运行已保存的图，立即返回运行编号")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:test')")
    public CommonResult<Long> createWorkflowRun(@Valid @RequestBody AiWorkflowRunCreateReqVO reqVO) {
        return success(workflowRunService.executeWorkflow(reqVO.getWorkflowId(), reqVO.getInputs(), getLoginUserId()));
    }

    @PostMapping("/stop")
    @Operation(summary = "停止 AI 工作流运行")
    @Parameter(name = "id", description = "运行编号", required = true, example = "10086")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:test')")
    public CommonResult<Boolean> stopWorkflowRun(@RequestParam("id") Long id) {
        workflowRunService.stopWorkflowRun(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得 AI 工作流运行", description = "轮询用：运行与节点摘要，不含图与节点输入输出")
    @Parameter(name = "id", description = "运行编号", required = true, example = "10086")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:query')")
    public CommonResult<AiWorkflowRunRespVO> getWorkflowRun(@RequestParam("id") Long id) {
        AiWorkflowRunDO run = workflowRunService.validateWorkflowRunExists(id);
        AiWorkflowRunRespVO respVO = buildWorkflowRunList(Collections.singletonList(run)).get(0);
        respVO.setNodes(BeanUtils.toBean(workflowRunService.getWorkflowNodeRunSummaryList(id), AiWorkflowRunRespVO.Node.class));
        return success(respVO);
    }

    @GetMapping("/get-graph")
    @Operation(summary = "获得 AI 工作流运行的图", description = "返回本次运行使用的图 JSON 字符串")
    @Parameter(name = "id", description = "运行编号", required = true, example = "10086")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:query')")
    public CommonResult<String> getWorkflowRunGraph(@RequestParam("id") Long id) {
        return success(workflowRunService.validateWorkflowRunExists(id).getGraph());
    }

    @GetMapping("/get-node")
    @Operation(summary = "获得 AI 工作流节点运行", description = "节点的输入、输出快照；节点名称、类型取自本次运行的图")
    @Parameter(name = "runId", description = "运行编号", required = true, example = "10086")
    @Parameter(name = "nodeKey", description = "节点编号", required = true, example = "llm_1")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:query')")
    public CommonResult<AiWorkflowNodeRunRespVO> getWorkflowNodeRun(@RequestParam("runId") Long runId,
                                                                   @RequestParam("nodeKey") String nodeKey) {
        AiWorkflowNodeRunDO nodeRun = workflowRunService.getWorkflowNodeRun(runId, nodeKey);
        AiWorkflowNodeRunRespVO respVO = BeanUtils.toBean(nodeRun, AiWorkflowNodeRunRespVO.class);
        // 节点名称、类型：从本次运行的图中取
        AiWorkflowRunGraph.Node node = AiWorkflowGraphParser.findNode(
                workflowRunService.validateWorkflowRunExists(runId).getGraph(), nodeKey);
        if (node != null) {
            respVO.setNodeType(node.getType()).setNodeName(node.getName());
        }
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "获得 AI 工作流运行分页", description = "不含图、入参、输出")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:query')")
    public CommonResult<PageResult<AiWorkflowRunRespVO>> getWorkflowRunPage(@Valid AiWorkflowRunPageReqVO pageReqVO) {
        PageResult<AiWorkflowRunDO> pageResult = workflowRunService.getWorkflowRunPage(pageReqVO);
        return success(new PageResult<>(buildWorkflowRunList(pageResult.getList()), pageResult.getTotal()));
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
