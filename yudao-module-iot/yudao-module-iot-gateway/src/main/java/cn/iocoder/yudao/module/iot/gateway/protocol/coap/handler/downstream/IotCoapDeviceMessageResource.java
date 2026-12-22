package cn.iocoder.yudao.module.iot.gateway.protocol.coap.handler.downstream;

import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.topic.IotDeviceIdentity;
import lombok.Getter;
import lombok.Setter;
import org.eclipse.californium.core.CoapResource;
import org.eclipse.californium.core.coap.CoAP;
import org.eclipse.californium.core.observe.ObserveRelation;
import org.eclipse.californium.core.server.resources.CoapExchange;

/**
 * IoT 网关 CoAP 协议的【转发消息】设备资源：/message/{productKey}/{deviceName}，支持观察（Observe）
 *
 * 每次请求都会新建；只有观察成功后，才登记到 {@link IotCoapMessageHandler}
 *
 * @author 芋道源码
 */
@Getter
public class IotCoapDeviceMessageResource extends CoapResource {

    /**
     * 所属设备
     */
    private final IotDeviceIdentity device;
    /**
     * 最近一条消息
     */
    @Setter
    private volatile IotDeviceMessage message;

    private final IotCoapMessageHandler messageHandler;

    public IotCoapDeviceMessageResource(IotDeviceIdentity device, IotCoapMessageHandler messageHandler) {
        super(device.getDeviceName());
        this.device = device;
        this.messageHandler = messageHandler;
        setObservable(true);
        setObserveType(CoAP.Type.CON); // 使用 CON 推送：设备没有确认时会重发，多次失败后自动取消观察
    }

    @Override
    public void handleGET(CoapExchange exchange) {
        messageHandler.handle(exchange);
    }

    @Override
    public int getNotificationSequenceNumber() {
        return messageHandler.getNotificationSequenceNumber();
    }

    @Override
    public void addObserveRelation(ObserveRelation relation) {
        super.addObserveRelation(relation);
        messageHandler.registerResource(this);
    }

    @Override
    public void removeObserveRelation(ObserveRelation relation) {
        super.removeObserveRelation(relation);
        if (getObserverCount() == 0) {
            messageHandler.unregisterResource(this);
        }
    }

}
