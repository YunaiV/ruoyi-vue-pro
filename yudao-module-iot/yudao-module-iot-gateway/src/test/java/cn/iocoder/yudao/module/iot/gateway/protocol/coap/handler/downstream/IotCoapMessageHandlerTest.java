package cn.iocoder.yudao.module.iot.gateway.protocol.coap.handler.downstream;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.enums.IotSerializeTypeEnum;
import cn.iocoder.yudao.module.iot.core.enums.device.IotDeviceStateEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.topic.IotDeviceIdentity;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import cn.iocoder.yudao.module.iot.gateway.protocol.coap.handler.upstream.IotCoapAbstractHandler;
import cn.iocoder.yudao.module.iot.gateway.service.auth.IotDeviceTokenService;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.gateway.service.device.message.IotDeviceMessageService;
import org.eclipse.californium.core.CoapClient;
import org.eclipse.californium.core.CoapHandler;
import org.eclipse.californium.core.CoapResponse;
import org.eclipse.californium.core.CoapServer;
import org.eclipse.californium.core.coap.CoAP;
import org.eclipse.californium.core.coap.Option;
import org.eclipse.californium.core.coap.Request;
import org.eclipse.californium.core.config.CoapConfig;
import org.eclipse.californium.core.network.CoapEndpoint;
import org.eclipse.californium.elements.config.Configuration;
import org.eclipse.californium.elements.config.UdpConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.iot.gateway.enums.ErrorCodeConstants.DEVICE_TOKEN_EXPIRED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link IotCoapMessageHandler} 的单元测试：在本机回环地址启动 CoAP 服务器，使用真实的 CoAP 客户端观察
 *
 * @author 芋道源码
 */
public class IotCoapMessageHandlerTest extends BaseMockitoUnitTest {

    private static final String PRODUCT_KEY = "pk";
    private static final String DEVICE_NAME = "dn";
    private static final Long DEVICE_ID = 1024L;
    private static final String TOKEN = "token";
    private static final String SERVER_ID = "coap-server";

    @Mock
    private IotDeviceTokenService deviceTokenService;
    @Mock
    private IotDeviceService deviceService;
    @Mock
    private IotDeviceMessageService deviceMessageService;

    private MockedStatic<SpringUtil> springUtilMockedStatic;
    private IotCoapMessageHandler messageHandler;

    private Configuration configuration;
    private CoapServer server;
    private String uri;
    private final List<CoapEndpoint> clientEndpoints = new ArrayList<>();

