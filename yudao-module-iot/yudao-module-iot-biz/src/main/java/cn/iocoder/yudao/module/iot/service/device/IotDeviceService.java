package cn.iocoder.yudao.module.iot.service.device;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.device.IotDeviceAuthInfoRespVO;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.device.IotDeviceImportExcelVO;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.device.IotDeviceImportRespVO;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.device.IotDevicePageReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.device.IotDeviceSaveReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.device.IotDeviceUpdateGroupReqVO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceAuthReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotSubDeviceRegisterFullReqDTO;
import cn.iocoder.yudao.module.iot.core.enums.device.IotDeviceStateEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.core.topic.IotDeviceIdentity;
import cn.iocoder.yudao.module.iot.core.topic.auth.IotDeviceRegisterReqDTO;
import cn.iocoder.yudao.module.iot.core.topic.auth.IotDeviceRegisterRespDTO;
import cn.iocoder.yudao.module.iot.core.topic.auth.IotSubDeviceRegisterRespDTO;
import cn.iocoder.yudao.module.iot.core.topic.topo.IotDeviceTopoGetRespDTO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import jakarta.validation.Valid;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * IoT 设备 Service 接口
 *
 * @author 芋道源码
 */
public interface IotDeviceService {

    /**
     * 【管理员】新增设备
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createDevice(@Valid IotDeviceSaveReqVO createReqVO);

    /**
     * 更新设备
     *
     * @param updateReqVO 更新信息
     */
    void updateDevice(@Valid IotDeviceSaveReqVO updateReqVO);

    /**
     * 更新设备状态：按事件时间条件更新，迟到的旧消息、重复的状态不会覆盖较新的状态
     *
     * 状态未变化时：在线可按 refresh 推进最后上线时间；离线推进最后离线时间（离线水位）。二者都不算状态变化
     *
     * @param device  设备信息
     * @param state   状态，只能是在线或离线
     * @param time    事件时间
     * @param refresh 状态未变化的在线，是否刷新最后上线时间
     * @return 状态是否真的发生了变化
     */
    boolean updateDeviceState(IotDeviceDO device, Integer state, LocalDateTime time, boolean refresh);

    /**
     * 处理网关下线：给它下面在线的子设备逐个发送离线消息
     *
     * 注意：需在网关的状态事务提交之后调用，不能在事务内调用
     *
     * @param gatewayDevice 网关设备
     * @param offlineTime   网关离线的事件时间，作为子设备离线的事件时间
     */
    void handleGatewayOffline(IotDeviceDO gatewayDevice, LocalDateTime offlineTime);

    /**
     * 批量更新设备的分组：把请求里的一组设备，改到指定的分组
     *
     * @param updateReqVO 更新信息
     */
    void updateDeviceListGroup(@Valid IotDeviceUpdateGroupReqVO updateReqVO);

    /**
     * 删除设备
     *
     * @param id 编号
     */
    void deleteDevice(Long id);

    /**
     * 批量删除设备
     *
     * @param ids 编号数组
     */
    void deleteDeviceList(Collection<Long> ids);

    /**
     * 校验设备是否存在
     *
     * @param id 设备 ID
     * @return 设备对象
     */
    IotDeviceDO validateDeviceExists(Long id);

    /**
     * 【缓存】校验设备是否存在
     *
     * @param id 设备 ID
     * @return 设备对象
     */
    IotDeviceDO validateDeviceExistsFromCache(Long id);

    /**
     * 查询设备
     *
     * @param id 编号
     * @return IoT 设备
     */
    IotDeviceDO getDevice(Long id);

    /**
     * 【缓存】查询设备
     * <p>
     * 注意：该方法会忽略租户信息，所以调用时，需要确认会不会有跨租户访问的风险！！！
     *
     * @param id 编号
     * @return IoT 设备
     */
    IotDeviceDO getDeviceFromCache(Long id);

