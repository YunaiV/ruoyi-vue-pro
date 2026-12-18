package cn.iocoder.yudao.module.im.service.conversation;

import cn.hutool.core.date.LocalDateTimeUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.im.dal.dataobject.conversation.ImConversationReadDO;
import cn.iocoder.yudao.module.im.dal.mysql.conversation.ImConversationReadMapper;
import cn.iocoder.yudao.module.im.enums.ImConversationTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ImConversationReadServiceImpl} 的单元测试类：读位置的写入和查询都落在 SQL 条件上，使用真实的 Mapper 核对落库结果
 *
 * @author 芋道源码
 */
@Import(ImConversationReadServiceImpl.class)
public class ImConversationReadServiceImplTest extends BaseDbUnitTest {

    private static final Integer PRIVATE = ImConversationTypeEnum.PRIVATE.getType();
    private static final Integer GROUP = ImConversationTypeEnum.GROUP.getType();

    @Resource
    private ImConversationReadServiceImpl conversationReadService;

    @Resource
    private ImConversationReadMapper conversationReadMapper;

    @Test
    public void testUpdateConversationReadPosition_firstRead() {
        // mock 数据：别的用户在同一个群已有读位置
        ImConversationReadDO otherRead = insertRead(2L, GROUP, 10L, 30L);

        // 调用
        boolean advanced = conversationReadService.updateConversationReadPosition(1L, GROUP, 10L, 50L);
        // 断言：新增一条当前用户的读位置
        assertTrue(advanced);
        ImConversationReadDO read = conversationReadMapper.selectByUserIdAndConversationTypeAndTargetId(1L, GROUP, 10L);
        assertEquals(50L, read.getMessageId());
        assertNotNull(read.getReadTime());
        // 断言：别的用户的读位置不变
        assertEquals(30L, conversationReadMapper.selectById(otherRead.getId()).getMessageId());
    }

    @Test
    public void testUpdateConversationReadPosition_advance() {
        // mock 数据：用户 1 在群 10 读到 50
        ImConversationReadDO read = insertRead(1L, GROUP, 10L, 50L);
        // mock 数据：只有一个维度不同的读位置，都不应该被波及
        ImConversationReadDO otherUserRead = insertRead(2L, GROUP, 10L, 50L);
        ImConversationReadDO otherTypeRead = insertRead(1L, PRIVATE, 10L, 50L);
        ImConversationReadDO otherTargetRead = insertRead(1L, GROUP, 11L, 50L);

        // 调用
        boolean advanced = conversationReadService.updateConversationReadPosition(1L, GROUP, 10L, 100L);
        // 断言：读位置前进
        assertTrue(advanced);
        assertEquals(100L, conversationReadMapper.selectById(read.getId()).getMessageId());
        // 断言：别的用户、别的会话类型、别的会话都不变
        assertEquals(50L, conversationReadMapper.selectById(otherUserRead.getId()).getMessageId());
        assertEquals(50L, conversationReadMapper.selectById(otherTypeRead.getId()).getMessageId());
        assertEquals(50L, conversationReadMapper.selectById(otherTargetRead.getId()).getMessageId());
    }

    @Test
    public void testUpdateConversationReadPosition_notAdvance() {
        // mock 数据：用户 1 在群 10 读到 100
        ImConversationReadDO read = insertRead(1L, GROUP, 10L, 100L);

        // 调用：上报相同的位置
        boolean sameAdvanced = conversationReadService.updateConversationReadPosition(1L, GROUP, 10L, 100L);
        // 断言：不算前进
        assertFalse(sameAdvanced);

        // 调用：乱序上报更小的位置
        boolean smallerAdvanced = conversationReadService.updateConversationReadPosition(1L, GROUP, 10L, 80L);
        // 断言：不回退
        assertFalse(smallerAdvanced);
        assertEquals(100L, conversationReadMapper.selectById(read.getId()).getMessageId());
    }

    @Test
    public void testGetConversationReadMessageId() {
        // mock 数据：同一个用户、同一个目标编号，私聊和群聊各有一条读位置
        insertRead(1L, GROUP, 10L, 50L);
        insertRead(1L, PRIVATE, 10L, 99L);

        // 调用
        Long messageId = conversationReadService.getConversationReadMessageId(1L, GROUP, 10L);
        Long noneMessageId = conversationReadService.getConversationReadMessageId(1L, GROUP, 11L);
        // 断言：按会话类型区分；没有读位置时返回 null
        assertEquals(50L, messageId);
        assertNull(noneMessageId);
    }

