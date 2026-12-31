package cn.iocoder.yudao.module.mp.framework.mp.core;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.service.handler.menu.MenuHandler;
import cn.iocoder.yudao.module.mp.service.handler.message.MessageAutoReplyHandler;
import cn.iocoder.yudao.module.mp.service.handler.message.MessageReceiveHandler;
import cn.iocoder.yudao.module.mp.service.handler.other.KfSessionHandler;
import cn.iocoder.yudao.module.mp.service.handler.other.NullHandler;
import cn.iocoder.yudao.module.mp.service.handler.other.ScanHandler;
import cn.iocoder.yudao.module.mp.service.handler.other.StoreCheckNotifyHandler;
import cn.iocoder.yudao.module.mp.service.handler.user.LocationHandler;
import cn.iocoder.yudao.module.mp.service.handler.user.SubscribeHandler;
import cn.iocoder.yudao.module.mp.service.handler.user.UnsubscribeHandler;
import com.binarywang.spring.starter.wxjava.mp.properties.WxMpProperties;
import me.chanjar.weixin.common.api.WxConsts;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.common.redis.RedisTemplateWxRedisOps;
import me.chanjar.weixin.mp.api.WxMpMessageHandler;
import me.chanjar.weixin.mp.api.WxMpMessageRouter;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.message.WxMpXmlMessage;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import me.chanjar.weixin.mp.config.WxMpConfigStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link DefaultMpServiceFactory} 的单元测试类
 *
 * @author 芋道源码
 */
public class DefaultMpServiceFactoryTest extends BaseMockitoUnitTest {

    /**
     * 公众号 appId
     */
    private static final String APP_ID = "wx_app";

    private DefaultMpServiceFactory mpServiceFactory;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private MessageReceiveHandler messageReceiveHandler;
    @Mock
    private KfSessionHandler kfSessionHandler;
    @Mock
    private StoreCheckNotifyHandler storeCheckNotifyHandler;
    @Mock
    private MenuHandler menuHandler;
    @Mock
    private NullHandler nullHandler;
    @Mock
    private SubscribeHandler subscribeHandler;
    @Mock
    private UnsubscribeHandler unsubscribeHandler;
    @Mock
    private LocationHandler locationHandler;
    @Mock
    private ScanHandler scanHandler;
    @Mock
    private MessageAutoReplyHandler messageAutoReplyHandler;

    /**
     * 消息的编号和创建时间的序列，每条消息递增，避开路由的重复消息检查
     */
    private static final AtomicLong MESSAGE_SEQUENCE = new AtomicLong(System.currentTimeMillis());

    @BeforeEach
    public void setUp() {
        mpServiceFactory = new DefaultMpServiceFactory(new RedisTemplateWxRedisOps(stringRedisTemplate),
                new WxMpProperties(), messageReceiveHandler, kfSessionHandler, storeCheckNotifyHandler, menuHandler,
                nullHandler, subscribeHandler, unsubscribeHandler, locationHandler, scanHandler, messageAutoReplyHandler);
    }

    @AfterEach
    public void tearDown() {
        // 路由自带线程池，用例结束后关闭
        WxMpMessageRouter router = mpServiceFactory.getMpMessageRouter(APP_ID);
        if (router != null) {
            router.shutDownExecutorService();
        }
    }

    @Test
    public void testInit_success() {
        // 准备参数
        MpAccountDO account = new MpAccountDO().setId(1L).setAppId(APP_ID).setAppSecret("secret_01")
                .setToken("token_01").setAesKey("aes_01");
        MpAccountDO otherAccount = new MpAccountDO().setId(2L).setAppId("wx_other").setAppSecret("secret_02")
                .setToken("token_02");

        // 调用
        mpServiceFactory.init(Arrays.asList(account, otherAccount));
        // tearDown 只关闭 APP_ID 的路由，另一个公众号的路由在用例结束时关闭
        WxMpMessageRouter otherRouter = mpServiceFactory.getMpMessageRouter("wx_other");
        // 断言：按编号和 appId 取到的是同一个 WxMpService，凭证取自对应的账号
        try {
            WxMpService mpService = mpServiceFactory.getMpService(1L);
            assertSame(mpService, mpServiceFactory.getMpService(APP_ID));
            WxMpConfigStorage configStorage = mpService.getWxMpConfigStorage();
            assertEquals(APP_ID, configStorage.getAppId());
            assertEquals("secret_01", configStorage.getSecret());
            assertEquals("token_01", configStorage.getToken());
            assertEquals("aes_01", configStorage.getAesKey());
            // 断言：不同公众号各自一个 WxMpService 和消息路由
            WxMpService otherMpService = mpServiceFactory.getMpService("wx_other");
            assertNotSame(mpService, otherMpService);
            assertEquals("token_02", otherMpService.getWxMpConfigStorage().getToken());
            assertNotNull(otherRouter);
            assertNotSame(mpServiceFactory.getMpMessageRouter(APP_ID), otherRouter);
        } finally {
            if (otherRouter != null) {
                otherRouter.shutDownExecutorService();
            }
        }
    }

    @Test
    public void testInit_accountRemoved() {
        // mock 数据（先用一个账号初始化）
        initAccount();
        // 重新初始化后 tearDown 按 APP_ID 取不到这个路由，先留下引用，用例结束时关闭它的线程池
        WxMpMessageRouter removedRouter = mpServiceFactory.getMpMessageRouter(APP_ID);
        try {
            // 调用：重新初始化时账号已经不在
            mpServiceFactory.init(Collections.emptyList());
            // 断言：取不到已移除账号的实例
            assertNull(mpServiceFactory.getMpService(1L));
            assertNull(mpServiceFactory.getMpService(APP_ID));
            assertNull(mpServiceFactory.getMpMessageRouter(APP_ID));
            assertThrows(IllegalArgumentException.class, () -> mpServiceFactory.getRequiredMpService(APP_ID));
            assertThrows(IllegalArgumentException.class, () -> mpServiceFactory.getRequiredMpMessageRouter(APP_ID));
        } finally {
            removedRouter.shutDownExecutorService();
        }
    }

