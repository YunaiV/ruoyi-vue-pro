package cn.iocoder.yudao.module.mp.service.handler.user;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mp.framework.mp.core.context.MpContextHolder;
import cn.iocoder.yudao.module.mp.service.message.MpAutoReplyService;
import me.chanjar.weixin.common.api.WxConsts;
import me.chanjar.weixin.mp.bean.message.WxMpXmlMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LocationHandler} 的单元测试类
 *
 * @author 芋道源码
 */
public class LocationHandlerTest extends BaseMockitoUnitTest {

    private static final String APP_ID = "wx_app";

    @InjectMocks
    private LocationHandler locationHandler;

    @Mock
    private MpAutoReplyService mpAutoReplyService;

    @AfterEach
    public void tearDown() {
        MpContextHolder.clear();
    }

    @Test
    public void testHandle_locationMessage() {
        // 准备参数
        MpContextHolder.setAppId(APP_ID);
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setMsgType(WxConsts.XmlMsgType.LOCATION);
        // mock 方法（自动回复）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("位置回复").build();
        when(mpAutoReplyService.replyForMessage(eq(APP_ID), same(wxMessage))).thenReturn(outMessage);

        // 调用
        WxMpXmlOutMessage result = locationHandler.handle(wxMessage, null, null, null);
        // 断言：地理位置消息按当前公众号的自动回复处理
        assertSame(outMessage, result);
    }

    @Test
    public void testHandle_locationEvent() {
        // 准备参数：进入会话时自动上报位置的事件，消息类型是 event
        MpContextHolder.setAppId(APP_ID);
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setMsgType(WxConsts.XmlMsgType.EVENT);
        wxMessage.setEvent(WxConsts.EventType.LOCATION);

        // 调用
        WxMpXmlOutMessage result = locationHandler.handle(wxMessage, null, null, null);
        // 断言：不是地理位置消息时不回复
        assertNull(result);
        verify(mpAutoReplyService, never()).replyForMessage(any(), any());
    }

}
