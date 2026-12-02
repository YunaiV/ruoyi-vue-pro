package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;

import java.util.List;
import java.util.Map;

/**
 * AI 工作流运行 Service 接口
 *
 * @author 芋道源码
 */
public interface AiWorkflowRunService {

    /**
     * 调试：运行传入的图（可以是未保存的修改），复制为本次运行的快照
     *
     * @param workflowId 工作流编号
     * @param graph      图 JSON
     * @param inputs     调用参数
     * @param userId     触发用户编号
     * @return 运行编号
     */
    Long debugWorkflow(Long workflowId, String graph, Map<String, Object> inputs, Long userId);

    /**
     * 运行已保存的图，复制为本次运行的快照
     *
     * 也是后端调用方的入口：调用方需在工作流所属租户内调用（例如说 TenantUtils.execute），授权由调用方负责
     *
     * @param workflowId 工作流编号
     * @param inputs     调用参数
     * @param userId     触发用户编号，可为空（无用户的系统调用）
     * @return 运行编号
     */
    Long executeWorkflow(Long workflowId, Map<String, Object> inputs, Long userId);

    /**
     * 停止运行中的运行
     *
     * @param id 运行编号
     */
    void stopWorkflowRun(Long id);

    /**
     * 获得运行，并校验存在
     *
     * @param id 运行编号
     * @return 运行
     */
    AiWorkflowRunDO validateWorkflowRunExists(Long id);

    /**
     * 获得运行的节点摘要（不含输入、输出），按开始时间升序
     *
     * @param runId 运行编号
     * @return 节点运行列表
     */
    List<AiWorkflowNodeRunDO> getNodeRunSummaryList(Long runId);

    /**
     * 获得单个节点的运行记录（含输入、输出快照）
     *
     * @param runId   运行编号
     * @param nodeKey 节点编号
     * @return 节点运行
     */
    AiWorkflowNodeRunDO getNodeRun(Long runId, String nodeKey);

    /**
     * 获得运行分页（不含图、入参、输出）
     *
     * @param pageReqVO 分页查询
     * @return 运行分页
     */
    PageResult<AiWorkflowRunDO> getWorkflowRunPage(AiWorkflowRunPageReqVO pageReqVO);

}
