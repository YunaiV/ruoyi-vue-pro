package cn.iocoder.yudao.module.ai.service.workflow;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowPublishReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.version.AiWorkflowVersionRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.AiChannelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.workflow.AiWorkflowVersionMapper;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.automation.AiAutomationService;
import cn.iocoder.yudao.module.ai.service.channel.AiChannelService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.tool.AiToolService;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphError;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowServiceImpl} 的单元测试类
 *
 * 重点：工作流标识唯一、分页筛选、保存前的图结构校验（空图草稿边界、畸形图）、validate 校验；
 * 归属（只能改、删、发布自己的）、发布与版本（版本号递增、草稿不变不重复发布、恢复为草稿）、公开与广场、复制、正式运行的可用校验；
 * 图引用的资源名称（不按资源状态、归属过滤，跨图批量查询后按图取名称，只认对应节点的资源字段）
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

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Resource
    private AiWorkflowServiceImpl workflowService;

    @Resource
    private AiWorkflowMapper workflowMapper;
    @Resource
    private AiWorkflowVersionMapper workflowVersionMapper;

    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AiAutomationService automationService;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiKnowledgeService knowledgeService;
    @MockitoBean
    private AiMcpService mcpService;
    @MockitoBean
    private AiToolService toolService;
    @MockitoBean
    private AiChannelService channelService;

    @Test
    public void testCreateWorkflow_success() {
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "order_assistant", "订单助手", VUE_FLOW_GRAPH);

        // 调用
        Long id = workflowService.createWorkflow(reqVO, USER_ID);
        // 断言
        AiWorkflowDO workflow = workflowMapper.selectById(id);
        assertNotNull(workflow);
        assertEquals("order_assistant", workflow.getCode());
        assertEquals("订单助手", workflow.getName());
        assertEquals(VUE_FLOW_GRAPH, workflow.getGraph());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), workflow.getStatus());
        // 断言：属于创建用户，默认不公开、没有线上版本
        assertEquals(USER_ID, workflow.getUserId());
        assertFalse(workflow.getPublicStatus());
        assertNull(workflow.getVersion());
    }

    @Test
    public void testCreateWorkflow_codeExists() {
        // mock 数据（标识已被使用）
        insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "order_assistant", "另一个订单助手", VUE_FLOW_GRAPH);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.createWorkflow(reqVO, USER_ID), WORKFLOW_CODE_EXISTS);
        // 断言：没有新增
        assertEquals(1, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_validateFail() {
        // 准备参数：工作流标识为空
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "", "订单助手", VUE_FLOW_GRAPH);
        // mock 方法：参数校验由 Spring 代理触发
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(Validation.buildDefaultValidatorFactory().getValidator());
        processor.afterPropertiesSet();
        AiWorkflowService proxyService = (AiWorkflowService) processor.postProcessAfterInitialization(
                new AiWorkflowServiceImpl(), "workflowService");

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> proxyService.createWorkflow(reqVO, USER_ID));
        // 断言：没有新增
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_vueFlowIncomplete() {
        // 准备参数：未完成的 Vue Flow 图（缺少结束节点、未连线）
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "draft", "草稿", VUE_FLOW_INCOMPLETE_GRAPH);

        // 调用
        Long id = workflowService.createWorkflow(reqVO, USER_ID);
        // 断言：允许保存
        assertEquals(VUE_FLOW_INCOMPLETE_GRAPH, workflowMapper.selectById(id).getGraph());
    }

    @Test
    public void testCreateWorkflow_condition() {
        // 准备参数：条件分支等运行支持的节点类型，以及条件分支未连线的草稿
        String draft = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"branch\",\"type\":\"condition\",\"data\":{\"config\":{}}}],\"edges\":[]}";

        // 调用
        Long id = workflowService.createWorkflow(buildSaveReqVO(null, "condition", "条件", VUE_FLOW_CONDITION_GRAPH), USER_ID);
        Long draftId = workflowService.createWorkflow(buildSaveReqVO(null, "condition_draft", "条件草稿", draft), USER_ID);
        // 断言：保存与运行使用同一套节点类型，两者都允许保存
        assertEquals(VUE_FLOW_CONDITION_GRAPH, workflowMapper.selectById(id).getGraph());
        assertEquals(draft, workflowMapper.selectById(draftId).getGraph());
    }

    @Test
    public void testCreateWorkflow_emptyDraft() {
        // 调用：空图草稿允许先保存基本信息：空对象，或 nodes、edges 均为空数组（缺省视为空）
        workflowService.createWorkflow(buildSaveReqVO(null, "empty_1", "空图 1", "{\"nodes\":[],\"edges\":[]}"), USER_ID);
        workflowService.createWorkflow(buildSaveReqVO(null, "empty_2", "空图 2", "{}"), USER_ID);
        workflowService.createWorkflow(buildSaveReqVO(null, "empty_3", "空图 3", "{\"nodes\":[]}"), USER_ID);
        // 断言
        assertEquals(3, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_malformedGraph() {
        // 调用，并断言异常：nodes 类型非法（AGY 复现：曾返回 code=0 并入库）
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":\"bad\",\"edges\":[]}"), USER_ID), WORKFLOW_GRAPH_INVALID, "缺少节点");
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":{},\"edges\":[]}"), USER_ID), WORKFLOW_GRAPH_INVALID, "缺少节点");

        // 调用，并断言异常：edges 类型非法
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":[],\"edges\":\"bad\"}"), USER_ID), WORKFLOW_GRAPH_INVALID, "缺少节点");

        // 调用，并断言异常：节点为空、但边非空
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "bad", "畸形",
                        "{\"nodes\":[],\"edges\":[{\"id\":\"e1\",\"source\":\"a\",\"target\":\"b\"}]}"), USER_ID),
                WORKFLOW_GRAPH_INVALID, "缺少节点");

        // 调用，并断言异常：空数组但带其它字段，不是空图草稿
        assertServiceException(() -> workflowService.createWorkflow(
                buildSaveReqVO(null, "bad", "畸形", "{\"nodes\":[],\"edges\":[],\"foo\":1}"), USER_ID), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 断言：都没有入库
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_notVueFlow() {
        // 准备参数：混合，合法节点 + 非法节点
        String mixedGraph = "{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}},"
                + "{\"id\":\"2\",\"type\":\"llmNode\",\"data\":{\"title\":\"大模型\"}}],\"edges\":[]}";

        // 调用，并断言异常：节点都没有 data.config 的图，按结构校验，类型不支持
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "old", "旧图", NOT_VUE_FLOW_GRAPH), USER_ID),
                WORKFLOW_GRAPH_INVALID, "节点(1)的类型(startNode)暂不支持");
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "old", "旧图", mixedGraph), USER_ID),
                WORKFLOW_GRAPH_INVALID, "节点(2)的类型(llmNode)暂不支持");
        // 断言：没有入库
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_vueFlowBroken() {
        // 调用，并断言异常
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "broken", "断边", VUE_FLOW_BROKEN_GRAPH), USER_ID),
                WORKFLOW_GRAPH_INVALID, "边(start -> ghost)连接了不存在的节点");
        // 断言：没有入库
        assertEquals(0, workflowMapper.selectCount());
    }

    @Test
    public void testCreateWorkflow_notJson() {
        // 调用，并断言异常
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "text", "文本", "abc"), USER_ID),
                WORKFLOW_GRAPH_INVALID, "工作流模型不是合法的 JSON 对象");
        assertServiceException(() -> workflowService.createWorkflow(buildSaveReqVO(null, "array", "数组", "[1]"), USER_ID),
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
        workflowService.updateWorkflow(reqVO, USER_ID);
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
        assertServiceException(() -> workflowService.updateWorkflow(reqVO, USER_ID), WORKFLOW_NOT_EXISTS);
    }

    @Test
    public void testUpdateWorkflow_codeUsedByOther() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        insertWorkflow("refund_assistant", "退款助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：改成另一个工作流的标识
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "refund_assistant", "订单助手", VUE_FLOW_GRAPH);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.updateWorkflow(reqVO, USER_ID), WORKFLOW_CODE_EXISTS);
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
        workflowService.updateWorkflow(reqVO, USER_ID);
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
        assertServiceException(() -> workflowService.updateWorkflow(reqVO, USER_ID),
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
        assertServiceException(() -> workflowService.updateWorkflow(reqVO, USER_ID), WORKFLOW_GRAPH_INVALID, "缺少节点");
        // 断言：图没有被覆盖
        assertEquals(VUE_FLOW_GRAPH, workflowMapper.selectById(dbWorkflow.getId()).getGraph());
    }

    @Test
    public void testDeleteWorkflow_success() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        AiWorkflowDO otherWorkflow = insertWorkflow("refund_assistant", "退款助手", CommonStatusEnum.ENABLE.getStatus(), null);

        // 调用
        workflowService.deleteWorkflow(dbWorkflow.getId(), USER_ID);
        // 断言：只删除指定的工作流
        assertNull(workflowMapper.selectById(dbWorkflow.getId()));
        assertNotNull(workflowMapper.selectById(otherWorkflow.getId()));
    }

    @Test
    public void testDeleteWorkflow_usedByAgent() {
        // mock 数据：被 Agent 挂载
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        when(agentService.getAgentCountByWorkflowIds(Collections.singleton(dbWorkflow.getId()))).thenReturn(1L);

        // 调用，并断言异常：没有被删除
        assertServiceException(() -> workflowService.deleteWorkflow(dbWorkflow.getId(), USER_ID), WORKFLOW_USED_BY_AGENT);
        // 断言
        assertNotNull(workflowMapper.selectById(dbWorkflow.getId()));
    }

    @Test
    public void testValidateWorkflowList_usableAndPublic() {
        // mock 数据：自己的已发布、自己的未发布
        AiWorkflowDO published = insertWorkflow("mine_published", "我的已发布", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowService.publishWorkflow(buildPublishReqVO(published.getId()), USER_ID);
        AiWorkflowDO draft = insertWorkflow("mine_draft", "我的草稿", CommonStatusEnum.ENABLE.getStatus(), null);

        // 所有者可以挂载已发布的；未发布、不存在的不行；他人不能挂载未公开的
        workflowService.validateWorkflowListUsable(ImmutableList.of(published.getId()), USER_ID);
        workflowService.validateWorkflowListUsable(Collections.emptyList(), USER_ID);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.validateWorkflowListUsable(ImmutableList.of(published.getId(), draft.getId()), USER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "工作流", draft.getId());
        assertServiceException(() -> workflowService.validateWorkflowListUsable(ImmutableList.of(1024L), USER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "工作流", 1024L);
        assertServiceException(() -> workflowService.validateWorkflowListUsable(ImmutableList.of(published.getId()), OTHER_USER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "工作流", published.getId());
        // 公开 Agent 只能挂载已公开的
        assertServiceException(() -> workflowService.validateWorkflowListPublic(ImmutableList.of(published.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "工作流", published.getId());
        workflowService.updateWorkflowPublicStatus(published.getId(), true, USER_ID, false);
        workflowService.validateWorkflowListPublic(ImmutableList.of(published.getId()));
        workflowService.validateWorkflowListUsable(ImmutableList.of(published.getId()), OTHER_USER_ID);
    }

    @Test
    public void testDeleteWorkflow_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> workflowService.deleteWorkflow(1024L, USER_ID), WORKFLOW_NOT_EXISTS);
    }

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
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofGraph("nodes", "必须有且只有一个结束节点")),
                workflowService.validateWorkflowGraph(VUE_FLOW_INCOMPLETE_GRAPH));
        // 结束节点的输出缺少名称：定位到节点与配置字段
        String unnamedOutput = VUE_FLOW_GRAPH.replace("{\"name\":\"text\",", "{\"name\":\"\",");
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofNode("end", "outputs[0].name", "节点(end)的输出缺少名称")),
                workflowService.validateWorkflowGraph(unnamedOutput));
        // 边连接了不存在的节点：定位到边与端点字段
        assertTrue(workflowService.validateWorkflowGraph(VUE_FLOW_BROKEN_GRAPH).contains(
                AiWorkflowGraphError.ofEdge("e1", "target", "边(start -> ghost)连接了不存在的节点")));
        // 不是 JSON 对象
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofGraph(null, "工作流模型不是合法的 JSON 对象")),
                workflowService.validateWorkflowGraph("abc"));
        // 节点都没有 data.config 的图：按结构校验
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofNode("1", "type", "节点(1)的类型(startNode)暂不支持"),
                        AiWorkflowGraphError.ofNode("2", "type", "节点(2)的类型(llmNode)暂不支持")),
                workflowService.validateWorkflowGraph(NOT_VUE_FLOW_GRAPH));
        // nodes 类型非法
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofGraph("nodes", "缺少节点")),
                workflowService.validateWorkflowGraph("{\"nodes\":\"bad\",\"edges\":[]}"));
        // 空图
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofGraph("nodes", "缺少节点")),
                workflowService.validateWorkflowGraph("{\"nodes\":[],\"edges\":[]}"));
    }

    @Test
    public void testUpdateAndDeleteWorkflow_notOwner() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "别人改的", VUE_FLOW_CONDITION_GRAPH);

        // 调用，并断言异常：他人不能更新、删除、发布、恢复
        assertServiceException(() -> workflowService.updateWorkflow(reqVO, OTHER_USER_ID), WORKFLOW_NOT_OWNER);
        assertServiceException(() -> workflowService.deleteWorkflow(dbWorkflow.getId(), OTHER_USER_ID), WORKFLOW_NOT_OWNER);
        assertServiceException(() -> workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), OTHER_USER_ID),
                WORKFLOW_NOT_OWNER);
        // 断言：没有变化
        AiWorkflowDO workflow = workflowMapper.selectById(dbWorkflow.getId());
        assertEquals("订单助手", workflow.getName());
        assertEquals(VUE_FLOW_GRAPH, workflow.getGraph());
        assertNull(workflow.getVersion());
    }

    @Test
    public void testUpdateWorkflow_keepVersionAndOwner() {
        // mock 数据：已发布、已公开
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID);
        workflowService.updateWorkflowPublicStatus(dbWorkflow.getId(), true, USER_ID, false);

        // 调用：保存草稿
        workflowService.updateWorkflow(buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "订单助手", VUE_FLOW_CONDITION_GRAPH), USER_ID);
        // 断言：线上版本、所属用户、公开状态不随保存变化；线上版本的图仍是发布时的
        AiWorkflowDO workflow = workflowMapper.selectById(dbWorkflow.getId());
        assertEquals(1, workflow.getVersion());
        assertEquals(USER_ID, workflow.getUserId());
        assertTrue(workflow.getPublicStatus());
        assertEquals(VUE_FLOW_GRAPH, workflowService.getWorkflowVersion(dbWorkflow.getId(), 1).getGraph());
        assertTrue(workflowService.isWorkflowDraftChanged(workflow));
    }

    @Test
    public void testPublishWorkflow_success() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        assertTrue(workflowService.isWorkflowDraftChanged(dbWorkflow));

        // 调用：第一次发布
        Integer version = workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID);
        // 断言：版本号从 1 开始，保存草稿快照
        assertEquals(1, version);
        AiWorkflowDO workflow = workflowMapper.selectById(dbWorkflow.getId());
        assertEquals(1, workflow.getVersion());
        assertFalse(workflowService.isWorkflowDraftChanged(workflow));
        AiWorkflowVersionDO dbVersion = workflowService.getWorkflowVersion(dbWorkflow.getId(), 1);
        assertEquals(VUE_FLOW_GRAPH, dbVersion.getGraph());
        assertEquals("发布说明", dbVersion.getRemark());

        // 调用，并断言异常：草稿没有变化时不重复发布
        assertServiceException(() -> workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID),
                WORKFLOW_PUBLISH_UNCHANGED);

        // 调用：修改草稿后再发布
        workflowService.updateWorkflow(buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "订单助手", VUE_FLOW_CONDITION_GRAPH), USER_ID);
        assertEquals(2, workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID));
        // 断言：版本号递增，旧版本不变；版本列表按版本号倒序、含各自的图快照
        assertEquals(2, workflowMapper.selectById(dbWorkflow.getId()).getVersion());
        assertEquals(VUE_FLOW_GRAPH, workflowService.getWorkflowVersion(dbWorkflow.getId(), 1).getGraph());
        assertEquals(VUE_FLOW_CONDITION_GRAPH, workflowService.getWorkflowVersion(dbWorkflow.getId(), 2).getGraph());
        List<AiWorkflowVersionDO> versions = workflowService.getWorkflowVersionList(dbWorkflow.getId());
        assertEquals(ImmutableList.of(2, 1), versions.stream().map(AiWorkflowVersionDO::getVersion).collect(Collectors.toList()));
        assertEquals(ImmutableList.of(VUE_FLOW_CONDITION_GRAPH, VUE_FLOW_GRAPH),
                versions.stream().map(AiWorkflowVersionDO::getGraph).collect(Collectors.toList()));
    }

    @Test
    public void testPublishWorkflow_graphInvalid() {
        // mock 数据：未完成的草稿
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowMapper.updateById(new AiWorkflowDO().setId(dbWorkflow.getId()).setGraph(VUE_FLOW_INCOMPLETE_GRAPH));

        // 调用，并断言异常：完整校验不通过时不能发布
        assertServiceException(() -> workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID),
                WORKFLOW_GRAPH_INVALID, "必须有且只有一个结束节点");
        // 断言：没有版本
        assertNull(workflowMapper.selectById(dbWorkflow.getId()).getVersion());
        assertEquals(0, workflowVersionMapper.selectCount());
    }

    @Test
    public void testRestoreWorkflowVersion() {
        // mock 数据：发布 v1 后修改草稿
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID);
        workflowService.updateWorkflow(buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "订单助手", VUE_FLOW_CONDITION_GRAPH), USER_ID);
        workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID);
        Long versionId = workflowService.getWorkflowVersion(dbWorkflow.getId(), 1).getId();

        // 调用，并断言异常：他人不能恢复；版本不存在
        assertServiceException(() -> workflowService.restoreWorkflowVersion(versionId, OTHER_USER_ID), WORKFLOW_NOT_OWNER);
        assertServiceException(() -> workflowService.restoreWorkflowVersion(1024L, USER_ID), WORKFLOW_VERSION_NOT_EXISTS);

        // 调用
        workflowService.restoreWorkflowVersion(versionId, USER_ID);
        // 断言：草稿恢复为 v1 的图，线上版本仍是 v2
        AiWorkflowDO workflow = workflowMapper.selectById(dbWorkflow.getId());
        assertEquals(VUE_FLOW_GRAPH, workflow.getGraph());
        assertEquals(2, workflow.getVersion());
        assertTrue(workflowService.isWorkflowDraftChanged(workflow));
    }

    @Test
    public void testDeleteWorkflow_keepVersion() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowService.publishWorkflow(buildPublishReqVO(dbWorkflow.getId()), USER_ID);

        // 调用
        workflowService.deleteWorkflow(dbWorkflow.getId(), USER_ID);
        // 断言：版本保留，历史的正式运行仍能读到运行图
        assertNull(workflowMapper.selectById(dbWorkflow.getId()));
        assertEquals(VUE_FLOW_GRAPH, workflowService.getWorkflowVersion(dbWorkflow.getId(), 1).getGraph());
    }

    @Test
    public void testUpdateWorkflowPublicStatus() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        Long id = dbWorkflow.getId();

        // 调用，并断言异常：没有发布时不能公开
        assertServiceException(() -> workflowService.updateWorkflowPublicStatus(id, true, USER_ID, false), WORKFLOW_NOT_PUBLISHED);
        workflowService.publishWorkflow(buildPublishReqVO(id), USER_ID);

        // 调用，并断言异常：他人、管理员都不能代为公开
        assertServiceException(() -> workflowService.updateWorkflowPublicStatus(id, true, OTHER_USER_ID, false), WORKFLOW_NOT_OWNER);
        assertServiceException(() -> workflowService.updateWorkflowPublicStatus(id, true, OTHER_USER_ID, true), WORKFLOW_NOT_OWNER);

        // 调用：所有者公开
        workflowService.updateWorkflowPublicStatus(id, true, USER_ID, false);
        assertTrue(workflowMapper.selectById(id).getPublicStatus());
        // 调用，并断言异常：他人不能取消公开
        assertServiceException(() -> workflowService.updateWorkflowPublicStatus(id, false, OTHER_USER_ID, false), WORKFLOW_NOT_OWNER);

        // 调用：管理员强制下架
        workflowService.updateWorkflowPublicStatus(id, false, OTHER_USER_ID, true);
        assertFalse(workflowMapper.selectById(id).getPublicStatus());
    }

    @Test
    public void testValidateWorkflowReadableAndUsable() {
        // mock 数据：私有、未发布
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        Long id = dbWorkflow.getId();

        // 调用，并断言：私有时所有者、管理员可读
        assertNotNull(workflowService.validateWorkflowReadable(id, USER_ID, false));
        assertNotNull(workflowService.validateWorkflowReadable(id, OTHER_USER_ID, true));

        // 调用，并断言异常：私有时他人不可读；没有发布时不能正式运行
        assertServiceException(() -> workflowService.validateWorkflowReadable(id, OTHER_USER_ID, false), WORKFLOW_NOT_OWNER);
        assertServiceException(() -> workflowService.validateWorkflowUsable(id, USER_ID), WORKFLOW_NOT_PUBLISHED);
        assertServiceException(() -> workflowService.validateWorkflowUsable(id, OTHER_USER_ID), WORKFLOW_NOT_OWNER);

        // 调用：发布
        workflowService.publishWorkflow(buildPublishReqVO(id), USER_ID);
        // 断言：所有者可以正式运行，他人仍不可用
        assertEquals(1, workflowService.validateWorkflowUsable(id, USER_ID).getVersion());
        assertServiceException(() -> workflowService.validateWorkflowUsable(id, OTHER_USER_ID), WORKFLOW_NOT_OWNER);
        assertServiceException(() -> workflowService.validateWorkflowUsable(id, null), WORKFLOW_NOT_OWNER);

        // 调用：公开
        workflowService.updateWorkflowPublicStatus(id, true, USER_ID, false);
        // 断言：他人可读、可以正式运行，出现在可用列表里（不含图）
        assertNotNull(workflowService.validateWorkflowReadable(id, OTHER_USER_ID, false));
        assertNotNull(workflowService.validateWorkflowUsable(id, OTHER_USER_ID));
        List<AiWorkflowDO> usableList = workflowService.getUsableWorkflowList(OTHER_USER_ID);
        assertEquals(1, usableList.size());
        assertNull(usableList.get(0).getGraph());

        // mock 数据：停用
        workflowMapper.updateById(new AiWorkflowDO().setId(id).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：他人不可读，所有人都不能正式运行
        assertServiceException(() -> workflowService.validateWorkflowReadable(id, OTHER_USER_ID, false), WORKFLOW_NOT_OWNER);
        assertServiceException(() -> workflowService.validateWorkflowUsable(id, USER_ID), WORKFLOW_DISABLED);
        // 断言
        assertTrue(workflowService.getUsableWorkflowList(USER_ID).isEmpty());
    }

    @Test
    public void testGetWorkflowPage_ownerAndPublished() {
        // mock 数据：自己的未发布、自己的已发布并公开、他人的未发布
        insertWorkflow("mine_draft", "我的草稿", CommonStatusEnum.ENABLE.getStatus(), null);
        AiWorkflowDO published = insertWorkflow("mine_published", "我的已发布", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowService.publishWorkflow(buildPublishReqVO(published.getId()), USER_ID);
        workflowService.updateWorkflowPublicStatus(published.getId(), true, USER_ID, false);
        AiWorkflowDO other = insertWorkflow("other_draft", "他人的草稿", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowMapper.updateById(new AiWorkflowDO().setId(other.getId()).setUserId(OTHER_USER_ID));

        // 我的：按所属用户；按是否已发布筛选
        AiWorkflowPageReqVO myReqVO = new AiWorkflowPageReqVO();
        myReqVO.setUserId(USER_ID);
        assertEquals(2, workflowService.getWorkflowPage(myReqVO).getTotal());
        myReqVO.setPublished(false);
        assertEquals("mine_draft", workflowService.getWorkflowPage(myReqVO).getList().get(0).getCode());
        myReqVO.setPublished(true);
        assertEquals("mine_published", workflowService.getWorkflowPage(myReqVO).getList().get(0).getCode());
        // 广场：已公开、已发布
        AiWorkflowPageReqVO marketReqVO = new AiWorkflowPageReqVO();
        marketReqVO.setPublicStatus(true);
        marketReqVO.setPublished(true);

        // 调用
        PageResult<AiWorkflowDO> marketResult = workflowService.getWorkflowPage(marketReqVO);
        // 断言
        assertEquals(1, marketResult.getTotal());
        assertEquals(published.getId(), marketResult.getList().get(0).getId());
        // 控制台：全部
        assertEquals(3, workflowService.getWorkflowPage(new AiWorkflowPageReqVO()).getTotal());
    }

    @Test
    public void testGetWorkflowOnlineVersionList() {
        // mock 数据：a 发布 v1、v2；b 发布 v1 后改了草稿未发布；c 未发布。a 也有 v1，用来区分按（编号，版本号）成对匹配
        AiWorkflowDO a = insertWorkflow("workflow_a", "工作流 A", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowService.publishWorkflow(buildPublishReqVO(a.getId()), USER_ID);
        workflowService.updateWorkflow(buildSaveReqVO(a.getId(), "workflow_a", "工作流 A", VUE_FLOW_CONDITION_GRAPH), USER_ID);
        workflowService.publishWorkflow(buildPublishReqVO(a.getId()), USER_ID);
        AiWorkflowDO b = insertWorkflow("workflow_b", "工作流 B", CommonStatusEnum.ENABLE.getStatus(), null);
        workflowService.publishWorkflow(buildPublishReqVO(b.getId()), USER_ID);
        workflowService.updateWorkflow(buildSaveReqVO(b.getId(), "workflow_b", "工作流 B", VUE_FLOW_CONDITION_GRAPH), USER_ID);
        AiWorkflowDO c = insertWorkflow("workflow_c", "工作流 C", CommonStatusEnum.ENABLE.getStatus(), null);

        // 调用
        List<AiWorkflowVersionDO> list = workflowService.getWorkflowOnlineVersionList(
                workflowMapper.selectByIds(ImmutableList.of(a.getId(), b.getId(), c.getId())));
        // 断言：只返回 a 的 v2、b 的 v1（线上版本的图，不是草稿），不含 a 的 v1，跳过未发布的 c
        assertEquals(2, list.size());
        Map<Long, AiWorkflowVersionDO> versionMap = convertMap(list, AiWorkflowVersionDO::getWorkflowId);
        assertEquals(2, versionMap.get(a.getId()).getVersion());
        assertEquals(VUE_FLOW_CONDITION_GRAPH, versionMap.get(a.getId()).getGraph());
        assertEquals(1, versionMap.get(b.getId()).getVersion());
        assertEquals(VUE_FLOW_GRAPH, versionMap.get(b.getId()).getGraph());
        // 断言：没有已发布的工作流时返回空
        assertTrue(workflowService.getWorkflowOnlineVersionList(ImmutableList.of(workflowMapper.selectById(c.getId()))).isEmpty());
        assertTrue(workflowService.getWorkflowOnlineVersionList(Collections.emptyList()).isEmpty());
    }

    @Test
    public void testFillWorkflowResourceNames_allResourceTypes() {
        // 准备参数：六类资源各引用一次；模型 12 被两个节点引用，模型 13 在循环体内
        String graph = buildResourceGraph(
                buildResourceNode("llm_1", "llm", "{\"modelId\":12}"),
                buildResourceNode("intent_1", "intent", "{\"modelId\":12}"),
                buildResourceNode("loop_1", "loop", "{}"),
                "{\"id\":\"llm_2\",\"type\":\"llm\",\"parentNode\":\"loop_1\",\"data\":{\"config\":{\"modelId\":13}}}",
                buildResourceNode("agent_1", "agent", "{\"agentId\":34}"),
                buildResourceNode("knowledge_1", "knowledge", "{\"knowledgeId\":56}"),
                buildResourceNode("mcp_1", "mcp", "{\"mcpId\":78}"),
                buildResourceNode("tool_1", "tool", "{\"toolId\":90}"),
                buildResourceNode("channel_1", "channel", "{\"channelId\":21}"));
        // mock 方法：模型；他人公开的 Agent、工具，自己私有的 MCP、渠道
        when(modelService.getModelList(eq(asSet(12L, 13L)))).thenReturn(ImmutableList.of(
                buildModel(12L, "DeepSeek V3", CommonStatusEnum.ENABLE.getStatus(), 1L),
                buildModel(13L, "通义千问", CommonStatusEnum.ENABLE.getStatus(), 1L)));
        when(agentService.getAgentList(eq(asSet(34L)))).thenReturn(ImmutableList.of(new AiAgentDO().setId(34L).setName("客服")
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPublicStatus(true).setUserId(OTHER_USER_ID)));
        when(knowledgeService.getKnowledgeList(eq(asSet(56L)))).thenReturn(
                ImmutableList.of(new AiKnowledgeDO().setId(56L).setName("产品手册")));
        when(mcpService.getMcpList(eq(asSet(78L)))).thenReturn(ImmutableList.of(new AiMcpDO().setId(78L).setName("高德地图")
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPublicStatus(false).setUserId(USER_ID)));
        when(toolService.getToolList(eq(asSet(90L)))).thenReturn(ImmutableList.of(new AiToolDO().setId(90L).setName("查询订单")
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPublicStatus(true).setUserId(OTHER_USER_ID)));
        when(channelService.getChannelList(eq(asSet(21L)))).thenReturn(ImmutableList.of(new AiChannelDO().setId(21L)
                .setName("运营群").setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(USER_ID)));
        mockResourceMapRealMethods();

        // 调用
        AiWorkflowRespVO workflow = new AiWorkflowRespVO().setGraph(graph);
        workflowService.fillWorkflowResourceNames(workflow);
        // 断言：名称按资源编号填充，重复引用只出现一次，循环体内的节点同样解析
        assertEquals(ImmutableMap.of(12L, "DeepSeek V3", 13L, "通义千问"), workflow.getModels());
        assertEquals(ImmutableMap.of(34L, "客服"), workflow.getAgents());
        assertEquals(ImmutableMap.of(56L, "产品手册"), workflow.getKnowledges());
        assertEquals(ImmutableMap.of(78L, "高德地图"), workflow.getMcps());
        assertEquals(ImmutableMap.of(90L, "查询订单"), workflow.getTools());
        assertEquals(ImmutableMap.of(21L, "运营群"), workflow.getChannels());
        // 断言：每类资源只批量查询一次
        verify(modelService).getModelList(eq(asSet(12L, 13L)));
        verify(agentService).getAgentList(eq(asSet(34L)));
        verify(knowledgeService).getKnowledgeList(eq(asSet(56L)));
        verify(mcpService).getMcpList(eq(asSet(78L)));
        verify(toolService).getToolList(eq(asSet(90L)));
        verify(channelService).getChannelList(eq(asSet(21L)));
    }

    @Test
    public void testFillWorkflowResourceNames_ignoreStatusAndOwner() {
        // 准备参数：模型 15、Agent 36 不存在
        String graph = buildResourceGraph(
                buildResourceNode("llm_1", "llm", "{\"modelId\":12}"),
                buildResourceNode("llm_2", "llm", "{\"modelId\":13}"),
                buildResourceNode("llm_3", "llm", "{\"modelId\":14}"),
                buildResourceNode("llm_4", "llm", "{\"modelId\":15}"),
                buildResourceNode("agent_1", "agent", "{\"agentId\":34}"),
                buildResourceNode("agent_2", "agent", "{\"agentId\":35}"),
                buildResourceNode("agent_3", "agent", "{\"agentId\":36}"),
                buildResourceNode("knowledge_1", "knowledge", "{\"knowledgeId\":56}"),
                buildResourceNode("mcp_1", "mcp", "{\"mcpId\":78}"),
                buildResourceNode("tool_1", "tool", "{\"toolId\":90}"),
                buildResourceNode("channel_1", "channel", "{\"channelId\":21}"),
                buildResourceNode("channel_2", "channel", "{\"channelId\":22}"));
        // mock 方法（模型）：12 的供应商不可用，13 已停用，14 已启用
        when(modelService.getModelList(eq(asSet(12L, 13L, 14L, 15L)))).thenReturn(ImmutableList.of(
                buildModel(12L, "供应商停用", CommonStatusEnum.ENABLE.getStatus(), 1L),
                buildModel(13L, "模型停用", CommonStatusEnum.DISABLE.getStatus(), 2L),
                buildModel(14L, "启用模型", CommonStatusEnum.ENABLE.getStatus(), 2L)));
        // mock 方法（其它资源）：他人私有、自己已停用、他人私有并停用的知识库、公开但已停用、他人的渠道、自己已停用的渠道
        when(agentService.getAgentList(eq(asSet(34L, 35L, 36L)))).thenReturn(ImmutableList.of(
                new AiAgentDO().setId(34L).setName("他人私有").setStatus(CommonStatusEnum.ENABLE.getStatus())
                        .setPublicStatus(false).setUserId(OTHER_USER_ID),
                new AiAgentDO().setId(35L).setName("自己停用").setStatus(CommonStatusEnum.DISABLE.getStatus())
                        .setPublicStatus(true).setUserId(USER_ID)));
        when(knowledgeService.getKnowledgeList(eq(asSet(56L)))).thenReturn(ImmutableList.of(new AiKnowledgeDO().setId(56L)
                .setName("他人知识库").setStatus(CommonStatusEnum.DISABLE.getStatus()).setPublicStatus(false).setUserId(OTHER_USER_ID)));
        when(mcpService.getMcpList(eq(asSet(78L)))).thenReturn(ImmutableList.of(new AiMcpDO().setId(78L).setName("他人私有")
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPublicStatus(false).setUserId(OTHER_USER_ID)));
        when(toolService.getToolList(eq(asSet(90L)))).thenReturn(ImmutableList.of(new AiToolDO().setId(90L).setName("公开停用")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()).setPublicStatus(true).setUserId(OTHER_USER_ID)));
        when(channelService.getChannelList(eq(asSet(21L, 22L)))).thenReturn(ImmutableList.of(
                new AiChannelDO().setId(21L).setName("他人渠道").setStatus(CommonStatusEnum.ENABLE.getStatus()).setUserId(OTHER_USER_ID),
                new AiChannelDO().setId(22L).setName("自己停用").setStatus(CommonStatusEnum.DISABLE.getStatus()).setUserId(USER_ID)));
        mockResourceMapRealMethods();

        // 调用
        AiWorkflowVersionRespVO version = new AiWorkflowVersionRespVO().setGraph(graph);
        AiWorkflowVersionRespVO otherVersion = new AiWorkflowVersionRespVO().setGraph(
                buildResourceGraph(buildResourceNode("agent_1", "agent", "{\"agentId\":34}")));
        workflowService.fillWorkflowVersionResourceNames(Arrays.asList(version, otherVersion));
        // 断言：名称不按资源状态、归属、供应商过滤，不存在的模型 15、Agent 36 省略
        assertEquals(ImmutableMap.of(12L, "供应商停用", 13L, "模型停用", 14L, "启用模型"), version.getModels());
        assertEquals(ImmutableMap.of(34L, "他人私有", 35L, "自己停用"), version.getAgents());
        assertEquals(ImmutableMap.of(56L, "他人知识库"), version.getKnowledges());
        assertEquals(ImmutableMap.of(78L, "他人私有"), version.getMcps());
        assertEquals(ImmutableMap.of(90L, "公开停用"), version.getTools());
        assertEquals(ImmutableMap.of(21L, "他人渠道", 22L, "自己停用"), version.getChannels());
        // 断言：另一份图只引用 Agent 34，只填充它，不带上前一份图的其它名称
        assertEquals(ImmutableMap.of(34L, "他人私有"), otherVersion.getAgents());
        assertNull(otherVersion.getModels());
        assertNull(otherVersion.getKnowledges());
        assertNull(otherVersion.getMcps());
        assertNull(otherVersion.getTools());
        assertNull(otherVersion.getChannels());
        // 断言：两份图引用的 Agent 合并后只查询一次
        verify(agentService).getAgentList(eq(asSet(34L, 35L, 36L)));
    }

    @Test
    public void testFillWorkflowResourceNames_draftAndVersionIsolated() {
        // 准备参数：版本 1 的图与草稿相同、引用 Agent 34 和模型 12，版本 2、3 的图相同、引用 Agent 35 和模型 13
        String draftGraph = buildResourceGraph(buildResourceNode("agent_1", "agent", "{\"agentId\":34}"),
                buildResourceNode("llm_1", "llm", "{\"modelId\":12}"));
        String versionGraph = buildResourceGraph(buildResourceNode("agent_1", "agent", "{\"agentId\":35}"),
                buildResourceNode("llm_1", "llm", "{\"modelId\":13}"));
        List<AiWorkflowVersionRespVO> versions = Arrays.asList(new AiWorkflowVersionRespVO().setGraph(draftGraph),
                new AiWorkflowVersionRespVO().setGraph(versionGraph), new AiWorkflowVersionRespVO().setGraph(versionGraph));
        // mock 方法
        when(agentService.getAgentList(eq(asSet(34L, 35L)))).thenReturn(ImmutableList.of(
                new AiAgentDO().setId(34L).setName("草稿 Agent").setStatus(CommonStatusEnum.ENABLE.getStatus())
                        .setPublicStatus(false).setUserId(USER_ID),
                new AiAgentDO().setId(35L).setName("版本 Agent").setStatus(CommonStatusEnum.ENABLE.getStatus())
                        .setPublicStatus(false).setUserId(USER_ID)));
        when(modelService.getModelList(eq(asSet(12L, 13L)))).thenReturn(ImmutableList.of(
                buildModel(12L, "DeepSeek V3", CommonStatusEnum.ENABLE.getStatus(), 1L),
                buildModel(13L, "通义千问", CommonStatusEnum.DISABLE.getStatus(), 1L)));
        // mock 方法：只引用了 Agent、模型，它们的 Map 走真实的 default 实现
        doCallRealMethod().when(agentService).getAgentMap(any());
        doCallRealMethod().when(modelService).getModelMap(any());

        // 调用
        workflowService.fillWorkflowVersionResourceNames(versions);
        // 断言：跨图只查询一次，每个版本只填充自己的图引用的，不串名
        assertEquals(ImmutableMap.of(34L, "草稿 Agent"), versions.get(0).getAgents());
        assertEquals(ImmutableMap.of(12L, "DeepSeek V3"), versions.get(0).getModels());
        for (AiWorkflowVersionRespVO version : versions.subList(1, 3)) {
            assertEquals(ImmutableMap.of(35L, "版本 Agent"), version.getAgents());
            assertEquals(ImmutableMap.of(13L, "通义千问"), version.getModels());
        }
        verify(agentService).getAgentList(eq(asSet(34L, 35L)));
        verify(modelService).getModelList(eq(asSet(12L, 13L)));
    }

    @Test
    public void testFillWorkflowResourceNames_noReference() {
        // 准备参数：空、非 JSON 对象、缺少或畸形的节点数组、没有引用资源的图
        List<String> graphs = Arrays.asList(null, "", "{}", "abc", "[1]", "{\"nodes\":\"bad\"}",
                "{\"nodes\":[1,\"x\",{\"id\":\"a\"},{\"id\":\"b\",\"type\":\"llm\",\"data\":\"bad\"}]}",
                VUE_FLOW_GRAPH, VUE_FLOW_INCOMPLETE_GRAPH, NOT_VUE_FLOW_GRAPH);

        // 调用
        List<AiWorkflowVersionRespVO> versions = convertList(graphs, graph -> new AiWorkflowVersionRespVO().setGraph(graph));
        workflowService.fillWorkflowVersionResourceNames(versions);
        workflowService.fillWorkflowVersionResourceNames(Collections.emptyList());
        // 断言：不填充资源名称，也不查询资源
        versions.forEach(AiWorkflowServiceImplTest::assertNoResourceNames);
        verifyNoInteractions(modelService, agentService, knowledgeService, mcpService, toolService, channelService);
    }

    @Test
    public void testFillWorkflowResourceNames_ignoreUnrelatedConfig() {
        // 准备参数：其它节点里的同名字段、节点里的其它资源字段、不是正整数的编号、未知类型的节点
        String graph = buildResourceGraph(
                buildResourceNode("template_1", "template", "{\"modelId\":12,\"template\":\"你好\"}"),
                buildResourceNode("search_1", "search", "{\"modelId\":12,\"agentId\":34}"),
                buildResourceNode("llm_1", "llm", "{\"modelId\":\"12\",\"toolId\":90,\"knowledgeId\":56}"),
                buildResourceNode("agent_1", "agent", "{\"agentId\":-1,\"modelId\":12}"),
                buildResourceNode("knowledge_1", "knowledge", "{\"knowledgeId\":1.5}"),
                buildResourceNode("mcp_1", "mcp", "{\"mcpId\":0}"),
                buildResourceNode("tool_1", "tool", "{\"toolId\":true}"),
                buildResourceNode("channel_1", "channel", "{\"channelId\":null}"),
                buildResourceNode("unknown_1", "unknown", "{\"mcpId\":78}"));

        // 调用
        AiWorkflowVersionRespVO version = new AiWorkflowVersionRespVO().setGraph(graph);
        workflowService.fillWorkflowVersionResourceNames(Collections.singletonList(version));
        // 断言：都不算资源引用，不查询资源
        assertNoResourceNames(version);
        verifyNoInteractions(modelService, agentService, knowledgeService, mcpService, toolService, channelService);
    }

    private static void assertNoResourceNames(AiWorkflowVersionRespVO version) {
        assertNull(version.getModels());
        assertNull(version.getAgents());
        assertNull(version.getKnowledges());
        assertNull(version.getMcps());
        assertNull(version.getTools());
        assertNull(version.getChannels());
    }

    /**
     * 六类资源的 Map 走真实的 default 实现：基于已 mock 的列表方法组装，不直接模拟 Map 结果
     */
    private void mockResourceMapRealMethods() {
        doCallRealMethod().when(modelService).getModelMap(any());
        doCallRealMethod().when(agentService).getAgentMap(any());
        doCallRealMethod().when(knowledgeService).getKnowledgeMap(any());
        doCallRealMethod().when(mcpService).getMcpMap(any());
        doCallRealMethod().when(toolService).getToolMap(any());
        doCallRealMethod().when(channelService).getChannelMap(any());
    }

    private static String buildResourceGraph(String... nodes) {
        return "{\"nodes\":[" + String.join(",", nodes) + "],\"edges\":[]}";
    }

    private static String buildResourceNode(String id, String type, String config) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"data\":{\"config\":" + config + "}}";
    }

    private static AiModelDO buildModel(Long id, String name, Integer status, Long providerId) {
        return new AiModelDO().setId(id).setName(name).setStatus(status).setProviderId(providerId);
    }

    private static AiWorkflowPublishReqVO buildPublishReqVO(Long id) {
        AiWorkflowPublishReqVO reqVO = new AiWorkflowPublishReqVO();
        reqVO.setId(id);
        reqVO.setRemark("发布说明");
        return reqVO;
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
        AiWorkflowDO workflow = new AiWorkflowDO().setCode(code).setName(name).setGraph(VUE_FLOW_GRAPH).setStatus(status)
                .setUserId(USER_ID).setPublicStatus(false);
        workflow.setCreateTime(createTime);
        workflowMapper.insert(workflow);
        return workflow;
    }

}
