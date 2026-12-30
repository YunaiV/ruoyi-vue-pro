package cn.iocoder.yudao.module.tms.service.md.capacity;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.md.capacity.bo.TmsCapacityStateBO;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCertStateBO;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * TMS 运力合规检查 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsCapacityCheckServiceImpl implements TmsCapacityCheckService {

    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    private TmsDriverService driverService;
    @Resource
    private TmsCertService certService;

    @Override
    public TmsCertDispatchCheckRespVO checkCapacity(Long carrierId, Long vehicleId, Long trailerId, Long driverId,
                                                    LocalDate checkDate) {
        Set<String> blocks = new LinkedHashSet<>();
        Set<String> warns = new LinkedHashSet<>();
        // 1. 检查承运商
        if (carrierId != null) {
            TmsCarrierDO carrier = carrierService.getCarrier(carrierId);
            if (carrier == null) {
                blocks.add("承运商不存在");
            } else {
                appendState(getCarrierStateMap(Collections.singleton(carrier), checkDate).get(carrierId),
                        blocks, warns);
            }
        }
        // 2. 检查主车
        TmsVehicleDO vehicle = vehicleService.getVehicle(vehicleId);
        if (vehicle == null) {
            blocks.add("主车不存在");
        } else {
            checkVehicle(vehicle, carrierId, blocks);
            appendState(getVehicleStateMap(Collections.singleton(vehicle), checkDate).get(vehicleId), blocks, warns);
        }
        // 3. 检查挂车
        checkTrailer(vehicle, trailerId, carrierId, checkDate, blocks, warns);
        // 4. 检查司机
        TmsDriverDO driver = driverService.getDriver(driverId);
        if (driver == null) {
            blocks.add("司机不存在");
        } else {
            if (ObjUtil.notEqual(driver.getCarrierId(), carrierId)) {
                blocks.add(StrUtil.format("司机【{}】的归属与所选承运商不一致", driver.getName()));
            }
            appendState(getDriverStateMap(Collections.singleton(driver), checkDate).get(driverId), blocks, warns);
        }
        return new TmsCertDispatchCheckRespVO().setPass(blocks.isEmpty())
                .setBlocks(new ArrayList<>(blocks)).setWarns(new ArrayList<>(warns));
    }

    private void checkVehicle(TmsVehicleDO vehicle, Long carrierId, Set<String> blocks) {
        if (ObjUtil.notEqual(vehicle.getVehicleCategory(), TmsVehicleCategoryEnum.MAIN.getCategory())) {
            blocks.add(StrUtil.format("车辆【{}】是挂车，不能作为主车", vehicle.getPlateNo()));
        }
        if (ObjUtil.notEqual(vehicle.getCarrierId(), carrierId)) {
            blocks.add(StrUtil.format("主车【{}】的归属与所选承运商不一致", vehicle.getPlateNo()));
        }
    }

    private void checkTrailer(TmsVehicleDO vehicle, Long trailerId, Long carrierId, LocalDate checkDate,
                              Set<String> blocks, Set<String> warns) {
        boolean tractor = vehicle != null && TmsVehicleServiceImpl.VEHICLE_TYPE_TRACTOR.equals(vehicle.getVehicleType());
        // 情况一：没有挂车，牵引车必须选择挂车
        if (trailerId == null) {
            if (tractor) {
                blocks.add(StrUtil.format("牵引车【{}】需要选择挂车", vehicle.getPlateNo()));
            }
            return;
        }
        // 情况二：有挂车。允许承运商的主车搭配自有挂车
        TmsVehicleDO trailer = vehicleService.getVehicle(trailerId);
        if (trailer == null) {
            blocks.add("挂车不存在");
            return;
        }
        if (ObjUtil.notEqual(trailer.getVehicleCategory(), TmsVehicleCategoryEnum.TRAILER.getCategory())) {
            blocks.add(StrUtil.format("车辆【{}】是主车，不能作为挂车", trailer.getPlateNo()));
        }
        if (vehicle != null && !tractor) {
            blocks.add(StrUtil.format("主车【{}】不是牵引车，不能搭配挂车", vehicle.getPlateNo()));
        }
        if (trailer.getCarrierId() != null && ObjUtil.notEqual(trailer.getCarrierId(), carrierId)) {
            blocks.add(StrUtil.format("挂车【{}】的归属与所选承运商不一致", trailer.getPlateNo()));
        }
        appendState(getVehicleStateMap(Collections.singleton(trailer), checkDate).get(trailerId), blocks, warns);
    }

    private void appendState(TmsCapacityStateBO state, Set<String> blocks, Set<String> warns) {
        blocks.addAll(state.getBlocks());
        warns.addAll(state.getWarns());
    }

    @Override
    public Map<Long, TmsCapacityStateBO> getCarrierStateMap(Collection<TmsCarrierDO> carriers, LocalDate checkDate) {
        Map<Long, TmsCertStateBO> certStateMap = certService.getCertStateMap(TmsCertOwnerTypeEnum.CARRIER,
                convertSet(carriers, TmsCarrierDO::getId), Collections.emptySet(), checkDate);
        return convertMap(carriers, TmsCarrierDO::getId, carrier -> buildState(
                "承运商【" + carrier.getName() + "】", carrier.getStatus(), certStateMap.get(carrier.getId())));
    }

    @Override
    public Map<Long, TmsCapacityStateBO> getVehicleStateMap(Collection<TmsVehicleDO> vehicles, LocalDate checkDate) {
        // 1. 计算车辆自身的证照状态
        Map<Long, TmsCertStateBO> certStateMap = certService.getCertStateMap(TmsCertOwnerTypeEnum.VEHICLE,
                convertSet(vehicles, TmsVehicleDO::getId), convertSet(vehicles, TmsVehicleDO::getId,
                        vehicle -> TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory())),
                checkDate);
        // 2. 合并承运商的可派状态
        Map<Long, TmsCapacityStateBO> carrierStateMap = getCarrierStateMapByIds(
                convertSet(vehicles, TmsVehicleDO::getCarrierId, vehicle -> vehicle.getCarrierId() != null), checkDate);
        return convertMap(vehicles, TmsVehicleDO::getId, vehicle -> {
            String label = (TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory())
                    ? "挂车【" : "主车【") + vehicle.getPlateNo() + "】";
            return mergeCarrierState(buildState(label, vehicle.getStatus(), certStateMap.get(vehicle.getId())),
                    carrierStateMap.get(vehicle.getCarrierId()));
        });
    }

    @Override
    public Map<Long, TmsCapacityStateBO> getDriverStateMap(Collection<TmsDriverDO> drivers, LocalDate checkDate) {
        // 1. 计算司机自身的证照状态
        Map<Long, TmsCertStateBO> certStateMap = certService.getCertStateMap(TmsCertOwnerTypeEnum.DRIVER,
                convertSet(drivers, TmsDriverDO::getId), Collections.emptySet(), checkDate);
        // 2. 合并承运商的可派状态
        Map<Long, TmsCapacityStateBO> carrierStateMap = getCarrierStateMapByIds(
                convertSet(drivers, TmsDriverDO::getCarrierId, driver -> driver.getCarrierId() != null), checkDate);
        return convertMap(drivers, TmsDriverDO::getId, driver -> mergeCarrierState(
                buildState("司机【" + driver.getName() + "】", driver.getStatus(), certStateMap.get(driver.getId())),
                carrierStateMap.get(driver.getCarrierId())));
    }

    private Map<Long, TmsCapacityStateBO> getCarrierStateMapByIds(Set<Long> carrierIds, LocalDate checkDate) {
        return getCarrierStateMap(carrierService.getCarrierList(carrierIds), checkDate);
    }

    private TmsCapacityStateBO mergeCarrierState(TmsCapacityStateBO state, TmsCapacityStateBO carrierState) {
        if (carrierState != null) {
            state.getBlocks().addAll(carrierState.getBlocks());
            state.getWarns().addAll(carrierState.getWarns());
        }
        return state;
    }

    /**
     * 构建可派状态
     *
     * @param label 对象名称，用于原因说明
     * @param status 启用状态
     * @param certState 证照状态
     * @return 可派状态
     */
    private TmsCapacityStateBO buildState(String label, Integer status, TmsCertStateBO certState) {
        TmsCapacityStateBO state = new TmsCapacityStateBO();
        state.setCertState(certState.getState());
        state.setCertRemainDays(certState.getRemainDays());
        // 1. 停用禁派
        if (CommonStatusEnum.isDisable(status)) {
            state.getBlocks().add(label + "已停用");
        }
        // 2. 证照禁派或提醒
        for (TmsCertStateBO.Item item : certState.getItems()) {
            appendCertReason(state, label, item);
        }
        return state;
    }

    private void appendCertReason(TmsCapacityStateBO state, String label, TmsCertStateBO.Item item) {
        String name = label + "的" + item.getType().getName();
        // 情况一：已过期，一律禁派
        if (TmsCertStateEnum.EXPIRED.getState().equals(item.getState())) {
            state.getBlocks().add(StrUtil.format("{}已于 {} 到期", name, item.getExpireDate()));
            return;
        }
        // 情况二：临期，只提醒
        if (TmsCertStateEnum.EXPIRING.getState().equals(item.getState())) {
            state.getWarns().add(StrUtil.format("{}将于 {} 到期，剩余 {} 天", name, item.getExpireDate(),
                    item.getRemainDays()));
            return;
        }
        // 情况三：未录入，只提醒；商业险为选填，不提醒
        if (TmsCertStateEnum.MISSING.getState().equals(item.getState())
                && item.getType() != TmsCertTypeEnum.VEHICLE_COMMERCIAL) {
            state.getWarns().add(name + "未录入");
        }
    }

}
