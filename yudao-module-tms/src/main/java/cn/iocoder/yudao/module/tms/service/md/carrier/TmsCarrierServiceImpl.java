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
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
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
        // 1. 校验并归一化数据
        TmsCarrierDO carrier = buildSaveCarrier(null, createReqVO).setStatus(CommonStatusEnum.ENABLE.getStatus());
        if (StrUtil.isEmpty(carrier.getCode())) {
            carrier.setCode(noRedisDAO.generate(TmsNoRedisDAO.CARRIER_NO_PREFIX));
        }
        validateCarrierCodeUnique(null, carrier.getCode());

        // 2. 插入承运商
        carrierMapper.insert(carrier);
        return carrier.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCarrier(TmsCarrierSaveReqVO updateReqVO) {
        // 1.1 校验存在
        TmsCarrierDO oldCarrier = validateCarrierExists(updateReqVO.getId());
        // 1.2 校验并归一化数据
        TmsCarrierDO updateObj = buildSaveCarrier(updateReqVO.getId(), updateReqVO);
        if (StrUtil.isEmpty(updateObj.getCode())) {
            updateObj.setCode(oldCarrier.getCode());
        }
        validateCarrierCodeUnique(updateReqVO.getId(), updateObj.getCode());

        // 2. 更新承运商
        carrierMapper.updateForSave(updateObj);
    }

    /**
     * 校验保存数据，并归一化名称、税号、账期
     *
     * @param id 编号，新增时为空
     * @param reqVO 保存信息
     * @return 承运商
     */
    private TmsCarrierDO buildSaveCarrier(Long id, TmsCarrierSaveReqVO reqVO) {
        TmsCarrierDO carrier = BeanUtils.toBean(reqVO, TmsCarrierDO.class)
                .setName(StrUtil.trim(reqVO.getName())).setCode(StrUtil.trim(reqVO.getCode()))
                .setTaxNo(StrUtil.emptyToNull(StrUtil.trimToEmpty(reqVO.getTaxNo()).toUpperCase()));
        // 1. 校验名称、税号唯一
        TmsCarrierDO sameNameCarrier = carrierMapper.selectByName(carrier.getName());
        if (sameNameCarrier != null && ObjUtil.notEqual(sameNameCarrier.getId(), id)) {
            throw exception(CARRIER_NAME_DUPLICATE, carrier.getName());
        }
        if (carrier.getTaxNo() != null) {
            TmsCarrierDO sameTaxNoCarrier = carrierMapper.selectByTaxNo(carrier.getTaxNo());
            if (sameTaxNoCarrier != null && ObjUtil.notEqual(sameTaxNoCarrier.getId(), id)) {
                throw exception(CARRIER_TAX_NO_DUPLICATE, carrier.getTaxNo());
            }
        }
        // 2. 非月结时，账期强制为 0
        carrier.setAccountPeriodDays(TmsCustomerServiceImpl.normalizeAccountPeriodDays(
                reqVO.getSettlementMethod(), reqVO.getAccountPeriodDays()));
        // 3. 校验收款信息
        validateBank(carrier);
        return carrier;
    }

    /**
     * 校验收款三项同时填写或同时为空
     *
     * @param carrier 承运商
     */
    @VisibleForTesting
    void validateBank(TmsCarrierDO carrier) {
        carrier.setBankAccountName(StrUtil.trimToNull(carrier.getBankAccountName()))
                .setBankName(StrUtil.trimToNull(carrier.getBankName()))
                .setBankAccount(StrUtil.emptyToNull(carrier.getBankAccount()));
        boolean allEmpty = StrUtil.isAllEmpty(carrier.getBankAccountName(), carrier.getBankName(),
                carrier.getBankAccount());
        if (!allEmpty && StrUtil.hasEmpty(carrier.getBankAccountName(), carrier.getBankName(),
                carrier.getBankAccount())) {
            throw exception(CARRIER_BANK_INCOMPLETE);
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
            throw exception(CARRIER_DELETE_FAIL_USED, "车辆");
        }
        if (CollUtil.isNotEmpty(driverService.getDriverListByCarrierIds(ids))) {
            throw exception(CARRIER_DELETE_FAIL_USED, "司机");
        }
        if (tripService.getTripCountByCarrierId(id) > 0) {
            throw exception(CARRIER_DELETE_FAIL_USED, "派车单");
        }
        if (priceAgreementService.getPriceAgreementCount(TmsFeeDirectionEnum.PAYABLE.getDirection(), id) > 0) {
            throw exception(CARRIER_DELETE_FAIL_USED, "价格协议");
        }
        if (feeService.getFeeCountByParty(TmsPartyTypeEnum.CARRIER.getType(), id) > 0) {
            throw exception(CARRIER_DELETE_FAIL_USED, "费用");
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
