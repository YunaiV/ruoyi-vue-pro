package cn.iocoder.yudao.module.tms.service.transit.exception;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionAdjudicateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCloseReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionRevokeReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.dal.mysql.transit.exception.TmsExceptionMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionLiableTypeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 异常理赔 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsExceptionServiceImpl implements TmsExceptionService {

    @Resource
    private TmsExceptionMapper exceptionMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsFeeService feeService;

    // ==================== 上报 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createException(TmsExceptionCreateReqVO createReqVO, TmsExceptionReportSourceEnum reportSource) {
        // 1.1 校验发生时间
        if (createReqVO.getOccurTime().isAfter(LocalDateTime.now().plusMinutes(5))) {
            throw exception(TRACK_EVENT_TIME_INVALID);
        }
        // 1.2 校验派车单存在
        TmsTripDO trip = createReqVO.getTripId() != null
                ? tripService.validateTripExists(createReqVO.getTripId()) : null;
        // 1.3 校验订单存在；单订单的车次，自动带出订单
        Long orderId = resolveOrderId(trip, createReqVO.getOrderId());
        TmsOrderDO order = orderId != null ? orderService.validateOrderExists(orderId) : null;
        // 1.4 生成单号，并校验唯一
        String no = noRedisDAO.generate(TmsNoRedisDAO.EXCEPTION_NO_PREFIX);
        validateExceptionNoUnique(null, no);

        // 2. 插入异常，并锁定上报时的责任方，避免改派后责任漂移
        TmsExceptionDO exception = BeanUtils.toBean(createReqVO, TmsExceptionDO.class).setNo(no).setOrderId(orderId)
                .setReportSource(reportSource.getSource()).setStatus(TmsExceptionStatusEnum.PENDING.getStatus());
        fillLiableSnapshot(exception, trip, order);
        exceptionMapper.insert(exception);
        return exception.getId();
    }

    @VisibleForTesting
    void validateExceptionNoUnique(Long id, String no) {
        TmsExceptionDO exception = exceptionMapper.selectByNo(no);
        if (exception != null && ObjUtil.notEqual(exception.getId(), id)) {
            throw exception(EXCEPTION_NO_DUPLICATE, no);
        }
    }

    /**
     * 确定异常归属的订单：未指定订单时，单订单的车次自动带出；指定订单时，校验属于该车次
     *
     * @param trip 派车单，可为空
     * @param orderId 指定的订单编号，可为空
     * @return 订单编号，无法定位时为空
     */
    private Long resolveOrderId(TmsTripDO trip, Long orderId) {
        if (trip == null) {
            return orderId;
        }
        List<TmsTripOrderDO> tripOrders = tripService.getTripOrderListByTripIds(Collections.singleton(trip.getId()));
        Set<Long> tripOrderIds = convertSet(tripOrders, TmsTripOrderDO::getOrderId);
        if (orderId == null) {
            return tripOrderIds.size() == 1 ? CollUtil.getFirst(tripOrderIds) : null;
        }
        if (!tripOrderIds.contains(orderId)) {
            throw exception(EXCEPTION_ORDER_NOT_IN_TRIP);
        }
        return orderId;
    }

    private void fillLiableSnapshot(TmsExceptionDO exception, TmsTripDO trip, TmsOrderDO order) {
        // 情况一：压车默认货主责任
        if (TmsExceptionTypeEnum.DETENTION.getType().equals(exception.getType())) {
            if (order != null) {
                exception.setLiableType(TmsExceptionLiableTypeEnum.CUSTOMER.getType())
                        .setLiableId(order.getCustomerId());
            }
            return;
        }
        // 情况二：其它类型，默认承运商；自营车次为司机
        if (trip == null) {
            return;
        }
        boolean outsource = trip.getCarrierId() != null;
        exception.setLiableType(outsource ? TmsExceptionLiableTypeEnum.CARRIER.getType()
                : TmsExceptionLiableTypeEnum.DRIVER.getType())
                .setLiableId(outsource ? trip.getCarrierId() : trip.getDriverId());
    }

    // ==================== 定责 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void adjudicateException(TmsExceptionAdjudicateReqVO reqVO, Long userId) {
        // 1.1 锁定派车单
        TmsTripDO trip = lockTripByExceptionId(reqVO.getId());
        // 1.2 校验异常待处理
        TmsExceptionDO exception = validateExceptionStatus(reqVO.getId(), TmsExceptionStatusEnum.PENDING);
        // 1.3 校验异常归属的订单
        Long orderId = resolveOrderId(trip, ObjUtil.defaultIfNull(reqVO.getOrderId(), exception.getOrderId()));
        if (orderId == null && !Boolean.TRUE.equals(reqVO.getOrderUnlocatable())) {
            throw exception(EXCEPTION_ORDER_REQUIRED);
        }
        TmsOrderDO order = orderId != null ? orderService.validateOrderExists(orderId) : null;
        // 1.4 校验定责金额
        validateAdjudicateAmount(exception.getType(), order, reqVO);
        // 1.5 校验责任方
        Long liableId = getLiableId(exception, trip, order, reqVO.getLiableType());

        // 2.1 更新异常，防止重复定责
        TmsExceptionDO updateObj = new TmsExceptionDO().setOrderId(orderId)
                .setStatus(TmsExceptionStatusEnum.ADJUDICATED.getStatus()).setLiableType(reqVO.getLiableType())
                .setLiableId(liableId).setAuditUserId(userId).setAuditTime(LocalDateTime.now())
                .setAuditRemark(reqVO.getAuditRemark());
        updatePendingException(exception.getId(), updateObj);
        // 2.2 生成费用
        exception.setLiableType(reqVO.getLiableType()).setLiableId(liableId);
        createAdjudicateFees(exception, trip, order, reqVO);
        // 2.3 全损时，回单豁免放行
        if (TmsExceptionTypeEnum.TOTAL_LOSS.getType().equals(exception.getType()) && order != null && trip != null) {
            String remark = "异常单【" + exception.getNo() + "】全损，豁免放行";
            receiptService.exemptReceiptByTotalLoss(orderId, trip.getId(), remark, userId);
        }
    }

    /**
     * 校验责任方与金额：压车只能由货主加收；货损、短少、晚点、全损由承运商或司机扣款，我方责任只能向货主赔付
     *
     * @param type 异常类型
     * @param order 归属订单，可为空
     * @param reqVO 定责信息
     */
    @VisibleForTesting
    void validateAdjudicateAmount(Integer type, TmsOrderDO order, TmsExceptionAdjudicateReqVO reqVO) {
        Long receivableAmount = reqVO.getReceivableAmount();
        Long payableAmount = reqVO.getPayableAmount();
        // 1. 应收需要归属到订单
        if (receivableAmount != null && order == null) {
            throw exception(EXCEPTION_AMOUNT_INVALID, "无法定位到订单时，不能填写应收影响");
        }
        // 2.1 压车
        if (TmsExceptionTypeEnum.DETENTION.getType().equals(type)) {
            if (ObjUtil.notEqual(reqVO.getLiableType(), TmsExceptionLiableTypeEnum.CUSTOMER.getType())) {
                throw exception(EXCEPTION_LIABLE_NOT_ALLOW);
            }
            if (receivableAmount == null || receivableAmount <= 0 || payableAmount != null) {
                throw exception(EXCEPTION_AMOUNT_INVALID, "压车需要填写大于 0 的应收影响，不能填写应付影响");
            }
            return;
        }
        // 2.2 其它类型
        if ((receivableAmount != null && receivableAmount >= 0) || (payableAmount != null && payableAmount >= 0)) {
            throw exception(EXCEPTION_AMOUNT_INVALID, "赔付、扣款金额需要小于 0");
        }
        if (TmsExceptionLiableTypeEnum.CUSTOMER.getType().equals(reqVO.getLiableType())
                && (receivableAmount != null || payableAmount != null)) {
            throw exception(EXCEPTION_AMOUNT_INVALID, "货主责任不产生赔付、扣款");
        }
        if (TmsExceptionLiableTypeEnum.SELF.getType().equals(reqVO.getLiableType()) && payableAmount != null) {
            throw exception(EXCEPTION_AMOUNT_INVALID, "我方责任不能填写应付影响");
        }
    }

    /**
     * 获得责任方编号，优先使用上报时锁定的责任方
     *
     * @param exception 异常
     * @param trip 派车单，可为空
     * @param order 订单，可为空
     * @param liableType 责任方类型
     * @return 责任方编号，我方责任时为空
     */
    private Long getLiableId(TmsExceptionDO exception, TmsTripDO trip, TmsOrderDO order, Integer liableType) {
        if (TmsExceptionLiableTypeEnum.SELF.getType().equals(liableType)) {
            return null;
        }
        if (liableType.equals(exception.getLiableType()) && exception.getLiableId() != null) {
            return exception.getLiableId();
        }
        Long liableId;
        String name;
        if (TmsExceptionLiableTypeEnum.CUSTOMER.getType().equals(liableType)) {
            liableId = order != null ? order.getCustomerId() : null;
            name = "货主";
        } else if (TmsExceptionLiableTypeEnum.CARRIER.getType().equals(liableType)) {
            liableId = trip != null ? trip.getCarrierId() : null;
            name = "承运商";
        } else {
            liableId = trip != null ? trip.getDriverId() : null;
            name = "司机";
        }
        if (liableId == null) {
            throw exception(EXCEPTION_LIABLE_MISSING, name);
        }
        return liableId;
    }

    /**
     * 按定责结果生成费用
     *
     * @param exception 异常
     * @param trip 派车单，可为空
     * @param order 归属订单，可为空
     * @param reqVO 定责信息
     */
    private void createAdjudicateFees(TmsExceptionDO exception, TmsTripDO trip, TmsOrderDO order,
                                      TmsExceptionAdjudicateReqVO reqVO) {
        Integer feeType = TmsExceptionTypeEnum.DETENTION.getType().equals(exception.getType())
                ? TmsFeeTypeEnum.DETENTION.getType() : TmsFeeTypeEnum.EXCEPTION.getType();
        Long orderId = order != null ? order.getId() : null;
        Long tripId = trip != null ? trip.getId() : null;
        // 1. 应收：往来方为订单货主
        if (reqVO.getReceivableAmount() != null) {
            TmsFeeDO receivableFee = new TmsFeeDO()
                    .setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection()).setOrderId(orderId)
                    .setTripId(tripId).setPartyType(TmsPartyTypeEnum.CUSTOMER.getType())
                    .setPartyId(order.getCustomerId()).setFeeType(feeType).setSourceId(exception.getId())
                    .setAmount(reqVO.getReceivableAmount()).setRemark(reqVO.getAuditRemark());
            feeService.createExceptionFee(receivableFee);
        }
        // 2. 应付：往来方为责任方；定位到订单时直属订单，否则由车上订单均摊
        if (reqVO.getPayableAmount() != null) {
            boolean carrier = TmsExceptionLiableTypeEnum.CARRIER.getType().equals(exception.getLiableType());
            TmsFeeDO payableFee = new TmsFeeDO()
                    .setDirection(TmsFeeDirectionEnum.PAYABLE.getDirection()).setOrderId(orderId).setTripId(tripId)
                    .setPartyType(carrier ? TmsPartyTypeEnum.CARRIER.getType() : TmsPartyTypeEnum.DRIVER.getType())
                    .setPartyId(exception.getLiableId()).setFeeType(feeType).setSourceId(exception.getId())
                    .setAmount(reqVO.getPayableAmount()).setRemark(reqVO.getAuditRemark());
            feeService.createExceptionFee(payableFee);
        }
    }

    // ==================== 关闭、撤销 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void closeException(TmsExceptionCloseReqVO reqVO, Long userId) {
        TmsExceptionDO updateObj = new TmsExceptionDO().setStatus(TmsExceptionStatusEnum.CLOSED.getStatus())
                .setAuditUserId(userId).setAuditTime(LocalDateTime.now()).setAuditRemark(reqVO.getAuditRemark());
        updatePendingException(reqVO.getId(), updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_EXCEPTION_TYPE, subType = TMS_EXCEPTION_REVOKE_SUB_TYPE, bizNo = "{{#reqVO.id}}",
            success = TMS_EXCEPTION_REVOKE_SUCCESS)
    public void revokeException(TmsExceptionRevokeReqVO reqVO) {
        // 1.1 锁定派车单
        lockTripByExceptionId(reqVO.getId());
        // 1.2 校验异常已定责
        TmsExceptionDO exception = validateExceptionStatus(reqVO.getId(), TmsExceptionStatusEnum.ADJUDICATED);
        // 1.3 校验费用未入账
        List<TmsFeeDO> fees = feeService.getFeeListByExceptionIds(Collections.singleton(exception.getId()));
        if (anyMatch(fees, fee -> fee.getStatementId() != null)) {
            throw exception(EXCEPTION_FEE_BILLED);
        }

        // 2.1 恢复待处理，防止重复撤销
        int updateCount = exceptionMapper.updatePendingByIdAndStatus(exception.getId(),
                TmsExceptionStatusEnum.ADJUDICATED.getStatus());
        if (updateCount == 0) {
            throw exception(EXCEPTION_STATUS_NOT_ALLOW);
        }
        // 2.2 删除费用；与入账并发时，按未入账删除
        fees.forEach(fee -> feeService.deleteUnbilledFee(fee.getId()));

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("tmsException", exception);
    }

    private TmsTripDO lockTripByExceptionId(Long id) {
        TmsExceptionDO exception = validateExceptionExists(id);
        return exception.getTripId() != null ? tripService.lockTrip(exception.getTripId()) : null;
    }

    @VisibleForTesting
    TmsExceptionDO validateExceptionExists(Long id) {
        TmsExceptionDO exception = exceptionMapper.selectById(id);
        if (exception == null) {
            throw exception(EXCEPTION_NOT_EXISTS);
        }
        return exception;
    }

    @VisibleForTesting
    TmsExceptionDO validateExceptionStatus(Long id, TmsExceptionStatusEnum status) {
        TmsExceptionDO exception = validateExceptionExists(id);
        if (ObjUtil.notEqual(exception.getStatus(), status.getStatus())) {
            throw exception(EXCEPTION_STATUS_NOT_ALLOW);
        }
        return exception;
    }

    /**
     * 更新待处理的异常；按状态条件更新，防止并发定责、关闭
     *
     * @param id 编号
     * @param updateObj 更新内容
     */
    private void updatePendingException(Long id, TmsExceptionDO updateObj) {
        int updateCount = exceptionMapper.updateByIdAndStatus(id, TmsExceptionStatusEnum.PENDING.getStatus(), updateObj);
        if (updateCount == 0) {
            validateExceptionStatus(id, TmsExceptionStatusEnum.PENDING);
            throw exception(EXCEPTION_STATUS_NOT_ALLOW);
        }
    }

    // ==================== 查询 ====================

    @Override
    public TmsExceptionDO getException(Long id) {
        return exceptionMapper.selectById(id);
    }

    @Override
    public PageResult<TmsExceptionDO> getExceptionPage(TmsExceptionPageReqVO pageReqVO) {
        // 按订单号、派车单号搜索时，没有匹配则直接返回空
        Set<Long> orderIds = orderService.getOrderIdsByNo(pageReqVO.getOrderNo());
        Set<Long> tripIds = tripService.getTripIdsByNo(pageReqVO.getTripNo());
        if ((orderIds != null && orderIds.isEmpty()) || (tripIds != null && tripIds.isEmpty())) {
            return PageResult.empty();
        }
        return exceptionMapper.selectPage(pageReqVO, orderIds, tripIds);
    }

    @Override
    public PageResult<TmsExceptionDO> getExceptionPageByCreator(PageParam pageParam, Long userId,
                                                                Collection<Integer> statuses) {
        return exceptionMapper.selectPageByCreator(pageParam, String.valueOf(userId), statuses);
    }

    @Override
    public List<TmsExceptionDO> getExceptionList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return exceptionMapper.selectByIds(ids);
    }

    @Override
    public List<TmsExceptionDO> getExceptionListByOrderId(Long orderId) {
        return exceptionMapper.selectList(TmsExceptionDO::getOrderId, orderId);
    }

    @Override
    public List<TmsExceptionDO> getExceptionListByOrderIds(Collection<Long> orderIds) {
        return exceptionMapper.selectList(TmsExceptionDO::getOrderId, orderIds);
    }

    @Override
    public List<TmsExceptionDO> getExceptionListByTripId(Long tripId) {
        return exceptionMapper.selectList(TmsExceptionDO::getTripId, tripId);
    }

    @Override
    public Long getExceptionCountByStatus(Integer status) {
        return exceptionMapper.selectCountByStatus(status);
    }

}
