package cn.iocoder.yudao.module.ai1.service.automation;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import jakarta.validation.Valid;

/**
 * AI 定时任务 Service 接口
 *
 * @author 芋道源码
 */
public interface AiAutomationService {

    // ========== 我的：增删改查、启停、执行 ==========

    /**
     * 新增定时任务，归属于该用户
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createAutomation(@Valid AiAutomationSaveReqVO createReqVO, Long userId);

    /**
     * 更新定时任务，只能更新该用户的任务
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateAutomation(@Valid AiAutomationSaveReqVO updateReqVO, Long userId);

    /**
     * 更新定时任务状态：启用（运行中）、暂停；只能更新该用户的任务
     *
     * @param id     编号
     * @param status 状态
     * @param userId 用户编号
     */
    void updateAutomationStatus(Long id, Integer status, Long userId);

    /**
     * 删除定时任务，同时删除执行记录；只能删除该用户的任务
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteAutomation(Long id, Long userId);

    /**
     * 查询定时任务
     *
     * @param id 编号
     * @return 定时任务
     */
    AiAutomationDO getAutomation(Long id);

    /**
     * 查询定时任务分页
     *
     * @param pageReqVO 分页查询；我的任务由调用方填充用户编号
     * @return 定时任务分页
     */
    PageResult<AiAutomationDO> getAutomationPage(AiAutomationPageReqVO pageReqVO);

    /**
     * 立即执行一次定时任务：写入执行记录后异步执行，暂停中的任务也可以执行；只能执行该用户的任务
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 执行记录编号
     */
    Long executeAutomation(Long id, Long userId);

    // ========== 调度 ==========

    /**
     * 触发到点的定时任务：扫描当前租户运行中的任务，Cron 在上次执行之后、当前时间之前有触发点的，以「定时触发」异步执行一次
     *
     * @return 触发的任务数量
     */
    int triggerDueAutomations();

    /**
     * 回写执行结束：只更新仍是执行中的执行记录，回写成功时同步任务的最近一次执行状态
     *
     * @param automationLog 执行中的执行记录
     * @param updateObj     执行结果
     * @return 是否回写；记录已被删除、被超时收尾时返回 false
     */
    boolean updateAutomationLogFinished(AiAutomationLogDO automationLog, AiAutomationLogDO updateObj);

    // ========== 引用校验：删除 Agent、工作流时使用 ==========

    /**
     * 校验 Agent 没有被定时任务使用
     *
     * @param agentId Agent 编号
     */
    void validateAgentNotUsed(Long agentId);

    /**
     * 校验工作流没有被定时任务使用
     *
     * @param workflowId 工作流编号
     */
    void validateWorkflowNotUsed(Long workflowId);

}
