package cn.iocoder.yudao.module.iot.gateway.protocol.coap.handler.downstream;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.core.enums.IotSerializeTypeEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.topic.IotDeviceIdentity;
import cn.iocoder.yudao.module.iot.gateway.protocol.coap.handler.upstream.IotCoapAbstractHandler;
import cn.iocoder.yudao.module.iot.gateway.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.gateway.service.device.message.IotDeviceMessageService;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.californium.core.coap.CoAP;
import org.eclipse.californium.core.coap.MediaTypeRegistry;
import org.eclipse.californium.core.observe.ObserveNotificationOrderer;
import org.eclipse.californium.core.observe.ObserveRelation;
import org.eclipse.californium.core.server.resources.CoapExchange;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.*;
import static cn.iocoder.yudao.module.iot.gateway.enums.ErrorCodeConstants.DEVICE_TOKEN_EXPIRED;

/**
 * IoT 网关 CoAP 协议的【转发消息】处理器：设备观察（Observe）自己的消息地址，有新消息时推送给设备
 * <p>
 * 1. 设备发起观察后才能收到消息；没有观察时，消息直接丢弃，不补发
 * 2. 只保留最近一条消息：设备重新发起观察、或直接读取时返回它；连续推送过快时，设备可能只收到最新的一条
 * 3. 同一设备只保留最后一次发起的观察，例如说设备重启、网络切换后重新观察
 *
 * @author 芋道源码
 */
@Slf4j
public class IotCoapMessageHandler extends IotCoapAbstractHandler {

    private final String serverId;

    private final IotDeviceService deviceService;
    private final IotDeviceMessageService deviceMessageService;

    /**
     * 正在被观察的资源：设备 -> 资源
     */
    private final Map<IotDeviceIdentity, IotCoapDeviceMessageResource> resources = new ConcurrentHashMap<>();
    /**
     * 通知序号：所有设备共用，保证设备重新发起观察后，收到的序号仍然递增
     */
    private final ObserveNotificationOrderer notificationOrderer = new ObserveNotificationOrderer();

    public IotCoapMessageHandler(String serverId) {
        this.serverId = serverId;
        this.deviceService = SpringUtil.getBean(IotDeviceService.class);
        this.deviceMessageService = SpringUtil.getBean(IotDeviceMessageService.class);
    }

    // ========== 设备观察、读取 ==========

    /**
     * 处理设备的 GET 请求；推送消息时，Californium 也会用观察时的请求再次调用，所以每次推送都会重新校验 token
     */
    @Override
    protected CommonResult<Object> handle0(CoapExchange exchange) {
        List<String> uriPath = exchange.getRequestOptions().getUriPath();
        String productKey = getProductKey(uriPath);
        String deviceName = getDeviceName(uriPath);
        // 1. 首次观察：发送上线消息，平台据此把该设备的消息发到当前网关
        ObserveRelation relation = exchange.advanced().getRelation();
        if (relation != null && !relation.isEstablished()) {
            notificationOrderer.getNextObserveNumber();
            deviceMessageService.sendDeviceStateMessage(IotDeviceMessage.buildStateUpdateOnline(),
                    productKey, deviceName, serverId);
            log.info("[handle0][productKey({}) deviceName({}) 开始观察消息]", productKey, deviceName);
        }

        // 2. 返回最近一条消息；没有时，返回空内容
        IotCoapDeviceMessageResource resource = resources.get(new IotDeviceIdentity(productKey, deviceName));
        return CommonResult.success(resource != null ? resource.getMessage() : null);
    }

    @Override
    protected boolean requiresAuthentication() {
        return true;
    }

    @Override
    protected String getProductKey(List<String> uriPath) {
        return CollUtil.get(uriPath, 1); // /message/{productKey}/{deviceName}
    }

    @Override
    protected String getDeviceName(List<String> uriPath) {
        return CollUtil.get(uriPath, 2);
    }

