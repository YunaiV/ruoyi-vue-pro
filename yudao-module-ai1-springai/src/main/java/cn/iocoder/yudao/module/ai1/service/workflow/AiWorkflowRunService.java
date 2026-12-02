package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;

import java.time.LocalDateTime;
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

    // ========== 执行过程的读写：供执行器、检查点 Saver 使用 ==========

    /**
     * 条件更新运行：只在状态仍为 whereStatus 时更新，用于运行结束、停止、残留清理之间先到者生效
     *
     * @param id          运行编号
     * @param whereStatus 当前状态
     * @param updateObj   更新内容
     * @return 更新条数：0 表示状态已变化
     */
    int updateWorkflowRunByIdAndStatus(Long id, Integer whereStatus, AiWorkflowRunDO updateObj);

    /**
     * 获得运行状态：只查询状态列，节点开始前判断是否已停止
     *
     * @param id 运行编号
     * @return 状态；运行不存在时为 null
     */
    Integer getWorkflowRunStatus(Long id);

    /**
     * 获得指定状态、开始时间早于指定时间的运行列表：不忽略租户，调用方需在忽略租户的上下文中调用；
     * 只返回编号、状态、开始时间、租户编号，用于清理残留运行
     *
     * @param status    状态
     * @param startTime 开始时间（不含）
     * @return 运行列表
     */
    List<AiWorkflowRunDO> getWorkflowRunListByStatusAndStartTimeLt(Integer status, LocalDateTime startTime);

    /**
     * 更新运行的检查点
     *
     * @param id         运行编号
     * @param checkpoint 检查点 JSON；为空时清空
     */
    // TODO @AI：方法名，要是完整的动名词，都u检查下；
    void updateWorkflowRunCheckpoint(Long id, String checkpoint);

    /**
     * 创建节点运行
     *
     * @param nodeRun 节点运行，插入后回填编号
     * @return 节点运行编号
     */
    // TODO @AI：方法名，要是完整的动名词，都u检查下；
    Long createNodeRun(AiWorkflowNodeRunDO nodeRun);

    /**
     * 条件更新节点运行：只在状态仍为 whereStatus 时更新
     *
     * @param id          节点运行编号
     * @param whereStatus 当前状态
     * @param updateObj   更新内容
     * @return 更新条数：0 表示状态已变化
     */
    // TODO @AI：方法名，要是完整的动名词，都u检查下；
    int updateNodeRunByIdAndStatus(Long id, Integer whereStatus, AiWorkflowNodeRunDO updateObj);

    // TODO @AI：方法名，要是完整的动名词，都u检查下；
    /**
     * 条件更新运行下的节点运行：只更新状态仍为 whereStatus 的
     *
     * @param runId       运行编号
     * @param whereStatus 当前状态
     * @param updateObj   更新内容
     * @return 更新条数
     */
    int updateNodeRunByRunIdAndStatus(Long runId, Integer whereStatus, AiWorkflowNodeRunDO updateObj);

}
