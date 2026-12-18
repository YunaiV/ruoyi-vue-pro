package cn.iocoder.yudao.module.iot.service.device.property;

import cn.iocoder.yudao.module.iot.controller.admin.device.vo.property.IotDevicePropertyHistoryListReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.property.IotDevicePropertyRespVO;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDevicePropertyDO;
import jakarta.validation.Valid;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * IoT 设备【属性】数据 Service 接口
 *
 * @author 芋道源码
 */
public interface IotDevicePropertyService {

    // ========== 设备属性相关操作 ==========

    /**
     * 定义设备属性数据的结构
     *
     * @param productId 产品编号
     */
    void defineDevicePropertyData(Long productId);

    /**
     * 删除设备属性数据的结构（产品属性表及其历史数据）
     *
     * 幂等：属性表不存在时，直接成功
     *
     * @param productId 产品编号
     */
    void deleteDevicePropertyData(Long productId);

    /**
     * 保存设备数据
     *
     * @param device 设备
     * @param message 设备消息
     */
    void saveDeviceProperty(IotDeviceDO device, IotDeviceMessage message);

    /**
     * 查询设备最新属性 Map
     *
     * @param deviceId 设备编号
     * @return 设备属性最新数据
     */
    Map<String, IotDevicePropertyDO> getLatestDeviceProperties(Long deviceId);

    /**
     * 查询设备属性历史数据列表
     *
     * @param listReqVO 列表请求
     * @return 设备属性历史数据
     */
    List<IotDevicePropertyRespVO> getHistoryDevicePropertyList(@Valid IotDevicePropertyHistoryListReqVO listReqVO);

    // ========== 设备时间相关操作 ==========

    /**
     * 查询最后上报时间不晚于指定时间的设备 Map
     *
     * @param maxReportTime 最大上报时间
     * @return 设备编号与最后上报时间的映射
     */
    Map<Long, LocalDateTime> getDeviceReportTimeMapByReportTime(LocalDateTime maxReportTime);

    /**
     * 更新设备上报时间
     *
     * @param id 设备编号
     * @param reportTime 上报时间
     */
    void updateDeviceReportTimeAsync(Long id, LocalDateTime reportTime);

    /**
     * 更新设备上报时间：只增不减，早于已记录的时间时不更新（补传的消息使用）
     *
     * @param id 设备编号
     * @param reportTime 上报时间
     */
    void updateDeviceReportTimeIfLaterAsync(Long id, LocalDateTime reportTime);

    /**
     * 更新设备关联的网关服务 serverId
     *
     * @param id 设备编号
     * @param serverId 网关 serverId
     */
    void updateDeviceServerIdAsync(Long id, String serverId);

    /**
     * 查询设备关联的网关服务 serverId
     *
     * @param id 设备编号
     * @return 网关 serverId
     */
    String getDeviceServerId(Long id);

    /**
     * 查询网关协议实例的启动时间
     *
     * @param serverId 网关 serverId
     * @return 启动时间（毫秒）；网关已停止或宕机时返回 null
     */
    Long getGatewayServerStartTime(String serverId);

    /**
     * 更新网关协议实例的启动时间，同时续期存活标记
     *
     * @param serverId  网关 serverId
     * @param startTime 网关上报的启动时间（毫秒）
     */
    void updateGatewayServerStartTime(String serverId, Long startTime);

}