package cn.iocoder.yudao.module.ai1.service.automation;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.log.AiAutomationLogPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import jakarta.validation.Valid;

import java.time.LocalDateTime;

/**
 * AI 定时任务执行记录 Service 接口
 *
 * @author 芋道源码
 */
public interface AiAutomationLogService {

    /**
     * 写入执行中的执行记录
     *
     * @param automationId 定时任务编号
     * @param triggerMode  触发方式
     * @param startTime    开始时间
     * @return 执行中的执行记录
     */
    AiAutomationLogDO createAutomationLog(Long automationId, Integer triggerMode, LocalDateTime startTime);

    /**
     * 回写执行结束：补上结束时间、耗时，只更新仍是执行中的记录
     *
     * @param automationLog 执行中的执行记录
     * @param updateObj     执行结果
     * @return 是否回写；记录已被删除、被超时收尾时返回 false
     */
    boolean updateAutomationLogFinished(AiAutomationLogDO automationLog, AiAutomationLogDO updateObj);

    /**
     * 把超时仍是执行中的记录（实例重启等原因没有回写）收尾为失败；按执行中的状态条件更新，执行线程之后的推送、回写会跳过
     *
     * @param automationId 定时任务编号；为空时处理当前租户的全部任务
     * @param now          当前时间
     */
    void updateStaleAutomationLogListFailed(Long automationId, LocalDateTime now);

    /**
     * 删除定时任务的全部执行记录
     *
     * @param automationId 定时任务编号
     */
    void deleteAutomationLogListByAutomationId(Long automationId);

    /**
     * 判断任务是否有执行中的记录：超过执行超时仍是执行中的（实例重启等原因没有回写）不算
     *
     * @param automationId 定时任务编号
     * @param now          当前时间
     * @return 是否执行中
     */
    boolean isAutomationExecuting(Long automationId, LocalDateTime now);

    /**
     * 查询定时任务执行记录，不校验归属
     *
     * @param id 执行记录编号
     * @return 执行记录
     */
    AiAutomationLogDO getAutomationLog(Long id);

    /**
     * 查询定时任务执行记录，只能查询该用户任务的执行记录
     *
     * @param id     执行记录编号
     * @param userId 用户编号
     * @return 执行记录；不存在或不属于该用户时返回 null
     */
    AiAutomationLogDO getAutomationLog(Long id, Long userId);

    /**
     * 查询定时任务执行记录分页，只能查询该用户任务的执行记录
     *
     * @param pageReqVO 分页查询
     * @param userId    用户编号
     * @return 执行记录分页
     */
    PageResult<AiAutomationLogDO> getAutomationLogPage(@Valid AiAutomationLogPageReqVO pageReqVO, Long userId);

}
