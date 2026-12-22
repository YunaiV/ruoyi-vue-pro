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
    public void testIsBroadcastTopicSubscribeAllowed_sameTenant() {
        // mock 方法：Topic 属于同一个租户的其它产品
        mockDevice(1L, "dn", 1L);
        mockProduct(new IotProductRespDTO().setId(TOPIC_PRODUCT_ID).setTenantId(1L));

        // 调用，并断言
        assertTrue(deviceService.isBroadcastTopicSubscribeAllowed(TOPIC, "pk", "dn"));
        // 断言：再次校验时，使用缓存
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

    private void mockDevice(Long id, String deviceName, Long tenantId) {
        when(deviceApi.getDevice(new IotDeviceGetReqDTO().setProductKey("pk").setDeviceName(deviceName)))
                .thenReturn(CommonResult.success(new IotDeviceRespDTO().setId(id)
                        .setProductKey("pk").setDeviceName(deviceName).setTenantId(tenantId)));
    }

    private void mockProduct(IotProductRespDTO product) {
        when(deviceApi.getProduct(new IotProductGetReqDTO().setId(TOPIC_PRODUCT_ID)))
                .thenReturn(CommonResult.success(product));
    }

}