    /**
     * 【缓存】按产品标识和设备名称查询设备
     * <p>
     * 注意：该方法会忽略租户信息，所以调用时，需要确认会不会有跨租户访问的风险！！！
     *
     * @param productKey 产品 key
     * @param deviceName 设备名称
     * @return 设备信息
     */
    IotDeviceDO getDeviceFromCache(String productKey, String deviceName);

    /**
     * 查询设备分页
     *
     * @param pageReqVO 分页查询
     * @return IoT 设备分页
     */
    PageResult<IotDeviceDO> getDevicePage(IotDevicePageReqVO pageReqVO);

    /**
     * 查询符合条件的设备列表
     *
     * @param deviceType 设备类型
     * @param productId 产品编号
     * @return 设备列表
     */
    List<IotDeviceDO> getDeviceListByCondition(@Nullable Integer deviceType,
                                               @Nullable Long productId);

    /**
     * 查询指定状态的设备列表
     *
     * @param state 状态
     * @return 设备列表
     */
    List<IotDeviceDO> getDeviceListByState(Integer state);

    /**
     * 按产品编号查询设备列表
     *
     * @param productId 产品编号
     * @return 设备列表
     */
    List<IotDeviceDO> getDeviceListByProductId(Long productId);

    /**
     * 查询指定产品的设备数量
     *
     * @param productId 产品编号
     * @return 设备数量
     */
    Long getDeviceCountByProductId(Long productId);

    /**
     * 查询指定分组的设备数量
     *
     * @param groupId 分组编号
     * @return 设备数量
     */
    Long getDeviceCountByGroupId(Long groupId);

    /**
     * 查询指定分组的设备数量 Map
     *
     * @param groupIds 分组编号集合
     * @return key: 分组编号, value: 设备数量；不包含没有设备的分组
     */
    Map<Long, Long> getDeviceCountMapByGroupIds(Collection<Long> groupIds);

    /**
     * 导入设备
     *
     * @param importDevices 导入设备列表
     * @param updateSupport 是否支持更新
     * @return 导入结果
     */
    IotDeviceImportRespVO importDeviceList(List<IotDeviceImportExcelVO> importDevices, boolean updateSupport);

    /**
     * 查询设备数量
     *
     * @param createTime 创建时间，如果为空，则统计所有设备数量
     * @return 设备数量
     */
    Long getDeviceCount(@Nullable LocalDateTime createTime);

    /**
     * 查询设备认证信息
     *
     * @param id 设备编号
     * @return MQTT 连接参数
     */
    IotDeviceAuthInfoRespVO getDeviceAuthInfo(Long id);

    /**
     * 查询各个产品下的设备数量 Map
     *
     * @return key: 产品编号, value: 设备数量
     */
    Map<Long, Integer> getDeviceCountMapByProductId();

    /**
     * 查询各个状态下的设备数量 Map
     *
     * @return key: 设备状态枚举 {@link IotDeviceStateEnum}
     *         value: 设备数量
     */
    Map<Integer, Long> getDeviceCountMapByState();

    /**
     * 按产品标识和设备名称查询设备列表
     *
     * @param productKey  产品标识
     * @param deviceNames 设备名称列表
     * @return 设备列表
     */
    List<IotDeviceDO> getDeviceListByProductKeyAndNames(String productKey, List<String> deviceNames);

    /**
     * 认证设备
     *
     * @param authReqDTO 认证信息
     * @return 是否认证成功
     */
    boolean authDevice(@Valid IotDeviceAuthReqDTO authReqDTO);

    /**
     * 批量校验设备是否存在
     *
     * @param ids 设备编号数组
     * @return 设备列表
     */
    List<IotDeviceDO> validateDeviceList(Collection<Long> ids);

    /**
     * 按编号查询设备列表
     *
     * @param ids 设备编号数组
     * @return 设备列表
     */
    List<IotDeviceDO> getDeviceList(Collection<Long> ids);

    /**
     * 查询指定编号的设备 Map
     *
     * @param ids 设备编号数组
     * @return 设备 Map
     */
    default Map<Long, IotDeviceDO> getDeviceMap(Collection<Long> ids) {
        return convertMap(getDeviceList(ids), IotDeviceDO::getId);
    }

