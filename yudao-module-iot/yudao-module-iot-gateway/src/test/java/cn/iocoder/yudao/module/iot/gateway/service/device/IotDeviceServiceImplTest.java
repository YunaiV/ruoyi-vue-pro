package cn.iocoder.yudao.module.iot.gateway.service.device;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.biz.IotDeviceCommonApi;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceGetReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotProductGetReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotProductRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.INTERNAL_SERVER_ERROR;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link IotDeviceServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class IotDeviceServiceImplTest extends BaseMockitoUnitTest {

    private static final Long TOPIC_PRODUCT_ID = 100L;
    private static final String TOPIC = "/broadcast/100/alarm";

    @InjectMocks
    private IotDeviceServiceImpl deviceService;

    @Mock
    private IotDeviceCommonApi deviceApi;

    @Test
    public void testRefreshDevice_recreatedByOtherTenant() {
        // mock 方法：租户 1 的设备已缓存，之后被删除，租户 2 创建了同名的设备
        IotDeviceRespDTO oldDevice = mockDevice(1L, "dn", 1L);
        assertSame(oldDevice, deviceService.getDeviceFromCache("pk", "dn"));
        IotDeviceRespDTO newDevice = mockDevice(2L, "dn", 2L);
        assertSame(oldDevice, deviceService.getDeviceFromCache("pk", "dn"));

        // 调用
        IotDeviceRespDTO result = deviceService.refreshDevice("pk", "dn");
        // 断言：返回最新的设备，并更新缓存
        assertSame(newDevice, result);
        assertSame(newDevice, deviceService.getDeviceFromCache("pk", "dn"));
        assertSame(newDevice, deviceService.getDeviceFromCache(2L));
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_sameTenant() {
        // mock 方法：Topic 属于同一个租户的其它产品
        mockDevice(1L, "dn", 1L);
        mockProduct(new IotProductRespDTO().setId(TOPIC_PRODUCT_ID).setTenantId(1L));

        // 调用，并断言
        assertTrue(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
        // 断言：再次校验时，产品使用缓存
        assertTrue(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
        verify(deviceApi, times(1)).getProduct(any());
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_otherTenant() {
        // mock 方法：两个租户的设备使用同一个产品标识，Topic 属于租户 1
        mockDevice(1L, "dn1", 1L);
        mockDevice(2L, "dn2", 2L);
        mockProduct(new IotProductRespDTO().setId(TOPIC_PRODUCT_ID).setTenantId(1L));

        // 调用，并断言：租户 1 查询后产品已缓存，租户 2 仍然不允许
        assertTrue(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn1"));
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn2"));
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_recreatedByOtherTenant() {
        // mock 方法：Topic 属于租户 1，租户 1 的设备已缓存
        mockDevice(1L, "dn", 1L);
        mockProduct(new IotProductRespDTO().setId(TOPIC_PRODUCT_ID).setTenantId(1L));
        assertTrue(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
        // mock 方法：设备被删除，租户 2 创建了同名的设备
        mockDevice(2L, "dn", 2L);

        // 调用，并断言：使用当前设备的租户，不使用缓存
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_deviceQueryFailed() {
        // 准备参数
        IotDeviceGetReqDTO reqDTO = new IotDeviceGetReqDTO().setProductKey("pk").setDeviceName("dn");
        // mock 方法：设备已缓存，之后先是不存在，再是查询失败
        mockDevice(1L, "dn", 1L);
        deviceService.getDeviceFromCache("pk", "dn");
        when(deviceApi.getDevice(reqDTO)).thenReturn(CommonResult.success(null))
                .thenReturn(CommonResult.error(INTERNAL_SERVER_ERROR));

        // 调用，并断言：都不使用缓存
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
        // 断言：不查询产品
        verify(deviceApi, never()).getProduct(any());
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_tenantMissing() {
        // mock 方法：设备、产品都没有租户
        mockDevice(1L, "dn", null);
        mockProduct(new IotProductRespDTO().setId(TOPIC_PRODUCT_ID));

        // 调用，并断言
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_productNotExists() {
        // mock 方法
        mockDevice(1L, "dn", 1L);
        mockProduct(null);

        // 调用，并断言
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_queryFailed() {
        // mock 方法：查询产品失败
        mockDevice(1L, "dn", 1L);
        when(deviceApi.getProduct(any(IotProductGetReqDTO.class))).thenReturn(CommonResult.error(INTERNAL_SERVER_ERROR));

        // 调用，并断言
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
    }

    @Test
    public void testIsBroadcastTopicSubscribeAllowed_topicInvalid() {
        // 调用，并断言：包含通配符、缺少后缀、使用产品标识
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed("/broadcast/#", "pk", "dn"));
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed("/broadcast/+/alarm", "pk", "dn"));
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed("/broadcast/100/#", "pk", "dn"));
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed("/broadcast/100/", "pk", "dn"));
        assertFalse(deviceService.isBroadcastTopicSubscribeAllowed("/broadcast/pk/alarm", "pk", "dn"));
        // 断言：不查询设备、产品
        verifyNoInteractions(deviceApi);
    }

    private IotDeviceRespDTO mockDevice(Long id, String deviceName, Long tenantId) {
        IotDeviceRespDTO device = new IotDeviceRespDTO().setId(id)
                .setProductKey("pk").setDeviceName(deviceName).setTenantId(tenantId);
        when(deviceApi.getDevice(new IotDeviceGetReqDTO().setProductKey("pk").setDeviceName(deviceName)))
                .thenReturn(CommonResult.success(device));
        return device;
    }

    private void mockProduct(IotProductRespDTO product) {
        when(deviceApi.getProduct(new IotProductGetReqDTO().setId(TOPIC_PRODUCT_ID)))
                .thenReturn(CommonResult.success(product));
    }

}
