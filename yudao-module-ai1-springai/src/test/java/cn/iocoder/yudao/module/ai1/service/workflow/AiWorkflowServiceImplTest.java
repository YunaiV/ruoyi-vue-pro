package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphError;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_GRAPH_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowServiceImpl} 的单元测试：保存前的图结构校验（空图草稿边界、畸形图）、validate 校验
 *
 * @author 芋道源码
 */
public class AiWorkflowServiceImplTest extends BaseMockitoUnitTest {

    /**
     * Vue Flow 图：开始 → 模板 → 结束
     */
    private static final String VUE_FLOW_GRAPH = "{\"nodes\":["
            + "{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{\"parameters\":[{\"name\":\"name\",\"required\":true}]}}},"
            + "{\"id\":\"template_1\",\"type\":\"template\",\"data\":{\"config\":{\"template\":\"你好，{{start.name}}\"}}},"
            + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"config\":{\"outputs\":[{\"name\":\"text\",\"value\":\"{{template_1.output}}\"}]}}}],"
            + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"template_1\"},"
            + "{\"id\":\"e2\",\"source\":\"template_1\",\"target\":\"end\"}]}";
    /**
     * Vue Flow 图，含条件分支：开始 → 条件（命中 match → t1，默认 → t2）→ 结束
     */
    private static final String VUE_FLOW_CONDITION_GRAPH = "{\"nodes\":["
            + "{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{\"parameters\":[{\"name\":\"name\",\"required\":true}]}}},"
            + "{\"id\":\"branch\",\"type\":\"condition\",\"data\":{\"config\":{\"cases\":[{\"id\":\"match\",\"logic\":\"AND\","
            + "\"conditions\":[{\"left\":\"{{start.name}}\",\"operator\":\"EQ\",\"right\":\"匹配\"}]}]}}},"
            + "{\"id\":\"t1\",\"type\":\"template\",\"data\":{\"config\":{\"template\":\"命中\"}}},"
            + "{\"id\":\"t2\",\"type\":\"template\",\"data\":{\"config\":{\"template\":\"默认\"}}},"
            + "{\"id\":\"end\",\"type\":\"end\",\"data\":{\"config\":{\"outputs\":[{\"name\":\"branch\",\"value\":\"{{branch.branch}}\"}]}}}],"
            + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"branch\"},"
            + "{\"id\":\"e2\",\"source\":\"branch\",\"sourceHandle\":\"case:match\",\"target\":\"t1\"},"
            + "{\"id\":\"e3\",\"source\":\"branch\",\"sourceHandle\":\"default\",\"target\":\"t2\"},"
            + "{\"id\":\"e4\",\"source\":\"t1\",\"target\":\"end\"},"
            + "{\"id\":\"e5\",\"source\":\"t2\",\"target\":\"end\"}]}";
    /**
     * Vue Flow 图，未完成：只有开始节点
     */
    private static final String VUE_FLOW_INCOMPLETE_GRAPH = "{\"nodes\":["
            + "{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}}],\"edges\":[]}";
    /**
     * Vue Flow 图，结构错误：边连接了不存在的节点
     */
    private static final String VUE_FLOW_BROKEN_GRAPH = "{\"nodes\":["
            + "{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}}],"
            + "\"edges\":[{\"id\":\"e1\",\"source\":\"start\",\"target\":\"ghost\"}]}";
    /**
     * 非 Vue Flow 图：有节点，但都没有 data.config
     */
    private static final String NOT_VUE_FLOW_GRAPH = "{\"nodes\":["
            + "{\"id\":\"1\",\"type\":\"startNode\",\"data\":{\"title\":\"开始节点\",\"parameters\":[]}},"
            + "{\"id\":\"2\",\"type\":\"llmNode\",\"data\":{\"title\":\"大模型\"}}],"
            + "\"edges\":[{\"id\":\"e1\",\"source\":\"1\",\"target\":\"2\"}]}";

    @InjectMocks
    private AiWorkflowServiceImpl workflowService;

    @Mock
    private AiWorkflowMapper workflowMapper;

    @Test
    public void testCreateWorkflow_vueFlowIncomplete() {
        // 未完成的 Vue Flow 图（缺少结束节点、未连线）允许保存
        workflowService.createWorkflow(buildSaveReqVO(null, VUE_FLOW_INCOMPLETE_GRAPH));
        verify(workflowMapper).insert(any(AiWorkflowDO.class));
    }

