package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphError;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiWorkflowServiceImpl} 的单元测试类
 *
 * 重点：工作流标识唯一、分页筛选、保存前的图结构校验（空图草稿边界、畸形图）、validate 校验
 *
 * @author 芋道源码
 */
@Import(AiWorkflowServiceImpl.class)
public class AiWorkflowServiceImplTest extends BaseDbUnitTest {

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

    @Resource
    private AiWorkflowServiceImpl workflowService;

    @Resource
    private AiWorkflowMapper workflowMapper;

    // ========== 新增、修改、删除 ==========

    @Test
    public void testCreateWorkflow_success() {
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "order_assistant", "订单助手", VUE_FLOW_GRAPH);

        // 调用
        Long id = workflowService.createWorkflow(reqVO);
        // 断言
        AiWorkflowDO workflow = workflowMapper.selectById(id);
        assertNotNull(workflow);
        assertEquals("order_assistant", workflow.getCode());
        assertEquals("订单助手", workflow.getName());
        assertEquals(VUE_FLOW_GRAPH, workflow.getGraph());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), workflow.getStatus());
    }

    @Test
    public void testCreateWorkflow_codeExists() {
        // mock 数据（标识已被使用）
        insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "order_assistant", "另一个订单助手", VUE_FLOW_GRAPH);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.createWorkflow(reqVO), WORKFLOW_CODE_EXISTS);
        // 断言：没有新增
        assertEquals(1, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_vueFlowIncomplete() {
        // 准备参数：未完成的 Vue Flow 图（缺少结束节点、未连线）
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "draft", "草稿", VUE_FLOW_INCOMPLETE_GRAPH);

        // 调用
        Long id = workflowService.createWorkflow(reqVO);
        // 断言：允许保存
        assertEquals(VUE_FLOW_INCOMPLETE_GRAPH, workflowMapper.selectById(id).getGraph());
    }

    @Test
    public void testCreateWorkflow_condition() {
        // 准备参数：条件分支等运行支持的节点类型，以及条件分支未连线的草稿
        String draft = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"branch\",\"type\":\"condition\",\"data\":{\"config\":{}}}],\"edges\":[]}";

        // 调用
        Long id = workflowService.createWorkflow(buildSaveReqVO(null, "condition", "条件", VUE_FLOW_CONDITION_GRAPH));
        Long draftId = workflowService.createWorkflow(buildSaveReqVO(null, "condition_draft", "条件草稿", draft));
        // 断言：保存与运行使用同一套节点类型，两者都允许保存
        assertEquals(VUE_FLOW_CONDITION_GRAPH, workflowMapper.selectById(id).getGraph());
        assertEquals(draft, workflowMapper.selectById(draftId).getGraph());
    }

    @Test
    public void testCreateWorkflow_emptyDraft() {
        // 调用：空图草稿允许先保存基本信息：空对象，或 nodes、edges 均为空数组（缺省视为空）
        workflowService.createWorkflow(buildSaveReqVO(null, "empty_1", "空图 1", "{\"nodes\":[],\"edges\":[]}"));
        workflowService.createWorkflow(buildSaveReqVO(null, "empty_2", "空图 2", "{}"));
        workflowService.createWorkflow(buildSaveReqVO(null, "empty_3", "空图 3", "{\"nodes\":[]}"));
        // 断言
        assertEquals(3, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_malformedGraph() {
        // 调用，并断言异常：nodes 类型非法（AGY 复现：曾返回 code=0 并入库）
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":\"bad\",\"edges\":[]}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":{},\"edges\":[]}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 调用，并断言异常：edges 类型非法
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":[],\"edges\":\"bad\"}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 调用，并断言异常：节点为空、但边非空
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "bad", "畸形",
                        "{\"nodes\":[],\"edges\":[{\"id\":\"e1\",\"source\":\"a\",\"target\":\"b\"}]}")),
                WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 调用，并断言异常：空数组但带其它字段，不是空图草稿
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":[],\"edges\":[],\"foo\":1}")), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 断言：都没有入库
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_notVueFlow() {
        // 准备参数：混合，合法节点 + 非法节点
        String mixedGraph = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"2\",\"type\":\"llmNode\",\"data\":{\"title\":\"大模型\"}}],\"edges\":[]}";

        // 调用，并断言异常：节点都没有 data.config 的图，按结构校验，类型不支持
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "old", "旧图", NOT_VUE_FLOW_GRAPH)),
                WORKFLOW_GRAPH_INVALID, "节点(1)的类型(startNode)暂不支持");
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "old", "旧图", mixedGraph)),
                WORKFLOW_GRAPH_INVALID, "节点(2)的类型(llmNode)暂不支持");
        // 断言：没有入库
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_vueFlowBroken() {
        // 调用，并断言异常
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "broken", "断边", VUE_FLOW_BROKEN_GRAPH)),
                WORKFLOW_GRAPH_INVALID, "边(start -> ghost)连接了不存在的节点");
        // 断言：没有入库
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_notJson() {
        // 调用，并断言异常
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "text", "文本", "abc")),
                WORKFLOW_GRAPH_INVALID, "工作流模型不是合法的 JSON 对象");
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "array", "数组", "[1]")),
                WORKFLOW_GRAPH_INVALID, "工作流模型不是合法的 JSON 对象");
        // 断言：没有入库
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testUpdateWorkflow_success() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：标识不变，改名称和图
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "新的名称", VUE_FLOW_CONDITION_GRAPH);

        // 调用
        workflowService.updateWorkflow(reqVO);
        // 断言
        AiWorkflowDO workflow = workflowMapper.selectById(dbWorkflow.getId());
        assertEquals("order_assistant", workflow.getCode());
        assertEquals("新的名称", workflow.getName());
        assertEquals(VUE_FLOW_CONDITION_GRAPH, workflow.getGraph());
    }

    @Test
    public void testUpdateWorkflow_notExists() {
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(1024L, "order_assistant", "订单助手", VUE_FLOW_GRAPH);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.updateWorkflow(reqVO), WORKFLOW_NOT_EXISTS);
    }

    @Test
    public void testUpdateWorkflow_codeUsedByOther() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        insertWorkflow("refund_assistant", "退款助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：改成另一个工作流的标识
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "refund_assistant", "订单助手", VUE_FLOW_GRAPH);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.updateWorkflow(reqVO), WORKFLOW_CODE_EXISTS);
        // 断言：没有更新
        assertEquals("order_assistant", workflowMapper.selectById(dbWorkflow.getId()).getCode());
    }

    @Test
    public void testUpdateWorkflow_vueFlowIncomplete() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：未完成的图
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "订单助手", VUE_FLOW_INCOMPLETE_GRAPH);

        // 调用
        workflowService.updateWorkflow(reqVO);
        // 断言：允许保存
        assertEquals(VUE_FLOW_INCOMPLETE_GRAPH, workflowMapper.selectById(dbWorkflow.getId()).getGraph());
    }

    @Test
    public void testUpdateWorkflow_vueFlowBroken() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：含不支持的节点类型
        String graph = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"x\",\"type\":\"unknown\",\"data\":{\"config\":{}}}],\"edges\":[]}";
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "订单助手", graph);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.updateWorkflow(reqVO),
                WORKFLOW_GRAPH_INVALID, "节点(x)的类型(unknown)暂不支持");
        // 断言：图没有被覆盖
        assertEquals(VUE_FLOW_GRAPH, workflowMapper.selectById(dbWorkflow.getId()).getGraph());
    }

    @Test
    public void testUpdateWorkflow_malformedGraph() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "订单助手",
                "{\"nodes\":\"bad\",\"edges\":[]}");

        // 调用，并断言异常
        assertServiceException(() -> workflowService.updateWorkflow(reqVO), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 断言：图没有被覆盖
        assertEquals(VUE_FLOW_GRAPH, workflowMapper.selectById(dbWorkflow.getId()).getGraph());
    }

    @Test
    public void testDeleteWorkflow_success() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        AiWorkflowDO otherWorkflow = insertWorkflow("refund_assistant", "退款助手", CommonStatusEnum.ENABLE.getStatus(), null);

        // 调用
        workflowService.deleteWorkflow(dbWorkflow.getId());
        // 断言：只删除指定的工作流
        assertNull(workflowMapper.selectById(dbWorkflow.getId()));
        assertNotNull(workflowMapper.selectById(otherWorkflow.getId()));
    }

    @Test
    public void testDeleteWorkflow_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> workflowService.deleteWorkflow(1024L), WORKFLOW_NOT_EXISTS);
    }

    // ========== 查询、校验 ==========

    @Test
    public void testGetWorkflowPage() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(),
                buildTime(2026, 11, 12));
        // 测试 status 不匹配
        insertWorkflow("order_disabled", "订单助手（停用）", CommonStatusEnum.DISABLE.getStatus(), buildTime(2026, 11, 12));
        // 测试 name 不匹配
        insertWorkflow("order_other", "售后助手", CommonStatusEnum.ENABLE.getStatus(), buildTime(2026, 11, 12));
        // 测试 code 不匹配
        insertWorkflow("refund_assistant", "订单退款助手", CommonStatusEnum.ENABLE.getStatus(), buildTime(2026, 11, 12));
        // 测试 createTime 不匹配
        insertWorkflow("order_old", "订单助手（旧）", CommonStatusEnum.ENABLE.getStatus(), buildTime(2026, 10, 12));
        // 准备参数
        AiWorkflowPageReqVO reqVO = new AiWorkflowPageReqVO();
        reqVO.setName("订单");
        reqVO.setCode("order");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setCreateTime(buildBetweenTime(2026, 11, 1, 2026, 11, 30));

        // 调用
        PageResult<AiWorkflowDO> pageResult = workflowService.getWorkflowPage(reqVO);
        // 断言：只命中一条，不断言多条时的顺序（分页没有排序，见 bug 清单 AI-14）
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(dbWorkflow.getId(), pageResult.getList().get(0).getId());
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

    private static AiWorkflowSaveReqVO buildSaveReqVO(Long id, String code, String name, String graph) {
        AiWorkflowSaveReqVO reqVO = new AiWorkflowSaveReqVO();
        reqVO.setId(id);
        reqVO.setCode(code);
        reqVO.setName(name);
        reqVO.setGraph(graph);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private AiWorkflowDO insertWorkflow(String code, String name, Integer status, LocalDateTime createTime) {
        AiWorkflowDO workflow = new AiWorkflowDO().setCode(code).setName(name).setGraph(VUE_FLOW_GRAPH).setStatus(status);
        workflow.setCreateTime(createTime);
        workflowMapper.insert(workflow);
        return workflow;
    }

}
