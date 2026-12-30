package cn.iocoder.yudao.module.tms.service.finance.fee;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeSummaryRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCustomerCreditRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.util.TmsFeeUtils;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 费用流水 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsFeeServiceImpl implements TmsFeeService {

    @Resource
    private TmsFeeMapper feeMapper;

    @Resource
    private TmsCustomerService customerService;
    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsDriverService driverService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsPriceAgreementService priceAgreementService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsStatementService statementService;

    // ==================== 人工费用 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createFee(TmsFeeCreateReqVO createReqVO) {
        // 1.1 校验归属的订单
        TmsOrderDO order = createReqVO.getOrderId() != null
                ? validateFeeOrder(createReqVO.getOrderId(), createReqVO.getFeeType()) : null;
        // 1.2 校验归属的派车单，并锁定
        TmsTripDO trip = createReqVO.getTripId() != null ? lockFeeTrip(createReqVO.getTripId()) : null;
        // 1.3 校验干线应付协议
        TmsPriceCalculateRespVO price = createReqVO.getPriceAgreementId() != null
                ? validateFeeAgreement(trip, createReqVO.getPriceAgreementId(), createReqVO.getAmount()) : null;

        // 2.1 插入费用
        TmsFeeDO fee = BeanUtils.toBean(createReqVO, TmsFeeDO.class)
                .setSourceType(TmsFeeSourceTypeEnum.MANUAL.getType());
        if (TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(fee.getDirection())) {
            fee.setPartyType(TmsPartyTypeEnum.CUSTOMER.getType()).setPartyId(order.getCustomerId());
        } else if (trip != null) {
            fillTripParty(fee, trip);
        }
        if (price != null) {
            fee.setSourceType(TmsFeeSourceTypeEnum.TRIP.getType()).setSourceId(trip.getId())
                    .setPriceAgreementItemId(price.getItemId()).setUnitPrice(price.getUnitPrice());
        }
        insertFee(fee);
        // 2.2 更新派车单的协议
        if (price != null) {
            tripService.updateTripPriceAgreementId(trip.getId(), createReqVO.getPriceAgreementId());
        }
        return fee.getId();
    }

    @VisibleForTesting
    TmsOrderDO validateFeeOrder(Long orderId, Integer feeType) {
        TmsOrderDO order = orderService.validateOrderExists(orderId);
        // 已取消的订单，只能录入取消费、放空费
        if (TmsOrderStatusEnum.CANCELED.getStatus().equals(order.getStatus()) && ObjectUtils.notEqualsAny(
                feeType, TmsFeeTypeEnum.CANCEL.getType(), TmsFeeTypeEnum.EMPTY_RUN.getType())) {
            throw exception(FEE_TARGET_CANCELED);
        }
        return order;
    }

    private TmsTripDO lockFeeTrip(Long tripId) {
        TmsTripDO trip = tripService.lockTrip(tripId);
        if (TmsTripStatusEnum.CANCELED.getStatus().equals(trip.getStatus())) {
            throw exception(FEE_TARGET_CANCELED);
        }
        return trip;
    }

    /**
     * 校验按应付协议补录的干线运费；每个派车单只能有一笔干线运费
     *
     * @param trip 派车单
     * @param priceAgreementId 价格协议编号
     * @param amount 费用金额，单位：分
     * @return 协议价
     */
    @VisibleForTesting
    TmsPriceCalculateRespVO validateFeeAgreement(TmsTripDO trip, Long priceAgreementId, Long amount) {
        // 1. 校验没有干线运费，避免重复应付
        List<TmsFeeDO> sharedFees = feeMapper.selectSharedListByTripIds(Collections.singleton(trip.getId()));
        if (anyMatch(sharedFees,
                item -> TmsFeeTypeEnum.FREIGHT.getType().equals(item.getFeeType()))) {
            throw exception(FEE_TRIP_FREIGHT_EXISTS);
        }
        // 2. 校验协议属于本车承运商，并且在有效期内
        priceAgreementService.validateTripAgreement(priceAgreementId, trip.getCarrierId(),
                trip.getPlanDepartTime().toLocalDate());
        // 3. 校验金额与协议价一致
        return validateTripPrice(trip, priceAgreementId, amount);
    }

    private void fillTripParty(TmsFeeDO fee, TmsTripDO trip) {
        if (fee.getPartyType() != null && fee.getPartyId() != null) {
            return;
        }
        boolean outsource = trip.getCarrierId() != null;
        fee.setPartyType(outsource ? TmsPartyTypeEnum.CARRIER.getType() : TmsPartyTypeEnum.DRIVER.getType())
                .setPartyId(outsource ? trip.getCarrierId() : trip.getDriverId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void updateFee(TmsFeeUpdateReqVO updateReqVO) {
        // 1.1 校验费用可编辑
        TmsFeeDO fee = validateEditableFee(updateReqVO.getId());
        // 1.2 车次共享应付，锁定派车单
        if (TmsFeeUtils.isSharedFee(fee)) {
            tripService.lockTrip(fee.getTripId());
        }

        // 2. 更新费用；归属、往来方不能修改
        TmsFeeDO updateObj = new TmsFeeDO().setId(fee.getId()).setFeeType(updateReqVO.getFeeType())
                .setAmount(updateReqVO.getAmount()).setOccurTime(updateReqVO.getOccurTime())
                .setVoucherUrls(ObjUtil.defaultIfNull(updateReqVO.getVoucherUrls(), Collections.emptyList()))
                .setRemark(updateReqVO.getRemark())
                .setNeedReceiptStatus(isNeedReceipt(fee.setFeeType(updateReqVO.getFeeType())));
        updateUnbilledFee(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_FEE_TYPE, subType = TMS_FEE_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = TMS_FEE_DELETE_SUCCESS)
    public void deleteFee(Long id) {
        // 1.1 校验费用可编辑
        TmsFeeDO fee = validateEditableFee(id);
        // 1.2 车次共享应付，锁定派车单
        if (TmsFeeUtils.isSharedFee(fee)) {
            tripService.lockTrip(fee.getTripId());
        }

        // 2. 删除费用
        deleteUnbilledFee(id);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("fee", fee);
    }

    @VisibleForTesting
    TmsFeeDO validateEditableFee(Long id) {
        TmsFeeDO fee = validateFeeExists(id);
        // 订单运费、异常定责、大宗回单的费用，需要通过来源单据处理
        if (ObjectUtils.notEqualsAny(fee.getSourceType(), TmsFeeSourceTypeEnum.MANUAL.getType(),
                TmsFeeSourceTypeEnum.TRIP.getType())) {
            throw exception(FEE_UPDATE_FAIL_SOURCE);
        }
        if (fee.getStatementId() != null) {
            throw exception(FEE_BILLED);
        }
        return fee;
    }

    // ==================== 系统费用 ====================

    /**
     * 插入费用，并填充往来方名称、回单限制、发生时间
     *
     * @param fee 费用
     */
    private void insertFee(TmsFeeDO fee) {
        // 1. 填充默认值
        if (fee.getPartyId() != null) {
            fee.setPartyName(getPartyName(fee.getPartyType(), fee.getPartyId()));
        }
        fee.setNeedReceiptStatus(isNeedReceipt(fee))
                .setOccurTime(ObjUtil.defaultIfNull(fee.getOccurTime(), LocalDateTime.now()));
        // 2. 插入费用
        feeMapper.insert(fee);
        // 3. 已有核销的订单新增应收后，需要重新计算结算状态
        refreshOrderSettlementStatus(fee);
    }

    private void refreshOrderSettlementStatus(TmsFeeDO fee) {
        if (TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(fee.getDirection()) && fee.getOrderId() != null) {
            statementService.refreshOrderSettlementStatus(Collections.singleton(fee.getOrderId()));
        }
    }

    /**
     * 判断费用是否需要回单核收后才能入账：月结、回单付需要；预付、放空、取消、异常定责不需要
     *
     * @param fee 费用
     * @return 是否需要
     */
    private boolean isNeedReceipt(TmsFeeDO fee) {
        if (TmsFeeTypeEnum.RECEIPT_FREE_TYPES.contains(fee.getFeeType())
                || TmsFeeSourceTypeEnum.EXCEPTION.getType().equals(fee.getSourceType())) {
            return false;
        }
        Integer settlementMethod = null;
        if (TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(fee.getDirection())) {
            settlementMethod = orderService.validateOrderExists(fee.getOrderId()).getSettlementMethod();
        } else if (TmsPartyTypeEnum.CARRIER.getType().equals(fee.getPartyType())) {
            settlementMethod = carrierService.validateCarrierExists(fee.getPartyId()).getSettlementMethod();
        }
        return ObjectUtils.equalsAny(settlementMethod, TmsSettlementMethodEnum.MONTHLY.getMethod(),
                TmsSettlementMethodEnum.RECEIPT.getMethod());
    }

    @Override
    public void saveOrderFreightFee(TmsOrderDO order) {
        // 1.1 大宗订单在回单核收时，按车生成应收；运费为 0 时，不生成应收
        if (TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode()) || order.getReceivableAmount() == 0) {
            deleteOrderFreightFee(order.getId());
            return;
        }
        // 1.2 构建费用；金额与协议价一致时，记录协议明细快照
        TmsFeeDO fee = new TmsFeeDO().setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .setOrderId(order.getId()).setPartyType(TmsPartyTypeEnum.CUSTOMER.getType())
                .setPartyId(order.getCustomerId()).setFeeType(TmsFeeTypeEnum.FREIGHT.getType())
                .setSourceType(TmsFeeSourceTypeEnum.ORDER.getType()).setSourceId(order.getId())
                .setAmount(order.getReceivableAmount());
        TmsPriceCalculateRespVO price = getOrderAgreementPrice(order);
        if (price != null && price.getPrice().equals(order.getReceivableAmount())) {
            fee.setPriceAgreementItemId(price.getItemId()).setUnitPrice(price.getUnitPrice());
        }

        // 2.1 情况一：新增
        TmsFeeDO oldFee = getOrderFreightFee(order.getId());
        if (oldFee == null) {
            insertFee(fee);
            return;
        }
        // 2.2 情况二：更新；已入账时，不能修改金额、货主
        boolean changed = ObjUtil.notEqual(oldFee.getAmount(), fee.getAmount())
                || ObjUtil.notEqual(oldFee.getPartyId(), fee.getPartyId());
        if (oldFee.getStatementId() != null) {
            if (changed) {
                throw exception(ORDER_FEE_BILLED);
            }
            return;
        }
        fee.setId(oldFee.getId()).setPartyName(getPartyName(fee.getPartyType(), fee.getPartyId()))
                .setNeedReceiptStatus(isNeedReceipt(fee));
        int updateCount = feeMapper.updateUnbilledFreightById(fee);
        if (updateCount == 0) {
            throw exception(ORDER_FEE_BILLED);
        }
    }

    private TmsPriceCalculateRespVO getOrderAgreementPrice(TmsOrderDO order) {
        if (order.getPriceAgreementId() == null) {
            return null;
        }
        TmsPriceCalculateReqVO reqVO = new TmsPriceCalculateReqVO().setStartAreaId(order.getSenderAreaId())
                .setEndAreaId(order.getReceiverAreaId()).setGoodsType(order.getGoodsType())
                .setVehicleType(order.getRequireVehicleType()).setWeight(order.getPlannedWeight())
                .setVolume(order.getPlannedVolume()).setCount(order.getPlannedCount());
        return priceAgreementService.calculatePriceByAgreementId(order.getPriceAgreementId(), reqVO);
    }

    private TmsFeeDO getOrderFreightFee(Long orderId) {
        List<TmsFeeDO> fees = feeMapper.selectListByOrderIdAndSourceType(orderId,
                TmsFeeSourceTypeEnum.ORDER.getType());
        return CollUtil.getFirst(fees);
    }

    @Override
    public void deleteOrderFreightFee(Long orderId) {
        // 1. 没有应收运费时，无需删除
        TmsFeeDO fee = getOrderFreightFee(orderId);
        if (fee == null) {
            return;
        }

        // 2.1 删除费用；已入账时报错
        int deleteCount = feeMapper.deleteUnbilledById(fee.getId());
        if (deleteCount == 0) {
            throw exception(ORDER_FEE_BILLED);
        }
        // 2.2 重新计算结算状态
        refreshOrderSettlementStatus(fee);
    }

    @Override
    public void deleteFeeListByOrderId(Long orderId) {
        List<TmsFeeDO> fees = feeMapper.selectListByOrderIds(Collections.singleton(orderId), null);
        fees.forEach(fee -> {
            int deleteCount = feeMapper.deleteUnbilledById(fee.getId());
            if (deleteCount == 0) {
                throw exception(ORDER_DELETE_FAIL_FEE_BILLED);
            }
        });
    }

    @Override
    public Long createTripFreightFee(TmsTripDO trip, Long amount) {
        // 1. 采用协议价时，校验金额与协议价一致
        TmsPriceCalculateRespVO price = trip.getPriceAgreementId() != null
                ? validateTripPrice(trip, trip.getPriceAgreementId(), amount) : null;

        // 2. 插入费用
        TmsFeeDO fee = new TmsFeeDO().setDirection(TmsFeeDirectionEnum.PAYABLE.getDirection())
                .setTripId(trip.getId()).setFeeType(TmsFeeTypeEnum.FREIGHT.getType())
                .setSourceType(TmsFeeSourceTypeEnum.TRIP.getType()).setSourceId(trip.getId()).setAmount(amount);
        if (price != null) {
            fee.setPriceAgreementItemId(price.getItemId()).setUnitPrice(price.getUnitPrice());
        }
        fillTripParty(fee, trip);
        insertFee(fee);
        return fee.getId();
    }

    @Override
    public void deleteFeeListByTripId(Long tripId) {
        // 1. 查询车次共享应付；异常定责的费用，需要通过异常单处理
        List<TmsFeeDO> sharedFees = feeMapper.selectSharedListByTripIds(Collections.singleton(tripId));
        List<TmsFeeDO> fees = filterList(sharedFees,
                fee -> ObjUtil.notEqual(fee.getSourceType(), TmsFeeSourceTypeEnum.EXCEPTION.getType()));

        // 2. 删除费用；已入账时报错
        fees.forEach(fee -> {
            int deleteCount = feeMapper.deleteUnbilledById(fee.getId());
            if (deleteCount == 0) {
                throw exception(TRIP_CANCEL_FAIL_BILLED);
            }
        });
    }

    @Override
    public Long createBulkReceiptFee(TmsOrderDO order, TmsTripDO trip, BigDecimal receiveWeight, Long receiptId) {
        // 1. 没有报价时，不能按实收净重折算
        if (order.getReceivableAmount() == 0) {
            throw exception(RECEIPT_BULK_PRICE_REQUIRED, order.getNo());
        }
        // 2. 按实收净重占原计划重量的比例，折算订单报价
        long amount = BigDecimal.valueOf(order.getReceivableAmount()).multiply(receiveWeight)
                .divide(order.getPlannedWeight(), 0, RoundingMode.HALF_UP).longValueExact();
        if (amount == 0) {
            return null; // 实收为 0，不生成应收
        }
        TmsFeeDO fee = new TmsFeeDO().setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .setOrderId(order.getId()).setTripId(trip.getId())
                .setPartyType(TmsPartyTypeEnum.CUSTOMER.getType()).setPartyId(order.getCustomerId())
                .setFeeType(TmsFeeTypeEnum.FREIGHT.getType()).setSourceType(TmsFeeSourceTypeEnum.RECEIPT.getType())
                .setSourceId(receiptId).setAmount(amount)
                .setRemark(StrUtil.format("实收净重 {} 吨", receiveWeight.toPlainString()));
        insertFee(fee);
        return fee.getId();
    }

    @Override
    public void deleteBulkReceiptFee(Long orderId, Long tripId) {
        // 1. 查询该车次的回单应收
        List<TmsFeeDO> receiptFees = feeMapper.selectListByOrderIdAndSourceType(orderId,
                TmsFeeSourceTypeEnum.RECEIPT.getType());
        List<TmsFeeDO> fees = filterList(receiptFees, fee -> tripId.equals(fee.getTripId()));

        // 2. 删除费用，并重新计算结算状态；已入账时报错
        fees.forEach(fee -> {
            int deleteCount = feeMapper.deleteUnbilledById(fee.getId());
            if (deleteCount == 0) {
                throw exception(RECEIPT_FEE_BILLED);
            }
            refreshOrderSettlementStatus(fee);
        });
    }

    @Override
    public Long createExceptionFee(TmsFeeDO fee) {
        fee.setSourceType(TmsFeeSourceTypeEnum.EXCEPTION.getType());
        insertFee(fee);
        return fee.getId();
    }

    @Override
    public void updateUnbilledFee(TmsFeeDO updateObj) {
        if (updateObj.getAmount() != null && updateObj.getAmount() == 0) {
            throw exception(FEE_AMOUNT_ZERO);
        }
        // 人工调整金额时清空原计价快照，改派仅修改收款方时保留
        boolean negotiated = updateObj.getAmount() != null && updateObj.getPriceAgreementItemId() == null
                && ObjUtil.notEqual(updateObj.getAmount(), validateFeeExists(updateObj.getId()).getAmount());
        int updateCount = negotiated ? feeMapper.updateUnbilledFreightById(updateObj)
                : feeMapper.updateUnbilledById(updateObj);
        if (updateCount == 0) {
            throw exception(FEE_BILLED);
        }
    }

    @Override
    public void deleteUnbilledFee(Long id) {
        TmsFeeDO fee = validateFeeExists(id);
        int deleteCount = feeMapper.deleteUnbilledById(id);
        if (deleteCount == 0) {
            throw exception(FEE_BILLED);
        }
        refreshOrderSettlementStatus(fee);
    }

    @Override
    public int updateFeeListStatementId(Collection<Long> ids, Long statementId) {
        return feeMapper.updateStatementIdByIdsIfAbsent(ids, statementId);
    }

    @Override
    public void updateFeeListStatementIdToNull(Collection<Long> ids, Long statementId) {
        feeMapper.updateStatementIdToNullByIdsAndStatementId(ids, statementId);
    }

    // ==================== 查询 ====================

    @Override
    public TmsFeeDO validateFeeExists(Long id) {
        TmsFeeDO fee = feeMapper.selectById(id);
        if (fee == null) {
            throw exception(FEE_NOT_EXISTS);
        }
        return fee;
    }

    @Override
    public TmsFeeDO getFee(Long id) {
        return feeMapper.selectById(id);
    }

    @Override
    public PageResult<TmsFeeDO> getFeePage(TmsFeePageReqVO pageReqVO) {
        // 按订单号、派车单号搜索时，没有匹配则直接返回空
        Set<Long> orderIds = orderService.getOrderIdsByNo(pageReqVO.getOrderNo());
        Set<Long> tripIds = tripService.getTripIdsByNo(pageReqVO.getTripNo());
        if ((orderIds != null && orderIds.isEmpty()) || (tripIds != null && tripIds.isEmpty())) {
            return PageResult.empty();
        }
        return feeMapper.selectPage(pageReqVO, orderIds, tripIds);
    }

    @Override
    public TmsFeeSummaryRespVO getFeeSummary(TmsFeePageReqVO reqVO) {
        Set<Long> orderIds = orderService.getOrderIdsByNo(reqVO.getOrderNo());
        Set<Long> tripIds = tripService.getTripIdsByNo(reqVO.getTripNo());
        if ((orderIds != null && orderIds.isEmpty()) || (tripIds != null && tripIds.isEmpty())) {
            return new TmsFeeSummaryRespVO().setCount(0L).setPositiveAmount(0L).setDeductAmount(0L).setNetAmount(0L);
        }
        return feeMapper.selectSummary(reqVO, orderIds, tripIds);
    }

    @Override
    public List<TmsFeeDO> getFeeList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return feeMapper.selectByIds(ids);
    }

    @Override
    public List<TmsFeeDO> getFeeListByExceptionIds(Collection<Long> exceptionIds) {
        return feeMapper.selectListBySource(TmsFeeSourceTypeEnum.EXCEPTION.getType(), exceptionIds);
    }

    @Override
    public List<TmsFeeDO> getUnbilledFeeList(Integer direction, Integer partyType, Long partyId,
                                             LocalDateTime endTime) {
        return feeMapper.selectUnbilledList(direction, partyType, partyId, endTime);
    }

    @Override
    public List<TmsFeeDO> getSharedFeeListByTripIds(Collection<Long> tripIds) {
        if (CollUtil.isEmpty(tripIds)) {
            return Collections.emptyList();
        }
        return feeMapper.selectSharedListByTripIds(tripIds);
    }

    @Override
    public List<TmsFeeDO> getPayableFeeListByTripId(Long tripId) {
        return feeMapper.selectListByDirectionAndTripId(TmsFeeDirectionEnum.PAYABLE.getDirection(), tripId);
    }

    @Override
    public TmsFeeDO getUnbilledTripFreightFee(Long tripId) {
        List<TmsFeeDO> sharedFees = feeMapper.selectSharedListByTripIds(Collections.singleton(tripId));
        return findFirst(sharedFees,
                fee -> TmsFeeSourceTypeEnum.TRIP.getType().equals(fee.getSourceType())
                        && TmsFeeTypeEnum.FREIGHT.getType().equals(fee.getFeeType())
                        && fee.getStatementId() == null);
    }

    @Override
    public List<TmsFeeDO> getFeeListByOrderIdsOrTripIds(Collection<Long> orderIds, Collection<Long> tripIds) {
        if (CollUtil.isEmpty(orderIds) && CollUtil.isEmpty(tripIds)) {
            return Collections.emptyList();
        }
        return feeMapper.selectListByOrderIdsOrTripIds(orderIds, tripIds);
    }

    @Override
    public List<TmsFeeDO> getFeeListByOrderIds(Collection<Long> orderIds, Integer direction) {
        if (CollUtil.isEmpty(orderIds)) {
            return Collections.emptyList();
        }
        return feeMapper.selectListByOrderIds(orderIds, direction);
    }

    @Override
    public Map<String, String> getPartyNameMap(Collection<String> partyKeys) {
        // 1. 按往来方类型分组
        Map<Integer, Set<Long>> idMap = new HashMap<>();
        partyKeys.forEach(key -> {
            List<String> parts = StrUtil.split(key, '_');
            idMap.computeIfAbsent(Integer.valueOf(parts.get(0)), type -> new HashSet<>())
                    .add(Long.valueOf(parts.get(1)));
        });
        // 2. 逐个类型批量查询
        Map<String, String> nameMap = new HashMap<>();
        Integer customerType = TmsPartyTypeEnum.CUSTOMER.getType();
        customerService.getCustomerList(idMap.get(customerType)).forEach(customer ->
                nameMap.put(TmsFeeUtils.buildPartyKey(customerType, customer.getId()), customer.getName()));
        Integer carrierType = TmsPartyTypeEnum.CARRIER.getType();
        carrierService.getCarrierList(idMap.get(carrierType)).forEach(carrier ->
                nameMap.put(TmsFeeUtils.buildPartyKey(carrierType, carrier.getId()), carrier.getName()));
        Integer driverType = TmsPartyTypeEnum.DRIVER.getType();
        driverService.getDriverList(idMap.get(driverType)).forEach(driver ->
                nameMap.put(TmsFeeUtils.buildPartyKey(driverType, driver.getId()), driver.getName()));
        return nameMap;
    }

    @Override
    public String getPartyName(Integer partyType, Long partyId) {
        String key = TmsFeeUtils.buildPartyKey(partyType, partyId);
        String name = getPartyNameMap(Collections.singleton(key)).get(key);
        if (name == null) {
            throw exception(FEE_PARTY_INVALID);
        }
        return StrUtil.sub(name, 0, TmsFeeDO.PARTY_NAME_MAX_LENGTH);
    }

    @Override
    public TmsOrderCustomerCreditRespVO getCustomerCredit(Long customerId) {
        TmsCustomerDO customer = customerService.validateCustomerExists(customerId);
        long usedAmount = feeMapper.selectUnbilledReceivableSumByCustomerId(customerId)
                + statementService.getUnpaidReceivableAmountByCustomerId(customerId);
        return new TmsOrderCustomerCreditRespVO().setCreditLimit(customer.getCreditLimit()).setUsedAmount(usedAmount)
                .setExceeded(customer.getCreditLimit() != null && usedAmount > customer.getCreditLimit());
    }

    @Override
    public Long getFeeCountByParty(Integer partyType, Long partyId) {
        return feeMapper.selectCountByParty(partyType, partyId);
    }

    /**
     * 按派车单的实际方案重算协议价，并校验与费用金额一致
     *
     * @param trip 派车单
     * @param priceAgreementId 价格协议编号
     * @param amount 费用金额，单位：分
     * @return 协议价
     */
    @VisibleForTesting
    TmsPriceCalculateRespVO validateTripPrice(TmsTripDO trip, Long priceAgreementId, Long amount) {
        TmsPriceCalculateReqVO reqVO = priceAgreementService.buildTripCalculateReqVO(trip);
        TmsPriceCalculateRespVO price = priceAgreementService.calculatePriceByAgreementId(priceAgreementId, reqVO);
        if (price == null || ObjUtil.notEqual(price.getPrice(), amount)) {
            throw exception(TRIP_CHECK_FAIL, "协议价已变化，请重新试算");
        }
        return price;
    }

}
