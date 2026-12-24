package cn.iocoder.yudao.module.im.service.message;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.im.controller.admin.manager.message.vo.channel.ImChannelMessageSendReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.channel.ImChannelMaterialDO;
import cn.iocoder.yudao.module.im.dal.dataobject.message.ImChannelMessageDO;
import cn.iocoder.yudao.module.im.dal.mysql.message.ImChannelMessageMapper;
import cn.iocoder.yudao.module.im.enums.ImConversationTypeEnum;
import cn.iocoder.yudao.module.im.service.channel.ImChannelMaterialService;
import cn.iocoder.yudao.module.im.service.channel.ImChannelService;
import cn.iocoder.yudao.module.im.service.conversation.ImConversationReadService;
import cn.iocoder.yudao.module.im.service.websocket.ImWebSocketService;
import cn.iocoder.yudao.module.im.service.websocket.notification.message.ImChannelMessageNotification;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_IS_DISABLE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_IS_DISABLE;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link ImChannelMessageServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ImChannelMessageServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ImChannelMessageServiceImpl channelMessageService;

    @Mock
    private ImChannelMessageMapper channelMessageMapper;
    @Mock
    private ImChannelMaterialService channelMaterialService;
    @Mock
    private ImChannelService channelService;
    @Mock
    private ImWebSocketService webSocketService;
    @Mock
    private ImConversationReadService conversationReadService;
    @Mock
    private AdminUserApi adminUserApi;

    @Test
    public void testReadChannelMessages_messageNotExists() {
        // 准备：messageId 不存在（伪造 / 未来 id）
        when(channelMessageMapper.selectById(999L)).thenReturn(null);

        // 调用
        channelMessageService.readChannelMessages(1L, 10L, 999L);
        // 断言：不推进读位置
        verify(conversationReadService, never()).updateConversationReadPosition(anyLong(), anyInt(), anyLong(), anyLong());
    }

    @Test
    public void testReadChannelMessages_wrongChannel() {
        // 准备：消息属于别的频道
        ImChannelMessageDO message = ImChannelMessageDO.builder()
                .id(100L).channelId(20L).sendTime(LocalDateTime.now()).build();
        when(channelMessageMapper.selectById(100L)).thenReturn(message);

        // 调用：声称读的是频道 10
        channelMessageService.readChannelMessages(1L, 10L, 100L);
        // 断言：不推进读位置
        verify(conversationReadService, never()).updateConversationReadPosition(anyLong(), anyInt(), anyLong(), anyLong());
    }

    @Test
    public void testReadChannelMessages_notVisible() {
        // mock 方法（定向消息，接收人不含当前用户）
        ImChannelMessageDO message = ImChannelMessageDO.builder()
                .id(100L).channelId(10L).receiverUserIds(Arrays.asList(2L, 3L)).sendTime(LocalDateTime.now()).build();
        when(channelMessageMapper.selectById(100L)).thenReturn(message);

        // 调用
        channelMessageService.readChannelMessages(1L, 10L, 100L);
        // 断言：不推进读位置
        verify(conversationReadService, never()).updateConversationReadPosition(anyLong(), anyInt(), anyLong(), anyLong());
    }

    @Test
    public void testReadChannelMessages_notAdvanced() {
        // 准备：消息真实可见，但读位置未前进（updateConversationReadPosition 返回 false）
        ImChannelMessageDO message = ImChannelMessageDO.builder()
                .id(100L).channelId(10L).sendTime(LocalDateTime.now()).build();
        when(channelMessageMapper.selectById(100L)).thenReturn(message);
        when(conversationReadService.updateConversationReadPosition(anyLong(), anyInt(), anyLong(), anyLong()))
                .thenReturn(false);

        // 调用
        channelMessageService.readChannelMessages(1L, 10L, 100L);
        // 断言：读位置未前进 → 不推 READ 事件
        verify(webSocketService, never()).sendNotificationAsync(anyLong(), anyInt(), anyInt(), any());
    }

    @Test
    public void testSendMessage_channelDisabled() {
        // 准备参数
        ImChannelMessageSendReqVO reqVO = new ImChannelMessageSendReqVO();
        reqVO.setMaterialId(100L);
        // mock 方法
        when(channelMaterialService.validateMaterialExists(100L))
                .thenReturn(new ImChannelMaterialDO().setChannelId(10L));
        doThrow(exception(IM_CHANNEL_IS_DISABLE)).when(channelService).validateChannelExistsAndEnable(10L);

        // 调用，并断言异常
        assertServiceException(() -> channelMessageService.sendMessage(reqVO), IM_CHANNEL_IS_DISABLE);
        // 断言：不落库，不推送
        verify(channelMessageMapper, never()).insert(any(ImChannelMessageDO.class));
        verifyNoInteractions(webSocketService);
    }

    @Test
    public void testSendMessage_receiverUserDisabled() {
        // 准备参数
        List<Long> receiverUserIds = Arrays.asList(1L, 2L);
        ImChannelMessageSendReqVO reqVO = new ImChannelMessageSendReqVO();
        reqVO.setMaterialId(100L);
        reqVO.setReceiverUserIds(receiverUserIds);
        // mock 方法
        when(channelMaterialService.validateMaterialExists(100L))
                .thenReturn(new ImChannelMaterialDO().setId(100L).setChannelId(10L));
        doThrow(exception(USER_IS_DISABLE, "芋道")).when(adminUserApi).validateUserList(receiverUserIds);

        // 调用，并断言异常
        assertServiceException(() -> channelMessageService.sendMessage(reqVO), USER_IS_DISABLE, "芋道");
        // 断言：不落库，不推送
        verify(channelMessageMapper, never()).insert(any(ImChannelMessageDO.class));
        verifyNoInteractions(webSocketService);
    }

    @Test
    public void testSendMessage_receiverUsers() {
        // 准备参数
        List<Long> receiverUserIds = Arrays.asList(1L, 2L);
        ImChannelMessageSendReqVO reqVO = new ImChannelMessageSendReqVO();
        reqVO.setMaterialId(100L);
        reqVO.setReceiverUserIds(receiverUserIds);
        // mock 方法
        when(channelMaterialService.validateMaterialExists(100L))
                .thenReturn(new ImChannelMaterialDO().setId(100L).setChannelId(10L));

        // 调用
        channelMessageService.sendMessage(reqVO);
        // 断言：校验接收人，落库后只推送给指定用户
        verify(adminUserApi).validateUserList(receiverUserIds);
        verify(channelMessageMapper).insert(any(ImChannelMessageDO.class));
        verify(webSocketService).sendNotificationAsync(eq(receiverUserIds),
                eq(ImConversationTypeEnum.CHANNEL.getType()), anyInt(), any(ImChannelMessageNotification.class));
        verifyNoMoreInteractions(webSocketService);
    }

    @Test
    public void testSendMessage_receiverUserIdsNull() {
        // 准备参数
        ImChannelMessageSendReqVO reqVO = new ImChannelMessageSendReqVO();
        reqVO.setMaterialId(100L);
        // mock 方法
        when(channelMaterialService.validateMaterialExists(100L))
                .thenReturn(new ImChannelMaterialDO().setId(100L).setChannelId(10L));

        // 调用
        channelMessageService.sendMessage(reqVO);
        // 断言：不校验接收人，落库后全员广播
        verifyNoInteractions(adminUserApi);
        verify(channelMessageMapper).insert(any(ImChannelMessageDO.class));
        verify(webSocketService).broadcastNotificationAsync(eq(ImConversationTypeEnum.CHANNEL.getType()),
                anyInt(), any(ImChannelMessageNotification.class));
        verifyNoMoreInteractions(webSocketService);
    }

    @Test
    public void testSendMessage_receiverUserIdsEmpty() {
        // 准备参数
        ImChannelMessageSendReqVO reqVO = new ImChannelMessageSendReqVO();
        reqVO.setMaterialId(100L);
        reqVO.setReceiverUserIds(Collections.emptyList());
        // mock 方法
        when(channelMaterialService.validateMaterialExists(100L))
                .thenReturn(new ImChannelMaterialDO().setId(100L).setChannelId(10L));

        // 调用
        channelMessageService.sendMessage(reqVO);
        // 断言：不校验接收人，落库后全员广播
        verifyNoInteractions(adminUserApi);
        verify(channelMessageMapper).insert(any(ImChannelMessageDO.class));
        verify(webSocketService).broadcastNotificationAsync(eq(ImConversationTypeEnum.CHANNEL.getType()),
                anyInt(), any(ImChannelMessageNotification.class));
        verifyNoMoreInteractions(webSocketService);
    }

}
