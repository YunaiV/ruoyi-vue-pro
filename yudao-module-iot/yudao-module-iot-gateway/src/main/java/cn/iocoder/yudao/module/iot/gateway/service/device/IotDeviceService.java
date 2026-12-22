package cn.iocoder.yudao.module.iot.gateway.service.device;

import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;

/**
 * IoT 设备信息 Service 接口
 *
 * @author 芋道源码
 */
public interface IotDeviceService {

    /**
     * 根据 productKey 和 deviceName 获取设备信息
     *
     * @param productKey 产品标识
     * @param deviceName 设备名称
     * @return 设备信息
     */
    IotDeviceRespDTO getDeviceFromCache(String productKey, String deviceName);

    /**
     * 根据 id 获取设备信息
     *
     * @param id 设备编号
     * @return 设备信息
     */
    IotDeviceRespDTO getDeviceFromCache(Long id);

    /**
     * 查询最新的设备信息，并更新缓存
     * <p>
     * 用于确定设备当前所属的租户：设备删除后，其它租户可以创建 productKey、deviceName 都相同的设备，
     * 此时 {@link #getDeviceFromCache(String, String)} 可能还是原来的设备
     *
     * @param productKey 产品标识
     * @param deviceName 设备名称
     * @return 设备信息
     */
    IotDeviceRespDTO refreshDevice(String productKey, String deviceName);

    /**
     * 判断是否允许订阅公共 Topic：Topic 所属产品和设备必须属于同一个租户
     * <p>
     * 会阻塞（查询设备、产品）：只能在 worker 线程调用；查询失败时，一律不允许，不抛出异常
     * <p>
     * 注意：跨租户复用设备标识前，需要清除原设备的连接和持久会话
     *
     * @param topic      公共 Topic，格式见 {@link IotDeviceMessageUtils#buildBroadcastTopic(Long, String)}
     * @param productKey 设备的产品标识，必须是已认证的
     * @param deviceName 设备名称，必须是已认证的
     * @return 是否允许订阅
     */
    boolean isBroadcastTopicSubscribeAllowed(String topic, String productKey, String deviceName);

}