package cn.iocoder.yudao.module.iot.gateway.protocol.coap.handler.downstream;

import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.messagebus.core.IotMessageBus;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.gateway.protocol.AbstractIotProtocolDownstreamSubscriber;
import cn.iocoder.yudao.module.iot.gateway.protocol.coap.IotCoapProtocol;
import lombok.extern.slf4j.Slf4j;

/**
 * IoT 网关 CoAP 订阅者：接收下行给设备的消息
 *
 * @author 芋道源码
 */
@Slf4j
public class IotCoapDownstreamSubscriber extends AbstractIotProtocolDownstreamSubscriber {

    private final IotCoapMessageHandler messageHandler;

    public IotCoapDownstreamSubscriber(IotCoapProtocol protocol, IotCoapMessageHandler messageHandler,
                                       IotMessageBus messageBus) {
        super(protocol, messageBus);
        this.messageHandler = messageHandler;
    }

    @Override
    protected void handleMessage(IotDeviceMessage message) {
        // 情况一：转发消息，推送给正在观察的设备
        if (IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod().equals(message.getMethod())) {
            messageHandler.pushMessage(message);
            return;
        }
        // 情况二：其它下行消息，暂不支持
        log.warn("[handleMessage][IoT 网关 CoAP 协议只支持转发消息，忽略消息({})]", message);
    }

}