    /**
     * 写出 CoAP 响应：成功时直接返回消息内容；失败时必须返回失败的响应码，否则 Californium 会建立观察关系
     */
    @Override
    protected void writeResponse(CoapExchange exchange, CommonResult<?> result) {
        // 1. 失败
        if (result.isError()) {
            exchange.respond(getResponseCode(result.getCode()), JsonUtils.toJsonString(result),
                    MediaTypeRegistry.APPLICATION_JSON);
            return;
        }
        // 2.1 成功，没有消息
        if (result.getData() == null) {
            exchange.respond(CoAP.ResponseCode.CONTENT);
            return;
        }
        // 2.2 成功，有消息
        byte[] payload = deviceMessageService.serializeDeviceMessage((IotDeviceMessage) result.getData(),
                IotSerializeTypeEnum.JSON);
        exchange.respond(CoAP.ResponseCode.CONTENT, payload, MediaTypeRegistry.APPLICATION_JSON);
    }

    /**
     * 将错误码转换为 CoAP 响应码
     */
    private static CoAP.ResponseCode getResponseCode(Integer code) {
        if (ObjUtil.equal(code, UNAUTHORIZED.getCode()) || ObjUtil.equal(code, DEVICE_TOKEN_EXPIRED.getCode())) {
            return CoAP.ResponseCode.UNAUTHORIZED;
        }
        if (ObjUtil.equal(code, FORBIDDEN.getCode())) {
            return CoAP.ResponseCode.FORBIDDEN;
        }
        if (ObjUtil.equal(code, BAD_REQUEST.getCode())) {
            return CoAP.ResponseCode.BAD_REQUEST;
        }
        return CoAP.ResponseCode.INTERNAL_SERVER_ERROR;
    }

    // ========== 观察关系 ==========

    /**
     * 获取当前的通知序号
     */
    int getNotificationSequenceNumber() {
        return notificationOrderer.getCurrent();
    }

    /**
     * 登记被观察的资源：同一设备以最后一次发起的观察为准
     *
     * @param resource 资源
     */
    void registerResource(IotCoapDeviceMessageResource resource) {
        // 1. 替换为新的资源
        IotCoapDeviceMessageResource oldResource = resources.put(resource.getDevice(), resource);
        if (oldResource == null || oldResource == resource) {
            return;
        }
        // 2.1 沿用最近一条消息
        if (resource.getMessage() == null) {
            resource.setMessage(oldResource.getMessage());
        }
        // 2.2 取消旧的观察关系，避免重复推送
        oldResource.clearObserveRelations();
    }

    /**
     * 移除被观察的资源：已被新的资源替换时，不处理
     *
     * @param resource 资源
     */
    void unregisterResource(IotCoapDeviceMessageResource resource) {
        if (resources.remove(resource.getDevice(), resource)) {
            log.info("[unregisterResource][productKey({}) deviceName({}) 停止观察消息]",
                    resource.getDevice().getProductKey(), resource.getDevice().getDeviceName());
        }
    }

    // ========== 推送消息 ==========

    /**
     * 推送转发消息给设备：设备没有观察时，直接丢弃
     *
     * @param message 转发消息
     */
    public void pushMessage(IotDeviceMessage message) {
        // 1. 获取设备正在观察的资源
        IotDeviceRespDTO device = deviceService.getDeviceFromCache(message.getDeviceId());
        IotCoapDeviceMessageResource resource = resources.get(
                new IotDeviceIdentity(device.getProductKey(), device.getDeviceName()));
        if (resource == null) {
            log.warn("[pushMessage][设备({}) 没有观察消息地址，丢弃消息({})]", message.getDeviceId(), message.getId());
            return;
        }

        // 2. 更新最近一条消息，并通知设备
        resource.setMessage(message);
        notificationOrderer.getNextObserveNumber();
        resource.changed();
        log.info("[pushMessage][设备({}) 推送消息({})]", message.getDeviceId(), message.getId());
    }

}
