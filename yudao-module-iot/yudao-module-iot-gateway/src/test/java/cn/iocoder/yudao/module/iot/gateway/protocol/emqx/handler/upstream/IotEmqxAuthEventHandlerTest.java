package cn.iocoder.yudao.module.iot.gateway.protocol.emqx.handler.upstream;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.biz.IotDeviceCommonApi;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.enums.device.IotDeviceStateEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.gateway.service.device.message.IotDeviceMessageService;
import io.vertx.core.http.HttpServerResponse;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link IotEmqxAuthEventHandler} 的单元测试
 *
 * @author 芋道源码
 */
public class IotEmqxAuthEventHandlerTest extends BaseMockitoUnitTest {

    private static final String SERVER_ID = "emqx-server";

    @Mock
    private IotDeviceMessageService deviceMessageService;
    @Mock
    private IotDeviceCommonApi deviceApi;
    @Mock
    private IotDeviceService deviceService;

    private MockedStatic<SpringUtil> springUtilMockedStatic;
    private IotEmqxAuthEventHandler handler;

    @BeforeEach
    public void setUp() {
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceMessageService.class)).thenReturn(deviceMessageService);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceCommonApi.class)).thenReturn(deviceApi);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceService.class)).thenReturn(deviceService);
        handler = new IotEmqxAuthEventHandler(SERVER_ID, null);
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
    }

    @Test
    public void testHandleEvent_disconnectedTakenover() {
        // 调用：同一 ClientID 的新连接接管、丢弃旧会话
        handler.handleEvent(mockDisconnectedEvent("takenover"));
        handler.handleEvent(mockDisconnectedEvent("discarded"));
        // 断言：旧会话的断开被忽略，不发离线
        verify(deviceMessageService, never()).sendDeviceMessage(any(), any(), any(), any());
    }

    @Test
    public void testHandleEvent_disconnectedNormal() {
        // 调用：正常断开、心跳超时
        handler.handleEvent(mockDisconnectedEvent("normal"));
        handler.handleEvent(mockDisconnectedEvent("keepalive_timeout"));
        // 断言：发送离线
        verify(deviceMessageService, times(2)).sendDeviceMessage(argThat((IotDeviceMessage m) ->
                        IotDeviceMessageMethodEnum.STATE_UPDATE.getMethod().equals(m.getMethod())
                                && String.valueOf(IotDeviceStateEnum.OFFLINE.getState()).equals(IotDeviceMessageUtils.getIdentifier(m))),
                eq("pk"), eq("dn"), eq(SERVER_ID));
    }

    @Test
    public void testHandleAcl_subscribeBroadcastTopic() {
        // mock 方法：第一个 Topic 允许订阅，第二个不允许
        when(deviceService.isBroadcastTopicSubscribeAllowed("/broadcast/1/alarm", "pk", "dn")).thenReturn(true);
        when(deviceService.isBroadcastTopicSubscribeAllowed("/broadcast/2/alarm", "pk", "dn")).thenReturn(false);

        // 调用，并断言
        assertEquals("allow", handleAcl("subscribe", "/broadcast/1/alarm"));
        assertEquals("deny", handleAcl("subscribe", "/broadcast/2/alarm"));
    }

    @Test
    public void testHandleAcl_publishBroadcastTopic() {
        // 调用，并断言：设备不能向公共 Topic 发布消息
        assertEquals("deny", handleAcl("publish", "/broadcast/1/alarm"));
        verifyNoInteractions(deviceService);
    }

    @Test
    public void testHandleAcl_sysTopic() {
        // 调用，并断言
        assertEquals("allow", handleAcl("subscribe", "/sys/pk/dn/thing/message/forward"));
        assertEquals("allow", handleAcl("publish", "/sys/pk/dn/thing/property/post"));
        assertEquals("deny", handleAcl("subscribe", "/sys/pk/other/thing/message/forward"));
        assertEquals("deny", handleAcl("subscribe", "#"));
        verifyNoInteractions(deviceService);
    }

    /**
     * 调用 ACL 接口，返回结果
     */
    private String handleAcl(String action, String topic) {
        RoutingContext context = mock(RoutingContext.class, RETURNS_DEEP_STUBS);
        HttpServerResponse response = mock(HttpServerResponse.class, RETURNS_SELF);
        when(context.body().asJsonObject()).thenReturn(new JsonObject().put("username", "dn&pk")
                .put("action", action).put("topic", topic));
        when(context.response()).thenReturn(response);
        handler.handleAcl(context);

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(response).end(bodyCaptor.capture());
        return new JsonObject(bodyCaptor.getValue()).getString("result");
    }

    private static RoutingContext mockDisconnectedEvent(String reason) {
        RoutingContext context = mock(RoutingContext.class, RETURNS_DEEP_STUBS);
        JsonObject body = new JsonObject().put("event", "client.disconnected")
                .put("username", "dn&pk").put("reason", reason);
        when(context.body().asJsonObject()).thenReturn(body);
        return context;
    }

}