    @Test
    public void testRoute_text() throws WxErrorException {
        // mock 数据
        initAccount();
        // 准备参数
        WxMpXmlMessage wxMessage = buildMessage(WxConsts.XmlMsgType.TEXT, null);
        // mock 方法（自动回复）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("自动回复").build();
        mockHandle(messageAutoReplyHandler, wxMessage, outMessage);

        // 调用
        WxMpXmlOutMessage result = mpServiceFactory.getMpMessageRouter(APP_ID).route(wxMessage);
        // 断言：普通消息走自动回复，并异步记录消息
        assertSame(outMessage, result);
        verifyHandled(messageReceiveHandler, wxMessage);
        verifyNotHandled(subscribeHandler);
        verifyNotHandled(menuHandler);
    }

    @Test
    public void testRoute_subscribe() throws WxErrorException {
        // mock 数据
        initAccount();
        // 准备参数
        WxMpXmlMessage wxMessage = buildMessage(WxConsts.XmlMsgType.EVENT, WxConsts.EventType.SUBSCRIBE);
        // mock 方法（关注回复）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("感谢关注").build();
        mockHandle(subscribeHandler, wxMessage, outMessage);

        // 调用
        WxMpXmlOutMessage result = mpServiceFactory.getMpMessageRouter(APP_ID).route(wxMessage);
        // 断言：关注事件只走关注处理器，不再走自动回复
        assertSame(outMessage, result);
        verifyHandled(messageReceiveHandler, wxMessage);
        verifyNotHandled(messageAutoReplyHandler);
        verifyNotHandled(unsubscribeHandler);
    }

    @Test
    public void testRoute_unsubscribe() throws WxErrorException {
        // mock 数据
        initAccount();
        // 准备参数
        WxMpXmlMessage wxMessage = buildMessage(WxConsts.XmlMsgType.EVENT, WxConsts.EventType.UNSUBSCRIBE);

        // 调用
        WxMpXmlOutMessage result = mpServiceFactory.getMpMessageRouter(APP_ID).route(wxMessage);
        // 断言：取消关注事件走取消关注处理器
        assertNull(result);
        verify(unsubscribeHandler).handle(same(wxMessage), any(), any(), any());
        verifyNotHandled(subscribeHandler);
        verifyNotHandled(messageAutoReplyHandler);
    }

    @Test
    public void testRoute_menuClick() throws WxErrorException {
        // mock 数据
        initAccount();
        // 准备参数
        WxMpXmlMessage wxMessage = buildMessage(WxConsts.XmlMsgType.EVENT, WxConsts.EventType.CLICK);
        wxMessage.setEventKey("menu_key");
        // mock 方法（菜单回复）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("菜单回复").build();
        mockHandle(menuHandler, wxMessage, outMessage);

        // 调用
        WxMpXmlOutMessage result = mpServiceFactory.getMpMessageRouter(APP_ID).route(wxMessage);
        // 断言：点击菜单事件走菜单处理器
        assertSame(outMessage, result);
        verifyNotHandled(nullHandler);
        verifyNotHandled(messageAutoReplyHandler);
    }

    @Test
    public void testRoute_locationMessage() throws WxErrorException {
        // mock 数据
        initAccount();
        // 准备参数
        WxMpXmlMessage wxMessage = buildMessage(WxConsts.XmlMsgType.LOCATION, null);
        // mock 方法（位置回复）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("位置回复").build();
        mockHandle(locationHandler, wxMessage, outMessage);

        // 调用
        WxMpXmlOutMessage result = mpServiceFactory.getMpMessageRouter(APP_ID).route(wxMessage);
        // 断言：地理位置消息走位置处理器，不再走默认的自动回复
        assertSame(outMessage, result);
        verifyNotHandled(messageAutoReplyHandler);
    }

    private void initAccount() {
        mpServiceFactory.init(Collections.singletonList(new MpAccountDO().setId(1L).setAppId(APP_ID)
                .setAppSecret("secret_01").setToken("token_01")));
    }

    private WxMpXmlMessage buildMessage(String msgType, String event) {
        WxMpXmlMessage wxMessage = new WxMpXmlMessage();
        wxMessage.setFromUser("openid_01");
        wxMessage.setMsgType(msgType);
        wxMessage.setEvent(event);
        wxMessage.setCreateTime(MESSAGE_SEQUENCE.incrementAndGet());
        wxMessage.setMsgId(MESSAGE_SEQUENCE.incrementAndGet());
        return wxMessage;
    }

    private static void mockHandle(WxMpMessageHandler handler, WxMpXmlMessage wxMessage,
                                   WxMpXmlOutMessage outMessage) throws WxErrorException {
        when(handler.handle(same(wxMessage), any(), any(), any())).thenReturn(outMessage);
    }

    /**
     * 断言处理器被调用过；记录消息的规则是异步执行的，所以带超时等待
     */
    private static void verifyHandled(WxMpMessageHandler handler, WxMpXmlMessage wxMessage) throws WxErrorException {
        verify(handler, timeout(5000)).handle(same(wxMessage), any(), any(), any());
    }

    private static void verifyNotHandled(WxMpMessageHandler handler) throws WxErrorException {
        verify(handler, never()).handle(any(), any(), any(), any());
    }

}
