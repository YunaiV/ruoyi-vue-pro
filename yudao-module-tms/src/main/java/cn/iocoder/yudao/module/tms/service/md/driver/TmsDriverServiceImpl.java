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
        // 1. 校验保存数据
        String idCardNo = StrUtil.isNotEmpty(createReqVO.getIdCardNo()) ? createReqVO.getIdCardNo().toUpperCase() : null;
        validateDriverSaveData(null, createReqVO, idCardNo);

        // 2. 插入司机
        TmsDriverDO driver = BeanUtils.toBean(createReqVO, TmsDriverDO.class)
                .setIdCardNo(idCardNo).setCarrierId(calculateCarrierId(createReqVO))
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        driverMapper.insert(driver);
        return driver.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDriver(TmsDriverSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsDriverDO driver = validateDriverExists(updateReqVO.getId());
        // 1.2 校验保存数据
        String idCardNo = StrUtil.isNotEmpty(updateReqVO.getIdCardNo()) ? updateReqVO.getIdCardNo().toUpperCase() : null;
        validateDriverSaveData(updateReqVO.getId(), updateReqVO, idCardNo);
        // 1.3 校验运输中不能修改归属
        Long carrierId = calculateCarrierId(updateReqVO);
        if (ObjUtil.notEqual(driver.getCarrierId(), carrierId)) {
            validateDriverNotRunning(driver.getId());
        }

        // 2. 更新司机
        TmsDriverDO updateObj = BeanUtils.toBean(updateReqVO, TmsDriverDO.class)
                .setIdCardNo(idCardNo).setCarrierId(carrierId);
        driverMapper.updateForSave(updateObj);
    }

    /**
     * 计算承运商编号，自有司机不关联承运商
     *
     * @param reqVO 保存信息
     * @return 承运商编号，自有时为空
     */
    private Long calculateCarrierId(TmsDriverSaveReqVO reqVO) {
        return TmsOwnershipTypeEnum.OUTSOURCE.getType().equals(reqVO.getOwnershipType()) ? reqVO.getCarrierId() : null;
    }

    @VisibleForTesting
    void validateDriverSaveData(Long id, TmsDriverSaveReqVO reqVO, String idCardNo) {
        // 1. 校验手机号唯一
        validateDriverMobileUnique(id, reqVO.getMobile());
        // 2. 校验身份证号唯一
        validateDriverIdCardNoUnique(id, idCardNo);
        // 3. 校验归属承运商
        if (TmsOwnershipTypeEnum.OUTSOURCE.getType().equals(reqVO.getOwnershipType())) {
            carrierService.validateCarrierEnabled(reqVO.getCarrierId());
        }
        // 4. 校验默认车辆
        validateDriverDefaultVehicle(reqVO.getDefaultVehicleId(), calculateCarrierId(reqVO));
    }

    /**
     * 校验司机手机号唯一
     *
     * @param id 编号，新增时为空
     * @param mobile 手机号
     */
    @VisibleForTesting
    void validateDriverMobileUnique(Long id, String mobile) {
        TmsDriverDO driver = driverMapper.selectByMobile(mobile);
        if (driver != null && ObjUtil.notEqual(driver.getId(), id)) {
            throw exception(DRIVER_MOBILE_DUPLICATE, mobile);
        }
    }

    /**
     * 校验司机身份证号唯一
     *
     * @param id 编号，新增时为空
     * @param idCardNo 身份证号，可为空
     */
    @VisibleForTesting
    void validateDriverIdCardNoUnique(Long id, String idCardNo) {
        if (StrUtil.isEmpty(idCardNo)) {
            return;
        }
        TmsDriverDO driver = driverMapper.selectByIdCardNo(idCardNo);
        if (driver != null && ObjUtil.notEqual(driver.getId(), id)) {
            throw exception(DRIVER_ID_CARD_NO_DUPLICATE);
        }
    }

    /**
     * 校验默认车辆：需要是归属一致、已启用的主车，多个司机可以默认同一辆车
     *
     * @param defaultVehicleId 默认车辆编号，可为空
     * @param carrierId 司机的承运商编号，自有时为空
     */
    @VisibleForTesting
    void validateDriverDefaultVehicle(Long defaultVehicleId, Long carrierId) {
        if (defaultVehicleId == null) {
            return;
        }
        TmsVehicleDO vehicle = vehicleService.validateVehicleExists(defaultVehicleId);
        if (CommonStatusEnum.isDisable(vehicle.getStatus())
                || ObjUtil.notEqual(vehicle.getCarrierId(), carrierId)
                || ObjUtil.notEqual(vehicle.getVehicleCategory(), TmsVehicleCategoryEnum.MAIN.getCategory())) {
            throw exception(DRIVER_DEFAULT_VEHICLE_INVALID);
        }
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
            throw exception(DRIVER_DELETE_FAIL_TRIP_EXISTS);
        }
        if (partyUserService.getPartyUserCount(TmsPartyTypeEnum.DRIVER.getType(), id) > 0) {
            throw exception(DRIVER_DELETE_FAIL_PARTY_USER_EXISTS);
        }
        if (feeService.getFeeCountByParty(TmsPartyTypeEnum.DRIVER.getType(), id) > 0) {
            throw exception(DRIVER_DELETE_FAIL_FEE_EXISTS);
        }

        // 2.1 删除司机
        driverMapper.deleteById(id);
        // 2.2 删除证照
        certService.deleteCertListByOwner(TmsCertOwnerTypeEnum.DRIVER.getType(), id);
    }

    @Override
    public TmsDriverDO validateDriverExists(Long id) {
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
        if (CollUtil.isEmpty(carrierIds)) {
            return Collections.emptyList();
        }
        return driverMapper.selectListByCarrierIds(carrierIds);
    }

    @Override
    public Long getDriverCountByDefaultVehicleId(Long vehicleId) {
        return driverMapper.selectCountByDefaultVehicleId(vehicleId);
    }

}
