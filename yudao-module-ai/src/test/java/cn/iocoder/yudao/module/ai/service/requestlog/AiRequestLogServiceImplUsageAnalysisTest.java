package cn.iocoder.yudao.module.ai.service.requestlog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageDetailRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageTrendRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.requestlog.AiRequestLogMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.USAGE_HOUR_RANGE_TOO_LARGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

// TODO @AI：融合到 AiRequestLogServiceImpl 里噢；
/**
 * {@link AiRequestLogServiceImpl} 用量分析的单元测试类
 *
 * @author 芋道源码
 */
@Import(AiRequestLogServiceImpl.class)
public class AiRequestLogServiceImplUsageAnalysisTest extends BaseDbUnitTest {

    private static final LocalDateTime DAY_1 = LocalDateTime.of(2026, 11, 20, 10, 0);
    private static final LocalDateTime DAY_2 = LocalDateTime.of(2026, 11, 21, 10, 0);

    @Resource
    private AiRequestLogServiceImpl requestLogService;

    @Resource
    private AiRequestLogMapper requestLogMapper;
    @Resource
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;

    /**
     * mock 数据
     *
     * 会话侧：Agent 1 下用户 1 两个会话（第一天 2 条消息、第二天 1 条）、用户 2 一个会话（第二天 2 条）；
     * 已删除会话下的消息不计入；
     * 请求侧：用户 1 两条成功（Agent 1，模型 7，分属两个会话）、用户 2 一条失败（Agent 1，模型 8，用量未知）；
     * 非对话业务类型、无 Agent 的请求不计入 Agent 维度；活跃用户、会话数按请求日志去重
     */
    private void mockData() {
        Long session11 = insertSession(1L, 1L);
        Long session12 = insertSession(1L, 1L);
        Long session21 = insertSession(1L, 2L);
        Long deletedSession = insertSession(1L, 3L);
        insertMessage(session11, DAY_1, null);
        insertMessage(session11, DAY_1.plusMinutes(1), 7L);
        insertMessage(session12, DAY_2, 7L);
        insertMessage(session21, DAY_2, null);
        insertMessage(session21, DAY_2.plusMinutes(1), 8L);
        insertMessage(deletedSession, DAY_2, 7L);
        sessionMapper.deleteById(deletedSession);

        insertLog(1L, session11, 1L, 7L, DAY_1, 10L, 20L, 30L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 1000L);
        insertLog(1L, session12, 1L, 7L, DAY_2, 1L, 2L, 3L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 3000L);
        insertLog(2L, session21, 1L, 8L, DAY_2, null, null, null, AiRequestLogStatusEnum.FAIL, AiRequestLogBizTypeEnum.CHAT, 500L);
        insertLog(2L, session21, 1L, 8L, DAY_2, 5L, 5L, 10L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.MEMORY, 100L);
    }

    @Test
    public void testGetUsageSummary() {
        // mock 数据
        mockData();

        // 调用：不筛选
        AiUsageReqVO reqVO = new AiUsageReqVO();
        AiUsageSummaryRespVO summary = requestLogService.getUsageSummary(reqVO);
        // 断言：活跃用户、会话数来自请求日志，消息数来自消息表
        assertEquals(2L, summary.getActiveUserCount());
        assertEquals(3L, summary.getSessionCount());
        assertEquals(5L, summary.getMessageCount());
        // 断言：请求侧只取对话业务类型，平均耗时只算成功记录，总量只累加用量已知的记录
        assertEquals(3L, summary.getRequestCount());
        assertEquals(2L, summary.getSuccessCount());
        assertEquals(1L, summary.getFailCount());
        assertEquals(0L, summary.getCancelCount());
        assertEquals(11L, summary.getInputTokens());
        assertEquals(33L, summary.getTotalTokens());
        assertEquals(2L, summary.getKnownUsageCount());
        assertEquals(1L, summary.getUnknownUsageCount());
        assertEquals(2000L, summary.getAvgDuration());

        // 调用：按用户、时间范围筛选
        reqVO.setUserId(1L);
        reqVO.setBeginTime(new LocalDateTime[]{DAY_2.minusHours(1), DAY_2.plusHours(1)});
        summary = requestLogService.getUsageSummary(reqVO);
        assertEquals(1L, summary.getActiveUserCount());
        assertEquals(1L, summary.getMessageCount());
        assertEquals(1L, summary.getRequestCount());
        // 调用：按模型筛选，会话侧按消息的实际模型
        reqVO = new AiUsageReqVO();
        reqVO.setModelId(8L);
        summary = requestLogService.getUsageSummary(reqVO);
        assertEquals(1L, summary.getMessageCount());
        assertEquals(1L, summary.getRequestCount());
    }

