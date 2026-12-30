package cn.iocoder.yudao.module.tms.service.md.carrier;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.carrier.TmsCarrierMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 承运商 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsCarrierServiceImpl implements TmsCarrierService {

    @Resource
    private TmsCarrierMapper carrierMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsCertService certService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsVehicleService vehicleService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsDriverService driverService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsTripService tripService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsFeeService feeService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsPriceAgreementService priceAgreementService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCarrier(TmsCarrierSaveReqVO createReqVO) {
        // 1.1 校验名称唯一
        validateCarrierNameUnique(null, createReqVO.getName());
        // 1.2 校验税号唯一
        // TODO DONE @AI：目前项目里，默认使用 isEmpty 居多，前后端都是，如果是这样的话，我们要不要使用 isNotBlank？还是 isEmpty 足够，不用过度了；isEmpty 足够，TMS 各模块已统一改为 isEmpty / isNotEmpty / emptyToDefault
        String taxNo = StrUtil.isNotEmpty(createReqVO.getTaxNo()) ? createReqVO.getTaxNo().toUpperCase() : null;
        validateCarrierTaxNoUnique(null, taxNo);
        // 1.3 生成编码，并校验唯一
        String code = createReqVO.getCode();
        if (StrUtil.isEmpty(code)) {
            code = noRedisDAO.generate(TmsNoRedisDAO.CARRIER_NO_PREFIX);
        }
        validateCarrierCodeUnique(null, code);

        // 2. 插入承运商
        TmsCarrierDO carrier = BeanUtils.toBean(createReqVO, TmsCarrierDO.class)
                .setCode(code).setTaxNo(taxNo).setStatus(CommonStatusEnum.ENABLE.getStatus());
        clearAccountPeriodDaysIfNotMonthly(carrier);
        carrierMapper.insert(carrier);
        return carrier.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCarrier(TmsCarrierSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsCarrierDO carrier = validateCarrierExists(updateReqVO.getId());
        // 1.2 校验名称唯一
        validateCarrierNameUnique(updateReqVO.getId(), updateReqVO.getName());
        // 1.3 校验税号唯一
        String taxNo = StrUtil.isNotEmpty(updateReqVO.getTaxNo()) ? updateReqVO.getTaxNo().toUpperCase() : null;
        validateCarrierTaxNoUnique(updateReqVO.getId(), taxNo);
        // 1.4 校验编码唯一，未传时沿用原编码
        // TODO DONE @AI：每个校验，是不是独立一个 1.2 1.3 这样噢？agents md 里加下？；是，每个独立校验已各占一个 1.x 编号，AGENTS.md 已补充该规则
        String code = StrUtil.emptyToDefault(updateReqVO.getCode(), carrier.getCode());
        validateCarrierCodeUnique(updateReqVO.getId(), code);

        // 2. 更新承运商
        TmsCarrierDO updateObj = BeanUtils.toBean(updateReqVO, TmsCarrierDO.class)
                .setCode(code).setTaxNo(taxNo);
        clearAccountPeriodDaysIfNotMonthly(updateObj);
        carrierMapper.updateForSave(updateObj);
    }

    /**
     * 非月结时，账期天数清零
     *
     * @param carrier 承运商
     */
    private void clearAccountPeriodDaysIfNotMonthly(TmsCarrierDO carrier) {
        if (ObjUtil.notEqual(carrier.getSettlementMethod(), TmsSettlementMethodEnum.MONTHLY.getMethod())) {
            carrier.setAccountPeriodDays(0);
        }
    }

    /**
     * 校验承运商名称唯一，停用的承运商仍占用名称
     *
     * @param id 编号，新增时为空
     * @param name 名称
     */
    @VisibleForTesting
    void validateCarrierNameUnique(Long id, String name) {
        TmsCarrierDO carrier = carrierMapper.selectByName(name);
        if (carrier != null && ObjUtil.notEqual(carrier.getId(), id)) {
            throw exception(CARRIER_NAME_DUPLICATE, name);
        }
    }

    /**
     * 校验承运商统一社会信用代码唯一
     *
     * @param id 编号，新增时为空
     * @param taxNo 统一社会信用代码，可为空
     */
    @VisibleForTesting
    void validateCarrierTaxNoUnique(Long id, String taxNo) {
        if (StrUtil.isEmpty(taxNo)) {
            return;
        }
        TmsCarrierDO carrier = carrierMapper.selectByTaxNo(taxNo);
        if (carrier != null && ObjUtil.notEqual(carrier.getId(), id)) {
            throw exception(CARRIER_TAX_NO_DUPLICATE, taxNo);
        }
    }

    /**
     * 校验承运商编码唯一
     *
     * @param id 编号，新增时为空
     * @param code 编码
     */
    @VisibleForTesting
    void validateCarrierCodeUnique(Long id, String code) {
        TmsCarrierDO carrier = carrierMapper.selectByCode(code);
        if (carrier != null && ObjUtil.notEqual(carrier.getId(), id)) {
            throw exception(CARRIER_CODE_DUPLICATE, code);
        }
    }

    @Override
    public void updateCarrierStatus(Long id, Integer status) {
        // 校验存在
        validateCarrierExists(id);
        // 更新状态，名下车辆、司机的状态不变，派车时统一校验
        TmsCarrierDO updateObj = new TmsCarrierDO().setId(id).setStatus(status);
        carrierMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCarrier(Long id) {
        // 1.1 校验存在
        validateCarrierExists(id);
        // 1.2 校验未被使用
        Set<Long> ids = Collections.singleton(id);
        if (CollUtil.isNotEmpty(vehicleService.getVehicleListByCarrierIds(ids))) {
            throw exception(CARRIER_DELETE_FAIL_VEHICLE_EXISTS);
        }
        if (CollUtil.isNotEmpty(driverService.getDriverListByCarrierIds(ids))) {
            throw exception(CARRIER_DELETE_FAIL_DRIVER_EXISTS);
        }
        if (tripService.getTripCountByCarrierId(id) > 0) {
            throw exception(CARRIER_DELETE_FAIL_TRIP_EXISTS);
        }
        if (priceAgreementService.getPriceAgreementCount(TmsFeeDirectionEnum.PAYABLE.getDirection(), id) > 0) {
            throw exception(CARRIER_DELETE_FAIL_AGREEMENT_EXISTS);
        }
        if (feeService.getFeeCountByParty(TmsPartyTypeEnum.CARRIER.getType(), id) > 0) {
            throw exception(CARRIER_DELETE_FAIL_FEE_EXISTS);
        }

        // 2.1 删除承运商
        carrierMapper.deleteById(id);
        // 2.2 删除证照
        certService.deleteCertListByOwner(TmsCertOwnerTypeEnum.CARRIER.getType(), id);
    }

    @Override
    public TmsCarrierDO validateCarrierExists(Long id) {
        TmsCarrierDO carrier = carrierMapper.selectById(id);
        if (carrier == null) {
            throw exception(CARRIER_NOT_EXISTS);
        }
        return carrier;
    }

    @Override
    public TmsCarrierDO validateCarrierEnabled(Long id) {
        TmsCarrierDO carrier = validateCarrierExists(id);
        if (CommonStatusEnum.isDisable(carrier.getStatus())) {
            throw exception(CARRIER_NOT_ENABLE, carrier.getName());
        }
        return carrier;
    }

    @Override
    public TmsCarrierDO getCarrier(Long id) {
        return carrierMapper.selectById(id);
    }

    @Override
    public PageResult<TmsCarrierDO> getCarrierPage(TmsCarrierPageReqVO pageReqVO) {
        return carrierMapper.selectPage(pageReqVO);
    }

    @Override
    public List<TmsCarrierDO> getSimpleCarrierList(Integer status) {
        return carrierMapper.selectListByStatus(status);
    }

    @Override
    public List<TmsCarrierDO> getCarrierList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return carrierMapper.selectByIds(ids);
    }

}
