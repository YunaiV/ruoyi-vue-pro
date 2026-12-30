package cn.iocoder.yudao.module.tms.service.md.vehicle;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehiclePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * TMS 车辆 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsVehicleService {

    /**
     * 创建车辆
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createVehicle(@Valid TmsVehicleSaveReqVO createReqVO);

    /**
     * 更新车辆
     *
     * @param updateReqVO 更新信息
     */
    void updateVehicle(@Valid TmsVehicleSaveReqVO updateReqVO);

    /**
     * 更新车辆状态
     *
     * @param id 编号
     * @param status 状态
     */
    void updateVehicleStatus(Long id, Integer status);

    /**
     * 删除车辆
     *
     * @param id 编号
     */
    void deleteVehicle(Long id);

    /**
     * 校验车辆存在
     *
     * @param id 编号
     * @return 车辆
     */
    TmsVehicleDO validateVehicleExists(Long id);

    /**
     * 获得车辆
     *
     * @param id 编号
     * @return 车辆
     */
    TmsVehicleDO getVehicle(Long id);

    /**
     * 获得车辆分页
     *
     * @param pageReqVO 分页查询
     * @return 车辆分页
     */
    PageResult<TmsVehicleDO> getVehiclePage(TmsVehiclePageReqVO pageReqVO);

    /**
     * 获得车辆精简列表
     *
     * @param status 状态，可为空
     * @param vehicleCategory 类别，可为空
     * @param ownershipType 归属，可为空
     * @param carrierId 承运商编号，可为空
     * @return 车辆列表
     */
    List<TmsVehicleDO> getSimpleVehicleList(Integer status, Integer vehicleCategory,
                                            Integer ownershipType, Long carrierId);

    /**
     * 获得车辆列表
     *
     * @param ids 编号数组
     * @return 车辆列表
     */
    List<TmsVehicleDO> getVehicleList(Collection<Long> ids);

    /**
     * 获得车辆 Map
     *
     * @param ids 编号数组
     * @return 车辆 Map，key 为编号
     */
    default Map<Long, TmsVehicleDO> getVehicleMap(Collection<Long> ids) {
        return convertMap(getVehicleList(ids), TmsVehicleDO::getId);
    }

    /**
     * 获得承运商名下的车辆列表
     *
     * @param carrierIds 承运商编号数组
     * @return 车辆列表
     */
    List<TmsVehicleDO> getVehicleListByCarrierIds(Collection<Long> carrierIds);

    /**
     * 获得承运商名下的车辆 Map
     *
     * @param carrierIds 承运商编号数组
     * @return 车辆列表 Map，key 为承运商编号
     */
    default Map<Long, List<TmsVehicleDO>> getVehicleMapByCarrierIds(Collection<Long> carrierIds) {
        return convertMultiMap(getVehicleListByCarrierIds(carrierIds), TmsVehicleDO::getCarrierId);
    }

}
