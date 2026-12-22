package cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.handler.upstream;

import cn.hutool.core.util.ReflectUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.biz.IotDeviceCommonApi;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceAuthReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceGetReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager;
import cn.iocoder.yudao.module.iot.gateway.protocol.mqtt.manager.IotMqttConnectionManager.ConnectionInfo;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceServiceImpl;
import cn.iocoder.yudao.module.iot.gateway.service.device.message.IotDeviceMessageService;
import io.vertx.mqtt.MqttAuth;
import io.vertx.mqtt.MqttEndpoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link IotMqttAuthHandler} 的单元测试
 *
 * @author 芋道源码
 */
public class IotMqttAuthHandlerTest extends BaseMockitoUnitTest {

    @Mock
    private IotDeviceMessageService deviceMessageService;
    @Mock
    private IotDeviceCommonApi deviceApi;

    private final IotMqttConnectionManager connectionManager = new IotMqttConnectionManager();
    /**
     * 使用真实的设备服务，覆盖它的缓存
     */
    private final IotDeviceServiceImpl deviceService = new IotDeviceServiceImpl();

    private MockedStatic<SpringUtil> springUtilMockedStatic;
    private IotMqttAuthHandler authHandler;

    @BeforeEach
    public void setUp() {
        ReflectUtil.setFieldValue(deviceService, "deviceApi", deviceApi);
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceService.class)).thenReturn(deviceService);
        authHandler = new IotMqttAuthHandler(connectionManager, deviceMessageService, deviceApi, "mqtt-server");
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
    }

    @Test
    public void testHandleAuthenticationRequest_recreatedByOtherTenant() {
        // 准备参数
        MqttEndpoint oldEndpoint = mockEndpoint();
        MqttEndpoint newEndpoint = mockEndpoint();
        // mock 方法：租户 1 的设备已连接
        when(deviceApi.authDevice(any(IotDeviceAuthReqDTO.class))).thenReturn(CommonResult.success(true));
        mockDevice(1L, 1L);
        assertTrue(authHandler.handleAuthenticationRequest(oldEndpoint));
        // mock 方法：租户 1 删除设备，租户 2 创建了同名的设备
        mockDevice(2L, 2L);

        // 调用：租户 2 的设备连接
        boolean result = authHandler.handleAuthenticationRequest(newEndpoint);
        // 断言：新连接绑定租户 2 的设备
        assertTrue(result);
        assertConnection(newEndpoint, 2L, 2L);
        // 断言：原来的连接仍然属于租户 1
        assertConnection(oldEndpoint, 1L, 1L);
    }

    @Test
    public void testHandleAuthenticationRequest_fail() {
        // 准备参数
        MqttEndpoint endpoint = mockEndpoint();
        // mock 方法
        when(deviceApi.authDevice(any(IotDeviceAuthReqDTO.class))).thenReturn(CommonResult.success(false));

        // 调用，并断言
        assertFalse(authHandler.handleAuthenticationRequest(endpoint));
        assertNull(connectionManager.getConnectionInfo(endpoint));
        verify(deviceApi, never()).getDevice(any());
    }

    private void assertConnection(MqttEndpoint endpoint, Long deviceId, Long tenantId) {
        ConnectionInfo connectionInfo = connectionManager.getConnectionInfo(endpoint);
        assertEquals(deviceId, connectionInfo.getDeviceId());
        assertEquals(tenantId, connectionInfo.getTenantId());
    }

    private void mockDevice(Long id, Long tenantId) {
        when(deviceApi.getDevice(new IotDeviceGetReqDTO().setProductKey("pk").setDeviceName("dn")))
                .thenReturn(CommonResult.success(new IotDeviceRespDTO().setId(id)
                        .setProductKey("pk").setDeviceName("dn").setTenantId(tenantId)));
    }

    private static MqttEndpoint mockEndpoint() {
        MqttAuth auth = mock(MqttAuth.class);
        when(auth.getUsername()).thenReturn("dn&pk");
        when(auth.getPassword()).thenReturn("password");
        MqttEndpoint endpoint = mock(MqttEndpoint.class);
        when(endpoint.clientIdentifier()).thenReturn("pk.dn");
        when(endpoint.auth()).thenReturn(auth);
        return endpoint;
    }

}