    @Test
    public void testCreateWorkflow_condition() {
        // 条件分支等运行支持的节点类型，保存与运行使用同一套节点类型
        workflowService.createWorkflow(buildSaveReqVO(null, VUE_FLOW_CONDITION_GRAPH));
        // 条件分支未连线的草稿也允许保存
        String draft = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"branch\",\"type\":\"condition\",\"data\":{\"config\":{}}}],\"edges\":[]}";
        workflowService.createWorkflow(buildSaveReqVO(null, draft));
        verify(workflowMapper, times(2)).insert(any(AiWorkflowDO.class));
    }

    @Test
    public void testUpdateWorkflow_condition() {
        when(workflowMapper.selectById(1L)).thenReturn(new AiWorkflowDO().setId(1L));
        workflowService.updateWorkflow(buildSaveReqVO(1L, VUE_FLOW_CONDITION_GRAPH));
        verify(workflowMapper).updateById(any(AiWorkflowDO.class));
    }

    @Test
    public void testCreateWorkflow_emptyDraft() {
        // 空图草稿允许先保存基本信息：空对象，或 nodes、edges 均为空数组（缺省视为空）
        workflowService.createWorkflow(buildSaveReqVO(null, "{\"nodes\":[],\"edges\":[]}"));
        workflowService.createWorkflow(buildSaveReqVO(null, "{}"));
        workflowService.createWorkflow(buildSaveReqVO(null, "{\"nodes\":[]}"));
        verify(workflowMapper, times(3)).insert(any(AiWorkflowDO.class));
    }

