package cn.iocoder.yudao.module.im.service.statistics;

import cn.hutool.core.util.ReflectUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.im.dal.dataobject.group.ImGroupDO;
import cn.iocoder.yudao.module.im.dal.dataobject.group.ImGroupMemberDO;
import cn.iocoder.yudao.module.im.dal.dataobject.message.ImGroupMessageDO;
import cn.iocoder.yudao.module.im.dal.dataobject.message.ImPrivateMessageDO;
import cn.iocoder.yudao.module.im.dal.mysql.group.ImGroupMapper;
import cn.iocoder.yudao.module.im.dal.mysql.group.ImGroupMemberMapper;
import cn.iocoder.yudao.module.im.dal.mysql.message.ImGroupMessageMapper;
import cn.iocoder.yudao.module.im.dal.mysql.message.ImPrivateMessageMapper;
import cn.iocoder.yudao.module.im.dal.mysql.statistics.ImStatisticsManagerMapper;
import cn.iocoder.yudao.module.im.enums.ImContentTypeEnum;
import cn.iocoder.yudao.module.im.enums.group.ImGroupMemberRoleEnum;
import cn.iocoder.yudao.module.im.enums.message.ImMessageStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigInteger;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link ImStatisticsManagerServiceImpl} 的单元测试类：统计口径都落在手写 SQL 上，使用真实的 Mapper 核对
 *
 * @author 芋道源码
 */
@Import(ImStatisticsManagerServiceImpl.class)
public class ImStatisticsManagerServiceImplTest extends BaseDbUnitTest {

