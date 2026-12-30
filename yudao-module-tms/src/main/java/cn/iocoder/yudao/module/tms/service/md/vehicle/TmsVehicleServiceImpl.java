package cn.iocoder.yudao.module.tms.service.md.vehicle;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehiclePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.vehicle.TmsVehicleMapper;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * TMS 车辆 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsVehicleServiceImpl implements TmsVehicleService {

    /**
     * 车型：牵引车，对应字典 {@link DictTypeConstants#VEHICLE_TYPE} 的固定值
     */
    public static final Integer VEHICLE_TYPE_TRACTOR = 1;

    @Resource
    private TmsVehicleMapper vehicleMapper;

    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsCertService certService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsDriverService driverService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsTripService tripService;

    @Override
    public Long createVehicle(TmsVehicleSaveReqVO createReqVO) {
        // 校验并归一化数据
        TmsVehicleDO vehicle = buildSaveVehicle(null, createReqVO).setStatus(CommonStatusEnum.ENABLE.getStatus());
        // 插入车辆
        vehicleMapper.insert(vehicle);
        return vehicle.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVehicle(TmsVehicleSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsVehicleDO vehicle = validateVehicleExists(updateReqVO.getId());
        // 1.2 校验并归一化数据
        TmsVehicleDO updateObj = buildSaveVehicle(updateReqVO.getId(), updateReqVO);
        // 1.3 校验运输中不能修改归属
        if (ObjUtil.notEqual(vehicle.getCarrierId(), updateObj.getCarrierId())) {
            validateVehicleNotRunning(vehicle.getId());
        }
        // 1.4 校验被引用后不能修改类别
        if (ObjUtil.notEqual(vehicle.getVehicleCategory(), updateObj.getVehicleCategory())
                && (tripService.getTripCountByVehicleId(vehicle.getId()) > 0
                || vehicleMapper.selectCountByDefaultTrailerId(vehicle.getId()) > 0
                || driverService.getDriverCountByDefaultVehicleId(vehicle.getId()) > 0)) {
            throw exception(VEHICLE_CATEGORY_CHANGE_FORBIDDEN);
        }

        // 2. 更新车辆
        vehicleMapper.updateForSave(updateObj);
    }

    /**
     * 校验保存数据，并归一化车牌、归属
     *
     * @param id 编号，新增时为空
     * @param reqVO 保存信息
     * @return 车辆
     */
    private TmsVehicleDO buildSaveVehicle(Long id, TmsVehicleSaveReqVO reqVO) {
        TmsVehicleDO vehicle = BeanUtils.toBean(reqVO, TmsVehicleDO.class)
                .setPlateNo(reqVO.getPlateNo().toUpperCase())
                .setVin(StrUtil.emptyToNull(StrUtil.trimToEmpty(reqVO.getVin()).toUpperCase()));
        // 1. 校验车牌唯一，主车、挂车共用
        TmsVehicleDO samePlateVehicle = vehicleMapper.selectByPlateNo(vehicle.getPlateNo());
        if (samePlateVehicle != null && ObjUtil.notEqual(samePlateVehicle.getId(), id)) {
            throw exception(VEHICLE_PLATE_NO_DUPLICATE, vehicle.getPlateNo());
        }
        // 2. 校验归属：外协必须选择承运商，自有强制清空
        if (TmsOwnershipTypeEnum.OUTSOURCE.getType().equals(vehicle.getOwnershipType())) {
            if (vehicle.getCarrierId() == null) {
                throw exception(VEHICLE_CARRIER_REQUIRED);
            }
            carrierService.validateCarrierEnabled(vehicle.getCarrierId());
        } else {
            vehicle.setCarrierId(null);
        }
        // 3. 校验核载：牵引车的装载能力取挂车，可为空
        boolean main = TmsVehicleCategoryEnum.MAIN.getCategory().equals(vehicle.getVehicleCategory());
        boolean tractor = main && VEHICLE_TYPE_TRACTOR.equals(vehicle.getVehicleType());
        if (!tractor && (vehicle.getLoadWeight() == null || vehicle.getLoadWeight().signum() <= 0)) {
            throw exception(VEHICLE_LOAD_WEIGHT_REQUIRED);
        }
        // 4. 校验默认挂车：只有牵引车可以设置，目标需要是启用的挂车
        if (vehicle.getDefaultTrailerId() != null) {
            TmsVehicleDO trailer = vehicleMapper.selectById(vehicle.getDefaultTrailerId());
            if (!tractor || trailer == null || CommonStatusEnum.isDisable(trailer.getStatus())
                    || ObjUtil.notEqual(trailer.getVehicleCategory(), TmsVehicleCategoryEnum.TRAILER.getCategory())) {
                throw exception(VEHICLE_DEFAULT_TRAILER_INVALID);
            }
        }
        return vehicle;
    }

    @VisibleForTesting
    void validateVehicleNotRunning(Long id) {
        if (CollUtil.isNotEmpty(tripService.getRunningTripListByVehicleIds(Collections.singleton(id)))) {
            throw exception(VEHICLE_RUNNING_FORBIDDEN);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVehicleStatus(Long id, Integer status) {
        // 1.1 校验存在
        TmsVehicleDO vehicle = validateVehicleExists(id);
        // 1.2 校验运输中不能停用
        if (CommonStatusEnum.isEnable(vehicle.getStatus()) && CommonStatusEnum.isDisable(status)) {
            validateVehicleNotRunning(id);
        }

        // 2. 更新状态
        TmsVehicleDO updateObj = new TmsVehicleDO().setId(id).setStatus(status);
        vehicleMapper.updateById(updateObj);
    }

    @VisibleForTesting
    TmsVehicleDO validateVehicleExists(Long id) {
        TmsVehicleDO vehicle = vehicleMapper.selectById(id);
        if (vehicle == null) {
            throw exception(VEHICLE_NOT_EXISTS);
        }
        return vehicle;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteVehicle(Long id) {
        // 1.1 校验存在
        validateVehicleExists(id);
        // 1.2 校验未被使用
        if (tripService.getTripCountByVehicleId(id) > 0) {
            throw exception(VEHICLE_DELETE_FAIL_USED, "派车单");
        }
        if (vehicleMapper.selectCountByDefaultTrailerId(id) > 0) {
            throw exception(VEHICLE_DELETE_FAIL_USED, "牵引车默认挂车");
        }
        if (driverService.getDriverCountByDefaultVehicleId(id) > 0) {
            throw exception(VEHICLE_DELETE_FAIL_USED, "司机默认车辆");
        }

        // 2.1 删除车辆
        vehicleMapper.deleteById(id);
        // 2.2 删除证照
        certService.deleteCertListByOwner(TmsCertOwnerTypeEnum.VEHICLE.getType(), id);
    }

    @Override
    public TmsVehicleDO getVehicle(Long id) {
        return vehicleMapper.selectById(id);
    }

    @Override
    public PageResult<TmsVehicleDO> getVehiclePage(TmsVehiclePageReqVO pageReqVO) {
        return vehicleMapper.selectPage(pageReqVO);
    }

    @Override
    public List<TmsVehicleDO> getSimpleVehicleList(Integer status, Integer vehicleCategory,
                                                   Integer ownershipType, Long carrierId) {
        return vehicleMapper.selectListByStatus(status, vehicleCategory, ownershipType, carrierId);
    }

    @Override
    public List<TmsVehicleDO> getVehicleList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return vehicleMapper.selectByIds(ids);
    }

    @Override
    public List<TmsVehicleDO> getVehicleListByCarrierIds(Collection<Long> carrierIds) {
        return vehicleMapper.selectListByCarrierIds(carrierIds);
    }

}
