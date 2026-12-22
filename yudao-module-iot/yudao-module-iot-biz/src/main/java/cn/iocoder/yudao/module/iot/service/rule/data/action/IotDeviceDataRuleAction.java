package cn.iocoder.yudao.module.iot.service.rule.data.action;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.topic.forward.IotDeviceMessageForwardReqDTO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.config.IotDataSinkDeviceConfig;
import cn.iocoder.yudao.module.iot.enums.rule.IotDataSinkTypeEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.device.message.IotDeviceMessageService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 转发到设备的 {@link IotDataRuleAction} 实现类
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class IotDeviceDataRuleAction implements IotDataRuleAction {

    @Resource
    private IotDeviceService deviceService;
    @Resource
    private IotDeviceMessageService deviceMessageService;

    @Override
    public Integer getType() {
        return IotDataSinkTypeEnum.DEVICE.getType();
    }

    @Override
    public void execute(IotDeviceMessage message, IotDataSinkDO dataSink) {
        IotDataSinkDeviceConfig config = (IotDataSinkDeviceConfig) dataSink.getConfig();
        Assert.notNull(config, "配置({})不能为空", dataSink.getId());
        // 1.1 查询来源设备
        IotDeviceDO sourceDevice = deviceService.getDeviceFromCache(message.getDeviceId());
        if (sourceDevice == null) {
            log.warn("[execute][messageId({}) dataSinkId({}) 来源设备({}) 不存在]",
                    message.getId(), dataSink.getId(), message.getDeviceId());
            return;
        }
        // 1.2 查询目标设备：缓存忽略租户，所以需要校验两台设备属于同一个租户
        IotDeviceDO targetDevice = deviceService.getDeviceFromCache(config.getDeviceId());
        if (targetDevice == null || ObjUtil.notEqual(targetDevice.getTenantId(), sourceDevice.getTenantId())) {
            log.warn("[execute][messageId({}) dataSinkId({}) 目标设备({}) 不存在]",
                    message.getId(), dataSink.getId(), config.getDeviceId());
            return;
        }

        // 2. 下发给目标设备所在的网关
        IotDeviceMessage forwardMessage = IotDeviceMessage.requestOf(IotDeviceMessageMethodEnum.MESSAGE_FORWARD.getMethod(),
                IotDeviceMessageForwardReqDTO.of(message, sourceDevice.getProductKey(), sourceDevice.getDeviceName()));
        try {
            deviceMessageService.sendDeviceMessage(forwardMessage, targetDevice);
            log.info("[execute][messageId({}) dataSinkId({}) 转发到设备({}) 成功，转发消息编号({})]",
                    message.getId(), dataSink.getId(), targetDevice.getId(), forwardMessage.getId());
        } catch (ServiceException e) {
            // 例如说，目标设备从未上线。属于正常情况，所以不打印堆栈
            log.warn("[execute][messageId({}) dataSinkId({}) 转发到设备({}) 失败，原因({})]",
                    message.getId(), dataSink.getId(), targetDevice.getId(), e.getMessage());
        }
    }

}
