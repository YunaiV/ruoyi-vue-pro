package cn.iocoder.yudao.module.im.dal.mysql.statistics;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.im.dal.dataobject.message.ImGroupMessageDO;
import cn.iocoder.yudao.module.im.dal.dataobject.message.ImPrivateMessageDO;
import cn.iocoder.yudao.module.im.dal.mysql.message.ImGroupMessageMapper;
import cn.iocoder.yudao.module.im.dal.mysql.message.ImPrivateMessageMapper;
import cn.iocoder.yudao.module.im.enums.ImContentTypeEnum;
import cn.iocoder.yudao.module.im.enums.message.ImMessageStatusEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link ImStatisticsManagerMapper} 的单元测试
 *
 * @author 芋道源码
 */
public class ImStatisticsManagerMapperTest extends BaseDbUnitTest {

    private static final LocalDateTime WINDOW_BEGIN = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final LocalDateTime WINDOW_END = LocalDateTime.of(2026, 2, 1, 0, 0);

    @Resource
    private ImStatisticsManagerMapper mapper;

    @Resource
    private ImPrivateMessageMapper privateMessageMapper;
    @Resource
    private ImGroupMessageMapper groupMessageMapper;

    /**
     * 不能从 Service 验证的原因：{@code ImStatisticsManagerServiceImpl#getTopSenderCountMap} 把结果转成 HashMap，
     * 行的先后丢失，也不再保留原始的列标签；按消息数倒序、倒序之后再 LIMIT、{@code CaseInsensitiveResultMap} 的配置，只能直接看 Mapper 返回的行。
     * 统计口径（时间窗、逻辑删除、消息类型与状态过滤）仍由 {@code ImStatisticsManagerServiceImplTest} 经真实 Service 在 H2 上断言，这里不重复
     */
    @Test
    public void testSelectTopSenders() {
        // mock 数据：user 30 共 3 条，user 10 共 2 条，user 20 共 1 条；编号、首次出现的顺序都和排名不一致
        LocalDateTime sendTime = WINDOW_BEGIN.plusDays(1);
        privateMessageMapper.insert(buildPrivateMessage(20L, 9L, sendTime));
        groupMessageMapper.insert(buildGroupMessage(10L, 100L, sendTime));
        privateMessageMapper.insert(buildPrivateMessage(30L, 9L, sendTime));
        privateMessageMapper.insert(buildPrivateMessage(10L, 9L, sendTime));
        groupMessageMapper.insert(buildGroupMessage(30L, 100L, sendTime));
        groupMessageMapper.insert(buildGroupMessage(30L, 100L, sendTime));

        // 调用
        List<Map<String, Object>> rows = mapper.selectTopSenders(WINDOW_BEGIN, WINDOW_END, 2);
        // 断言：按消息数倒序，LIMIT 2 截掉排第三的 user 20
        assertEquals(2, rows.size());
        assertEquals(30L, ((Number) rows.get(0).get("userId")).longValue());
        assertEquals(3L, ((Number) rows.get(0).get("messageCount")).longValue());
        assertEquals(10L, ((Number) rows.get(1).get("userId")).longValue());
        assertEquals(2L, ((Number) rows.get(1).get("messageCount")).longValue());
        // 断言：列标签大小写不敏感，兼容 PostgreSQL 小写、Oracle 大写的列标签
        assertEquals(30L, ((Number) rows.get(0).get("userid")).longValue());
        assertEquals(30L, ((Number) rows.get(0).get("USERID")).longValue());
        assertEquals(3L, ((Number) rows.get(0).get("messagecount")).longValue());
        assertEquals(3L, ((Number) rows.get(0).get("MESSAGECOUNT")).longValue());
    }

    private static ImPrivateMessageDO buildPrivateMessage(Long senderId, Long receiverId, LocalDateTime sendTime) {
        return ImPrivateMessageDO.builder()
                .clientMessageId("uuid-" + System.nanoTime())
                .senderId(senderId).receiverId(receiverId)
                .type(ImContentTypeEnum.TEXT.getType())
                .content("{}")
                .status(ImMessageStatusEnum.NORMAL.getStatus())
                .sendTime(sendTime).build();
    }

    private static ImGroupMessageDO buildGroupMessage(Long senderId, Long groupId, LocalDateTime sendTime) {
        return new ImGroupMessageDO()
                .setClientMessageId("uuid-" + System.nanoTime())
                .setSenderId(senderId).setGroupId(groupId)
                .setType(ImContentTypeEnum.TEXT.getType())
                .setContent("{}")
                .setStatus(ImMessageStatusEnum.NORMAL.getStatus())
                .setSendTime(sendTime);
    }

}
