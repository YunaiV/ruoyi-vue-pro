package cn.iocoder.yudao.module.tms.service.md.driver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.driver.TmsDriverMapper;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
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
 * TMS 司机 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsDriverServiceImpl implements TmsDriverService {

    @Resource
    private TmsDriverMapper driverMapper;

    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    private TmsCertService certService;
    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsTripService tripService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsFeeService feeService;

    @Override
    public Long createDriver(TmsDriverSaveReqVO createReqVO) {
        // 校验并归一化数据
        TmsDriverDO driver = buildSaveDriver(null, createReqVO).setStatus(CommonStatusEnum.ENABLE.getStatus());
        // 插入司机
        driverMapper.insert(driver);
        return driver.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDriver(TmsDriverSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsDriverDO driver = validateDriverExists(updateReqVO.getId());
        // 1.2 校验并归一化数据
        TmsDriverDO updateObj = buildSaveDriver(updateReqVO.getId(), updateReqVO);
        // 1.3 校验运输中不能修改归属
        if (ObjUtil.notEqual(driver.getCarrierId(), updateObj.getCarrierId())) {
            validateDriverNotRunning(driver.getId());
        }

        // 2. 更新司机
        driverMapper.updateForSave(updateObj);
    }

    /**
     * 校验保存数据，并归一化身份证号、归属
     *
     * @param id 编号，新增时为空
     * @param reqVO 保存信息
     * @return 司机
     */
    private TmsDriverDO buildSaveDriver(Long id, TmsDriverSaveReqVO reqVO) {
        TmsDriverDO driver = BeanUtils.toBean(reqVO, TmsDriverDO.class)
                .setIdCardNo(StrUtil.emptyToNull(StrUtil.trimToEmpty(reqVO.getIdCardNo()).toUpperCase()));
        // 1. 校验手机号、身份证号唯一
        TmsDriverDO sameMobileDriver = driverMapper.selectByMobile(driver.getMobile());
        if (sameMobileDriver != null && ObjUtil.notEqual(sameMobileDriver.getId(), id)) {
            throw exception(DRIVER_MOBILE_DUPLICATE, driver.getMobile());
        }
        if (driver.getIdCardNo() != null) {
            TmsDriverDO sameIdCardDriver = driverMapper.selectByIdCardNo(driver.getIdCardNo());
            if (sameIdCardDriver != null && ObjUtil.notEqual(sameIdCardDriver.getId(), id)) {
                throw exception(DRIVER_ID_CARD_NO_DUPLICATE);
            }
        }
        // 2. 校验归属：外协必须选择承运商，自有强制清空
        if (TmsOwnershipTypeEnum.OUTSOURCE.getType().equals(driver.getOwnershipType())) {
            if (driver.getCarrierId() == null) {
                throw exception(VEHICLE_CARRIER_REQUIRED);
            }
            carrierService.validateCarrierEnabled(driver.getCarrierId());
        } else {
            driver.setCarrierId(null);
        }
        // 3. 校验默认车辆：需要是归属一致的主车，多个司机可以默认同一辆车
        if (driver.getDefaultVehicleId() != null) {
            TmsVehicleDO vehicle = vehicleService.getVehicle(driver.getDefaultVehicleId());
            if (vehicle == null || CommonStatusEnum.isDisable(vehicle.getStatus())
                    || ObjUtil.notEqual(vehicle.getCarrierId(), driver.getCarrierId())
                    || ObjUtil.notEqual(vehicle.getVehicleCategory(), TmsVehicleCategoryEnum.MAIN.getCategory())) {
                throw exception(DRIVER_DEFAULT_VEHICLE_INVALID);
            }
        }
        return driver;
    }

    @VisibleForTesting
    void validateDriverNotRunning(Long id) {
        if (CollUtil.isNotEmpty(tripService.getRunningTripListByDriverId(id))) {
            throw exception(DRIVER_RUNNING_FORBIDDEN);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDriverStatus(Long id, Integer status) {
        // 1.1 校验存在
        TmsDriverDO driver = validateDriverExists(id);
        // 1.2 校验运输中不能停用
        if (CommonStatusEnum.isEnable(driver.getStatus()) && CommonStatusEnum.isDisable(status)) {
            validateDriverNotRunning(id);
        }

        // 2. 更新状态
        TmsDriverDO updateObj = new TmsDriverDO().setId(id).setStatus(status);
        driverMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDriver(Long id) {
        // 1.1 校验存在
        validateDriverExists(id);
        // 1.2 校验未被使用
        if (tripService.getTripCountByDriverId(id) > 0) {
            throw exception(DRIVER_DELETE_FAIL_USED, "派车单");
        }
        if (partyUserService.getPartyUserCount(TmsPartyTypeEnum.DRIVER.getType(), id) > 0) {
            throw exception(DRIVER_DELETE_FAIL_USED, "App 账号");
        }
        if (feeService.getFeeCountByParty(TmsPartyTypeEnum.DRIVER.getType(), id) > 0) {
            throw exception(DRIVER_DELETE_FAIL_USED, "费用");
        }

        // 2.1 删除司机
        driverMapper.deleteById(id);
        // 2.2 删除证照
        certService.deleteCertListByOwner(TmsCertOwnerTypeEnum.DRIVER.getType(), id);
    }

    @VisibleForTesting
    TmsDriverDO validateDriverExists(Long id) {
        TmsDriverDO driver = driverMapper.selectById(id);
        if (driver == null) {
            throw exception(DRIVER_NOT_EXISTS);
        }
        return driver;
    }

    @Override
    public TmsDriverDO getDriver(Long id) {
        return driverMapper.selectById(id);
    }

    @Override
    public PageResult<TmsDriverDO> getDriverPage(TmsDriverPageReqVO pageReqVO) {
        return driverMapper.selectPage(pageReqVO);
    }

    @Override
    public List<TmsDriverDO> getSimpleDriverList(Integer status, Integer ownershipType, Long carrierId) {
        return driverMapper.selectListByStatus(status, ownershipType, carrierId);
    }

    @Override
    public List<TmsDriverDO> getDriverList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return driverMapper.selectByIds(ids);
    }

    @Override
    public List<TmsDriverDO> getDriverListByCarrierIds(Collection<Long> carrierIds) {
        return driverMapper.selectListByCarrierIds(carrierIds);
    }

    @Override
    public Long getDriverCountByDefaultVehicleId(Long vehicleId) {
        return driverMapper.selectCountByDefaultVehicleId(vehicleId);
    }

}
