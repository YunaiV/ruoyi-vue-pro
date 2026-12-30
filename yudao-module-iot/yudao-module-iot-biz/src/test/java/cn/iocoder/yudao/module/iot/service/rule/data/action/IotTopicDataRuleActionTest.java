package cn.iocoder.yudao.module.iot.service.rule.data.action;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.mq.producer.IotDeviceMessageProducer;
import cn.iocoder.yudao.module.iot.core.topic.forward.IotDeviceMessageForwardReqDTO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.product.IotProductDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkTopicConfig;
import cn.iocoder.yudao.module.iot.enums.rule.IotDataSinkTypeEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.product.IotProductService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link IotTopicDataRuleAction} 的单元测试
 *
 * @author 芋道源码
 */
public class IotTopicDataRuleActionTest extends BaseMockitoUnitTest {

    /**
     * 来源设备编号
     */
    private static final Long SOURCE_DEVICE_ID = 1L;
    /**
     * 产品编号
     */
    private static final Long PRODUCT_ID = 100L;
    /**
     * 其它产品编号
     */
    private static final Long OTHER_PRODUCT_ID = 200L;

    @InjectMocks
    private IotTopicDataRuleAction topicDataRuleAction;

    @Mock
    private IotDeviceService deviceService;
    @Mock
    private IotProductService productService;
    @Mock
    private IotDeviceMessageProducer deviceMessageProducer;

    @Test
    public void testGetType() {
        // 调用，并断言
        assertEquals(IotDataSinkTypeEnum.TOPIC.getType(), topicDataRuleAction.getType());
    }

    @Test
    public void testExecute_success() {
        // 准备参数
        IotDeviceMessage message = buildMessage();
        // mock 方法
        mockSourceDevice(10L);
        mockProduct(PRODUCT_ID, 10L);

        // 调用
        topicDataRuleAction.execute(message, buildDataSink(PRODUCT_ID));
        // 断言：带上 Topic 和所属租户；消息不属于某一台设备，所以不带设备编号
        ArgumentCaptor<IotDeviceMessage> captor = ArgumentCaptor.forClass(IotDeviceMessage.class);
        verify(deviceMessageProducer).sendTopicForwardMessage(captor.capture());
        IotDeviceMessage forwardMessage = captor.getValue();
        assertEquals(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod(), forwardMessage.getMethod());
        assertEquals(10L, forwardMessage.getTenantId());
        assertEquals("/broadcast/100/alarm/high", forwardMessage.getTopic());
        assertNull(forwardMessage.getDeviceId());
        // 断言：不修改来源消息
        assertNull(message.getTopic());
        IotDeviceMessageForwardReqDTO params = (IotDeviceMessageForwardReqDTO) forwardMessage.getParams();
        assertEquals(message.getId(), params.getId());
        assertEquals("sourcePk", params.getProductKey());
        assertEquals("source", params.getDeviceName());
        assertEquals(message.getParams(), params.getParams());
    }

    @Test
    public void testExecute_sameProductKeyInDifferentTenants() {
        // mock 方法：两个租户的产品使用同一个产品标识
        mockProduct(PRODUCT_ID, 10L);
        mockProduct(OTHER_PRODUCT_ID, 20L);

        // 调用：两个租户分别转发，后缀相同
        mockSourceDevice(10L);
        topicDataRuleAction.execute(buildMessage(), buildDataSink(PRODUCT_ID));
        mockSourceDevice(20L);
        topicDataRuleAction.execute(buildMessage(), buildDataSink(OTHER_PRODUCT_ID));
        // 断言：Topic 不同
        ArgumentCaptor<IotDeviceMessage> captor = ArgumentCaptor.forClass(IotDeviceMessage.class);
        verify(deviceMessageProducer, times(2)).sendTopicForwardMessage(captor.capture());
        assertEquals(10L, captor.getAllValues().get(0).getTenantId());
        assertEquals("/broadcast/100/alarm/high", captor.getAllValues().get(0).getTopic());
        assertEquals(20L, captor.getAllValues().get(1).getTenantId());
        assertEquals("/broadcast/200/alarm/high", captor.getAllValues().get(1).getTopic());
    }

    @Test
    public void testExecute_sourceDeviceNotExists() {
        // 调用
        topicDataRuleAction.execute(buildMessage(), buildDataSink(PRODUCT_ID));
        // 断言：不发送
        verifyNoInteractions(deviceMessageProducer);
    }

    @Test
    public void testExecute_productNotExists() {
        // mock 方法
        mockSourceDevice(10L);

        // 调用
        topicDataRuleAction.execute(buildMessage(), buildDataSink(PRODUCT_ID));
        // 断言：不发送
        verifyNoInteractions(deviceMessageProducer);
    }

    @Test
    public void testExecute_otherTenant() {
        // mock 方法：Topic 所属产品属于其它租户
        mockSourceDevice(10L);
        mockProduct(PRODUCT_ID, 20L);

        // 调用
        topicDataRuleAction.execute(buildMessage(), buildDataSink(PRODUCT_ID));
        // 断言：不发送
        verifyNoInteractions(deviceMessageProducer);
    }

    private void mockSourceDevice(Long tenantId) {
        IotDeviceDO device = IotDeviceDO.builder().id(SOURCE_DEVICE_ID).productKey("sourcePk").deviceName("source").build();
        device.setTenantId(tenantId);
        when(deviceService.getDeviceFromCache(SOURCE_DEVICE_ID)).thenReturn(device);
    }

    private void mockProduct(Long id, Long tenantId) {
        IotProductDO product = IotProductDO.builder().id(id).productKey("targetPk").build();
        product.setTenantId(tenantId);
        when(productService.getProductFromCache(id)).thenReturn(product);
    }

    private static IotDeviceMessage buildMessage() {
        return IotDeviceMessage.requestOf(SOURCE_DEVICE_ID, 10L, "127_0_0_1_1883",
                IotDeviceMessageMethodEnum.PROPERTY_POST.getMethod(), Collections.singletonMap("temperature", 25));
    }

    private static IotDataSinkDO buildDataSink(Long productId) {
        IotDataSinkTopicConfig config = new IotDataSinkTopicConfig();
        config.setProductId(productId);
        config.setTopicSuffix("alarm/high");
        return IotDataSinkDO.builder().id(1000L).type(IotDataSinkTypeEnum.TOPIC.getType()).config(config).build();
    }

}
