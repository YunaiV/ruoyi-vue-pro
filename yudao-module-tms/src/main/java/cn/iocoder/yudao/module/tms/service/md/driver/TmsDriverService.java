package cn.iocoder.yudao.module.tms.service.md.driver;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * TMS 司机 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsDriverService {

    /**
     * 创建司机，不要求开通账号
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createDriver(@Valid TmsDriverSaveReqVO createReqVO);

    /**
     * 更新司机
     *
     * @param updateReqVO 更新信息
     */
    void updateDriver(@Valid TmsDriverSaveReqVO updateReqVO);

    /**
     * 更新司机状态
     *
     * @param id 编号
     * @param status 状态
     */
    void updateDriverStatus(Long id, Integer status);

    /**
     * 删除司机
     *
     * @param id 编号
     */
    void deleteDriver(Long id);

    /**
     * 校验司机存在
     *
     * @param id 编号
     * @return 司机
     */
    TmsDriverDO validateDriverExists(Long id);

    /**
     * 获得司机
     *
     * @param id 编号
     * @return 司机
     */
    TmsDriverDO getDriver(Long id);

    /**
     * 获得司机分页
     *
     * @param pageReqVO 分页查询
     * @return 司机分页
     */
    PageResult<TmsDriverDO> getDriverPage(TmsDriverPageReqVO pageReqVO);

    /**
     * 获得司机列表，包含未开通账号的司机
     *
     * @param status 状态，可为空
     * @param ownershipType 归属，可为空
     * @param carrierId 承运商编号，可为空
     * @return 司机列表
     */
    List<TmsDriverDO> getSimpleDriverList(Integer status, Integer ownershipType, Long carrierId);

    /**
     * 获得司机列表
     *
     * @param ids 编号数组
     * @return 司机列表
     */
    List<TmsDriverDO> getDriverList(Collection<Long> ids);

    /**
     * 获得承运商名下的司机列表
     *
     * @param carrierIds 承运商编号数组
     * @return 司机列表
     */
    List<TmsDriverDO> getDriverListByCarrierIds(Collection<Long> carrierIds);

    /**
     * 获得承运商名下的司机 Map
     *
     * @param carrierIds 承运商编号数组
     * @return 司机列表 Map，key 为承运商编号
     */
    default Map<Long, List<TmsDriverDO>> getDriverMapByCarrierIds(Collection<Long> carrierIds) {
        return convertMultiMap(getDriverListByCarrierIds(carrierIds), TmsDriverDO::getCarrierId);
    }

    /**
     * 获得以指定车辆为默认车辆的司机数量
     *
     * @param vehicleId 车辆编号
     * @return 司机数量
     */
    Long getDriverCountByDefaultVehicleId(Long vehicleId);

}
