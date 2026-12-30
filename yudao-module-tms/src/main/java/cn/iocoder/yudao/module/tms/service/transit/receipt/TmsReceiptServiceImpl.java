package cn.iocoder.yudao.module.tms.service.transit.receipt;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptCancelConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptRejectReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.transit.receipt.TmsReceiptMapper;
import cn.iocoder.yudao.module.tms.enums.order.TmsPriceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 回单 Service 实现类
 *
 * 核收、反核收、全损豁免放行，以及大宗按车生成应收的唯一写入方
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsReceiptServiceImpl implements TmsReceiptService {

    @Resource
    private TmsReceiptMapper receiptMapper;

    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsPriceAgreementService priceAgreementService;
    @Resource
    private TmsFeeService feeService;

    @Override
    public Long createReceipt(TmsReceiptDO receipt, TmsOrderDO order) {
        if (receipt.getStatus() == null) {
            boolean bulk = TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode());
            receipt.setStatus(isReceiptComplete(receipt, bulk) ? TmsReceiptStatusEnum.PENDING_AUDIT.getStatus()
                    : TmsReceiptStatusEnum.PENDING_UPLOAD.getStatus());
        }
        receiptMapper.insert(receipt);
        return receipt.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void uploadReceipt(TmsReceiptUploadReqVO reqVO) {
        uploadReceipt0(BeanUtils.toBean(reqVO, TmsReceiptDO.class));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void uploadReceiptByDriver(TmsReceiptDO updateObj) {
        uploadReceipt0(updateObj);
    }

    /**
     * 上传回单，与已有的回单、磅单、重量合并
     *
     * @param updateObj 回单，只包含编号和本次提交的内容
     */
    private void uploadReceipt0(TmsReceiptDO updateObj) {
        // 1. 更新本次提交的内容；按可上传的状态条件更新，未提交的内容保持不变
        Long id = updateObj.getId();
        updateObj.setStatus(TmsReceiptStatusEnum.PENDING_UPLOAD.getStatus())
                .setFileUrls(CollUtil.isEmpty(updateObj.getFileUrls()) ? null : updateObj.getFileUrls())
                .setPoundFileUrls(CollUtil.isEmpty(updateObj.getPoundFileUrls()) ? null : updateObj.getPoundFileUrls());
        int updateCount = receiptMapper.updateByIdAndStatuses(id, TmsReceiptStatusEnum.UPLOADABLE_STATUSES, updateObj);
        if (updateCount == 0) {
            validateReceiptExists(id);
            throw exception(RECEIPT_UPLOAD_FAIL_STATUS);
        }

        // 2.1 按合并后的内容判断，资料齐全时进入待核收
        TmsReceiptDO receipt = validateReceiptExists(id);
        TmsOrderDO order = orderService.validateOrderExists(receipt.getOrderId());
        boolean bulk = TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode());
        if (isReceiptComplete(receipt, bulk)) {
            TmsReceiptDO statusUpdateObj = new TmsReceiptDO().setId(id)
                    .setStatus(TmsReceiptStatusEnum.PENDING_AUDIT.getStatus());
            receiptMapper.updateById(statusUpdateObj);
        }
        // 2.2 大宗以实收净重作为实卸量
        if (bulk && receipt.getReceiveWeight() != null) {
            TmsTripOrderDO tripOrder = tripService.validateTripOrderExists(receipt.getTripId(), receipt.getOrderId());
            tripService.updateTripOrderUnloadedMeasure(tripOrder.getId(), receipt.getReceiveWeight());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirmReceipt(TmsReceiptConfirmReqVO reqVO, Long userId) {
        // 1. 锁定派车单、订单
        TmsReceiptDO receipt = validateReceiptExists(reqVO.getId());
        TmsTripDO trip = tripService.lockTrip(receipt.getTripId());
        List<TmsOrderDO> orders = orderService.lockOrderList(Collections.singleton(receipt.getOrderId()));
        TmsOrderDO order = CollUtil.getFirst(orders);

        // 2. 更新回单为已核收，防止重复核收；后续校验不通过时整体回滚
        TmsReceiptDO updateObj = new TmsReceiptDO().setStatus(TmsReceiptStatusEnum.AUDITED.getStatus())
                .setAuditUserId(userId).setAuditTime(LocalDateTime.now())
                .setAuditRemark(StrUtil.nullToEmpty(reqVO.getAuditRemark()));
        updatePendingAuditReceipt(reqVO.getId(), updateObj);

        // 3. 大宗校验磅重后，按实收净重生成应收，并校准干线应付
        if (TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode())) {
            receipt = validateReceiptExists(reqVO.getId());
            validateBulkReceipt(receipt, reqVO);
            feeService.createBulkReceiptFee(order, trip, receipt.getReceiveWeight(), receipt.getId());
            adjustTripFreight(trip);
        }
    }

    /**
     * 更新待核收的回单；按状态条件更新，防止并发核收、驳回
     *
     * @param id 编号
     * @param updateObj 更新内容
     */
    private void updatePendingAuditReceipt(Long id, TmsReceiptDO updateObj) {
        int updateCount = receiptMapper.updateByIdAndStatuses(id,
                Collections.singleton(TmsReceiptStatusEnum.PENDING_AUDIT.getStatus()), updateObj);
        if (updateCount == 0) {
            validateReceiptExists(id);
            throw exception(RECEIPT_AUDIT_FAIL_STATUS);
        }
    }

    @VisibleForTesting
    void validateBulkReceipt(TmsReceiptDO receipt, TmsReceiptConfirmReqVO reqVO) {
        // 1. 校验资料齐全
        if (!isReceiptComplete(receipt, true)) {
            throw exception(RECEIPT_BULK_WEIGHT_REQUIRED);
        }
        // 2. 校验页面所见的重量与当前一致
        if (isWeightChanged(reqVO.getLoadWeight(), receipt.getLoadWeight())
                || isWeightChanged(reqVO.getReceiveWeight(), receipt.getReceiveWeight())) {
            throw exception(RECEIPT_CONCURRENT_UPDATE);
        }
    }

    private boolean isWeightChanged(BigDecimal pageWeight, BigDecimal currentWeight) {
        return pageWeight == null || pageWeight.compareTo(currentWeight) != 0;
    }

    /**
     * 按实收净重校准干线应付；只处理按重计价、未入账，并且金额未经人工议价的运费
     *
     * @param trip 派车单
     */
    private void adjustTripFreight(TmsTripDO trip) {
        // 1. 查询未入账的干线应付
        TmsFeeDO fee = trip.getPriceAgreementId() != null ? feeService.getUnbilledTripFreightFee(trip.getId()) : null;
        if (fee == null || fee.getPriceAgreementItemId() == null) {
            return;
        }

        // 2.1 回单状态已在本事务更新，与派车单试算和后补运费共用计价重量
        TmsPriceCalculateReqVO calculateReqVO = priceAgreementService.buildTripCalculateReqVO(trip);
        TmsPriceCalculateRespVO newPrice = priceAgreementService.calculatePriceByAgreementId(
                trip.getPriceAgreementId(), calculateReqVO);
        // 2.2 只校准按重量计费、保留协议明细快照的干线运费
        if (newPrice == null
                || ObjUtil.notEqual(newPrice.getPriceType(), TmsPriceTypeEnum.WEIGHT.getType())
                || ObjUtil.equal(newPrice.getPrice(), fee.getAmount())) {
            return;
        }

        // 3. 更新应付
        TmsFeeDO updateObj = new TmsFeeDO().setId(fee.getId()).setAmount(newPrice.getPrice())
                .setUnitPrice(newPrice.getUnitPrice()).setPriceAgreementItemId(newPrice.getItemId());
        feeService.updateUnbilledFee(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void rejectReceipt(TmsReceiptRejectReqVO reqVO, Long userId) {
        TmsReceiptDO updateObj = new TmsReceiptDO().setStatus(TmsReceiptStatusEnum.REJECTED.getStatus())
                .setAuditUserId(userId).setAuditTime(LocalDateTime.now()).setAuditRemark(reqVO.getAuditRemark());
        updatePendingAuditReceipt(reqVO.getId(), updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_RECEIPT_TYPE, subType = TMS_RECEIPT_CANCEL_CONFIRM_SUB_TYPE, bizNo = "{{#reqVO.id}}",
            success = TMS_RECEIPT_CANCEL_CONFIRM_SUCCESS)
    public void cancelConfirmReceipt(TmsReceiptCancelConfirmReqVO reqVO) {
        // 1.1 锁定派车单、订单
        TmsReceiptDO receipt = validateReceiptExists(reqVO.getId());
        TmsTripDO trip = tripService.lockTrip(receipt.getTripId());
        List<TmsOrderDO> orders = orderService.lockOrderList(Collections.singleton(receipt.getOrderId()));
        TmsOrderDO order = CollUtil.getFirst(orders);
        // 1.2 锁定后重新读取回单，校验已放行
        receipt = validateReceiptExists(reqVO.getId());
        if (!TmsReceiptService.isPassed(receipt)) {
            throw exception(RECEIPT_CANCEL_CONFIRM_FAIL_STATUS);
        }
        // 1.3 校验受控费用未入账
        Set<Long> billedReceiptIds = getBilledReceiptIds(Collections.singletonList(receipt));
        if (CollUtil.isNotEmpty(billedReceiptIds)) {
            throw exception(RECEIPT_FEE_BILLED);
        }

        // 2.1 更新回单
        boolean bulk = TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode());
        Integer newStatus = isReceiptComplete(receipt, bulk)
                ? TmsReceiptStatusEnum.PENDING_AUDIT.getStatus() : TmsReceiptStatusEnum.PENDING_UPLOAD.getStatus();
        int updateCount = receiptMapper.updateUnauditedByIdAndStatus(receipt.getId(), receipt.getStatus(), newStatus);
        if (updateCount == 0) {
            throw exception(RECEIPT_CANCEL_CONFIRM_FAIL_STATUS);
        }
        // 2.2 删除大宗应收，并恢复干线应付
        if (bulk) {
            feeService.deleteBulkReceiptFee(order.getId(), trip.getId());
            adjustTripFreight(trip);
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("receipt", receipt);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void exemptReceiptByTotalLoss(Long orderId, Long tripId, String remark, Long userId) {
        TmsReceiptDO receipt = getReceipt(orderId, tripId);
        // 情况一：尚未签收，直接建立豁免的回单
        if (receipt == null) {
            TmsOrderDO order = orderService.validateOrderExists(orderId);
            TmsReceiptDO exemptedReceipt = new TmsReceiptDO().setOrderId(orderId).setTripId(tripId)
                    .setStatus(TmsReceiptStatusEnum.EXEMPTED.getStatus()).setSignTime(LocalDateTime.now())
                    .setAuditUserId(userId).setAuditTime(LocalDateTime.now()).setAuditRemark(remark);
            createReceipt(exemptedReceipt, order);
            orderService.refreshOrderStatus(Collections.singleton(orderId));
            return;
        }
        // 情况二：已签收未核收，直接豁免；已放行的不重复处理
        TmsReceiptDO updateObj = new TmsReceiptDO().setStatus(TmsReceiptStatusEnum.EXEMPTED.getStatus())
                .setAuditUserId(userId).setAuditTime(LocalDateTime.now()).setAuditRemark(remark);
        receiptMapper.updateByIdAndStatuses(receipt.getId(), TmsReceiptStatusEnum.UNPASSED_STATUSES, updateObj);
    }

    @Override
    public boolean isReceiptComplete(TmsReceiptDO receipt, boolean bulk) {
        return CollUtil.isNotEmpty(receipt.getFileUrls()) && (!bulk || (CollUtil.isNotEmpty(receipt.getPoundFileUrls())
                && receipt.getLoadWeight() != null && receipt.getReceiveWeight() != null));
    }

    @Override
    public TmsReceiptDO validateReceiptExists(Long id) {
        TmsReceiptDO receipt = receiptMapper.selectById(id);
        if (receipt == null) {
            throw exception(RECEIPT_NOT_EXISTS);
        }
        return receipt;
    }

    @Override
    public TmsReceiptDO validateReceiptExists(Long orderId, Long tripId) {
        TmsReceiptDO receipt = receiptMapper.selectByOrderIdAndTripId(orderId, tripId);
        if (receipt == null) {
            throw exception(RECEIPT_NOT_EXISTS);
        }
        return receipt;
    }

    @Override
    public TmsReceiptDO getReceipt(Long id) {
        return receiptMapper.selectById(id);
    }

    @Override
    public TmsReceiptDO getReceipt(Long orderId, Long tripId) {
        return receiptMapper.selectByOrderIdAndTripId(orderId, tripId);
    }

    @Override
    public PageResult<TmsReceiptDO> getReceiptPage(TmsReceiptPageReqVO pageReqVO) {
        // 按订单号、派车单号搜索时，没有匹配则直接返回空
        Set<Long> orderIds = orderService.getOrderIdsByNo(pageReqVO.getOrderNo());
        Set<Long> tripIds = tripService.getTripIdsByNo(pageReqVO.getTripNo());
        if ((orderIds != null && orderIds.isEmpty()) || (tripIds != null && tripIds.isEmpty())) {
            return PageResult.empty();
        }
        return receiptMapper.selectPage(pageReqVO, orderIds, tripIds);
    }

    @Override
    public List<TmsReceiptDO> getReceiptListByOrderIds(Collection<Long> orderIds) {
        return receiptMapper.selectList(TmsReceiptDO::getOrderId, orderIds);
    }

    @Override
    public List<TmsReceiptDO> getReceiptListByTripId(Long tripId) {
        return receiptMapper.selectList(TmsReceiptDO::getTripId, tripId);
    }

    @Override
    public Long getReceiptCountByStatus(Integer status) {
        return receiptMapper.selectCountByStatus(status);
    }

    @Override
    public Set<Long> getBlockedFeeIds(Collection<TmsFeeDO> fees) {
        // 1. 只检查受电子回单控制的费用
        List<TmsFeeDO> controlledFees = filterList(fees, fee -> Boolean.TRUE.equals(fee.getNeedReceiptStatus()));
        if (CollUtil.isEmpty(controlledFees)) {
            return Collections.emptySet();
        }
        // 2. 批量查询费用涉及的有效配载、回单
        List<TmsTripOrderDO> orderTripOrders = tripService.getActiveTripOrderListByOrderIds(
                convertSet(controlledFees, TmsFeeDO::getOrderId, fee -> fee.getOrderId() != null));
        List<TmsTripOrderDO> sharedTripOrders = tripService.getTripOrderListByTripIds(
                convertSet(controlledFees, TmsFeeDO::getTripId, fee -> fee.getOrderId() == null));
        List<TmsTripOrderDO> tripOrders = new ArrayList<>(orderTripOrders);
        tripOrders.addAll(sharedTripOrders);
        List<TmsReceiptDO> receipts = getReceiptListByOrderIds(convertSet(tripOrders, TmsTripOrderDO::getOrderId));
        Set<String> passedKeys = convertSet(receipts,
                receipt -> receipt.getOrderId() + "_" + receipt.getTripId(), TmsReceiptService::isPassed);
        // 3. 逐笔判断：费用涉及的全部配载都已放行，才能入账
        return convertSet(controlledFees, TmsFeeDO::getId, fee -> {
            List<TmsTripOrderDO> feeTripOrders = filterList(tripOrders, item -> isFeeTripOrder(fee, item));
            return CollUtil.isEmpty(feeTripOrders) || anyMatch(feeTripOrders,
                    item -> !passedKeys.contains(item.getOrderId() + "_" + item.getTripId()));
        });
    }

    /**
     * 判断配载是否受费用控制：订单费用对应该订单的全部批次，同时有派车单的只对应该批次，车次共享费用对应整车
     *
     * @param fee 费用
     * @param tripOrder 配载
     * @return 是否相关
     */
    private boolean isFeeTripOrder(TmsFeeDO fee, TmsTripOrderDO tripOrder) {
        return (fee.getOrderId() == null || fee.getOrderId().equals(tripOrder.getOrderId()))
                && (fee.getTripId() == null || fee.getTripId().equals(tripOrder.getTripId()));
    }

    @Override
    public Set<Long> getBilledReceiptIds(Collection<TmsReceiptDO> receipts) {
        List<TmsFeeDO> fees = feeService.getFeeListByOrderIdsOrTripIds(
                convertSet(receipts, TmsReceiptDO::getOrderId), convertSet(receipts, TmsReceiptDO::getTripId));
        List<TmsFeeDO> billedFees = filterList(fees, fee -> fee.getStatementId() != null
                && Boolean.TRUE.equals(fee.getNeedReceiptStatus()));
        return convertSet(receipts, TmsReceiptDO::getId, receipt -> anyMatch(billedFees,
                fee -> isFeeTripOrder(fee, new TmsTripOrderDO().setOrderId(receipt.getOrderId())
                        .setTripId(receipt.getTripId()))));
    }

}
