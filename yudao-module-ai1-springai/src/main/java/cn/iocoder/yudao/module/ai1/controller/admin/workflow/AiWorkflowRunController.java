package cn.iocoder.yudao.module.ai1.controller.admin.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowNodeRunRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunCreateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunDebugReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 工作流运行")
@RestController
@RequestMapping("/ai1/workflow/run")
@Validated
public class AiWorkflowRunController {

    @Resource
    private AiWorkflowRunService workflowRunService;

    // TODO @AI：不要调用 mapper 噢；
    @Resource
    private AiWorkflowMapper workflowMapper;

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
        AiWorkflowRunRespVO respVO = buildRunRespVO(run, getWorkflowNameMap(List.of(run)));
        respVO.setNodes(BeanUtils.toBean(workflowRunService.getNodeRunSummaryList(id), AiWorkflowRunRespVO.Node.class));
        return success(respVO);
    }

    @GetMapping("/get-graph")
    @Operation(summary = "获得 AI 工作流运行的图", description = "返回本次运行使用的图 JSON 字符串")
    @Parameter(name = "id", description = "运行编号", required = true, example = "10086")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:query')")
    public CommonResult<String> getWorkflowRunGraph(@RequestParam("id") Long id) {
        return success(workflowRunService.validateWorkflowRunExists(id).getGraph());
    }

    // TODO @AI：get-node？
    @GetMapping("/node/get")
    @Operation(summary = "获得 AI 工作流节点运行", description = "节点的输入、输出快照；节点名称、类型取自本次运行的图")
    @Parameter(name = "runId", description = "运行编号", required = true, example = "10086")
    @Parameter(name = "nodeKey", description = "节点编号", required = true, example = "llm_1")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:query')")
    public CommonResult<AiWorkflowNodeRunRespVO> getWorkflowNodeRun(@RequestParam("runId") Long runId,
                                                                   @RequestParam("nodeKey") String nodeKey) {
        AiWorkflowNodeRunDO nodeRun = workflowRunService.getNodeRun(runId, nodeKey);
        AiWorkflowNodeRunRespVO respVO = BeanUtils.toBean(nodeRun, AiWorkflowNodeRunRespVO.class);
        // 节点名称、类型：从本次运行的图中取
        JSONObject node = findGraphNode(workflowRunService.validateWorkflowRunExists(runId).getGraph(), nodeKey);
        if (node != null) {
            // TODO @AI：是不是也可以拿一下，更简洁一点，utils；
            respVO.setNodeType(node.getString("type"));
            JSONObject data = node.getJSONObject("data");
            respVO.setNodeName(data != null ? data.getString("name") : null);
        }
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "获得 AI 工作流运行分页", description = "不含图、入参、输出")
    @PreAuthorize("@ss.hasPermission('ai1:workflow:query')")
    public CommonResult<PageResult<AiWorkflowRunRespVO>> getWorkflowRunPage(@Valid AiWorkflowRunPageReqVO pageReqVO) {
        PageResult<AiWorkflowRunDO> pageResult = workflowRunService.getWorkflowRunPage(pageReqVO);
        Map<Long, String> workflowNameMap = getWorkflowNameMap(pageResult.getList());
        return success(new PageResult<>(pageResult.getList().stream()
                .map(run -> buildRunRespVO(run, workflowNameMap)).toList(), pageResult.getTotal()));
    }

    // TODO @AI：不太合理噢。另外，最好直接 workflowservice 可以返回 mapper
    private Map<Long, String> getWorkflowNameMap(Collection<AiWorkflowRunDO> runs) {
        if (CollUtil.isEmpty(runs)) {
            return Map.of();
        }
        List<AiWorkflowDO> workflows = workflowMapper.selectByIds(convertSet(runs, AiWorkflowRunDO::getWorkflowId));
        return convertMap(workflows, AiWorkflowDO::getId, AiWorkflowDO::getName);
    }

    // TODO @AI：参考别的 vo 的搞法！== 单个、多个的读取；
    private static AiWorkflowRunRespVO buildRunRespVO(AiWorkflowRunDO run, Map<Long, String> workflowNameMap) {
        AiWorkflowRunRespVO respVO = BeanUtils.toBean(run, AiWorkflowRunRespVO.class);
        respVO.setWorkflowName(workflowNameMap.get(run.getWorkflowId()));
        return respVO;
    }

    // TODO @AI：是不是弄到 utils 里。。这里不要有这种噢；
    private static JSONObject findGraphNode(String graphJson, String nodeKey) {
        JSONObject graph;
        try {
            graph = JSON.parseObject(graphJson);
        } catch (JSONException ex) {
            return null;
        }
        if (graph == null || !(graph.get("nodes") instanceof JSONArray nodes)) {
            return null;
        }
        for (Object item : nodes) {
            if (item instanceof JSONObject node && nodeKey.equals(node.getString("id"))) {
                return node;
            }
        }
        return null;
    }

}
