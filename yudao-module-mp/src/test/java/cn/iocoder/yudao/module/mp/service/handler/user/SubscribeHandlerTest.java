package cn.iocoder.yudao.module.mp.service.handler.user;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mp.framework.mp.core.context.MpContextHolder;
import cn.iocoder.yudao.module.mp.service.message.MpAutoReplyService;
import cn.iocoder.yudao.module.mp.service.user.MpUserService;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.api.WxMpUserService;
import me.chanjar.weixin.mp.bean.message.WxMpXmlMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import me.chanjar.weixin.mp.bean.result.WxMpUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SubscribeHandler} 的单元测试类
 *
 * @author 芋道源码
 */
public class SubscribeHandlerTest extends BaseMockitoUnitTest {

    private static final String APP_ID = "wx_app";

    @InjectMocks
    private SubscribeHandler subscribeHandler;

    @Mock
    private MpUserService mpUserService;
    @Mock
    private MpAutoReplyService mpAutoReplyService;

    @Mock
    private WxMpService weixinService;
    @Mock
    private WxMpUserService wxUserService;

    @BeforeEach
    public void setUp() {
        MpContextHolder.setAppId(APP_ID);
        when(weixinService.getUserService()).thenReturn(wxUserService);
    }

    @AfterEach
    public void tearDown() {
        MpContextHolder.clear();
    }

    @Test
    public void testHandle_success() throws WxErrorException {
        // 准备参数
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser("openid_01");
        // mock 方法（公众号平台返回粉丝信息）
        WxMpUser wxMpUser = new WxMpUser();
        wxMpUser.setOpenId("openid_01");
        when(wxUserService.userInfo(eq("openid_01"))).thenReturn(wxMpUser);
        // mock 方法（关注回复）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("感谢关注").build();
        when(mpAutoReplyService.replyForSubscribe(eq(APP_ID), same(wxMessage))).thenReturn(outMessage);

        // 调用
        WxMpXmlOutMessage result = subscribeHandler.handle(wxMessage, null, weixinService, null);
        // 断言：按当前公众号保存粉丝，并返回关注回复
        assertSame(outMessage, result);
        verify(mpUserService).saveUser(eq(APP_ID), same(wxMpUser));
    }

    @Test
    public void testHandle_userInfoUnauthorized() throws WxErrorException {
        // 准备参数
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser("openid_01");
        // mock 方法（个人公众号没有获取粉丝信息的接口权限）
        when(wxUserService.userInfo(eq("openid_01")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(48001).errorMsg("api unauthorized").build()));
        // mock 方法（关注回复）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("感谢关注").build();
        when(mpAutoReplyService.replyForSubscribe(eq(APP_ID), same(wxMessage))).thenReturn(outMessage);

        // 调用
        WxMpXmlOutMessage result = subscribeHandler.handle(wxMessage, null, weixinService, null);
        // 断言：只用 openid 保存一个已关注的粉丝，仍然返回关注回复
        assertSame(outMessage, result);
        ArgumentCaptor<WxMpUser> captor = ArgumentCaptor.forClass(WxMpUser.class);
        verify(mpUserService).saveUser(eq(APP_ID), captor.capture());
        assertEquals("openid_01", captor.getValue().getOpenId());
        assertTrue(captor.getValue().getSubscribe());
        assertNotNull(captor.getValue().getSubscribeTime());
    }

}