    /**
     * 更新设备固件版本
     *
     * @param deviceId 设备编号
     * @param firmwareId 固件编号
     */
    void updateDeviceFirmware(Long deviceId, Long firmwareId);

    /**
     * 更新设备定位信息（GeoLocation 上报时调用）
     *
     * @param device    设备信息（用于清除缓存）
     * @param longitude 经度
     * @param latitude  纬度
     */
    void updateDeviceLocation(IotDeviceDO device, BigDecimal longitude, BigDecimal latitude);

    /**
     * 查询有位置信息的设备列表
     *
     * @return 设备列表
     */
    List<IotDeviceDO> getDeviceListByHasLocation();

    // ========== 网关-拓扑管理（后台操作） ==========

    /**
     * 绑定子设备到网关
     *
     * @param subIds    子设备编号列表
     * @param gatewayId 网关设备编号
     */
    void bindDeviceGateway(Collection<Long> subIds, Long gatewayId);

    /**
     * 解绑子设备与网关
     *
     * @param subIds    子设备编号列表
     * @param gatewayId 网关设备编号
     */
    void unbindDeviceGateway(Collection<Long> subIds, Long gatewayId);

    /**
     * 查询未绑定网关的子设备分页
     *
     * @param pageReqVO 分页查询参数（仅使用 productId、deviceName、nickname）
     * @return 子设备分页
     */
    PageResult<IotDeviceDO> getUnboundSubDevicePage(IotDevicePageReqVO pageReqVO);

    /**
     * 查询网关的子设备列表
     *
     * @param gatewayId 网关设备编号
     * @return 子设备列表
     */
    List<IotDeviceDO> getDeviceListByGatewayId(Long gatewayId);

    // ========== 网关-拓扑管理（设备上报） ==========

    /**
     * 处理添加拓扑关系消息（网关设备上报）
     *
     * @param message       消息
     * @param gatewayDevice 网关设备
     * @return 成功添加的子设备列表
     */
    List<IotDeviceIdentity> handleTopoAddMessage(IotDeviceMessage message, IotDeviceDO gatewayDevice);

    /**
     * 处理删除拓扑关系消息（网关设备上报）
     *
     * @param message       消息
     * @param gatewayDevice 网关设备
     * @return 成功删除的子设备列表
     */
    List<IotDeviceIdentity> handleTopoDeleteMessage(IotDeviceMessage message, IotDeviceDO gatewayDevice);

    /**
     * 处理获取拓扑关系消息（网关设备上报）
     *
     * @param gatewayDevice 网关设备
     * @return 拓扑关系响应
     */
    IotDeviceTopoGetRespDTO handleTopoGetMessage(IotDeviceDO gatewayDevice);

    // ========== 设备动态注册 ==========

    /**
     * 直连/网关设备动态注册
     *
     * @param reqDTO 动态注册请求
     * @return 注册结果（包含 DeviceSecret）
     */
    IotDeviceRegisterRespDTO registerDevice(@Valid IotDeviceRegisterReqDTO reqDTO);

    /**
     * 网关子设备动态注册
     * <p>
     * 与 {@link #handleSubDeviceRegisterMessage} 方法的区别：
     * 该方法网关设备信息通过 reqDTO 参数传入，而 {@link #handleSubDeviceRegisterMessage} 方法通过 gatewayDevice 参数传入
     *
     * @param reqDTO 子设备注册请求（包含网关设备信息）
     * @return 注册结果列表
     */
    List<IotSubDeviceRegisterRespDTO> registerSubDevices(@Valid IotSubDeviceRegisterFullReqDTO reqDTO);

    /**
     * 处理子设备动态注册消息（网关设备上报）
     *
     * @param message       消息
     * @param gatewayDevice 网关设备
     * @return 注册结果列表
     */
    List<IotSubDeviceRegisterRespDTO> handleSubDeviceRegisterMessage(IotDeviceMessage message, IotDeviceDO gatewayDevice);

}
