package cn.iocoder.yudao.module.iot.gateway.protocol.emqx.handler.downstream;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.gateway.protocol.emqx.IotEmqxProtocol;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.gateway.service.device.message.IotDeviceMessageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import static org.mockito.Mockito.*;

/**
 * {@link IotEmqxDownstreamHandler} 的单元测试
 *
 * @author 芋道源码
 */
public class IotEmqxDownstreamHandlerTest extends BaseMockitoUnitTest {

    private static final Long DEVICE_ID = 1024L;

    @Mock
    private IotEmqxProtocol protocol;
    @Mock
    private IotDeviceService deviceService;
    @Mock
    private IotDeviceMessageService deviceMessageService;

    private MockedStatic<SpringUtil> springUtilMockedStatic;
    private IotEmqxDownstreamHandler downstreamHandler;

    @BeforeEach
    public void setUp() {
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceService.class)).thenReturn(deviceService);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(IotDeviceMessageService.class)).thenReturn(deviceMessageService);
        downstreamHandler = new IotEmqxDownstreamHandler(protocol);
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
    }

    @Test
    public void testHandle_messageForward() {
        // 准备参数
        IotDeviceMessage message = new IotDeviceMessage().setId("m1").setDeviceId(DEVICE_ID)
                .setMethod(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod());
        byte[] payload = "{\"id\":\"m1\"}".getBytes();
        // mock 方法
        when(deviceService.getDeviceFromCache(DEVICE_ID)).thenReturn(new IotDeviceRespDTO().setId(DEVICE_ID)
                .setProductKey("pk").setDeviceName("dn"));
        when(deviceMessageService.serializeDeviceMessage(message, "pk", "dn")).thenReturn(payload);

        // 调用
        downstreamHandler.handle(message);
        // 断言：发布到目标设备自己的 message/forward 主题
        verify(protocol).publishMessage("/sys/pk/dn/thing/message/forward", payload);
    }

}
