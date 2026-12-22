package cn.iocoder.yudao.module.promotion.service.kefu;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.promotion.dal.dataobject.kefu.KeFuConversationDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.kefu.KeFuMessageDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.kefu.KeFuConversationMapper;
import cn.iocoder.yudao.module.promotion.enums.kefu.KeFuMessageContentTypeEnum;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.KEFU_CONVERSATION_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link KeFuConversationServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class KeFuConversationServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 会话编号
     */
    private static final Long CONVERSATION_ID = 1L;
    /**
     * 会员编号
     */
    private static final Long USER_ID = 10L;

    @InjectMocks
    private KeFuConversationServiceImpl conversationService;

    @Mock
    private KeFuConversationMapper conversationMapper;

    @Test
    public void testGetOrCreateConversation_exists() {
        // mock 方法（已有历史会话）
        KeFuConversationDO conversation = buildConversation(false);
        when(conversationMapper.selectByUserId(eq(USER_ID))).thenReturn(conversation);

        // 调用
        KeFuConversationDO result = conversationService.getOrCreateConversation(USER_ID);
        // 断言：复用历史会话，不新建
        assertSame(conversation, result);
        verify(conversationMapper, never()).insert(any(KeFuConversationDO.class));
    }

    @Test
    public void testGetOrCreateConversation_create() {
        // mock 方法（没有历史会话）
        when(conversationMapper.selectByUserId(eq(USER_ID))).thenReturn(null);

        // 调用
        KeFuConversationDO result = conversationService.getOrCreateConversation(USER_ID);
        // 断言：插入的就是返回的会话
        ArgumentCaptor<KeFuConversationDO> captor = ArgumentCaptor.forClass(KeFuConversationDO.class);
        verify(conversationMapper).insert(captor.capture());
        assertSame(result, captor.getValue());
        // 断言：初始化字段
        assertEquals(USER_ID, result.getUserId());
        assertNotNull(result.getLastMessageTime());
        assertEquals("", result.getLastMessageContent());
        assertEquals(KeFuMessageContentTypeEnum.TEXT.getType(), result.getLastMessageContentType());
        assertFalse(result.getAdminPinned());
        assertFalse(result.getUserDeleted());
        assertFalse(result.getAdminDeleted());
        assertEquals(0, result.getAdminUnreadMessageCount());
    }

    @Test
    public void testUpdateConversationLastMessage_memberSend() {
        // 准备参数
        KeFuMessageDO message = buildMessage(UserTypeEnum.MEMBER.getValue());
        // mock 方法（管理员未删除会话）
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(buildConversation(false));

        // 调用
        conversationService.updateConversationLastMessage(message);
        // 断言：更新最后消息冗余，且只更新一次
        ArgumentCaptor<KeFuConversationDO> captor = ArgumentCaptor.forClass(KeFuConversationDO.class);
        verify(conversationMapper).updateById(captor.capture());
        KeFuConversationDO updateObj = captor.getValue();
        assertEquals(CONVERSATION_ID, updateObj.getId());
        assertEquals(message.getCreateTime(), updateObj.getLastMessageTime());
        assertEquals(message.getContent(), updateObj.getLastMessageContent());
        assertEquals(message.getContentType(), updateObj.getLastMessageContentType());
        assertNull(updateObj.getAdminDeleted());
        // 断言：会员发送时，管理员未读数加一
        verify(conversationMapper).updateAdminUnreadMessageCountIncr(eq(CONVERSATION_ID));
    }

    @Test
    public void testUpdateConversationLastMessage_adminSend() {
        // 准备参数
        KeFuMessageDO message = buildMessage(UserTypeEnum.ADMIN.getValue());
        // mock 方法（管理员未删除会话）
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(buildConversation(false));

        // 调用
        conversationService.updateConversationLastMessage(message);
        // 断言：更新最后消息冗余
        ArgumentCaptor<KeFuConversationDO> captor = ArgumentCaptor.forClass(KeFuConversationDO.class);
        verify(conversationMapper).updateById(captor.capture());
        assertEquals(message.getContent(), captor.getValue().getLastMessageContent());
        // 断言：管理员发送时，不增加管理员未读数
        verify(conversationMapper, never()).updateAdminUnreadMessageCountIncr(anyLong());
    }

    @Test
    public void testUpdateConversationLastMessage_restoreAdminDeleted() {
        // 准备参数
        KeFuMessageDO message = buildMessage(UserTypeEnum.MEMBER.getValue());
        // mock 方法（管理员已删除会话）
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(buildConversation(true));

        // 调用
        conversationService.updateConversationLastMessage(message);
        // 断言：先更新最后消息冗余，再恢复管理员可见
        ArgumentCaptor<KeFuConversationDO> captor = ArgumentCaptor.forClass(KeFuConversationDO.class);
        verify(conversationMapper, times(2)).updateById(captor.capture());
        List<KeFuConversationDO> updateObjs = captor.getAllValues();
        assertEquals(message.getContent(), updateObjs.get(0).getLastMessageContent());
        assertEquals(CONVERSATION_ID, updateObjs.get(1).getId());
        assertFalse(updateObjs.get(1).getAdminDeleted());
        verify(conversationMapper).updateAdminUnreadMessageCountIncr(eq(CONVERSATION_ID));
    }

    @Test
    public void testUpdateConversationLastMessage_notExists() {
        // 准备参数
        KeFuMessageDO message = buildMessage(UserTypeEnum.MEMBER.getValue());
        // mock 方法（会话不存在）
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> conversationService.updateConversationLastMessage(message),
                KEFU_CONVERSATION_NOT_EXISTS);
        // 断言：未更新会话
        verify(conversationMapper, never()).updateById(any(KeFuConversationDO.class));
        verify(conversationMapper, never()).updateAdminUnreadMessageCountIncr(anyLong());
    }

    @Test
    public void testUpdateAdminUnreadMessageCountToZero_success() {
        // mock 方法
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(buildConversation(false));

        // 调用
        conversationService.updateAdminUnreadMessageCountToZero(CONVERSATION_ID);
        // 断言
        ArgumentCaptor<KeFuConversationDO> captor = ArgumentCaptor.forClass(KeFuConversationDO.class);
        verify(conversationMapper).updateById(captor.capture());
        assertEquals(CONVERSATION_ID, captor.getValue().getId());
        assertEquals(0, captor.getValue().getAdminUnreadMessageCount());
    }

    @Test
    public void testUpdateAdminUnreadMessageCountToZero_notExists() {
        // mock 方法（会话不存在）
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> conversationService.updateAdminUnreadMessageCountToZero(CONVERSATION_ID),
                KEFU_CONVERSATION_NOT_EXISTS);
        // 断言：未更新会话
        verify(conversationMapper, never()).updateById(any(KeFuConversationDO.class));
    }

    @Test
    public void testDeleteKefuConversation_success() {
        // mock 方法
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(buildConversation(false));

        // 调用
        conversationService.deleteKefuConversation(CONVERSATION_ID);
        // 断言：只标记管理员不可见，不物理删除
        ArgumentCaptor<KeFuConversationDO> captor = ArgumentCaptor.forClass(KeFuConversationDO.class);
        verify(conversationMapper).updateById(captor.capture());
        assertEquals(CONVERSATION_ID, captor.getValue().getId());
        assertTrue(captor.getValue().getAdminDeleted());
        verify(conversationMapper, never()).deleteById(anyLong());
    }

    @Test
    public void testDeleteKefuConversation_notExists() {
        // mock 方法（会话不存在）
        when(conversationMapper.selectById(eq(CONVERSATION_ID))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> conversationService.deleteKefuConversation(CONVERSATION_ID),
                KEFU_CONVERSATION_NOT_EXISTS);
        // 断言：未更新会话
        verify(conversationMapper, never()).updateById(any(KeFuConversationDO.class));
    }

    private KeFuConversationDO buildConversation(boolean adminDeleted) {
        return new KeFuConversationDO().setId(CONVERSATION_ID).setUserId(USER_ID).setAdminDeleted(adminDeleted);
    }

    private KeFuMessageDO buildMessage(Integer senderType) {
        KeFuMessageDO message = new KeFuMessageDO().setId(100L).setConversationId(CONVERSATION_ID)
                .setSenderType(senderType).setContentType(KeFuMessageContentTypeEnum.TEXT.getType()).setContent("你好");
        message.setCreateTime(LocalDateTime.of(2026, 12, 21, 10, 0, 0));
        return message;
    }

}
