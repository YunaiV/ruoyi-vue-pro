package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowTestReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiWorkflowServiceImpl} 的单元测试类
 *
 * 重点：工作流标识唯一、分页筛选、试运行前拒绝已不支持的 LLM 节点；不执行真实的工作流
 *
 * @author 芋道源码
 */
@Import(AiWorkflowServiceImpl.class)
public class AiWorkflowServiceImplTest extends BaseDbUnitTest {

    /**
     * 不含 LLM 节点的工作流模型
     */
    private static final String GRAPH = "{\"nodes\":[{\"id\":\"1\",\"type\":\"startNode\"}]}";
    /**
     * 包含旧 LLM 节点的工作流模型
     */
    private static final String GRAPH_LLM = "{\"nodes\":[{\"id\":\"1\",\"type\":\"startNode\"},{\"id\":\"2\",\"type\":\"llmNode\"}]}";

    @Resource
    private AiWorkflowServiceImpl workflowService;

    @Resource
    private AiWorkflowMapper workflowMapper;

    @Test
    public void testCreateWorkflow_success() {
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "order_assistant", "订单助手");

        // 调用
        Long id = workflowService.createWorkflow(reqVO);
        // 断言
        AiWorkflowDO workflow = workflowMapper.selectById(id);
        assertNotNull(workflow);
        assertEquals("order_assistant", workflow.getCode());
        assertEquals("订单助手", workflow.getName());
        assertEquals(GRAPH, workflow.getGraph());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), workflow.getStatus());
    }

    @Test
    public void testCreateWorkflow_codeExists() {
        // mock 数据（标识已被使用）
        insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(null, "order_assistant", "另一个订单助手");

        // 调用，并断言异常
        assertServiceException(() -> workflowService.createWorkflow(reqVO), WORKFLOW_CODE_EXISTS);
        // 断言：没有新增
        assertEquals(1, workflowMapper.selectCount());
    }

    @Test
    public void testUpdateWorkflow_success() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：标识不变，只改名称
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "order_assistant", "新的名称");

        // 调用
        workflowService.updateWorkflow(reqVO);
        // 断言
        AiWorkflowDO workflow = workflowMapper.selectById(dbWorkflow.getId());
        assertEquals("order_assistant", workflow.getCode());
        assertEquals("新的名称", workflow.getName());
    }

    @Test
    public void testUpdateWorkflow_notExists() {
        // 准备参数
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(1024L, "order_assistant", "订单助手");

        // 调用，并断言异常
        assertServiceException(() -> workflowService.updateWorkflow(reqVO), WORKFLOW_NOT_EXISTS);
    }

    @Test
    public void testUpdateWorkflow_codeUsedByOther() {
        // mock 数据
        AiWorkflowDO dbWorkflow = insertWorkflow("order_assistant", "订单助手", CommonStatusEnum.ENABLE.getStatus(), null);
        insertWorkflow("refund_assistant", "退款助手", CommonStatusEnum.ENABLE.getStatus(), null);
        // 准备参数：改成另一个工作流的标识
        AiWorkflowSaveReqVO reqVO = buildSaveReqVO(dbWorkflow.getId(), "refund_assistant", "订单助手");

        // 调用，并断言异常
        assertServiceException(() -> workflowService.updateWorkflow(reqVO), WORKFLOW_CODE_EXISTS);
        // 断言：没有更新
        assertEquals("order_assistant", workflowMapper.selectById(dbWorkflow.getId()).getCode());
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
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(dbWorkflow.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testTestWorkflow_llmNodeNotSupported() {
        // 准备参数：直接提交模型，其中包含旧的 LLM 节点
        AiWorkflowTestReqVO reqVO = new AiWorkflowTestReqVO().setGraph(GRAPH_LLM);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.testWorkflow(reqVO), WORKFLOW_LLM_NODE_NOT_SUPPORTED);
    }

    @Test
    public void testTestWorkflow_savedGraphLlmNodeNotSupported() {
        // mock 数据（已保存的模型包含旧的 LLM 节点）
        AiWorkflowDO dbWorkflow = new AiWorkflowDO().setCode("order_assistant").setName("订单助手").setGraph(GRAPH_LLM)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        workflowMapper.insert(dbWorkflow);
        // 准备参数：没有提交模型，按编号读取已保存的模型
        AiWorkflowTestReqVO reqVO = new AiWorkflowTestReqVO().setId(dbWorkflow.getId());

        // 调用，并断言异常
        assertServiceException(() -> workflowService.testWorkflow(reqVO), WORKFLOW_LLM_NODE_NOT_SUPPORTED);
    }

    @Test
    public void testTestWorkflow_notExists() {
        // 准备参数：没有提交模型，编号对应的工作流不存在
        AiWorkflowTestReqVO reqVO = new AiWorkflowTestReqVO().setId(1024L);

        // 调用，并断言异常
        assertServiceException(() -> workflowService.testWorkflow(reqVO), WORKFLOW_NOT_EXISTS);
    }

    private static AiWorkflowSaveReqVO buildSaveReqVO(Long id, String code, String name) {
        return new AiWorkflowSaveReqVO().setId(id).setCode(code).setName(name).setGraph(GRAPH)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private AiWorkflowDO insertWorkflow(String code, String name, Integer status, LocalDateTime createTime) {
        AiWorkflowDO workflow = new AiWorkflowDO().setCode(code).setName(name).setGraph(GRAPH).setStatus(status);
        workflow.setCreateTime(createTime);
        workflowMapper.insert(workflow);
        return workflow;
    }

}