    /**
     * 同一会话多次模型请求时会话、用户只计一次；没有模型请求的会话消息仍计入消息数
     */
    @Test
    public void testGetUsage_logScope() {
        // mock 数据：用户 1 的会话产生两次请求；用户 2 的会话只有消息、没有请求；非对话请求不计入
        Long requestSession = insertSession(1L, 1L);
        Long messageOnlySession = insertSession(1L, 2L);
        insertMessage(requestSession, DAY_1, null);
        insertMessage(requestSession, DAY_1.plusMinutes(1), 7L);
        insertMessage(messageOnlySession, DAY_1, null);
        insertMessage(messageOnlySession, DAY_1.plusMinutes(1), 7L);
        insertLog(1L, requestSession, 1L, 7L, DAY_1, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, requestSession, 1L, 7L, DAY_1.plusSeconds(10), 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(3L, messageOnlySession, 1L, 7L, DAY_1, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.MEMORY, 100L);

        // 调用：汇总
        AiUsageSummaryRespVO summary = requestLogService.getUsageSummary(new AiUsageReqVO());
        assertEquals(1L, summary.getActiveUserCount());
        assertEquals(1L, summary.getSessionCount());
        assertEquals(4L, summary.getMessageCount());
        assertEquals(2L, summary.getRequestCount());

        // 调用：趋势
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{LocalDateTime.of(2026, 11, 20, 0, 0, 0), LocalDateTime.of(2026, 11, 20, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = requestLogService.getUsageTrendList(reqVO);
        assertEquals(1, list.size());
        assertEquals(1L, list.get(0).getActiveUserCount());
        assertEquals(1L, list.get(0).getSessionCount());
        assertEquals(4L, list.get(0).getMessageCount());

        // 调用：按用户明细，只有消息的用户仍出现在明细中
        reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_USER);
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<AiUsageDetailRespVO> page = requestLogService.getUsageDetailPage(reqVO);
        assertEquals(2L, page.getTotal());
        AiUsageDetailRespVO user1 = page.getList().get(0);
        assertEquals(1L, user1.getUserId());
        assertEquals(1L, user1.getSessionCount());
        assertEquals(2L, user1.getMessageCount());
        assertEquals(2L, user1.getRequestCount());
        AiUsageDetailRespVO user2 = page.getList().get(1);
        assertEquals(2L, user2.getUserId());
        assertEquals(0L, user2.getSessionCount());
        assertEquals(2L, user2.getMessageCount());
        assertEquals(0L, user2.getRequestCount());
        assertNotNull(user2.getLastUsedTime());
    }

    @Test
    public void testGetUsageSummary_empty() {
        AiUsageSummaryRespVO summary = requestLogService.getUsageSummary(new AiUsageReqVO());
        assertEquals(0L, summary.getRequestCount());
        assertEquals(0L, summary.getMessageCount());
        assertEquals(0L, summary.getActiveUserCount());
        assertEquals(0L, summary.getSessionCount());
        assertEquals(0L, summary.getUnknownUsageCount());
        assertNull(summary.getTotalTokens());
        assertNull(summary.getAvgDuration());
    }

    @Test
    public void testGetUsageTrendList_day() {
        // mock 数据
        mockData();

        // 调用：三天范围，第三天没有数据
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{
                LocalDateTime.of(2026, 11, 20, 0, 0, 0), LocalDateTime.of(2026, 11, 22, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = requestLogService.getUsageTrendList(reqVO);
        // 断言：补零且连续
        assertEquals(3, list.size());
        assertEquals("2026-11-20", list.get(0).getTime());
        assertEquals(2L, list.get(0).getMessageCount());
        assertEquals(1L, list.get(0).getRequestCount());
        assertEquals(30L, list.get(0).getTotalTokens());
        assertEquals("2026-11-21", list.get(1).getTime());
        assertEquals(3L, list.get(1).getMessageCount());
        assertEquals(2L, list.get(1).getSessionCount());
        assertEquals(2L, list.get(1).getActiveUserCount());
        assertEquals(2L, list.get(1).getRequestCount());
        assertEquals(1L, list.get(1).getFailCount());
        assertEquals("2026-11-22", list.get(2).getTime());
        assertEquals(0L, list.get(2).getMessageCount());
        assertEquals(0L, list.get(2).getRequestCount());
    }

    @Test
    public void testGetUsageTrendList_hour() {
        // mock 数据
        mockData();

        // 调用：按小时，范围 1 天
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setGranularity(AiUsageReqVO.GRANULARITY_HOUR);
        reqVO.setBeginTime(new LocalDateTime[]{LocalDateTime.of(2026, 11, 21, 0, 0, 0), LocalDateTime.of(2026, 11, 21, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = requestLogService.getUsageTrendList(reqVO);
        // 断言：24 个小时点，10 点有数据
        assertEquals(24, list.size());
        assertEquals("2026-11-21 00:00", list.get(0).getTime());
        assertEquals("2026-11-21 10:00", list.get(10).getTime());
        assertEquals(3L, list.get(10).getMessageCount());
        assertEquals(2L, list.get(10).getRequestCount());
        assertEquals(0L, list.get(11).getMessageCount());

        // 调用：超过 2 天不允许按小时
        reqVO.setBeginTime(new LocalDateTime[]{LocalDateTime.of(2026, 11, 18, 0, 0, 0), LocalDateTime.of(2026, 11, 21, 23, 59, 59)});
        assertServiceException(() -> requestLogService.getUsageTrendList(reqVO), USAGE_HOUR_RANGE_TOO_LARGE);
    }

    @Test
    public void testGetUsageDetailPage_user() {
        // mock 数据
        mockData();

        // 调用：按用户，每页 1 条
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_USER);
        reqVO.setPageNo(1);
        reqVO.setPageSize(1);
        PageResult<AiUsageDetailRespVO> page = requestLogService.getUsageDetailPage(reqVO);
        // 断言：以任一侧出现的用户为全集，按消息数倒序（用户 1：3 条、用户 2：2 条）
        assertEquals(2L, page.getTotal());
        assertEquals(1, page.getList().size());
        AiUsageDetailRespVO user1 = page.getList().get(0);
        assertEquals(1L, user1.getUserId());
        assertEquals(2L, user1.getSessionCount());
        assertEquals(3L, user1.getMessageCount());
        assertEquals(2L, user1.getRequestCount());
        assertEquals(0L, user1.getFailCount());
        assertEquals(33L, user1.getTotalTokens());
        assertEquals(2000L, user1.getAvgDuration());
        assertNotNull(user1.getLastUsedTime());

        // 调用：第二页
        reqVO.setPageNo(2);
        page = requestLogService.getUsageDetailPage(reqVO);
        assertEquals(2L, page.getList().get(0).getUserId());
        assertEquals(1L, page.getList().get(0).getFailCount());
        assertNull(page.getList().get(0).getAvgDuration());
    }

    @Test
    public void testGetUsageDetailPage_otherDimensions() {
        // mock 数据
        mockData();

        // 调用：按 Agent，不分页
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_AGENT);
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<AiUsageDetailRespVO> page = requestLogService.getUsageDetailPage(reqVO);
        assertEquals(1L, page.getTotal());
        assertEquals(1L, page.getList().get(0).getAgentId());
        assertEquals(5L, page.getList().get(0).getMessageCount());
        assertEquals(3L, page.getList().get(0).getRequestCount());

        // 调用：按模型，会话侧只有助手消息有模型
        reqVO.setDimension(AiUsageReqVO.DIMENSION_MODEL);
        page = requestLogService.getUsageDetailPage(reqVO);
        assertEquals(2L, page.getTotal());
        assertEquals(7L, page.getList().get(0).getModelId());
        assertEquals(2L, page.getList().get(0).getMessageCount());
        assertEquals(2L, page.getList().get(0).getRequestCount());

        // 调用：按日期，日期倒序
        reqVO.setDimension(AiUsageReqVO.DIMENSION_DATE);
        page = requestLogService.getUsageDetailPage(reqVO);
        assertEquals(2L, page.getTotal());
        assertEquals("2026-11-21", page.getList().get(0).getDate());
        assertEquals(3L, page.getList().get(0).getMessageCount());
        assertEquals("2026-11-20", page.getList().get(1).getDate());
    }

    /**
     * 历史 CHAT 日志可能没有 Agent、会话：汇总仍计入，按 Agent 明细不生成空分组
     */
    @Test
    public void testGetUsage_nullAgentLog() {
        // mock 数据：一条有 Agent 的请求，一条没有 Agent、会话的历史请求
        insertLog(1L, 11L, 1L, 7L, DAY_1, 1L, 2L, 3L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(2L, null, null, 7L, DAY_1, 4L, 5L, 9L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);

        // 调用：汇总包含没有 Agent 的日志
        AiUsageSummaryRespVO summary = requestLogService.getUsageSummary(new AiUsageReqVO());
        assertEquals(2L, summary.getRequestCount());
        assertEquals(12L, summary.getTotalTokens());
        // 调用：按 Agent 明细只有一组
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_AGENT);
        PageResult<AiUsageDetailRespVO> page = requestLogService.getUsageDetailPage(reqVO);
        assertEquals(1L, page.getTotal());
        assertEquals(1L, page.getList().get(0).getAgentId());
        assertEquals(1L, page.getList().get(0).getRequestCount());
    }

    private Long insertSession(Long agentId, Long userId) {
        AiSessionDO session = AiSessionDO.builder().agentId(agentId).userId(userId).title("会话").pinned(false).build();
        sessionMapper.insert(session);
        return session.getId();
    }

    private void insertMessage(Long sessionId, LocalDateTime createTime, Long modelId) {
        AiSessionMessageDO message = AiSessionMessageDO.builder().sessionId(sessionId)
                .role(modelId != null ? "assistant" : "user").status(1).modelId(modelId).build();
        message.setCreateTime(createTime);
        sessionMessageMapper.insert(message);
    }

    private void insertLog(Long userId, Long sessionId, Long agentId, Long modelId, LocalDateTime beginTime,
                           Long inputTokens, Long outputTokens, Long totalTokens, AiRequestLogStatusEnum status,
                           AiRequestLogBizTypeEnum bizType, Long duration) {
        requestLogMapper.insert(AiRequestLogDO.builder().requestId(String.valueOf(System.nanoTime()))
                .userId(userId).sessionId(sessionId).agentId(agentId).modelId(modelId)
                .bizType(bizType.getType()).status(status.getStatus())
                .beginTime(beginTime).endTime(beginTime.plusSeconds(1)).duration(duration)
                .inputTokens(inputTokens).outputTokens(outputTokens).totalTokens(totalTokens).build());
    }

}
