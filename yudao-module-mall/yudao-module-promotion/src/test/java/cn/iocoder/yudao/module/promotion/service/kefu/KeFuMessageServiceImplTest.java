package cn.iocoder.yudao.module.promotion.service.kefu;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.websocket.WebSocketSenderApi;
import cn.iocoder.yudao.module.member.api.user.MemberUserApi;
import cn.iocoder.yudao.module.member.api.user.dto.MemberUserRespDTO;
import cn.iocoder.yudao.module.promotion.controller.admin.kefu.vo.message.KeFuMessageListReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.kefu.vo.message.KeFuMessageRespVO;
import cn.iocoder.yudao.module.promotion.controller.admin.kefu.vo.message.KeFuMessageSendReqVO;
import cn.iocoder.yudao.module.promotion.controller.app.kefu.vo.message.AppKeFuMessageListReqVO;
import cn.iocoder.yudao.module.promotion.controller.app.kefu.vo.message.AppKeFuMessageSendReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.kefu.KeFuConversationDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.kefu.KeFuMessageDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.kefu.KeFuMessageMapper;
import cn.iocoder.yudao.module.promotion.enums.kefu.KeFuMessageContentTypeEnum;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.KEFU_CONVERSATION_NOT_EXISTS;
import static cn.iocoder.yudao.module.promotion.enums.WebSocketMessageTypeConstants.KEFU_MESSAGE_ADMIN_READ;
import static cn.iocoder.yudao.module.promotion.enums.WebSocketMessageTypeConstants.KEFU_MESSAGE_TYPE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link KeFuMessageServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class KeFuMessageServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 会话编号
     */
    private static final Long CONVERSATION_ID = 1L;
    /**
     * 会话所属的会员编号
     */
    private static final Long MEMBER_USER_ID = 10L;
    /**
     * 客服（管理员）编号
     */
    private static final Long ADMIN_USER_ID = 100L;
    /**
     * 新消息编号，由 Mapper 插入时回填
     */
    private static final Long MESSAGE_ID = 1000L;

    @InjectMocks
    private KeFuMessageServiceImpl keFuMessageService;

    @Mock
    private KeFuMessageMapper keFuMessageMapper;
    @Mock
    private KeFuConversationService conversationService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private MemberUserApi memberUserApi;
    @Mock
    private WebSocketSenderApi webSocketSenderApi;

    @Test
    public void testSendKefuMessage_adminSuccess() {
        // 准备参数
        KeFuMessageSendReqVO sendReqVO = new KeFuMessageSendReqVO();
        sendReqVO.setConversationId(CONVERSATION_ID).setContentType(KeFuMessageContentTypeEnum.TEXT.getType())
                .setContent("您好，请问有什么可以帮您").setSenderId(ADMIN_USER_ID).setSenderType(UserTypeEnum.ADMIN.getValue());
        // mock 方法（会话、插入回填编号、发送人头像）
        when(conversationService.validateKefuConversationExists(eq(CONVERSATION_ID))).thenReturn(buildConversation());
        mockInsertMessage();
        AdminUserRespDTO adminUser = new AdminUserRespDTO();
        adminUser.setAvatar("https://www.iocoder.cn/admin.jpg");
        when(adminUserApi.getUser(eq(ADMIN_USER_ID))).thenReturn(adminUser);

        try (MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class)) {
            // mock 方法（getSelf 返回被测对象，同步执行推送）
            springUtilMock.when(() -> SpringUtil.getBean(KeFuMessageServiceImpl.class)).thenReturn(keFuMessageService);

            // 调用
            Long messageId = keFuMessageService.sendKefuMessage(sendReqVO);
            // 断言：返回新消息编号
            assertEquals(MESSAGE_ID, messageId);
        }
        // 断言：校验的是会话所属会员，不校验管理员
        verify(memberUserApi).validateUser(eq(MEMBER_USER_ID));
        verify(adminUserApi, never()).validateUser(anyLong());
        // 断言：保存的消息接收人是会话所属会员
        ArgumentCaptor<KeFuMessageDO> messageCaptor = ArgumentCaptor.forClass(KeFuMessageDO.class);
        verify(conversationService).updateConversationLastMessage(messageCaptor.capture());
        KeFuMessageDO message = messageCaptor.getValue();
        assertEquals(MESSAGE_ID, message.getId());
        assertEquals(CONVERSATION_ID, message.getConversationId());
        assertEquals(ADMIN_USER_ID, message.getSenderId());
        assertEquals(UserTypeEnum.ADMIN.getValue(), message.getSenderType());
        assertEquals(MEMBER_USER_ID, message.getReceiverId());
        assertEquals(UserTypeEnum.MEMBER.getValue(), message.getReceiverType());
        assertEquals("您好，请问有什么可以帮您", message.getContent());
        // 断言：推送给会话所属会员
        ArgumentCaptor<Object> memberContentCaptor = ArgumentCaptor.forClass(Object.class);
        verify(webSocketSenderApi).sendObject(eq(UserTypeEnum.MEMBER.getValue()), eq(MEMBER_USER_ID),
                eq(KEFU_MESSAGE_TYPE), memberContentCaptor.capture());
        KeFuMessageRespVO memberContent = (KeFuMessageRespVO) memberContentCaptor.getValue();
        assertEquals(MESSAGE_ID, memberContent.getId());
        assertEquals(MEMBER_USER_ID, memberContent.getReceiverId());
        assertEquals("https://www.iocoder.cn/admin.jpg", memberContent.getSenderAvatar());
        // 断言：通知所有管理员，内容与推送会员的一致
        verify(webSocketSenderApi).sendObject(eq(UserTypeEnum.ADMIN.getValue()), eq(KEFU_MESSAGE_TYPE), same(memberContent));
    }

    @Test
    public void testSendKefuMessage_adminReceiverNotExists() {
        // 准备参数
        KeFuMessageSendReqVO sendReqVO = new KeFuMessageSendReqVO();
        sendReqVO.setConversationId(CONVERSATION_ID).setContentType(KeFuMessageContentTypeEnum.TEXT.getType())
                .setContent("您好").setSenderId(ADMIN_USER_ID).setSenderType(UserTypeEnum.ADMIN.getValue());
        // mock 方法（会话存在，但会员不存在）
        when(conversationService.validateKefuConversationExists(eq(CONVERSATION_ID))).thenReturn(buildConversation());
        doThrow(exception(USER_NOT_EXISTS)).when(memberUserApi).validateUser(eq(MEMBER_USER_ID));

        // 调用，并断言异常
        assertServiceException(() -> keFuMessageService.sendKefuMessage(sendReqVO), USER_NOT_EXISTS);
        // 断言：未保存消息、未更新会话、未推送
        verify(keFuMessageMapper, never()).insert(any(KeFuMessageDO.class));
        verify(conversationService, never()).updateConversationLastMessage(any());
        verifyNoInteractions(webSocketSenderApi);
    }

    @Test
    public void testSendKefuMessage_memberSuccess() {
        // 准备参数
        AppKeFuMessageSendReqVO sendReqVO = new AppKeFuMessageSendReqVO();
        sendReqVO.setContentType(KeFuMessageContentTypeEnum.TEXT.getType()).setContent("我的订单还没发货")
                .setSenderId(MEMBER_USER_ID).setSenderType(UserTypeEnum.MEMBER.getValue());
        // mock 方法（会话、插入回填编号、发送人头像）
        when(conversationService.getOrCreateConversation(eq(MEMBER_USER_ID))).thenReturn(buildConversation());
        mockInsertMessage();
        MemberUserRespDTO memberUser = new MemberUserRespDTO();
        memberUser.setAvatar("https://www.iocoder.cn/member.jpg");
        when(memberUserApi.getUser(eq(MEMBER_USER_ID))).thenReturn(memberUser);

        try (MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class)) {
            // mock 方法（getSelf 返回被测对象，同步执行推送）
            springUtilMock.when(() -> SpringUtil.getBean(KeFuMessageServiceImpl.class)).thenReturn(keFuMessageService);

            // 调用
            Long messageId = keFuMessageService.sendKefuMessage(sendReqVO);
            // 断言：返回新消息编号
            assertEquals(MESSAGE_ID, messageId);
        }
        // 断言：消息挂到会员的会话上，并更新会话冗余
        ArgumentCaptor<KeFuMessageDO> messageCaptor = ArgumentCaptor.forClass(KeFuMessageDO.class);
        verify(conversationService).updateConversationLastMessage(messageCaptor.capture());
        KeFuMessageDO message = messageCaptor.getValue();
        assertEquals(MESSAGE_ID, message.getId());
        assertEquals(CONVERSATION_ID, message.getConversationId());
        assertEquals(MEMBER_USER_ID, message.getSenderId());
        assertEquals(UserTypeEnum.MEMBER.getValue(), message.getSenderType());
        assertEquals("我的订单还没发货", message.getContent());
        // 断言：通知所有管理员
        ArgumentCaptor<Object> adminContentCaptor = ArgumentCaptor.forClass(Object.class);
        verify(webSocketSenderApi).sendObject(eq(UserTypeEnum.ADMIN.getValue()), eq(KEFU_MESSAGE_TYPE),
                adminContentCaptor.capture());
        KeFuMessageRespVO adminContent = (KeFuMessageRespVO) adminContentCaptor.getValue();
        assertEquals(MESSAGE_ID, adminContent.getId());
        assertEquals(CONVERSATION_ID, adminContent.getConversationId());
        assertEquals("https://www.iocoder.cn/member.jpg", adminContent.getSenderAvatar());
        // 断言：同步推送给会员本人（多端同步），内容一致
        verify(webSocketSenderApi).sendObject(eq(UserTypeEnum.MEMBER.getValue()), eq(MEMBER_USER_ID),
                eq(KEFU_MESSAGE_TYPE), same(adminContent));
        // 断言：会员发送不走管理员接口
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testUpdateKeFuMessageReadStatus_memberNotOwner() {
        // 准备参数（其它会员模拟会话编号）
        Long otherUserId = 20L;
        // mock 方法（会话属于 MEMBER_USER_ID）
        when(conversationService.validateKefuConversationExists(eq(CONVERSATION_ID))).thenReturn(buildConversation());

        // 调用，并断言异常
        assertServiceException(() -> keFuMessageService.updateKeFuMessageReadStatus(CONVERSATION_ID, otherUserId,
                UserTypeEnum.MEMBER.getValue()), KEFU_CONVERSATION_NOT_EXISTS);
        // 断言：未查询、未更新已读状态
        verify(keFuMessageMapper, never()).selectListByConversationIdAndUserTypeAndReadStatus(anyLong(), anyInt(), anyBoolean());
        verify(keFuMessageMapper, never()).updateReadStatusByIds(any(), any());
        verify(conversationService, never()).updateAdminUnreadMessageCountToZero(anyLong());
        verifyNoInteractions(webSocketSenderApi);
    }

    @Test
    public void testUpdateKeFuMessageReadStatus_noUnread() {
        // mock 方法（会员本人的会话，没有未读消息）
        when(conversationService.validateKefuConversationExists(eq(CONVERSATION_ID))).thenReturn(buildConversation());
        when(keFuMessageMapper.selectListByConversationIdAndUserTypeAndReadStatus(eq(CONVERSATION_ID),
                eq(UserTypeEnum.MEMBER.getValue()), eq(Boolean.FALSE))).thenReturn(Collections.emptyList());

        // 调用
        keFuMessageService.updateKeFuMessageReadStatus(CONVERSATION_ID, MEMBER_USER_ID, UserTypeEnum.MEMBER.getValue());
        // 断言：提前返回，不更新、不推送
        verify(keFuMessageMapper, never()).updateReadStatusByIds(any(), any());
        verify(conversationService, never()).updateAdminUnreadMessageCountToZero(anyLong());
        verifyNoInteractions(webSocketSenderApi);
    }

    @Test
    public void testUpdateKeFuMessageReadStatus_memberSuccess() {
        // mock 方法（会员本人的会话，两条客服发送的未读消息）
        when(conversationService.validateKefuConversationExists(eq(CONVERSATION_ID))).thenReturn(buildConversation());
        List<KeFuMessageDO> unreadList = Arrays.asList(buildAdminMessage(1001L), buildAdminMessage(1002L));
        when(keFuMessageMapper.selectListByConversationIdAndUserTypeAndReadStatus(eq(CONVERSATION_ID),
                eq(UserTypeEnum.MEMBER.getValue()), eq(Boolean.FALSE))).thenReturn(unreadList);

        // 调用
        keFuMessageService.updateKeFuMessageReadStatus(CONVERSATION_ID, MEMBER_USER_ID, UserTypeEnum.MEMBER.getValue());
        // 断言：收到的客服消息批量标记已读
        verify(keFuMessageMapper).updateReadStatusByIds(eq(CollUtil.newHashSet(1001L, 1002L)),
                argThat(updateObj -> Boolean.TRUE.equals(updateObj.getReadStatus())));
        // 断言：不清零管理员未读数，不推送管理员已读通知
        verify(conversationService, never()).updateAdminUnreadMessageCountToZero(anyLong());
        verifyNoInteractions(webSocketSenderApi);
    }

    @Test
    public void testUpdateKeFuMessageReadStatus_adminSuccess() {
        // mock 方法（会话属于会员，管理员不校验归属；两条会员发送的未读消息）
        when(conversationService.validateKefuConversationExists(eq(CONVERSATION_ID))).thenReturn(buildConversation());
        List<KeFuMessageDO> unreadList = Arrays.asList(buildMemberMessage(1001L), buildMemberMessage(1002L));
        when(keFuMessageMapper.selectListByConversationIdAndUserTypeAndReadStatus(eq(CONVERSATION_ID),
                eq(UserTypeEnum.ADMIN.getValue()), eq(Boolean.FALSE))).thenReturn(unreadList);

        try (MockedStatic<SpringUtil> springUtilMock = mockStatic(SpringUtil.class)) {
            // mock 方法（getSelf 返回被测对象，同步执行推送）
            springUtilMock.when(() -> SpringUtil.getBean(KeFuMessageServiceImpl.class)).thenReturn(keFuMessageService);

            // 调用
            keFuMessageService.updateKeFuMessageReadStatus(CONVERSATION_ID, ADMIN_USER_ID, UserTypeEnum.ADMIN.getValue());
        }
        // 断言：未读消息批量标记已读
        verify(keFuMessageMapper).updateReadStatusByIds(eq(CollUtil.newHashSet(1001L, 1002L)),
                argThat(updateObj -> Boolean.TRUE.equals(updateObj.getReadStatus())));
        // 断言：管理员未读数归零
        verify(conversationService).updateAdminUnreadMessageCountToZero(eq(CONVERSATION_ID));
        // 断言：通知发送消息的会员，管理员已读
        ArgumentCaptor<Object> memberContentCaptor = ArgumentCaptor.forClass(Object.class);
        verify(webSocketSenderApi).sendObject(eq(UserTypeEnum.MEMBER.getValue()), eq(MEMBER_USER_ID),
                eq(KEFU_MESSAGE_ADMIN_READ), memberContentCaptor.capture());
        assertEquals(CONVERSATION_ID, ((KeFuMessageRespVO) memberContentCaptor.getValue()).getConversationId());
        // 断言：通知所有管理员已读
        ArgumentCaptor<Object> adminContentCaptor = ArgumentCaptor.forClass(Object.class);
        verify(webSocketSenderApi).sendObject(eq(UserTypeEnum.ADMIN.getValue()), eq(KEFU_MESSAGE_ADMIN_READ),
                adminContentCaptor.capture());
        assertEquals(CONVERSATION_ID, ((KeFuMessageRespVO) adminContentCaptor.getValue()).getConversationId());
    }

    @Test
    public void testValidateReceiverExist_admin() {
        // 调用
        keFuMessageService.validateReceiverExist(ADMIN_USER_ID, UserTypeEnum.ADMIN.getValue());
        // 断言
        verify(adminUserApi).validateUser(eq(ADMIN_USER_ID));
        verifyNoInteractions(memberUserApi);
    }

    @Test
    public void testValidateReceiverExist_member() {
        // 调用
        keFuMessageService.validateReceiverExist(MEMBER_USER_ID, UserTypeEnum.MEMBER.getValue());
        // 断言
        verify(memberUserApi).validateUser(eq(MEMBER_USER_ID));
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testGetKeFuMessageList_appSuccess() {
        // 准备参数
        AppKeFuMessageListReqVO listReqVO = new AppKeFuMessageListReqVO();
        listReqVO.setCreateTime(LocalDateTime.of(2026, 12, 21, 10, 0, 0)).setLimit(20);
        // mock 方法（会员本人的会话、消息列表）
        when(conversationService.getConversationByUserId(eq(MEMBER_USER_ID))).thenReturn(buildConversation());
        List<KeFuMessageDO> messageList = Collections.singletonList(buildMemberMessage(1001L));
        when(keFuMessageMapper.selectList(any(KeFuMessageListReqVO.class))).thenReturn(messageList);

        // 调用
        List<KeFuMessageDO> result = keFuMessageService.getKeFuMessageList(listReqVO, MEMBER_USER_ID);
        // 断言：返回查询结果
        assertSame(messageList, result);
        // 断言：只查会员本人的会话，并带上分页条件
        ArgumentCaptor<KeFuMessageListReqVO> reqCaptor = ArgumentCaptor.forClass(KeFuMessageListReqVO.class);
        verify(keFuMessageMapper).selectList(reqCaptor.capture());
        KeFuMessageListReqVO mapperReqVO = reqCaptor.getValue();
        assertEquals(CONVERSATION_ID, mapperReqVO.getConversationId());
        assertEquals(LocalDateTime.of(2026, 12, 21, 10, 0, 0), mapperReqVO.getCreateTime());
        assertEquals(20, mapperReqVO.getLimit());
    }

    @Test
    public void testGetKeFuMessageList_appNoConversation() {
        // 准备参数
        AppKeFuMessageListReqVO listReqVO = new AppKeFuMessageListReqVO();
        // mock 方法（会员没有会话）
        when(conversationService.getConversationByUserId(eq(MEMBER_USER_ID))).thenReturn(null);

        // 调用
        List<KeFuMessageDO> result = keFuMessageService.getKeFuMessageList(listReqVO, MEMBER_USER_ID);
        // 断言：返回空列表，不查消息
        assertTrue(result.isEmpty());
        verifyNoInteractions(keFuMessageMapper);
    }

    /**
     * mock 消息插入，回填消息编号
     */
    private void mockInsertMessage() {
        when(keFuMessageMapper.insert(any(KeFuMessageDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, KeFuMessageDO.class).setId(MESSAGE_ID);
            return 1;
        });
    }

    private KeFuConversationDO buildConversation() {
        return new KeFuConversationDO().setId(CONVERSATION_ID).setUserId(MEMBER_USER_ID);
    }

    private KeFuMessageDO buildMemberMessage(Long id) {
        return new KeFuMessageDO().setId(id).setConversationId(CONVERSATION_ID)
                .setSenderId(MEMBER_USER_ID).setSenderType(UserTypeEnum.MEMBER.getValue())
                .setReceiverType(UserTypeEnum.ADMIN.getValue()).setReadStatus(Boolean.FALSE);
    }

    private KeFuMessageDO buildAdminMessage(Long id) {
        return new KeFuMessageDO().setId(id).setConversationId(CONVERSATION_ID)
                .setSenderId(ADMIN_USER_ID).setSenderType(UserTypeEnum.ADMIN.getValue())
                .setReceiverId(MEMBER_USER_ID).setReceiverType(UserTypeEnum.MEMBER.getValue()).setReadStatus(Boolean.FALSE);
    }

}
