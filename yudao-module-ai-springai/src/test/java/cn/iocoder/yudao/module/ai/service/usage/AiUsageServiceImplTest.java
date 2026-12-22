package cn.iocoder.yudao.module.ai.service.usage;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.usage.vo.AiUsageDetailRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.usage.vo.AiUsageMyRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.usage.vo.AiUsageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.usage.vo.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.usage.vo.AiUsageTrendRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.requestlog.AiRequestLogMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.UNAUTHORIZED;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.getDayBeginTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.USAGE_DAYS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * {@link AiUsageServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(AiUsageServiceImpl.class)
public class AiUsageServiceImplTest extends BaseDbUnitTest {

    private static final LocalDateTime DAY_1 = LocalDateTime.of(2026, 11, 20, 10, 0);
    private static final LocalDateTime DAY_2 = LocalDateTime.of(2026, 11, 21, 10, 0);

    @Resource
    private AiUsageServiceImpl usageService;

    @Resource
    private AiRequestLogMapper requestLogMapper;
    @Resource
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;

    @MockitoBean
    private AiAgentService agentService;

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
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(reqVO);
        // 断言：活跃用户、会话数来自请求日志，消息数来自消息表
        assertEquals(2L, summary.getActiveUserCount());
        assertEquals(1L, summary.getActiveAgentCount());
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
        // 断言：没有缓存读取样本，覆盖为 0、命中率为空；基数为用量已知的请求数
        assertEquals(0L, summary.getCacheCoveredRequestCount());
        assertEquals(2L, summary.getCacheEligibleRequestCount());
        assertNull(summary.getCacheHitRate());
        assertNull(summary.getCacheReadInputTokens());
        assertNull(summary.getCacheCoveredInputTokens());

        // 调用：按用户、时间范围筛选
        reqVO.setUserId(1L);
        reqVO.setBeginTime(new LocalDateTime[]{DAY_2.minusHours(1), DAY_2.plusHours(1)});
        summary = usageService.getUsageSummary(reqVO);
        assertEquals(1L, summary.getActiveUserCount());
        assertEquals(1L, summary.getMessageCount());
        assertEquals(1L, summary.getRequestCount());
        // 调用：按模型筛选，会话侧按消息的实际模型
        reqVO = new AiUsageReqVO();
        reqVO.setModelId(8L);
        summary = usageService.getUsageSummary(reqVO);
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
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(new AiUsageReqVO());
        // 断言
        assertEquals(1L, summary.getActiveUserCount());
        assertEquals(1L, summary.getSessionCount());
        assertEquals(4L, summary.getMessageCount());
        assertEquals(2L, summary.getRequestCount());

        // 调用：趋势
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{LocalDateTime.of(2026, 11, 20, 0, 0, 0), LocalDateTime.of(2026, 11, 20, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        // 断言
        assertEquals(1, list.size());
        assertEquals(1L, list.get(0).getActiveUserCount());
        assertEquals(1L, list.get(0).getSessionCount());
        assertEquals(4L, list.get(0).getMessageCount());

        // 调用：按用户明细，只有消息的用户仍出现在明细中
        reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_USER);
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<AiUsageDetailRespVO> page = usageService.getUsageDetailPage(reqVO);
        // 断言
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
        assertEquals(0L, user2.getCacheEligibleRequestCount());
        assertNull(user2.getCacheHitRate());
        assertNotNull(user2.getLastUsedTime());
    }

    @Test
    public void testGetUsageSummary_empty() {
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(new AiUsageReqVO());
        assertEquals(0L, summary.getRequestCount());
        assertEquals(0L, summary.getMessageCount());
        assertEquals(0L, summary.getActiveUserCount());
        assertEquals(0L, summary.getActiveAgentCount());
        assertEquals(0L, summary.getSessionCount());
        assertEquals(0L, summary.getUnknownUsageCount());
        assertEquals(0L, summary.getCacheCoveredRequestCount());
        assertEquals(0L, summary.getCacheEligibleRequestCount());
        assertNull(summary.getTotalTokens());
        assertNull(summary.getAvgDuration());
        assertNull(summary.getCacheHitRate());
    }

    @Test
    public void testGetUsageTrendList_day() {
        // mock 数据
        mockData();

        // 调用：三天范围，第三天没有数据
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{
                LocalDateTime.of(2026, 11, 20, 0, 0, 0), LocalDateTime.of(2026, 11, 22, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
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
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        // 断言：24 个小时点，10 点有数据
        assertEquals(24, list.size());
        assertEquals("2026-11-21 00:00", list.get(0).getTime());
        assertEquals("2026-11-21 10:00", list.get(10).getTime());
        assertEquals(3L, list.get(10).getMessageCount());
        assertEquals(2L, list.get(10).getRequestCount());
        assertEquals(0L, list.get(11).getMessageCount());

        // 调用：按小时，范围 4 天，不再限制范围，仍连续补零
        reqVO.setBeginTime(new LocalDateTime[]{LocalDateTime.of(2026, 11, 18, 0, 0, 0), LocalDateTime.of(2026, 11, 21, 23, 59, 59)});
        list = usageService.getUsageTrendList(reqVO);
        assertEquals(96, list.size());
        assertEquals("2026-11-21 10:00", list.get(82).getTime());
        assertEquals(3L, list.get(82).getMessageCount());
    }

    /**
     * 时间点不超过 1000 个时补零；超过时只返回有数据的时间点，按时间升序
     */
    @Test
    public void testGetUsageTrendList_fillBoundary() {
        // mock 数据
        mockData();

        // 调用：按日恰好 1000 个点，补零
        LocalDateTime endTime = LocalDateTime.of(2026, 11, 21, 23, 59, 59);
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{getDayBeginTime(endTime.minusDays(999)), endTime});
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        // 断言
        assertEquals(1000, list.size());
        assertEquals("2026-11-21", list.get(999).getTime());
        assertEquals(3L, list.get(999).getMessageCount());

        // 调用：按日 1001 个点，只返回有数据的两天
        reqVO.setBeginTime(new LocalDateTime[]{getDayBeginTime(endTime.minusDays(1000)), endTime});
        list = usageService.getUsageTrendList(reqVO);
        // 断言
        assertEquals(2, list.size());
        assertEquals("2026-11-20", list.get(0).getTime());
        assertEquals(2L, list.get(0).getMessageCount());
        assertEquals(1L, list.get(0).getRequestCount());
        assertEquals(30L, list.get(0).getTotalTokens());
        assertEquals("2026-11-21", list.get(1).getTime());
        assertEquals(3L, list.get(1).getMessageCount());
        assertEquals(2L, list.get(1).getRequestCount());
        assertEquals(1L, list.get(1).getFailCount());

        // 调用：按小时超过 1000 个点（约 61 天），只返回有数据的两个小时
        reqVO.setGranularity(AiUsageReqVO.GRANULARITY_HOUR);
        reqVO.setBeginTime(new LocalDateTime[]{LocalDateTime.of(2026, 10, 1, 0, 0, 0), LocalDateTime.of(2026, 11, 30, 23, 59, 59)});
        list = usageService.getUsageTrendList(reqVO);
        // 断言
        assertEquals(2, list.size());
        assertEquals("2026-11-20 10:00", list.get(0).getTime());
        assertEquals("2026-11-21 10:00", list.get(1).getTime());
        assertEquals(3L, list.get(1).getMessageCount());
    }

    /**
     * 只传起点：与汇总一样单边过滤，不重置为最近 7 天，只返回有数据的时间点
     */
    @Test
    public void testGetUsageTrendList_beginOnly() {
        // mock 数据
        mockData();

        // 调用：只传起点
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{LocalDateTime.of(2026, 11, 21, 0, 0, 0), null});
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(reqVO);
        // 断言：只有起点之后的一天，与汇总一致
        assertEquals(1, list.size());
        assertEquals("2026-11-21", list.get(0).getTime());
        assertEquals(3L, list.get(0).getMessageCount());
        assertEquals(2L, list.get(0).getRequestCount());
        assertEquals(summary.getMessageCount(), list.get(0).getMessageCount());
        assertEquals(summary.getRequestCount(), list.get(0).getRequestCount());
    }

    /**
     * 只传终点：与汇总一样单边过滤，不重置为最近 7 天，只返回有数据的时间点
     */
    @Test
    public void testGetUsageTrendList_endOnly() {
        // mock 数据
        mockData();

        // 调用：只传终点
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{null, LocalDateTime.of(2026, 11, 20, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(reqVO);
        // 断言：只有终点之前的一天，与汇总一致
        assertEquals(1, list.size());
        assertEquals("2026-11-20", list.get(0).getTime());
        assertEquals(2L, list.get(0).getMessageCount());
        assertEquals(1L, list.get(0).getRequestCount());
        assertEquals(30L, list.get(0).getTotalTokens());
        assertEquals(summary.getMessageCount(), list.get(0).getMessageCount());
        assertEquals(summary.getRequestCount(), list.get(0).getRequestCount());
    }

    /**
     * 两侧都未传：缺省最近 7 天（含今天），结束时间截到微秒；回写的条件与汇总一致
     */
    @Test
    public void testGetUsageTrendList_defaultRange() {
        // mock 数据：今天零点一条；7 天前一条，不在最近 7 天内
        LocalDateTime today = getDayBeginTime(LocalDateTime.now());
        Long session = insertSession(1L, 1L);
        insertMessage(session, today, 7L);
        insertMessage(session, today.minusDays(7), 7L);
        insertLog(1L, session, 1L, 7L, today, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, session, 1L, 7L, today.minusDays(7), 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);

        // 调用
        AiUsageReqVO reqVO = new AiUsageReqVO();
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(reqVO);
        // 断言：时间范围为最近 7 天，结束时间截到微秒
        assertEquals(today.minusDays(6), reqVO.getBeginTime()[0]);
        assertEquals(today.plusDays(1).minusNanos(1000), reqVO.getBeginTime()[1]);
        // 断言：7 个点连续补零，只有今天有数据，与汇总一致
        assertEquals(7, list.size());
        assertEquals(today.minusDays(6).toLocalDate().toString(), list.get(0).getTime());
        assertEquals(0L, list.get(0).getMessageCount());
        assertEquals(today.toLocalDate().toString(), list.get(6).getTime());
        assertEquals(1L, list.get(6).getMessageCount());
        assertEquals(1L, list.get(6).getRequestCount());
        assertEquals(1L, summary.getMessageCount());
        assertEquals(1L, summary.getRequestCount());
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
        PageResult<AiUsageDetailRespVO> page = usageService.getUsageDetailPage(reqVO);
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
        page = usageService.getUsageDetailPage(reqVO);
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
        PageResult<AiUsageDetailRespVO> page = usageService.getUsageDetailPage(reqVO);
        // 断言
        assertEquals(1L, page.getTotal());
        assertEquals(1L, page.getList().get(0).getAgentId());
        assertEquals(5L, page.getList().get(0).getMessageCount());
        assertEquals(3L, page.getList().get(0).getRequestCount());

        // 调用：按模型，会话侧只有助手消息有模型
        reqVO.setDimension(AiUsageReqVO.DIMENSION_MODEL);
        page = usageService.getUsageDetailPage(reqVO);
        // 断言
        assertEquals(2L, page.getTotal());
        assertEquals(7L, page.getList().get(0).getModelId());
        assertEquals(2L, page.getList().get(0).getMessageCount());
        assertEquals(2L, page.getList().get(0).getRequestCount());

        // 调用：按日期，日期倒序
        reqVO.setDimension(AiUsageReqVO.DIMENSION_DATE);
        page = usageService.getUsageDetailPage(reqVO);
        // 断言
        assertEquals(2L, page.getTotal());
        assertEquals("2026-11-21", page.getList().get(0).getDate());
        assertEquals(3L, page.getList().get(0).getMessageCount());
        assertEquals("2026-11-20", page.getList().get(1).getDate());
    }

    /**
     * 历史 CHAT 日志可能没有 Agent、会话：汇总仍计入，按 Agent 明细不生成空分组，活跃 Agent 不计空值
     */
    @Test
    public void testGetUsage_nullAgentLog() {
        // mock 数据：一条有 Agent 的请求，一条没有 Agent、会话的历史请求
        insertLog(1L, 11L, 1L, 7L, DAY_1, 1L, 2L, 3L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(2L, null, null, 7L, DAY_1, 4L, 5L, 9L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);

        // 调用：汇总包含没有 Agent 的日志
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(new AiUsageReqVO());
        // 断言
        assertEquals(2L, summary.getRequestCount());
        assertEquals(12L, summary.getTotalTokens());
        assertEquals(1L, summary.getActiveAgentCount());

        // 调用：按 Agent 明细只有一组
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_AGENT);
        PageResult<AiUsageDetailRespVO> page = usageService.getUsageDetailPage(reqVO);
        // 断言
        assertEquals(1L, page.getTotal());
        assertEquals(1L, page.getList().get(0).getAgentId());
        assertEquals(1L, page.getList().get(0).getRequestCount());
    }

    /**
     * 活跃 Agent：筛选范围内对话请求的非空 agent_id 去重；非对话业务类型、筛选外的不计入
     */
    @Test
    public void testGetUsageSummary_activeAgentCount() {
        // mock 数据：Agent 1 两次请求、Agent 2 一次请求、没有 Agent 一次请求；Agent 3 只有非对话请求；Agent 4 在筛选时间外
        insertLog(1L, 11L, 1L, 7L, DAY_1, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(2L, 12L, 1L, 7L, DAY_1, 1L, 1L, 2L, AiRequestLogStatusEnum.FAIL, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, 13L, 2L, 7L, DAY_1, null, null, null, AiRequestLogStatusEnum.CANCEL, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, null, null, 7L, DAY_1, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, 14L, 3L, 7L, DAY_1, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.MEMORY, 100L);
        insertLog(1L, 15L, 4L, 7L, DAY_2, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);

        // 调用：只取第一天
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{DAY_1.minusHours(1), DAY_1.plusHours(1)});
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(reqVO);
        // 断言：成功、失败、取消都计入；只有 Agent 1、2
        assertEquals(2L, summary.getActiveAgentCount());
        assertEquals(4L, summary.getRequestCount());

        // 调用：按用户筛选
        reqVO.setUserId(2L);
        assertEquals(1L, usageService.getUsageSummary(reqVO).getActiveAgentCount());
    }

    /**
     * 缓存命中率：同一覆盖集合上「缓存读取合计 ÷ 完整输入合计」，不是单条命中率的平均；
     * 显式 0 计入覆盖，NULL 不计入，覆盖只在用量已知的请求内，超过完整输入的缓存读取不计入
     */
    @Test
    public void testGetUsageSummary_cacheHitRate() {
        // mock 数据
        // 覆盖：输入 100、缓存读取 40（单条 40%）
        insertCacheLog(1L, 1L, DAY_1, 100L, 10L, 40L);
        // 覆盖：输入 50、缓存读取明确为 0（单条 0%）
        insertCacheLog(1L, 1L, DAY_1, 50L, 5L, 0L);
        // 用量已知、缓存读取未返回：计入基数，不计入覆盖
        insertCacheLog(1L, 2L, DAY_1, 200L, 20L, null);
        // 用量未知：不计入基数
        insertCacheLog(2L, 2L, DAY_1, null, null, null);
        // 输出未知（用量不完整）但有缓存读取：不计入覆盖，保证覆盖是基数的子集
        insertCacheLog(2L, 2L, DAY_1, 30L, null, 10L);
        // 缓存读取超过完整输入：无效，不计入覆盖
        insertCacheLog(2L, 2L, DAY_1, 10L, 1L, 20L);

        // 调用
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(new AiUsageReqVO());
        // 断言：基数 = 用量已知的 4 条，覆盖 2 条；命中率 = 40 ÷ 150，不是 (40% + 0%) ÷ 2
        assertEquals(4L, summary.getKnownUsageCount());
        assertEquals(4L, summary.getCacheEligibleRequestCount());
        assertEquals(2L, summary.getCacheCoveredRequestCount());
        assertEquals(40L, summary.getCacheReadInputTokens());
        assertEquals(150L, summary.getCacheCoveredInputTokens());
        assertEquals(new BigDecimal("26.67"), summary.getCacheHitRate());

        // 调用：按 Agent 明细，口径与汇总一致；Agent 2 没有覆盖请求，命中率为空
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_AGENT);
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<AiUsageDetailRespVO> list = usageService.getUsageDetailPage(reqVO).getList();
        AiUsageDetailRespVO agent1 = list.stream().filter(detail -> detail.getAgentId() == 1L).findFirst().get();
        assertEquals(2L, agent1.getCacheCoveredRequestCount());
        assertEquals(2L, agent1.getCacheEligibleRequestCount());
        assertEquals(new BigDecimal("26.67"), agent1.getCacheHitRate());
        AiUsageDetailRespVO agent2 = list.stream().filter(detail -> detail.getAgentId() == 2L).findFirst().get();
        assertEquals(0L, agent2.getCacheCoveredRequestCount());
        assertEquals(2L, agent2.getCacheEligibleRequestCount());
        assertNull(agent2.getCacheHitRate());
        assertNull(agent2.getCacheReadInputTokens());
    }

    /**
     * 缓存命中率无样本：没有覆盖请求时为空；覆盖请求的输入合计为 0 时（显式 0 ÷ 0）也为空，但覆盖数仍计入
     */
    @Test
    public void testGetUsageSummary_cacheHitRateNoSample() {
        // 调用：只有缓存读取未返回的请求
        insertCacheLog(1L, 1L, DAY_1, 100L, 10L, null);
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(new AiUsageReqVO());
        // 断言
        assertEquals(0L, summary.getCacheCoveredRequestCount());
        assertEquals(1L, summary.getCacheEligibleRequestCount());
        assertNull(summary.getCacheHitRate());
        assertNull(summary.getCacheReadInputTokens());
        assertNull(summary.getCacheCoveredInputTokens());

        // 调用：再加一条输入为 0、缓存读取明确为 0 的请求
        insertCacheLog(1L, 1L, DAY_1, 0L, 0L, 0L);
        summary = usageService.getUsageSummary(new AiUsageReqVO());
        // 断言
        assertEquals(1L, summary.getCacheCoveredRequestCount());
        assertEquals(0L, summary.getCacheReadInputTokens());
        assertEquals(0L, summary.getCacheCoveredInputTokens());
        assertNull(summary.getCacheHitRate());
    }

    /**
     * 缓存命中率趋势：按期独立计算，补点与没有覆盖请求的时间点为空
     */
    @Test
    public void testGetUsageTrendList_cacheHitRate() {
        // mock 数据：第一天有覆盖请求；第二天只有缓存读取未返回的请求；第三天没有请求
        insertCacheLog(1L, 1L, DAY_1, 100L, 10L, 25L);
        insertCacheLog(1L, 1L, DAY_1, 100L, 10L, 75L);
        insertCacheLog(1L, 1L, DAY_2, 100L, 10L, null);

        // 调用
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{
                LocalDateTime.of(2026, 11, 20, 0, 0, 0), LocalDateTime.of(2026, 11, 22, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        // 断言
        assertEquals(3, list.size());
        assertEquals(new BigDecimal("50.00"), list.get(0).getCacheHitRate());
        assertEquals(2L, list.get(0).getCacheCoveredRequestCount());
        assertEquals(2L, list.get(0).getCacheEligibleRequestCount());
        assertEquals(100L, list.get(0).getCacheReadInputTokens());
        assertEquals(200L, list.get(0).getCacheCoveredInputTokens());
        assertNull(list.get(1).getCacheHitRate());
        assertEquals(0L, list.get(1).getCacheCoveredRequestCount());
        assertEquals(1L, list.get(1).getCacheEligibleRequestCount());
        assertNull(list.get(2).getCacheHitRate());
        assertEquals(0L, list.get(2).getCacheCoveredRequestCount());
        assertEquals(0L, list.get(2).getCacheEligibleRequestCount());
        assertNull(list.get(2).getCacheReadInputTokens());
    }

    @Test
    public void testGetUsageMy() {
        // mock 数据：用户 1 今天在 Agent 1 下一个会话（2 条消息、1 次请求），上一周期一个会话（1 条消息、1 次请求）；
        // 用户 2 今天的数据不计入；Agent 2 只有请求、没有消息，不出现在 Agent 分布中
        LocalDateTime today = getDayBeginTime(LocalDateTime.now()).plusSeconds(1);
        LocalDateTime previous = today.minusDays(7);
        Long session = insertSession(1L, 1L);
        Long previousSession = insertSession(1L, 1L);
        Long otherUserSession = insertSession(1L, 2L);
        insertMessage(session, today, null);
        insertMessage(session, today, 7L);
        insertMessage(previousSession, previous, 7L);
        insertMessage(otherUserSession, today, 7L);
        insertLog(1L, session, 1L, 7L, today, 10L, 20L, 30L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, 99L, 2L, 7L, today, null, null, null, AiRequestLogStatusEnum.FAIL, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, previousSession, 1L, 7L, previous, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(2L, otherUserSession, 1L, 7L, today, 5L, 5L, 10L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        // mock 方法：Agent 1 对用户可用
        AiAgentDO agent = AiAgentDO.builder().id(1L).name("通用助手").avatar("https://www.iocoder.cn/1.png").build();
        when(agentService.getUsableAgentList(1L)).thenReturn(Collections.singletonList(agent));

        // 调用
        AiUsageMyRespVO usage = usageService.getUsageMy(1L, 7);
        // 断言：本周期只统计用户 1
        assertEquals(7, usage.getDays());
        assertEquals(2L, usage.getSessionCount());
        assertEquals(2L, usage.getMessageCount());
        assertEquals(2L, usage.getRequestCount());
        assertEquals(30L, usage.getTotalTokens());
        assertEquals(1L, usage.getUnknownUsageCount());
        // 断言：上一周期
        assertEquals(1L, usage.getPreviousSessionCount());
        assertEquals(1L, usage.getPreviousMessageCount());
        // 断言：按日趋势补齐 7 天，最后一天为今天
        assertEquals(7, usage.getTrends().size());
        assertEquals(today.toLocalDate().toString(), usage.getTrends().get(6).getTime());
        assertEquals(2L, usage.getTrends().get(6).getMessageCount());
        // 断言：Agent 分布只包含有消息的 Agent，并拼接可用 Agent 的名称、头像
        assertEquals(1, usage.getAgents().size());
        assertEquals(1L, usage.getAgents().get(0).getAgentId());
        assertEquals("通用助手", usage.getAgents().get(0).getAgentName());
        assertEquals(2L, usage.getAgents().get(0).getMessageCount());
    }

    @Test
    public void testGetUsageMy_periodBoundary() {
        // mock 数据：本周期第一刻（今天 00:00:00）一条；上一周期最后一个可存储时刻（昨天 23:59:59.999999）一条
        LocalDateTime today = getDayBeginTime(LocalDateTime.now());
        LocalDateTime previousLast = today.minusNanos(1000);
        Long session = insertSession(1L, 1L);
        Long previousSession = insertSession(1L, 1L);
        insertMessage(session, today, 7L);
        insertMessage(previousSession, previousLast, 7L);
        insertLog(1L, session, 1L, 7L, today, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(1L, previousSession, 1L, 7L, previousLast, 1L, 1L, 2L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);

        // 调用
        AiUsageMyRespVO usage = usageService.getUsageMy(1L, 1);
        // 断言：零点记录只属于本周期，上一周期覆盖到最后一个微秒，各计一次
        assertEquals(1L, usage.getSessionCount());
        assertEquals(1L, usage.getMessageCount());
        assertEquals(1L, usage.getPreviousSessionCount());
        assertEquals(1L, usage.getPreviousMessageCount());
    }

    @Test
    public void testGetUsageMy_invalidParams() {
        // 调用，并断言异常：没有用户编号
        assertServiceException(() -> usageService.getUsageMy(null, 7), UNAUTHORIZED);

        // 调用，并断言异常：天数为空、小于 1
        assertServiceException(() -> usageService.getUsageMy(1L, null), USAGE_DAYS_INVALID);
        assertServiceException(() -> usageService.getUsageMy(1L, 0), USAGE_DAYS_INVALID);
        assertServiceException(() -> usageService.getUsageMy(1L, -1), USAGE_DAYS_INVALID);
    }

    /**
     * 天数不限制上限：补零点数以内按天数返回连续趋势；超过时只返回有数据的时间点
     */
    @Test
    public void testGetUsageMy_noDaysLimit() {
        // 调用：下限 1 天、超过 366 天、超过 1000 天
        AiUsageMyRespVO minUsage = usageService.getUsageMy(1L, 1);
        AiUsageMyRespVO yearUsage = usageService.getUsageMy(1L, 367);
        AiUsageMyRespVO largeUsage = usageService.getUsageMy(1L, 1001);
        // 断言：按天数补零；超过补零点数时没有数据则不生成空点
        assertEquals(1, minUsage.getTrends().size());
        assertEquals(367, yearUsage.getDays());
        assertEquals(367, yearUsage.getTrends().size());
        assertEquals(1001, largeUsage.getDays());
        assertEquals(0, largeUsage.getTrends().size());
    }

    /**
     * 有请求但用量全部未知的分组，Token 为空；没有请求的时间点补 0；明确返回 0 的保留 0
     */
    @Test
    public void testGetUsage_unknownTokensGroup() {
        // mock 数据：第一天只有用量未知的请求；第二天用量明确为 0；第三天没有请求
        insertLog(1L, 11L, 1L, 7L, DAY_1, null, null, null, AiRequestLogStatusEnum.FAIL, AiRequestLogBizTypeEnum.CHAT, 100L);
        insertLog(2L, 12L, 1L, 8L, DAY_2, 0L, 0L, 0L, AiRequestLogStatusEnum.SUCCESS, AiRequestLogBizTypeEnum.CHAT, 100L);

        // 调用：趋势
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setBeginTime(new LocalDateTime[]{
                LocalDateTime.of(2026, 11, 20, 0, 0, 0), LocalDateTime.of(2026, 11, 22, 23, 59, 59)});
        List<AiUsageTrendRespVO> list = usageService.getUsageTrendList(reqVO);
        // 断言
        assertEquals(3, list.size());
        assertEquals(1L, list.get(0).getRequestCount());
        assertNull(list.get(0).getInputTokens());
        assertNull(list.get(0).getOutputTokens());
        assertNull(list.get(0).getTotalTokens());
        assertEquals(0L, list.get(1).getInputTokens());
        assertEquals(0L, list.get(1).getTotalTokens());
        assertEquals(0L, list.get(2).getRequestCount());
        assertEquals(0L, list.get(2).getInputTokens());
        assertEquals(0L, list.get(2).getOutputTokens());
        assertEquals(0L, list.get(2).getTotalTokens());

        // 调用：按模型明细
        reqVO = new AiUsageReqVO();
        reqVO.setDimension(AiUsageReqVO.DIMENSION_MODEL);
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<AiUsageDetailRespVO> page = usageService.getUsageDetailPage(reqVO);
        // 断言：模型 7 只有用量未知的请求，模型 8 明确为 0
        assertEquals(2L, page.getTotal());
        AiUsageDetailRespVO model7 = page.getList().stream().filter(o -> o.getModelId() == 7L).findFirst().get();
        assertEquals(1L, model7.getRequestCount());
        assertNull(model7.getInputTokens());
        assertNull(model7.getOutputTokens());
        assertNull(model7.getTotalTokens());
        AiUsageDetailRespVO model8 = page.getList().stream().filter(o -> o.getModelId() == 8L).findFirst().get();
        assertEquals(0L, model8.getInputTokens());
        assertEquals(0L, model8.getTotalTokens());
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

    private void insertCacheLog(Long userId, Long agentId, LocalDateTime beginTime,
                                Long inputTokens, Long outputTokens, Long cacheReadInputTokens) {
        Long totalTokens = inputTokens != null && outputTokens != null ? inputTokens + outputTokens : null;
        requestLogMapper.insert(AiRequestLogDO.builder().requestId(String.valueOf(System.nanoTime()))
                .userId(userId).sessionId(100L + userId).agentId(agentId).modelId(7L)
                .bizType(AiRequestLogBizTypeEnum.CHAT.getType()).status(AiRequestLogStatusEnum.SUCCESS.getStatus())
                .beginTime(beginTime).endTime(beginTime.plusSeconds(1)).duration(100L)
                .inputTokens(inputTokens).outputTokens(outputTokens).totalTokens(totalTokens)
                .cacheReadInputTokens(cacheReadInputTokens).build());
    }

}