    @Test
    public void testCreateWorkflow_malformedGraph() {
        // nodes 类型非法（AGY 复现：曾返回 code=0 并入库）
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "{\"nodes\":\"bad\",\"edges\":[]}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "{\"nodes\":{},\"edges\":[]}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // edges 类型非法
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "{\"nodes\":[],\"edges\":\"bad\"}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 节点为空、但边非空
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null,
                        "{\"nodes\":[],\"edges\":[{\"id\":\"e1\",\"source\":\"a\",\"target\":\"b\"}]}")),
                WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 空数组但带其它字段，不是空图草稿
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "{\"nodes\":[],\"edges\":[],\"foo\":1}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        verify(workflowMapper, never()).insert(any(AiWorkflowDO.class));
    }

    @Test
    public void testCreateWorkflow_notVueFlow() {
        // 节点都没有 data.config 的图：按结构校验，类型不支持
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, NOT_VUE_FLOW_GRAPH)),
                WORKFLOW_GRAPH_INVALID, "节点(1)的类型(startNode)暂不支持");
        // 混合：合法节点 + 非法节点
        String mixedGraph = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"2\",\"type\":\"llmNode\",\"data\":{\"title\":\"大模型\"}}],\"edges\":[]}";
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, mixedGraph)),
                WORKFLOW_GRAPH_INVALID, "节点(2)的类型(llmNode)暂不支持");
        verify(workflowMapper, never()).insert(any(AiWorkflowDO.class));
    }

    @Test
    public void testCreateWorkflow_vueFlowBroken() {
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, VUE_FLOW_BROKEN_GRAPH)),
                WORKFLOW_GRAPH_INVALID, "边(start -> ghost)连接了不存在的节点");
        verify(workflowMapper, never()).insert(any(AiWorkflowDO.class));
    }

    @Test
    public void testCreateWorkflow_notJson() {
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "abc")),
                WORKFLOW_GRAPH_INVALID, "工作流模型不是合法的 JSON 对象");
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "[1]")),
                WORKFLOW_GRAPH_INVALID, "工作流模型不是合法的 JSON 对象");
        verify(workflowMapper, never()).insert(any(AiWorkflowDO.class));
    }

    @Test
    public void testUpdateWorkflow_vueFlowBroken() {
        // mock 数据
        when(workflowMapper.selectById(1L)).thenReturn(new AiWorkflowDO().setId(1L));
        String graph = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"x\",\"type\":\"unknown\",\"data\":{\"config\":{}}}],\"edges\":[]}";

        // 调用，并断言
        assertServiceException(() -> workflowService.updateWorkflow(buildSaveReqVO(1L, graph)),
                WORKFLOW_GRAPH_INVALID, "节点(x)的类型(unknown)暂不支持");
        verify(workflowMapper, never()).updateById(any(AiWorkflowDO.class));
    }

    @Test
    public void testUpdateWorkflow_malformedGraph() {
        when(workflowMapper.selectById(1L)).thenReturn(new AiWorkflowDO().setId(1L));
        assertServiceException(() -> workflowService.updateWorkflow(
                buildSaveReqVO(1L, "{\"nodes\":\"bad\",\"edges\":[]}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        verify(workflowMapper, never()).updateById(any(AiWorkflowDO.class));
    }

    @Test
    public void testUpdateWorkflow_vueFlowIncomplete() {
        when(workflowMapper.selectById(1L)).thenReturn(new AiWorkflowDO().setId(1L));
        workflowService.updateWorkflow(buildSaveReqVO(1L, VUE_FLOW_INCOMPLETE_GRAPH));
        verify(workflowMapper).updateById(any(AiWorkflowDO.class));
    }

    @Test
    public void testValidateWorkflowGraph() {
        // 通过
        assertTrue(workflowService.validateWorkflowGraph(VUE_FLOW_GRAPH).isEmpty());
        assertTrue(workflowService.validateWorkflowGraph(VUE_FLOW_CONDITION_GRAPH).isEmpty());
        // 条件分支的默认分支未连线：完整校验不通过，并定位到条件节点
        String unlinkedDefault = VUE_FLOW_CONDITION_GRAPH.replace("\"sourceHandle\":\"default\",", "\"sourceHandle\":\"case:ghost\",");
        assertTrue(workflowService.validateWorkflowGraph(unlinkedDefault).contains(
                AiWorkflowGraphError.ofNode("branch", "default", "节点(branch)的默认分支未连线")));
        // 未完成：完整校验不通过
        assertEquals(List.of(AiWorkflowGraphError.ofGraph("nodes", "必须有且只有一个结束节点")),
                workflowService.validateWorkflowGraph(VUE_FLOW_INCOMPLETE_GRAPH));
        // 结束节点的输出缺少名称：定位到节点与配置字段
        String unnamedOutput = VUE_FLOW_GRAPH.replace("{\"name\":\"text\",", "{\"name\":\"\",");
        assertEquals(List.of(AiWorkflowGraphError.ofNode("end", "outputs[0].name", "节点(end)的输出缺少名称")),
                workflowService.validateWorkflowGraph(unnamedOutput));
        // 边连接了不存在的节点：定位到边与端点字段
        assertTrue(workflowService.validateWorkflowGraph(VUE_FLOW_BROKEN_GRAPH).contains(
                AiWorkflowGraphError.ofEdge("e1", "target", "边(start -> ghost)连接了不存在的节点")));
        // 不是 JSON 对象
        assertEquals(List.of(AiWorkflowGraphError.ofGraph(null, "工作流模型不是合法的 JSON 对象")),
                workflowService.validateWorkflowGraph("abc"));
        // 节点都没有 data.config 的图：按结构校验
        assertEquals(List.of(AiWorkflowGraphError.ofNode("1", "type", "节点(1)的类型(startNode)暂不支持"),
                        AiWorkflowGraphError.ofNode("2", "type", "节点(2)的类型(llmNode)暂不支持")),
                workflowService.validateWorkflowGraph(NOT_VUE_FLOW_GRAPH));
        // nodes 类型非法
        assertEquals(List.of(AiWorkflowGraphError.ofGraph("nodes", "缺少节点")),
                workflowService.validateWorkflowGraph("{\"nodes\":\"bad\",\"edges\":[]}"));
        // 空图
        assertEquals(List.of(AiWorkflowGraphError.ofGraph("nodes", "缺少节点")),
                workflowService.validateWorkflowGraph("{\"nodes\":[],\"edges\":[]}"));
    }

    private static AiWorkflowSaveReqVO buildSaveReqVO(Long id, String graph) {
        AiWorkflowSaveReqVO reqVO = new AiWorkflowSaveReqVO();
        reqVO.setId(id);
        reqVO.setCode("FLOW");
        reqVO.setName("工作流");
        reqVO.setGraph(graph);
        reqVO.setStatus(0);
        return reqVO;
    }

}