    private static final LocalDateTime BEGIN = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 2, 1, 0, 0);
    private static final LocalDateTime DAY2 = LocalDate.of(2026, 1, 2).atStartOfDay();
    private static final LocalDateTime DAY3 = LocalDate.of(2026, 1, 3).atStartOfDay();

    @Resource
    private ImStatisticsManagerServiceImpl statisticsService;

    @Resource
    private ImPrivateMessageMapper privateMessageMapper;
    @Resource
    private ImGroupMessageMapper groupMessageMapper;
    @Resource
    private ImGroupMapper groupMapper;
    @Resource
    private ImGroupMemberMapper groupMemberMapper;
    @Resource
    private DataSource dataSource;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    public void initJdbcTemplate() {
        jdbcTemplate = new JdbcTemplate(dataSource);
    }

    // ========== 用户 ==========

    @Test
    public void testGetTotalUserCount() {
        // mock 数据：3 个未删除用户、1 个已删除用户
        insertUser(1L, BEGIN.plusDays(1), false);
        insertUser(2L, BEGIN.plusDays(1), false);
        insertUser(3L, BEGIN.minusDays(1), false);
        insertUser(4L, BEGIN.plusDays(1), true);

        // 调用
        Long count = statisticsService.getTotalUserCount();
        // 断言：不计已删除用户
        assertEquals(3L, count);
    }

    @Test
    public void testGetNewUserCount() {
        // mock 数据：区间起点、区间内各 1 个
        insertUser(1L, BEGIN, false);
        insertUser(2L, BEGIN.plusDays(3), false);
        // mock 数据：区间前、正好在区间终点
        insertUser(3L, BEGIN.minusSeconds(1), false);
        insertUser(4L, END, false);

        // 调用
        Long count = statisticsService.getNewUserCount(BEGIN, END);
        // 断言：区间左闭右开
        assertEquals(2L, count);
    }

    @Test
    public void testGetNewUserDailyCountMap() {
        // mock 数据：第 2 天 2 个、第 3 天 1 个、区间外 1 个
        insertUser(1L, DAY2.plusHours(1), false);
        insertUser(2L, DAY2.plusHours(2), false);
        insertUser(3L, DAY3.plusHours(1), false);
        insertUser(4L, BEGIN.minusDays(1), false);

        // 调用
        Map<LocalDateTime, Long> result = statisticsService.getNewUserDailyCountMap(BEGIN, END);
        // 断言：按天分组，日期转换为当天零点
        assertEquals(2, result.size());
        assertEquals(2L, result.get(DAY2));
        assertEquals(1L, result.get(DAY3));
    }

    @Test
    public void testGetNewUserDailyCountMap_mixedValueTypes() {
        // mock 方法（各数据库返回的日期、计数类型不同：java.sql.Date / 日期文本，BigInteger / Integer）
        ImStatisticsManagerMapper statisticsMapper = mock(ImStatisticsManagerMapper.class);
        when(statisticsMapper.selectNewUserDailyCount(eq(BEGIN), eq(END))).thenReturn(Arrays.asList(
                row("statDate", Date.valueOf("2026-01-10"), "count", BigInteger.valueOf(5)),
                row("statDate", "2026-01-11", "count", 8)));

        // 调用
        Map<LocalDateTime, Long> result = buildMockStatisticsService(statisticsMapper)
                .getNewUserDailyCountMap(BEGIN, END);
        // 断言：都转换为当天零点和 Long
        assertEquals(2, result.size());
        assertEquals(5L, result.get(LocalDate.of(2026, 1, 10).atStartOfDay()));
        assertEquals(8L, result.get(LocalDate.of(2026, 1, 11).atStartOfDay()));
    }

    @Test
    public void testGetActiveUserCount() {
        // mock 数据：用户 1 发私聊和群聊（去重），用户 2 发群聊
        privateMessageMapper.insert(buildPrivateMessage(1L, BEGIN.plusDays(1)));
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(2)));
        groupMessageMapper.insert(buildGroupMessage(2L, BEGIN.plusDays(3)));
        // mock 数据：用户 3 只在区间外发消息，用户 4 只有不计入统计的消息
        privateMessageMapper.insert(buildPrivateMessage(3L, BEGIN.minusDays(1)));
        insertExcludedMessages(4L, BEGIN.plusDays(1));

        // 调用
        Long count = statisticsService.getActiveUserCount(BEGIN, END);
        // 断言
        assertEquals(2L, count);
    }

    @Test
    public void testGetActiveUserDailyCountMap() {
        // mock 数据：第 2 天用户 1 发私聊和群聊（同一天去重），第 3 天用户 2 发群聊
        privateMessageMapper.insert(buildPrivateMessage(1L, DAY2.plusHours(1)));
        groupMessageMapper.insert(buildGroupMessage(1L, DAY2.plusHours(2)));
        groupMessageMapper.insert(buildGroupMessage(2L, DAY3.plusHours(1)));
        // mock 数据：第 3 天用户 3 只有不计入统计的消息
        insertExcludedMessages(3L, DAY3.plusHours(1));

        // 调用
        Map<LocalDateTime, Long> result = statisticsService.getActiveUserDailyCountMap(BEGIN, END);
        // 断言
        assertEquals(2, result.size());
        assertEquals(1L, result.get(DAY2));
        assertEquals(1L, result.get(DAY3));
    }

    // ========== 群 ==========

    @Test
    public void testGetTotalGroupCount() {
        // mock 数据：2 个正常群
        insertGroup(CommonStatusEnum.ENABLE, BEGIN);
        insertGroup(CommonStatusEnum.ENABLE, BEGIN);
        // mock 数据：已解散的群、已删除的群
        insertGroup(CommonStatusEnum.DISABLE, BEGIN);
        groupMapper.deleteById(insertGroup(CommonStatusEnum.ENABLE, BEGIN).getId());

        // 调用
        Long count = statisticsService.getTotalGroupCount();
        // 断言
        assertEquals(2L, count);
    }

    @Test
    public void testGetNewGroupCount() {
        // mock 数据：区间起点、区间内各 1 个
        insertGroup(CommonStatusEnum.ENABLE, BEGIN);
        insertGroup(CommonStatusEnum.ENABLE, BEGIN.plusDays(3));
        // mock 数据：区间前、正好在区间终点
        insertGroup(CommonStatusEnum.ENABLE, BEGIN.minusSeconds(1));
        insertGroup(CommonStatusEnum.ENABLE, END);

        // 调用
        Long count = statisticsService.getNewGroupCount(BEGIN, END);
        // 断言：区间左闭右开
        assertEquals(2L, count);
    }

    @Test
    public void testGetGroupSizeCountMap() {
        // mock 数据：9 个有效成员 + 2 个已退出成员的群，退出的成员不计入人数
        ImGroupDO smallGroup = insertGroup(CommonStatusEnum.ENABLE, BEGIN);
        insertGroupMembers(smallGroup.getId(), 9, CommonStatusEnum.ENABLE);
        insertGroupMembers(smallGroup.getId(), 2, CommonStatusEnum.DISABLE);
        // mock 数据：10 个有效成员的群
        ImGroupDO midGroup = insertGroup(CommonStatusEnum.ENABLE, BEGIN);
        insertGroupMembers(midGroup.getId(), 10, CommonStatusEnum.ENABLE);
        // mock 数据：已解散的群
        ImGroupDO dissolvedGroup = insertGroup(CommonStatusEnum.DISABLE, BEGIN);
        insertGroupMembers(dissolvedGroup.getId(), 3, CommonStatusEnum.ENABLE);

        // 调用
        Map<String, Long> result = statisticsService.getGroupSizeCountMap();
        // 断言
        assertEquals(2, result.size());
        assertEquals(1L, result.get("1-9 人"));
        assertEquals(1L, result.get("10-49 人"));
    }

    // ========== 消息 ==========

    @Test
    public void testGetPrivateMessageCount() {
        // mock 数据：区间起点、区间内各 1 条私聊
        privateMessageMapper.insert(buildPrivateMessage(1L, BEGIN));
        privateMessageMapper.insert(buildPrivateMessage(1L, BEGIN.plusDays(1)));
        // mock 数据：正好在区间终点、已删除、群聊消息、不计入统计的消息
        privateMessageMapper.insert(buildPrivateMessage(1L, END));
        ImPrivateMessageDO deletedMessage = buildPrivateMessage(1L, BEGIN.plusDays(1));
        privateMessageMapper.insert(deletedMessage);
        privateMessageMapper.deleteById(deletedMessage.getId());
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(1)));
        insertExcludedMessages(1L, BEGIN.plusDays(1));

        // 调用
        Long count = statisticsService.getPrivateMessageCount(BEGIN, END);
        // 断言
        assertEquals(2L, count);
    }

    @Test
    public void testGetGroupMessageCount() {
        // mock 数据：区间起点、区间内各 1 条群聊
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN));
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(1)));
        // mock 数据：正好在区间终点、私聊消息、不计入统计的消息
        groupMessageMapper.insert(buildGroupMessage(1L, END));
        privateMessageMapper.insert(buildPrivateMessage(1L, BEGIN.plusDays(1)));
        insertExcludedMessages(1L, BEGIN.plusDays(1));

        // 调用
        Long count = statisticsService.getGroupMessageCount(BEGIN, END);
        // 断言
        assertEquals(2L, count);
    }

    @Test
    public void testGetPrivateMessageDailyCountMap() {
        // mock 数据：第 2 天 2 条、第 3 天 1 条私聊
        privateMessageMapper.insert(buildPrivateMessage(1L, DAY2.plusHours(1)));
        privateMessageMapper.insert(buildPrivateMessage(2L, DAY2.plusHours(2)));
        privateMessageMapper.insert(buildPrivateMessage(1L, DAY3.plusHours(1)));
        // mock 数据：第 2 天不计入统计的消息
        insertExcludedMessages(1L, DAY2.plusHours(1));

        // 调用
        Map<LocalDateTime, Long> result = statisticsService.getPrivateMessageDailyCountMap(BEGIN, END);
        // 断言
        assertEquals(2, result.size());
        assertEquals(2L, result.get(DAY2));
        assertEquals(1L, result.get(DAY3));
    }

    @Test
    public void testGetGroupMessageDailyCountMap() {
        // mock 数据：第 2 天 2 条、第 3 天 1 条群聊
        groupMessageMapper.insert(buildGroupMessage(1L, DAY2.plusHours(1)));
        groupMessageMapper.insert(buildGroupMessage(2L, DAY2.plusHours(2)));
        groupMessageMapper.insert(buildGroupMessage(1L, DAY3.plusHours(1)));
        // mock 数据：第 2 天不计入统计的消息
        insertExcludedMessages(1L, DAY2.plusHours(1));

        // 调用
        Map<LocalDateTime, Long> result = statisticsService.getGroupMessageDailyCountMap(BEGIN, END);
        // 断言
        assertEquals(2, result.size());
        assertEquals(2L, result.get(DAY2));
        assertEquals(1L, result.get(DAY3));
    }

    @Test
    public void testGetMessageTypeCountMap() {
        // mock 数据：私聊文本 1 条，群聊文本 2 条、图片 1 条
        privateMessageMapper.insert(buildPrivateMessage(1L, BEGIN.plusDays(1)));
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(1)));
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(1)));
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(1)).setType(ImContentTypeEnum.IMAGE.getType()));
        // mock 数据：不计入统计的消息（含已撤回的文本）
        insertExcludedMessages(1L, BEGIN.plusDays(1));

        // 调用
        Map<Integer, Long> result = statisticsService.getMessageTypeCountMap(BEGIN, END);
        // 断言：私聊、群聊合并；撤回事件、群事件不出现，已撤回的文本不计数
        assertEquals(2, result.size());
        assertEquals(3L, result.get(ImContentTypeEnum.TEXT.getType()));
        assertEquals(1L, result.get(ImContentTypeEnum.IMAGE.getType()));
    }

    @Test
    public void testGetMessageTypeCountMap_mixedValueTypes() {
        // mock 方法（各数据库返回的类型、计数类型不同：Long / Integer，BigInteger / Integer）
        ImStatisticsManagerMapper statisticsMapper = mock(ImStatisticsManagerMapper.class);
        when(statisticsMapper.selectMessageTypeDistribution(eq(BEGIN), eq(END))).thenReturn(Arrays.asList(
                row("type", 101L, "count", BigInteger.valueOf(8)),
                row("type", 102, "count", 1)));

        // 调用
        Map<Integer, Long> result = buildMockStatisticsService(statisticsMapper).getMessageTypeCountMap(BEGIN, END);
        // 断言
        assertEquals(8L, result.get(101));
        assertEquals(1L, result.get(102));
    }

    @Test
    public void testGetTopSenderCountMap() {
        // mock 数据：用户 1 共 3 条，用户 2 共 2 条，用户 3 共 1 条
        privateMessageMapper.insert(buildPrivateMessage(1L, BEGIN.plusDays(1)));
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(1)));
        groupMessageMapper.insert(buildGroupMessage(1L, BEGIN.plusDays(1)));
        privateMessageMapper.insert(buildPrivateMessage(2L, BEGIN.plusDays(1)));
        groupMessageMapper.insert(buildGroupMessage(2L, BEGIN.plusDays(1)));
        privateMessageMapper.insert(buildPrivateMessage(3L, BEGIN.plusDays(1)));
        // mock 数据：用户 3 另有 4 条不计入统计的消息，计入的话会排第一
        insertExcludedMessages(3L, BEGIN.plusDays(1));

        // 调用：取 TOP 2
        Map<Long, Long> result = statisticsService.getTopSenderCountMap(BEGIN, END, 2);
        // 断言：按消息数倒序取前 2 名
        assertEquals(2, result.size());
        assertEquals(3L, result.get(1L));
        assertEquals(2L, result.get(2L));
    }

    @Test
    public void testGetTopSenderCountMap_mixedValueTypes() {
        // mock 方法（各数据库返回的用户编号、计数类型不同：Integer / Long，BigInteger / Integer）
        ImStatisticsManagerMapper statisticsMapper = mock(ImStatisticsManagerMapper.class);
        when(statisticsMapper.selectTopSenders(eq(BEGIN), eq(END), eq(3))).thenReturn(Arrays.asList(
                row("userId", 1, "messageCount", BigInteger.valueOf(10)),
                row("userId", 2L, "messageCount", 5)));

        // 调用
        Map<Long, Long> result = buildMockStatisticsService(statisticsMapper).getTopSenderCountMap(BEGIN, END, 3);
        // 断言
        assertEquals(10L, result.get(1L));
        assertEquals(5L, result.get(2L));
    }

    // ========== 工具方法 ==========

    private void insertUser(Long id, LocalDateTime createTime, boolean deleted) {
        jdbcTemplate.update(
                "INSERT INTO system_users (id, username, password, nickname, status, create_time, update_time, deleted, tenant_id) " +
                        "VALUES (?, ?, '', ?, 0, ?, ?, ?, 0)",
                id, "u" + id, "n" + id, createTime, createTime, deleted);
    }

    private static ImPrivateMessageDO buildPrivateMessage(Long senderId, LocalDateTime sendTime) {
        return ImPrivateMessageDO.builder()
                .clientMessageId("uuid-" + System.nanoTime())
                .senderId(senderId).receiverId(99L)
                .type(ImContentTypeEnum.TEXT.getType())
                .content("{}")
                .status(ImMessageStatusEnum.NORMAL.getStatus())
                .sendTime(sendTime).build();
    }

    private static ImGroupMessageDO buildGroupMessage(Long senderId, LocalDateTime sendTime) {
        return new ImGroupMessageDO()
                .setClientMessageId("uuid-" + System.nanoTime())
                .setSenderId(senderId).setGroupId(100L)
                .setType(ImContentTypeEnum.TEXT.getType())
                .setContent("{}")
                .setStatus(ImMessageStatusEnum.NORMAL.getStatus())
                .setSendTime(sendTime);
    }

    /**
     * 插入不计入统计的消息：私聊、群聊各一条已撤回的文本消息，以及撤回事件、群创建事件（入库但不是用户聊天消息）
     */
    private void insertExcludedMessages(Long senderId, LocalDateTime sendTime) {
        privateMessageMapper.insert(buildPrivateMessage(senderId, sendTime)
                .setStatus(ImMessageStatusEnum.RECALL.getStatus()));
        privateMessageMapper.insert(buildPrivateMessage(senderId, sendTime)
                .setType(ImContentTypeEnum.RECALL.getType()));
        groupMessageMapper.insert(buildGroupMessage(senderId, sendTime)
                .setStatus(ImMessageStatusEnum.RECALL.getStatus()));
        groupMessageMapper.insert(buildGroupMessage(senderId, sendTime)
                .setType(ImContentTypeEnum.GROUP_CREATE.getType()));
    }

    private ImGroupDO insertGroup(CommonStatusEnum status, LocalDateTime createTime) {
        ImGroupDO group = ImGroupDO.builder().name("g" + System.nanoTime()).ownerUserId(1L)
                .status(status.getStatus()).build();
        group.setCreateTime(createTime);
        groupMapper.insert(group);
        return group;
    }

    private void insertGroupMembers(Long groupId, int count, CommonStatusEnum status) {
        for (int i = 0; i < count; i++) {
            groupMemberMapper.insert(new ImGroupMemberDO()
                    .setGroupId(groupId).setUserId(System.nanoTime())
                    .setStatus(status.getStatus()).setRole(ImGroupMemberRoleEnum.NORMAL.getRole()));
        }
    }

    /**
     * 构建使用 Mock Mapper 的 Service：用于覆盖各数据库方言返回值类型的差异，H2 只能返回其中一种
     */
    private static ImStatisticsManagerServiceImpl buildMockStatisticsService(ImStatisticsManagerMapper statisticsMapper) {
        ImStatisticsManagerServiceImpl service = new ImStatisticsManagerServiceImpl();
        ReflectUtil.setFieldValue(service, "statisticsMapper", statisticsMapper);
        return service;
    }

    private static Map<String, Object> row(String k1, Object v1, String k2, Object v2) {
        Map<String, Object> map = new HashMap<>();
        map.put(k1, v1);
        map.put(k2, v2);
        return map;
    }

}
