package cn.iocoder.yudao.module.iot.service.rule.data.action;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.topic.forward.IotDeviceMessageForwardReqDTO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkDeviceConfig;
import cn.iocoder.yudao.module.iot.enums.rule.IotDataSinkTypeEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.device.message.IotDeviceMessageService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.QueryTimeoutException;

import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DEVICE_DOWNSTREAM_FAILED_SERVER_ID_NULL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link IotDeviceDataRuleAction} 的单元测试
 *
 * @author 芋道源码
 */
public class IotDeviceDataRuleActionTest extends BaseMockitoUnitTest {

    /**
     * 来源设备编号
     */
    private static final Long SOURCE_DEVICE_ID = 1L;
    /**
     * 目标设备编号
     */
    private static final Long TARGET_DEVICE_ID = 2L;

    @InjectMocks
    private IotDeviceDataRuleAction deviceDataRuleAction;

    @Mock
    private IotDeviceService deviceService;
    @Mock
    private IotDeviceMessageService deviceMessageService;

    @Test
    public void testGetType() {
        // 调用，并断言
        assertEquals(IotDataSinkTypeEnum.DEVICE.getType(), deviceDataRuleAction.getType());
    }

    @Test
    public void testExecute_success() {
        // 准备参数
        IotDeviceMessage message = buildMessage();
        // mock 方法
        mockDevice(SOURCE_DEVICE_ID, 10L, "source");
        IotDeviceDO targetDevice = mockDevice(TARGET_DEVICE_ID, 10L, "target");

        // 调用
        deviceDataRuleAction.execute(message, buildDataSink());
        // 断言：以新的消息下发给目标设备，来源信息放到 params 中
        ArgumentCaptor<IotDeviceMessage> captor = ArgumentCaptor.forClass(IotDeviceMessage.class);
        verify(deviceMessageService).sendDeviceMessage(captor.capture(), same(targetDevice));
        IotDeviceMessage forwardMessage = captor.getValue();
        assertEquals(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod(), forwardMessage.getMethod());
        assertNotEquals(message.getId(), forwardMessage.getId());
        assertNull(forwardMessage.getDeviceId());
        assertNull(forwardMessage.getServerId());
        assertNull(forwardMessage.getRaw());
        IotDeviceMessageForwardReqDTO params = (IotDeviceMessageForwardReqDTO) forwardMessage.getParams();
        assertEquals(message.getId(), params.getId());
        assertEquals(message.getMethod(), params.getMethod());
        assertEquals("pk", params.getProductKey());
        assertEquals("source", params.getDeviceName());
        assertEquals(message.getParams(), params.getParams());
        assertEquals(message.getReportTime(), params.getReportTime());
    }

    @Test
    public void testExecute_sourceDeviceNotExists() {
        // 调用
        deviceDataRuleAction.execute(buildMessage(), buildDataSink());
        // 断言：不下发
        verifyNoInteractions(deviceMessageService);
    }

    @Test
    public void testExecute_targetDeviceNotExists() {
        // mock 方法
        mockDevice(SOURCE_DEVICE_ID, 10L, "source");

        // 调用
        deviceDataRuleAction.execute(buildMessage(), buildDataSink());
        // 断言：不下发
        verifyNoInteractions(deviceMessageService);
    }

    @Test
    public void testExecute_otherTenant() {
        // mock 方法：目标设备属于其它租户
        mockDevice(SOURCE_DEVICE_ID, 10L, "source");
        mockDevice(TARGET_DEVICE_ID, 20L, "target");

        // 调用
        deviceDataRuleAction.execute(buildMessage(), buildDataSink());
        // 断言：不下发
        verifyNoInteractions(deviceMessageService);
    }

    @Test
    public void testExecute_targetDeviceOffline() {
        // mock 方法：目标设备没有所在的网关
        mockDevice(SOURCE_DEVICE_ID, 10L, "source");
        IotDeviceDO targetDevice = mockDevice(TARGET_DEVICE_ID, 10L, "target");
        when(deviceMessageService.sendDeviceMessage(any(IotDeviceMessage.class), same(targetDevice)))
                .thenThrow(exception(DEVICE_DOWNSTREAM_FAILED_SERVER_ID_NULL));

        // 调用，并断言：不抛出异常
        assertDoesNotThrow(() -> deviceDataRuleAction.execute(buildMessage(), buildDataSink()));
    }

    @Test
    public void testExecute_dataAccessException() {
        // mock 方法：数据访问异常
        mockDevice(SOURCE_DEVICE_ID, 10L, "source");
        IotDeviceDO targetDevice = mockDevice(TARGET_DEVICE_ID, 10L, "target");
        when(deviceMessageService.sendDeviceMessage(any(IotDeviceMessage.class), same(targetDevice)))
                .thenThrow(new QueryTimeoutException("timeout"));

        // 调用，并断言异常：不吞掉，交给调用方处理
        assertThrows(QueryTimeoutException.class,
                () -> deviceDataRuleAction.execute(buildMessage(), buildDataSink()));
    }

    private IotDeviceDO mockDevice(Long id, Long tenantId, String deviceName) {
        IotDeviceDO device = IotDeviceDO.builder().id(id).productKey("pk").deviceName(deviceName).build();
        device.setTenantId(tenantId);
        when(deviceService.getDeviceFromCache(id)).thenReturn(device);
        return device;
    }

    private static IotDeviceMessage buildMessage() {
        return IotDeviceMessage.requestOf(SOURCE_DEVICE_ID, 10L, "127_0_0_1_1883",
                IotDeviceMessageMethodEnum.PROPERTY_POST.getMethod(), Collections.singletonMap("temperature", 25))
                .setRaw("AQ==");
    }

    private static IotDataSinkDO buildDataSink() {
        IotDataSinkDeviceConfig config = new IotDataSinkDeviceConfig();
        config.setProductId(100L);
        config.setDeviceId(TARGET_DEVICE_ID);
        return IotDataSinkDO.builder().id(1000L).type(IotDataSinkTypeEnum.DEVICE.getType()).config(config).build();
    }

}
