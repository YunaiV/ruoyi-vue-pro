package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowNodeDebugReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowNodeDebugRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunConfirmReqVO;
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
     * 单节点试跑：用手填的上游输出执行当前画布里的一个节点；不创建运行、不记录节点运行，只能试跑自己的工作流
     *
     * @param reqVO  试跑信息
     * @param userId 用户编号
     * @return 试跑结果：成功时带输入、输出，失败时带失败原因
     */
    AiWorkflowNodeDebugRespVO debugWorkflowNode(AiWorkflowNodeDebugReqVO reqVO, Long userId);

    /**
     * 停止运行中、等待确认的运行
     *
     * @param id 运行编号
     */
    void stopWorkflowRun(Long id);

    /**
     * 提交人工确认，从挂起处继续执行：第一个有效提交生效，之后的提交提示已被处理
     *
     * @param reqVO  提交内容
     * @param userId 确认人
     */
    void confirmWorkflowRun(AiWorkflowRunConfirmReqVO reqVO, Long userId);

    /**
     * 校验运行存在
     *
     * @param id 运行编号
     * @return 运行
     */
    AiWorkflowRunDO validateWorkflowRunExists(Long id);

    /**
     * 查询运行，并校验存在、可以被指定用户访问：触发用户本人、工作流的所有者；管理员可访问全部
     *
     * @param id     运行编号
     * @param userId 用户编号
     * @param manage 是否拥有工作流管理权限
     * @return 运行
     */
    AiWorkflowRunDO validateWorkflowRunAccessible(Long id, Long userId, boolean manage);

    /**
     * 查询本次运行使用的图：草稿调试为运行上保存的图，正式运行按版本号读取工作流版本的图
     *
     * @param run 运行，需包含工作流编号、版本号、图
     * @return 图 JSON；正式运行的版本不存在时为空
     */
    String getWorkflowRunGraph(AiWorkflowRunDO run);

    /**
     * 查询运行的节点摘要（不含输入、输出），按开始时间升序
     *
     * @param runId 运行编号
     * @return 节点运行列表
     */
    List<AiWorkflowNodeRunDO> getWorkflowNodeRunSummaryList(Long runId);

    /**
     * 查询 AI 工作流节点运行（含输入、输出快照）
     *
     * @param runId          运行编号
     * @param nodeKey        节点编号
     * @param iterationIndex 循环轮次；循环外为 {@link AiWorkflowNodeRunDO#ITERATION_INDEX_NONE}
     * @return 节点运行
     */
    AiWorkflowNodeRunDO getWorkflowNodeRun(Long runId, String nodeKey, Integer iterationIndex);

    /**
     * 查询 AI 工作流运行分页（不含图、入参、输出）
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
     * 查询运行状态：只查询状态列，节点开始前判断是否已停止
     *
     * @param id 运行编号
     * @return 状态；运行不存在时为 null
     */
    Integer getWorkflowRunStatus(Long id);

    /**
     * 查询指定状态、开始时间早于指定时间的运行列表：不忽略租户，调用方需在忽略租户的上下文中调用；
     * 只返回编号、状态、开始时间、租户编号，用于清理残留运行
     *
     * @param status    状态
     * @param startTime 开始时间（不含）
     * @return 运行列表
     */
    List<AiWorkflowRunDO> getWorkflowRunListByStatusAndStartTimeLt(Integer status, LocalDateTime startTime);

    /**
     * 查询指定状态的运行列表：不忽略租户，调用方需在忽略租户的上下文中调用；只返回编号、状态、开始时间、租户编号
     *
     * @param status 状态
     * @return 运行列表
     */
    List<AiWorkflowRunDO> getWorkflowRunListByStatus(Integer status);

    /**
     * 查询待恢复的运行列表：运行中且有检查点，即已提交确认、还没领取恢复的运行。
     * 不忽略租户，调用方需在忽略租户的上下文中调用；返回完整字段（含图、检查点）
     *
     * @return 运行列表
     */
    List<AiWorkflowRunDO> getWorkflowRunListToResume();

    /**
     * 领取恢复：运行仍为运行中、并且库中检查点仍是本次恢复请求带的检查点时清空检查点，
     * 多个恢复请求（提交确认、启动恢复）之间先到者生效；滞后的请求不会领取下一次等待的检查点
     *
     * @param id         运行编号
     * @param checkpoint 恢复请求带的检查点 JSON（提交确认、启动恢复时从库中读出）
     * @return 是否领取到；已停止、已由其它请求领取、已进入下一次等待时为 false
     */
    boolean claimWorkflowRunResume(Long id, String checkpoint);

    /**
     * 挂起等待确认：在一个事务中把运行从运行中改为等待确认并写入检查点，再插入等待确认的节点运行；
     * 三者同时提交，不会出现「有检查点、没有等待确认的节点运行」
     *
     * @param runId      运行编号
     * @param checkpoint 挂起时的检查点 JSON
     * @param nodeRun    等待确认的节点运行，插入后回填编号
     * @return 是否挂起；运行已不在运行中（例如说已停止）时为 false，不写检查点、不插入
     */
    boolean waitWorkflowRun(Long runId, String checkpoint, AiWorkflowNodeRunDO nodeRun);

    /**
     * 等待确认超时时，把运行与本次等待确认的节点运行改为失败；不要在其它事务内调用（未命中本次等待时会回滚所在事务）
     *
     * @param run 运行
     * @return 是否已超时并改为失败
     */
    boolean expireWorkflowRunIfTimeout(AiWorkflowRunDO run);

    /**
     * 更新运行的检查点：写入只在运行中时生效（停止等先到时不写）；清空不限状态。挂起时的写入见 {@link #waitWorkflowRun}
     *
     * 清空由现有路径负责：恢复执行的运行结束、失败时 Saver 释放；恢复执行开始时领取（{@link #claimWorkflowRunResume}）；
     * 停止（{@link #stopWorkflowRun}）、等待确认超时（{@link #expireWorkflowRunIfTimeout}）在改状态的同一条更新中清空
     *
     * @param id         运行编号
     * @param checkpoint 检查点 JSON；为空时清空
     */
    void updateWorkflowRunCheckpoint(Long id, String checkpoint);

    /**
     * 写入节点运行的结果（成功、失败）：在一个事务中先条件更新运行（仍为运行中，锁住运行行），再条件更新节点运行（仍为运行中）。
     * 与停止相同的加锁顺序（先运行、再节点运行），停止未提交时等待、已提交时不写，停止之后节点不会再变为成功、失败
     *
     * @param runId     运行编号
     * @param id        节点运行编号
     * @param updateObj 更新内容
     * @return 更新条数：0 表示运行或节点运行已不在运行中（例如说已停止）
     */
    int finishWorkflowNodeRun(Long runId, Long id, AiWorkflowNodeRunDO updateObj);

    /**
     * 查询节点运行：含输入、输出快照，不校验运行，供执行器使用
     *
     * @param runId          运行编号
     * @param nodeKey        图中的节点编号
     * @param iterationIndex 循环轮次；循环外为 -1
     * @return 节点运行；不存在时为 null
     */
    AiWorkflowNodeRunDO getWorkflowNodeRunByRunIdAndNodeKeyAndIterationIndex(Long runId, String nodeKey, Integer iterationIndex);

    /**
     * 新增节点运行
     *
     * @param nodeRun 节点运行，插入后回填编号
     * @return 节点运行编号
     */
    Long createWorkflowNodeRun(AiWorkflowNodeRunDO nodeRun);

    /**
     * 条件更新节点运行：只在状态仍为 whereStatus 时更新
     *
     * @param id          节点运行编号
     * @param whereStatus 当前状态
     * @param updateObj   更新内容
     * @return 更新条数：0 表示状态已变化
     */
    int updateWorkflowNodeRunByIdAndStatus(Long id, Integer whereStatus, AiWorkflowNodeRunDO updateObj);

    /**
     * 条件更新运行下的节点运行：只更新状态仍为 whereStatus 的
     *
     * @param runId       运行编号
     * @param whereStatus 当前状态
     * @param updateObj   更新内容
     * @return 更新条数
     */
    int updateWorkflowNodeRunListByRunIdAndStatus(Long runId, Integer whereStatus, AiWorkflowNodeRunDO updateObj);

}
