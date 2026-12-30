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
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleTypeEnum;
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

    // TODO DONE @AI：看看我在别的模块写的类似 TODO 噢；已按方案 B 删除 buildSaveVehicle，共同校验抽到 validateVehicleSaveData，转换和落库在 create / update 里展开
    @Override
    public Long createVehicle(TmsVehicleSaveReqVO createReqVO) {
        // 1. 校验保存数据
        validateVehicleSaveData(null, createReqVO);

        // 2. 插入车辆
        TmsVehicleDO vehicle = BeanUtils.toBean(createReqVO, TmsVehicleDO.class)
                .setPlateNo(createReqVO.getPlateNo().toUpperCase())
                .setVin(StrUtil.isNotBlank(createReqVO.getVin()) ? createReqVO.getVin().toUpperCase() : null)
                .setCarrierId(calculateCarrierId(createReqVO))
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        vehicleMapper.insert(vehicle);
        return vehicle.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVehicle(TmsVehicleSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsVehicleDO vehicle = validateVehicleExists(updateReqVO.getId());
        // 1.2 校验保存数据
        validateVehicleSaveData(updateReqVO.getId(), updateReqVO);
        // 1.3 校验运输中不能修改归属
        Long carrierId = calculateCarrierId(updateReqVO);
        if (ObjUtil.notEqual(vehicle.getCarrierId(), carrierId)) {
            validateVehicleNotRunning(vehicle.getId());
        }
        // 1.4 校验被引用后不能修改类别
        if (ObjUtil.notEqual(vehicle.getVehicleCategory(), updateReqVO.getVehicleCategory())
                && (tripService.getTripCountByVehicleId(vehicle.getId()) > 0
                || vehicleMapper.selectCountByDefaultTrailerId(vehicle.getId()) > 0
                || driverService.getDriverCountByDefaultVehicleId(vehicle.getId()) > 0)) {
            throw exception(VEHICLE_CATEGORY_CHANGE_FORBIDDEN);
        }

        // 2. 更新车辆
        TmsVehicleDO updateObj = BeanUtils.toBean(updateReqVO, TmsVehicleDO.class)
                .setPlateNo(updateReqVO.getPlateNo().toUpperCase())
                .setVin(StrUtil.isNotBlank(updateReqVO.getVin()) ? updateReqVO.getVin().toUpperCase() : null)
                .setCarrierId(carrierId);
        vehicleMapper.updateForSave(updateObj);
    }

    /**
     * 计算承运商编号，自有车辆不关联承运商
     *
     * @param reqVO 保存信息
     * @return 承运商编号，自有时为空
     */
    private Long calculateCarrierId(TmsVehicleSaveReqVO reqVO) {
        return TmsOwnershipTypeEnum.OUTSOURCE.getType().equals(reqVO.getOwnershipType()) ? reqVO.getCarrierId() : null;
    }

    @VisibleForTesting
    void validateVehicleSaveData(Long id, TmsVehicleSaveReqVO reqVO) {
        // 1. 校验车牌唯一
        validateVehiclePlateNoUnique(id, reqVO.getPlateNo().toUpperCase());
        // 2. 校验归属承运商
        if (TmsOwnershipTypeEnum.OUTSOURCE.getType().equals(reqVO.getOwnershipType())) {
            carrierService.validateCarrierEnabled(reqVO.getCarrierId());
        }
        // 3. 校验默认挂车
        validateVehicleDefaultTrailer(reqVO);
    }

    /**
     * 校验车牌号唯一，主车、挂车共用
     *
     * @param id 编号，新增时为空
     * @param plateNo 车牌号
     */
    @VisibleForTesting
    void validateVehiclePlateNoUnique(Long id, String plateNo) {
        TmsVehicleDO vehicle = vehicleMapper.selectByPlateNo(plateNo);
        if (vehicle != null && ObjUtil.notEqual(vehicle.getId(), id)) {
            throw exception(VEHICLE_PLATE_NO_DUPLICATE, plateNo);
        }
    }

    /**
     * 校验默认挂车：只有牵引车可以设置，目标需要是启用的挂车
     *
     * @param reqVO 保存信息
     */
    @VisibleForTesting
    void validateVehicleDefaultTrailer(TmsVehicleSaveReqVO reqVO) {
        if (reqVO.getDefaultTrailerId() == null) {
            return;
        }
        boolean tractor = TmsVehicleCategoryEnum.MAIN.getCategory().equals(reqVO.getVehicleCategory())
                && TmsVehicleTypeEnum.TRACTOR.getType().equals(reqVO.getVehicleType());
        TmsVehicleDO trailer = vehicleMapper.selectById(reqVO.getDefaultTrailerId());
        if (!tractor || trailer == null || CommonStatusEnum.isDisable(trailer.getStatus())
                || ObjUtil.notEqual(trailer.getVehicleCategory(), TmsVehicleCategoryEnum.TRAILER.getCategory())) {
            throw exception(VEHICLE_DEFAULT_TRAILER_INVALID);
        }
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

    @Override
    public TmsVehicleDO validateVehicleExists(Long id) {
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
            throw exception(VEHICLE_DELETE_FAIL_TRIP_EXISTS);
        }
        if (vehicleMapper.selectCountByDefaultTrailerId(id) > 0) {
            throw exception(VEHICLE_DELETE_FAIL_TRAILER_EXISTS);
        }
        if (driverService.getDriverCountByDefaultVehicleId(id) > 0) {
            throw exception(VEHICLE_DELETE_FAIL_DRIVER_EXISTS);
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
        if (CollUtil.isEmpty(carrierIds)) {
            return Collections.emptyList();
        }
        return vehicleMapper.selectListByCarrierIds(carrierIds);
    }

}