    @BeforeEach
    public void setUp() {
        // 1. 创建处理器
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceTokenService.class)).thenReturn(deviceTokenService);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceService.class)).thenReturn(deviceService);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceMessageService.class)).thenReturn(deviceMessageService);
        messageHandler = new IotCoapMessageHandler(SERVER_ID);

        // 2. 启动 CoAP 服务器：使用随机端口
        CoapConfig.register();
        UdpConfig.register();
        configuration = Configuration.createStandardWithoutFile();
        server = new CoapServer(configuration);
        server.addEndpoint(buildEndpoint());
        server.add(new IotCoapMessageResource(messageHandler));
        server.start();
        uri = String.format("coap://127.0.0.1:%d/message/%s/%s",
                server.getEndpoints().get(0).getAddress().getPort(), PRODUCT_KEY, DEVICE_NAME);
    }

    @AfterEach
    public void tearDown() {
        clientEndpoints.forEach(CoapEndpoint::destroy);
        server.destroy();
        springUtilMockedStatic.close();
    }

    @Test
    public void testHandle_observe() throws Exception {
        // mock 方法
        mockToken();
        mockDevice();
        IotDeviceMessage message = mockMessage("M1");

        // 调用：开始观察
        BlockingQueue<CoapResponse> responses = observe(TOKEN);
        // 断言：没有消息时返回空内容；发送一次上线消息
        CoapResponse response = poll(responses);
        assertEquals(CoAP.ResponseCode.CONTENT, response.getCode());
        assertEquals("", response.getResponseText());
        verifyOnlineMessage(1);

        // 调用：推送消息
        messageHandler.pushMessage(message);
        // 断言：设备收到消息；不再发送上线消息
        response = poll(responses);
        assertEquals(CoAP.ResponseCode.CONTENT, response.getCode());
        assertEquals("M1", response.getResponseText());
        verifyOnlineMessage(1);
    }

    @Test
    public void testHandle_observeReplaced() throws Exception {
        // mock 方法
        mockToken();
        mockDevice();
        IotDeviceMessage message1 = mockMessage("M1");
        IotDeviceMessage message2 = mockMessage("M2");
        // 准备参数：第一个连接观察，并收到一条消息
        BlockingQueue<CoapResponse> oldResponses = observe(TOKEN);
        poll(oldResponses);
        messageHandler.pushMessage(message1);
        assertEquals("M1", poll(oldResponses).getResponseText());

        // 调用：同一设备使用新的连接观察
        BlockingQueue<CoapResponse> newResponses = observe(TOKEN);
        // 断言：返回最近一条消息
        assertEquals("M1", poll(newResponses).getResponseText());

        // 调用：再推送一条消息
        messageHandler.pushMessage(message2);
        // 断言：只有新的连接收到
        assertEquals("M2", poll(newResponses).getResponseText());
        assertNull(oldResponses.poll(300, TimeUnit.MILLISECONDS));
    }

    @Test
    public void testHandle_tokenMissing() throws Exception {
        // 调用
        BlockingQueue<CoapResponse> responses = observe(null);
        // 断言：返回 4.01，不发送上线消息
        assertEquals(CoAP.ResponseCode.UNAUTHORIZED, poll(responses).getCode());
        verifyOnlineMessage(0);
    }

    @Test
    public void testHandle_deviceMismatch() throws Exception {
        // mock 方法：token 属于其它设备
        when(deviceTokenService.verifyToken(TOKEN)).thenReturn(new IotDeviceIdentity(PRODUCT_KEY, "other"));
        mockDevice();

        // 调用
        BlockingQueue<CoapResponse> responses = observe(TOKEN);
        // 断言：返回 4.03，不发送上线消息
        assertEquals(CoAP.ResponseCode.FORBIDDEN, poll(responses).getCode());
        verifyOnlineMessage(0);

        // 调用：推送消息
        messageHandler.pushMessage(buildMessage("M1"));
        // 断言：没有建立观察，设备收不到
        assertNull(responses.poll(300, TimeUnit.MILLISECONDS));
    }

    @Test
    public void testPushMessage_tokenExpired() throws Exception {
        // mock 方法：观察时 token 有效，推送时已经过期
        when(deviceTokenService.verifyToken(TOKEN)).thenReturn(new IotDeviceIdentity(PRODUCT_KEY, DEVICE_NAME))
                .thenThrow(exception(DEVICE_TOKEN_EXPIRED));
        mockDevice();
        BlockingQueue<CoapResponse> responses = observe(TOKEN);
        assertEquals(CoAP.ResponseCode.CONTENT, poll(responses).getCode());

        // 调用
        messageHandler.pushMessage(buildMessage("M1"));
        // 断言：返回 4.01，消息内容不会推送
        assertEquals(CoAP.ResponseCode.UNAUTHORIZED, poll(responses).getCode());
        verify(deviceMessageService, never()).serializeDeviceMessage(any(), any(IotSerializeTypeEnum.class));

        // 调用：再推送一条消息
        messageHandler.pushMessage(buildMessage("M2"));
        // 断言：观察已结束，不再推送
        assertNull(responses.poll(300, TimeUnit.MILLISECONDS));
        verify(deviceTokenService, times(2)).verifyToken(TOKEN);
    }

    @Test
    public void testPushMessage_notObserved() {
        // mock 方法
        mockDevice();

        // 调用：设备没有观察
        messageHandler.pushMessage(buildMessage("M1"));
        // 断言：直接丢弃
        verifyNoInteractions(deviceMessageService);
    }

    /**
     * 使用新的连接发起观察，返回收到的响应队列
     */
    private BlockingQueue<CoapResponse> observe(String token) throws Exception {
        CoapEndpoint endpoint = buildEndpoint();
        endpoint.start();
        clientEndpoints.add(endpoint);
        CoapClient client = new CoapClient(uri);
        client.setEndpoint(endpoint);

        Request request = Request.newGet();
        request.setURI(uri);
        request.setObserve();
        if (token != null) {
            request.getOptions().addOption(new Option(IotCoapAbstractHandler.OPTION_TOKEN,
                    token.getBytes(StandardCharsets.UTF_8)));
        }
        BlockingQueue<CoapResponse> responses = new LinkedBlockingQueue<>();
        client.observe(request, new CoapHandler() {

            @Override
            public void onLoad(CoapResponse response) {
                responses.add(response);
            }

            @Override
            public void onError() {
            }

        });
        return responses;
    }

    private CoapEndpoint buildEndpoint() {
        return CoapEndpoint.builder().setConfiguration(configuration)
                .setInetSocketAddress(new InetSocketAddress("127.0.0.1", 0)).build();
    }

    private static CoapResponse poll(BlockingQueue<CoapResponse> responses) throws InterruptedException {
        CoapResponse response = responses.poll(5, TimeUnit.SECONDS);
        assertNotNull(response);
        return response;
    }

    private void mockToken() {
        when(deviceTokenService.verifyToken(TOKEN)).thenReturn(new IotDeviceIdentity(PRODUCT_KEY, DEVICE_NAME));
    }

    private void mockDevice() {
        when(deviceService.getDeviceFromCache(DEVICE_ID)).thenReturn(new IotDeviceRespDTO().setId(DEVICE_ID)
                .setProductKey(PRODUCT_KEY).setDeviceName(DEVICE_NAME));
    }

    /**
     * 构建转发消息，并 mock 序列化结果为消息编号
     */
    private IotDeviceMessage mockMessage(String id) {
        IotDeviceMessage message = buildMessage(id);
        when(deviceMessageService.serializeDeviceMessage(message, IotSerializeTypeEnum.JSON))
                .thenReturn(id.getBytes(StandardCharsets.UTF_8));
        return message;
    }

    private static IotDeviceMessage buildMessage(String id) {
        return new IotDeviceMessage().setId(id).setDeviceId(DEVICE_ID)
                .setMethod(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod());
    }

    private void verifyOnlineMessage(int times) {
        verify(deviceMessageService, times(times)).sendDeviceStateMessage(argThat((IotDeviceMessage message) ->
                        IotDeviceMessageMethodEnum.STATE_UPDATE.getMethod().equals(message.getMethod())
                                && String.valueOf(IotDeviceStateEnum.ONLINE.getState())
                                .equals(IotDeviceMessageUtils.getIdentifier(message))),
                eq(PRODUCT_KEY), eq(DEVICE_NAME), eq(SERVER_ID));
    }

}
