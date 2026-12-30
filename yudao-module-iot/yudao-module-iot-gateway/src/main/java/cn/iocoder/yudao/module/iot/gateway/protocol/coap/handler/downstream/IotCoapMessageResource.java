package cn.iocoder.yudao.module.iot.gateway.protocol.coap.handler.downstream;

import cn.iocoder.yudao.module.iot.core.topic.IotDeviceIdentity;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.californium.core.CoapResource;
import org.eclipse.californium.core.server.resources.Resource;

/**
 * IoT 网关 CoAP 协议的【转发消息】根资源：/message
 *
 * 按路径 /message/{productKey}/{deviceName} 动态创建 {@link IotCoapDeviceMessageResource}
 *
 * @author 芋道源码
 */
@Slf4j
public class IotCoapMessageResource extends CoapResource {

    /**
     * 资源路径：转发消息的根资源
     */
    public static final String PATH = "message";

    private final IotCoapMessageHandler messageHandler;

    public IotCoapMessageResource(IotCoapMessageHandler messageHandler) {
        super(PATH);
        this.messageHandler = messageHandler;
        log.info("[IotCoapMessageResource][创建 CoAP 转发消息资源: /{}]", PATH);
    }

    @Override
    public Resource getChild(String productKey) {
        return new CoapResource(productKey) {

            @Override
            public Resource getChild(String deviceName) {
                return new IotCoapDeviceMessageResource(new IotDeviceIdentity(productKey, deviceName), messageHandler);
            }

        };
    }

}
