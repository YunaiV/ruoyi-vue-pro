package cn.iocoder.yudao.module.ai.service.automation;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.automation.vo.log.AiAutomationLogPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai.dal.mysql.automation.AiAutomationLogMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.automation.AiAutomationMapper;
import cn.iocoder.yudao.module.ai.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai.enums.automation.AiAutomationTargetTypeEnum;
import cn.iocoder.yudao.module.ai.enums.automation.AiAutomationTriggerModeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.AUTOMATION_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiAutomationLogServiceImpl} 的单元测试：覆盖写入、回写结束、超时收尾、执行中判断、删除、归属查询
 *
 * @author 芋道源码
 */
@Import({AiAutomationLogServiceImpl.class, YudaoAiProperties.class})
public class AiAutomationLogServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Resource
    private AiAutomationLogServiceImpl automationLogService;

    @Resource
    private AiAutomationMapper automationMapper;
    @Resource
    private AiAutomationLogMapper automationLogMapper;

    @Resource
    private YudaoAiProperties aiProperties;

    @Test
    public void testCreateAutomationLog() {
        // 准备参数
        Long automationId = insertAutomation(USER_ID);
        LocalDateTime startTime = LocalDateTime.now().withNano(0);

        // 调用
        AiAutomationLogDO automationLog = automationLogService.createAutomationLog(automationId,
                AiAutomationTriggerModeEnum.MANUAL.getMode(), startTime);
        // 断言：写入执行中的记录
        AiAutomationLogDO dbLog = automationLogMapper.selectById(automationLog.getId());
        assertEquals(automationId, dbLog.getAutomationId());
        assertEquals(AiAutomationTriggerModeEnum.MANUAL.getMode(), dbLog.getTriggerMode());
        assertEquals(AiAutomationLogStatusEnum.RUNNING.getStatus(), dbLog.getStatus());
        assertEquals(startTime, dbLog.getStartTime());
    }

    @Test
    public void testUpdateAutomationLogFinished() {
        // mock 数据
        Long automationId = insertAutomation(USER_ID);
        AiAutomationLogDO automationLog = insertAutomationLog(automationId, AiAutomationLogStatusEnum.RUNNING.getStatus(),
                LocalDateTime.now().minusSeconds(3));

        // 调用
        boolean updated = automationLogService.updateAutomationLogFinished(automationLog,
                new AiAutomationLogDO().setStatus(AiAutomationLogStatusEnum.SUCCESS.getStatus()).setOutputSummary("ok"));
        // 断言：回写结果、结束时间、耗时
        assertTrue(updated);
        AiAutomationLogDO dbLog = automationLogMapper.selectById(automationLog.getId());
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), dbLog.getStatus());
        assertEquals("ok", dbLog.getOutputSummary());
        assertNotNull(dbLog.getEndTime());
        assertTrue(dbLog.getDurationMs() >= 0);

        // 调用：记录已不是执行中，再次回写
        boolean updatedAgain = automationLogService.updateAutomationLogFinished(automationLog,
                new AiAutomationLogDO().setStatus(AiAutomationLogStatusEnum.FAILED.getStatus()));
        // 断言：忽略，不覆盖已结束的结果
        assertFalse(updatedAgain);
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(),
                automationLogMapper.selectById(automationLog.getId()).getStatus());
    }

    @Test
    public void testUpdateStaleAutomationLogListFailed() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // mock 数据（本任务：一条过期、一条没过期的执行中记录）
        Long automationId = insertAutomation(USER_ID);
        AiAutomationLogDO staleLog = insertAutomationLog(automationId, AiAutomationLogStatusEnum.RUNNING.getStatus(),
                now.minusHours(2));
        AiAutomationLogDO runningLog = insertAutomationLog(automationId, AiAutomationLogStatusEnum.RUNNING.getStatus(),
                now.minusMinutes(10));
        // mock 数据（其他任务：过期的执行中记录）
        Long otherAutomationId = insertAutomation(USER_ID);
        AiAutomationLogDO otherStaleLog = insertAutomationLog(otherAutomationId,
                AiAutomationLogStatusEnum.RUNNING.getStatus(), now.minusHours(2));

        // 调用
        automationLogService.updateStaleAutomationLogListFailed(automationId, now);
        // 断言：只收尾本任务过期的记录
        AiAutomationLogDO dbStaleLog = automationLogMapper.selectById(staleLog.getId());
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), dbStaleLog.getStatus());
        assertEquals(now, dbStaleLog.getEndTime());
        assertEquals("执行超过 35 分钟没有回写结果（可能是实例重启），已记为失败", dbStaleLog.getErrorMessage());
        assertEquals(AiAutomationLogStatusEnum.RUNNING.getStatus(), automationLogMapper.selectById(runningLog.getId()).getStatus());
        assertEquals(AiAutomationLogStatusEnum.RUNNING.getStatus(), automationLogMapper.selectById(otherStaleLog.getId()).getStatus());

        // 调用：不指定任务
        automationLogService.updateStaleAutomationLogListFailed(null, now);
        // 断言：收尾全部任务过期的记录
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), automationLogMapper.selectById(otherStaleLog.getId()).getStatus());
        assertEquals(AiAutomationLogStatusEnum.RUNNING.getStatus(), automationLogMapper.selectById(runningLog.getId()).getStatus());
    }

    @Test
    public void testUpdateStaleAutomationLogListFailed_executeTimeoutConfigured() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // mock 数据（开始 20 分钟的执行中记录：默认超时下没过期）
        Long automationId = insertAutomation(USER_ID);
        AiAutomationLogDO automationLog = insertAutomationLog(automationId, AiAutomationLogStatusEnum.RUNNING.getStatus(),
                now.minusMinutes(20));

        // 调用：执行超时配置为 10 分钟，过期时长为 10 + 5 分钟
        aiProperties.getAutomation().setExecuteTimeoutMinutes(10);
        boolean executing;
        try {
            executing = automationLogService.isAutomationExecuting(automationId, now);
            automationLogService.updateStaleAutomationLogListFailed(automationId, now);
        } finally {
            aiProperties.getAutomation().setExecuteTimeoutMinutes(30);
        }
        // 断言：按配置的超时判断过期并收尾，提示的分钟数与配置一致
        assertFalse(executing);
        AiAutomationLogDO dbLog = automationLogMapper.selectById(automationLog.getId());
        assertEquals(AiAutomationLogStatusEnum.FAILED.getStatus(), dbLog.getStatus());
        assertEquals("执行超过 15 分钟没有回写结果（可能是实例重启），已记为失败", dbLog.getErrorMessage());
    }

    @Test
    public void testIsAutomationExecuting() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // mock 数据（分别只有：过期的执行中、已结束、没过期的执行中记录）
        Long staleId = insertAutomation(USER_ID);
        insertAutomationLog(staleId, AiAutomationLogStatusEnum.RUNNING.getStatus(), now.minusHours(2));
        Long finishedId = insertAutomation(USER_ID);
        insertAutomationLog(finishedId, AiAutomationLogStatusEnum.SUCCESS.getStatus(), now.minusMinutes(1));
        Long runningId = insertAutomation(USER_ID);
        insertAutomationLog(runningId, AiAutomationLogStatusEnum.RUNNING.getStatus(), now.minusMinutes(1));

        // 调用，并断言：过期的执行中、已结束的不算执行中
        assertFalse(automationLogService.isAutomationExecuting(staleId, now));
        assertFalse(automationLogService.isAutomationExecuting(finishedId, now));
        assertTrue(automationLogService.isAutomationExecuting(runningId, now));
    }

    @Test
    public void testDeleteAutomationLogListByAutomationId() {
        // mock 数据
        Long automationId = insertAutomation(USER_ID);
        insertAutomationLog(automationId, AiAutomationLogStatusEnum.SUCCESS.getStatus(), LocalDateTime.now());
        Long otherAutomationId = insertAutomation(USER_ID);
        insertAutomationLog(otherAutomationId, AiAutomationLogStatusEnum.SUCCESS.getStatus(), LocalDateTime.now());

        // 调用
        automationLogService.deleteAutomationLogListByAutomationId(automationId);
        // 断言：只删除该任务的记录
        assertEquals(0, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, automationId));
        assertEquals(1, automationLogMapper.selectCount(AiAutomationLogDO::getAutomationId, otherAutomationId));
    }

    @Test
    public void testGetAutomationLog_onlyMine() {
        // mock 数据
        Long automationId = insertAutomation(USER_ID);
        AiAutomationLogDO automationLog = insertAutomationLog(automationId, AiAutomationLogStatusEnum.SUCCESS.getStatus(),
                LocalDateTime.now());

        // 调用
        AiAutomationLogDO mineLog = automationLogService.getAutomationLog(automationLog.getId(), USER_ID);
        AiAutomationLogDO otherUserLog = automationLogService.getAutomationLog(automationLog.getId(), OTHER_USER_ID);
        // 断言：只能查到自己任务的执行记录
        assertNotNull(mineLog);
        assertNull(otherUserLog);
    }

    @Test
    public void testGetAutomationLogPage_onlyMine() {
        // mock 数据
        Long automationId = insertAutomation(USER_ID);
        AiAutomationLogDO automationLog = insertAutomationLog(automationId, AiAutomationLogStatusEnum.SUCCESS.getStatus(),
                LocalDateTime.now());
        // 准备参数
        AiAutomationLogPageReqVO reqVO = new AiAutomationLogPageReqVO().setAutomationId(automationId);

        // 调用
        PageResult<AiAutomationLogDO> page = automationLogService.getAutomationLogPage(reqVO, USER_ID);
        // 断言
        assertEquals(1, page.getTotal());
        assertEquals(1, page.getList().size());
        AiAutomationLogDO pageLog = page.getList().get(0);
        assertEquals(automationLog.getId(), pageLog.getId());
        assertEquals(automationId, pageLog.getAutomationId());
        assertEquals(AiAutomationLogStatusEnum.SUCCESS.getStatus(), pageLog.getStatus());

        // 调用，并断言异常：其他用户不能查询
        assertServiceException(() -> automationLogService.getAutomationLogPage(reqVO, OTHER_USER_ID), AUTOMATION_NOT_EXISTS);
    }

    /**
     * 插入一条 Agent 目标的定时任务
     *
     * @param userId 所属用户编号
     * @return 定时任务编号
     */
    private Long insertAutomation(Long userId) {
        AiAutomationDO automation = new AiAutomationDO().setName("巡检").setCronExpression("0 0 9 * * ?")
                .setTargetType(AiAutomationTargetTypeEnum.AGENT.getType()).setTargetId(10L).setUserId(userId)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        automationMapper.insert(automation);
        return automation.getId();
    }

    /**
     * 插入一条定时触发的执行记录
     *
     * @param automationId 定时任务编号
     * @param status       执行状态
     * @param startTime    开始时间
     * @return 执行记录
     */
    private AiAutomationLogDO insertAutomationLog(Long automationId, Integer status, LocalDateTime startTime) {
        AiAutomationLogDO automationLog = new AiAutomationLogDO().setAutomationId(automationId)
                .setTriggerMode(AiAutomationTriggerModeEnum.CRON.getMode()).setStatus(status).setStartTime(startTime);
        automationLogMapper.insert(automationLog);
        return automationLog;
    }

}
