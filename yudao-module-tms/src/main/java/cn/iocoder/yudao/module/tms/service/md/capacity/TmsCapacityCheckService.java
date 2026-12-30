package cn.iocoder.yudao.module.tms.service.md.capacity;

import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.service.md.capacity.bo.TmsCapacityStateBO;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;

/**
 * TMS 运力合规检查 Service 接口
 *
 * 派车、改派、发车的唯一合规入口；证照过期一律禁派，未录入时只有行驶证、驾驶证禁派
 *
 * @author 芋道源码
 */
public interface TmsCapacityCheckService {

    /**
     * 检查运力组合是否可派
     *
     * @param carrierId 承运商编号，自营为空
     * @param vehicleId 主车编号
     * @param trailerId 挂车编号，可为空
     * @param driverId 司机编号
     * @param checkDate 检查日期
     * @return 检查结果
     */
    TmsCertDispatchCheckRespVO checkCapacity(Long carrierId, Long vehicleId, Long trailerId, Long driverId,
                                             LocalDate checkDate);

    /**
     * 获得承运商的可派状态
     *
     * @param carriers 承运商列表
     * @param checkDate 检查日期
     * @return 可派状态 Map，key 为承运商编号
     */
    Map<Long, TmsCapacityStateBO> getCarrierStateMap(Collection<TmsCarrierDO> carriers, LocalDate checkDate);

    /**
     * 获得车辆的可派状态，外协车同时计入承运商
     *
     * @param vehicles 车辆列表
     * @param checkDate 检查日期
     * @return 可派状态 Map，key 为车辆编号
     */
    Map<Long, TmsCapacityStateBO> getVehicleStateMap(Collection<TmsVehicleDO> vehicles, LocalDate checkDate);

    /**
     * 获得司机的可派状态，外协司机同时计入承运商
     *
     * @param drivers 司机列表
     * @param checkDate 检查日期
     * @return 可派状态 Map，key 为司机编号
     */
    Map<Long, TmsCapacityStateBO> getDriverStateMap(Collection<TmsDriverDO> drivers, LocalDate checkDate);

}