    @Test
    public void testGetUserReadMessageIdMap() {
        // mock 数据：群 10 内三个用户的读位置
        insertRead(1L, GROUP, 10L, 100L);
        insertRead(2L, GROUP, 10L, 80L);
        insertRead(3L, GROUP, 10L, 50L);
        // mock 数据：别的群、同目标编号的私聊会话
        insertRead(4L, GROUP, 20L, 999L);
        insertRead(5L, PRIVATE, 10L, 888L);

        // 调用
        Map<Long, Long> map = conversationReadService.getUserReadMessageIdMap(GROUP, 10L);
        // 断言：只汇总群 10 内各用户的读位置，别的群和别的会话类型不混入
        assertEquals(3, map.size());
        assertEquals(100L, map.get(1L));
        assertEquals(80L, map.get(2L));
        assertEquals(50L, map.get(3L));
    }

    @Test
    public void testGetConversationReadMessageIdMap() {
        // mock 数据：用户 1 在群 10、群 11 的读位置
        insertRead(1L, GROUP, 10L, 50L);
        insertRead(1L, GROUP, 11L, 60L);
        // mock 数据：别的用户、别的会话类型、不在入参里的群
        insertRead(2L, GROUP, 10L, 70L);
        insertRead(1L, PRIVATE, 10L, 80L);
        insertRead(1L, GROUP, 13L, 90L);

        // 调用
        Map<Long, Long> map = conversationReadService.getConversationReadMessageIdMap(1L, GROUP, Arrays.asList(10L, 11L, 12L));
        Map<Long, Long> emptyMap = conversationReadService.getConversationReadMessageIdMap(1L, GROUP, Collections.emptyList());
        // 断言：只返回当前用户在入参群里的读位置；没有读位置的群不出现
        assertEquals(2, map.size());
        assertEquals(50L, map.get(10L));
        assertEquals(60L, map.get(11L));
        assertTrue(emptyMap.isEmpty());
    }

    @Test
    public void testPullConversationReadList() {
        // mock 数据：用户 1 的三条读位置，后两条的更新时间相同
        LocalDateTime time1 = LocalDateTime.of(2026, 1, 1, 10, 0, 0);
        LocalDateTime time2 = LocalDateTime.of(2026, 1, 1, 11, 0, 0);
        ImConversationReadDO read1 = insertRead(1L, GROUP, 10L, 50L, time1);
        ImConversationReadDO read2 = insertRead(1L, GROUP, 11L, 60L, time2);
        ImConversationReadDO read3 = insertRead(1L, PRIVATE, 2L, 70L, time2);
        // mock 数据：别的用户的读位置
        insertRead(2L, GROUP, 10L, 80L, time2);

        // 调用：首次拉取
        List<ImConversationReadDO> firstList = conversationReadService.pullConversationReadList(1L, null, null, 10);
        // 断言：只有当前用户的读位置，按更新时间、编号升序
        assertEquals(Arrays.asList(read1.getId(), read2.getId(), read3.getId()),
                convertList(firstList, ImConversationReadDO::getId));

        // 调用：带上次拉到的游标（更新时间相同，靠编号往后翻）
        List<ImConversationReadDO> nextList = conversationReadService.pullConversationReadList(1L,
                LocalDateTimeUtil.toEpochMilli(time2), read2.getId(), 10);
        // 断言：只返回游标之后的记录
        assertEquals(Collections.singletonList(read3.getId()), convertList(nextList, ImConversationReadDO::getId));

        // 调用：限制条数
        List<ImConversationReadDO> limitList = conversationReadService.pullConversationReadList(1L, null, null, 2);
        // 断言：取最早的两条
        assertEquals(Arrays.asList(read1.getId(), read2.getId()), convertList(limitList, ImConversationReadDO::getId));
    }

    private ImConversationReadDO insertRead(Long userId, Integer conversationType, Long targetId, Long messageId) {
        return insertRead(userId, conversationType, targetId, messageId, null);
    }

    private ImConversationReadDO insertRead(Long userId, Integer conversationType, Long targetId, Long messageId,
                                            LocalDateTime updateTime) {
        ImConversationReadDO read = new ImConversationReadDO().setUserId(userId)
                .setConversationType(conversationType).setTargetId(targetId)
                .setMessageId(messageId).setReadTime(LocalDateTime.of(2026, 1, 1, 9, 0, 0));
        // 更新时间为空时由框架自动填充
        read.setUpdateTime(updateTime);
        conversationReadMapper.insert(read);
        return read;
    }

}
