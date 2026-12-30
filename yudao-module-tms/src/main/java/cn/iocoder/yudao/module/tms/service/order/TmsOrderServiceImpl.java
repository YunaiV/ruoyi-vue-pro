package cn.iocoder.yudao.module.tms.service.order;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderAcceptReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportExcelVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.order.TmsOrderItemMapper;
import cn.iocoder.yudao.module.tms.dal.mysql.order.TmsOrderMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 运输订单 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class TmsOrderServiceImpl implements TmsOrderService {

    /**
     * 按单号模糊匹配订单的最大条数，避免编号集合过大
     */
    private static final int NO_LIKE_MAX_COUNT = 1000;

    @Resource
    private TmsOrderMapper orderMapper;
    @Resource
    private TmsOrderItemMapper orderItemMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    private TmsCustomerService customerService;
    @Resource
    private TmsPriceAgreementService priceAgreementService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsTripService tripService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsReceiptService receiptService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsExceptionService exceptionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsFeeService feeService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsStatementService statementService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOrder(TmsOrderSaveReqVO createReqVO, TmsOrderSourceTypeEnum sourceType) {
        // 1.1 校验货主启用
        TmsCustomerDO customer = customerService.validateCustomerEnabled(createReqVO.getCustomerId());
        // 1.2 校验应收价格协议属于该货主
        validateOrderAgreement(createReqVO.getPriceAgreementId(), customer.getId());
        // 1.3 生成单号，并校验唯一
        String no = noRedisDAO.generate(TmsNoRedisDAO.ORDER_NO_PREFIX);
        validateOrderNoUnique(null, no);

        // 2.1 插入订单
        boolean shipper = sourceType == TmsOrderSourceTypeEnum.SHIPPER;
        TmsOrderDO order = BeanUtils.toBean(createReqVO, TmsOrderDO.class).setNo(no)
                .setSourceType(sourceType.getType()).setDispatchedMeasure(BigDecimal.ZERO)
                .setSettlementStatus(TmsSettlementStatusEnum.NONE.getStatus())
                .setAcceptTime(shipper ? null : LocalDateTime.now())
                .setStatus(shipper ? TmsOrderStatusEnum.PENDING_ACCEPT.getStatus()
                        : TmsOrderStatusEnum.PENDING_DISPATCH.getStatus());
        fillOrderCustomer(order, customer);
        calculateOrderPlanned(order, createReqVO.getItems());
        orderMapper.insert(order);
        // 2.2 插入货物明细
        insertOrderItems(order.getId(), createReqVO.getItems());

        // 3. 生成应收运费；待受理的订单，受理时再生成
        if (!shipper) {
            feeService.saveOrderFreightFee(order);
        }
        return order.getId();
    }

    /**
     * 填充货主快照；未填写结算方式时，沿用货主的结算方式
     *
     * @param order 订单
     * @param customer 货主
     */
    private void fillOrderCustomer(TmsOrderDO order, TmsCustomerDO customer) {
        order.setCustomerName(customer.getName())
                .setReceivableAmount(ObjUtil.defaultIfNull(order.getReceivableAmount(), 0L))
                .setSettlementMethod(ObjUtil.defaultIfNull(order.getSettlementMethod(),
                        customer.getSettlementMethod()));
    }

    /**
     * 按货物明细，汇总订单的计划量
     *
     * @param order 订单
     * @param items 货物明细
     */
    private void calculateOrderPlanned(TmsOrderDO order, List<TmsOrderSaveReqVO.Item> items) {
        int count = items.stream().mapToInt(TmsOrderSaveReqVO.Item::getCount).sum();
        BigDecimal weight = sumBigDecimal(items, TmsOrderSaveReqVO.Item::getWeight);
        BigDecimal volume = sumBigDecimal(items, TmsOrderSaveReqVO.Item::getVolume);
        BigDecimal measure = TmsMeasureTypeEnum.WEIGHT.getType().equals(order.getMeasureType()) ? weight
                : TmsMeasureTypeEnum.VOLUME.getType().equals(order.getMeasureType()) ? volume
                : BigDecimal.valueOf(count);
        order.setPlannedCount(count).setPlannedWeight(weight).setPlannedVolume(volume).setPlannedMeasure(measure);
    }

    @VisibleForTesting
    void validateOrderNoUnique(Long id, String no) {
        TmsOrderDO order = orderMapper.selectByNo(no);
        if (order != null && ObjUtil.notEqual(order.getId(), id)) {
            throw exception(ORDER_NO_DUPLICATE, no);
        }
    }

    @VisibleForTesting
    void validateOrderAgreement(Long priceAgreementId, Long customerId) {
        if (priceAgreementId == null) {
            return;
        }
        TmsPriceAgreementDO agreement = priceAgreementService.getPriceAgreement(priceAgreementId);
        if (agreement == null || ObjUtil.notEqual(agreement.getPartnerId(), customerId)
                || ObjUtil.notEqual(agreement.getDirection(), TmsFeeDirectionEnum.RECEIVABLE.getDirection())) {
            throw exception(ORDER_AGREEMENT_INVALID);
        }
    }

    private void insertOrderItems(Long orderId, List<TmsOrderSaveReqVO.Item> items) {
        orderItemMapper.insertBatch(BeanUtils.toBean(items, TmsOrderItemDO.class,
                item -> item.setId(null).setOrderId(orderId)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOrder(TmsOrderSaveReqVO updateReqVO) {
        // 1.1 锁定订单
        TmsOrderDO order = lockOrder(updateReqVO.getId());
        // 1.2 已派车、已取消的订单，只更新内部备注
        if (!TmsOrderStatusEnum.EDITABLE_STATUSES.contains(order.getStatus())) {
            TmsOrderDO updateObj = new TmsOrderDO().setId(order.getId())
                    .setRemark(StrUtil.nullToEmpty(updateReqVO.getRemark()));
            orderMapper.updateById(updateObj);
            return;
        }
        // 1.3 货主自建的订单，不能更换货主
        if (TmsOrderSourceTypeEnum.SHIPPER.getType().equals(order.getSourceType())
                && ObjUtil.notEqual(order.getCustomerId(), updateReqVO.getCustomerId())) {
            throw exception(ORDER_CUSTOMER_CHANGE_FORBIDDEN);
        }
        // 1.4 校验货主启用
        TmsCustomerDO customer = customerService.validateCustomerEnabled(updateReqVO.getCustomerId());
        // 1.5 校验应收价格协议属于该货主
        validateOrderAgreement(updateReqVO.getPriceAgreementId(), customer.getId());

        // 2. 更新订单、货物明细
        TmsOrderDO updateObj = BeanUtils.toBean(updateReqVO, TmsOrderDO.class);
        fillOrderCustomer(updateObj, customer);
        updateOrder0(order, updateObj, updateReqVO.getItems());

        // 3. 更新应收运费；待受理的订单，受理时再生成
        if (TmsOrderStatusEnum.PENDING_DISPATCH.getStatus().equals(order.getStatus())) {
            updateObj.setCreateTime(order.getCreateTime());
            feeService.saveOrderFreightFee(updateObj);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateShipperOrder(TmsOrderSaveReqVO updateReqVO) {
        // 1.1 锁定订单
        TmsOrderDO order = lockOrder(updateReqVO.getId());
        // 1.2 校验订单属于该货主
        if (ObjUtil.notEqual(order.getCustomerId(), updateReqVO.getCustomerId())) {
            throw exception(ORDER_NOT_EXISTS);
        }
        // 1.3 校验订单待受理
        if (ObjUtil.notEqual(order.getStatus(), TmsOrderStatusEnum.PENDING_ACCEPT.getStatus())) {
            throw exception(ORDER_CONCURRENT_UPDATE);
        }
        // 1.4 校验货主启用
        TmsCustomerDO customer = customerService.validateCustomerEnabled(order.getCustomerId());

        // 2. 更新订单、货物明细，沿用内部备注和报价
        TmsOrderDO updateObj = BeanUtils.toBean(updateReqVO, TmsOrderDO.class).setRemark(order.getRemark())
                .setPriceAgreementId(order.getPriceAgreementId()).setReceivableAmount(order.getReceivableAmount())
                .setSettlementMethod(order.getSettlementMethod()).setRequireVehicleType(order.getRequireVehicleType());
        fillOrderCustomer(updateObj, customer);
        updateOrder0(order, updateObj, updateReqVO.getItems());
    }

    private void updateOrder0(TmsOrderDO order, TmsOrderDO updateObj, List<TmsOrderSaveReqVO.Item> items) {
        // 1. 更新订单
        calculateOrderPlanned(updateObj, items);
        int updateCount = orderMapper.updateForSaveByIdAndStatus(order.getId(), order.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(ORDER_CONCURRENT_UPDATE);
        }
        // 2. 更新货物明细
        orderItemMapper.deleteListByOrderId(order.getId());
        insertOrderItems(order.getId(), items);
    }

    private void updateOrderByIdAndStatus(Long id, Integer status, TmsOrderDO updateObj) {
        int updateCount = orderMapper.updateByIdAndStatus(id, status, updateObj);
        if (updateCount == 0) {
            throw exception(ORDER_CONCURRENT_UPDATE);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptOrder(TmsOrderAcceptReqVO reqVO) {
        // 1.1 锁定订单
        TmsOrderDO order = lockOrder(reqVO.getId());
        // 1.2 校验订单待受理
        if (ObjUtil.notEqual(order.getStatus(), TmsOrderStatusEnum.PENDING_ACCEPT.getStatus())) {
            throw exception(ORDER_ACCEPT_FAIL_STATUS);
        }
        // 1.3 校验应收价格协议属于该货主
        validateOrderAgreement(reqVO.getPriceAgreementId(), order.getCustomerId());

        // 2. 更新订单
        order.setPriceAgreementId(reqVO.getPriceAgreementId())
                .setReceivableAmount(ObjUtil.defaultIfNull(reqVO.getReceivableAmount(), 0L))
                .setStatus(TmsOrderStatusEnum.PENDING_DISPATCH.getStatus());
        TmsOrderDO updateObj = new TmsOrderDO().setStatus(order.getStatus()).setAcceptTime(LocalDateTime.now())
                .setPriceAgreementId(order.getPriceAgreementId()).setReceivableAmount(order.getReceivableAmount());
        updateOrderByIdAndStatus(order.getId(), TmsOrderStatusEnum.PENDING_ACCEPT.getStatus(), updateObj);

        // 3. 生成应收运费
        feeService.saveOrderFreightFee(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = TMS_ORDER_TYPE, subType = TMS_ORDER_CANCEL_SUB_TYPE, bizNo = "{{#reqVO.id}}",
            success = TMS_ORDER_CANCEL_SUCCESS)
    public void cancelOrder(TmsOrderCancelReqVO reqVO) {
        // 1. 锁定订单
        TmsOrderDO order = lockOrder(reqVO.getId());

        // 2.1 情况一：部分调度，结清剩余未派量
        if (TmsOrderStatusEnum.PART_DISPATCHED.getStatus().equals(order.getStatus())) {
            TmsOrderDO updateObj = new TmsOrderDO().setPlannedMeasure(order.getDispatchedMeasure())
                    .setCancelReason(reqVO.getCancelReason());
            updateOrderByIdAndStatus(order.getId(), order.getStatus(), updateObj);
            refreshOrderStatus(Collections.singleton(order.getId()));
        // 2.2 情况二：未派车，取消订单
        } else {
            validateOrderNoActiveTrip(order.getId());
            cancelOrder0(order, TmsOrderStatusEnum.EDITABLE_STATUSES, reqVO.getCancelReason());
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("order", order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelShipperOrder(Long id, String cancelReason) {
        // 1. 锁定订单
        TmsOrderDO order = lockOrder(id);

        // 2. 取消订单，只支持待受理
        cancelOrder0(order, Collections.singletonList(TmsOrderStatusEnum.PENDING_ACCEPT.getStatus()), cancelReason);
    }

    /**
     * 校验订单没有有效的派车单，存在时列出派车单号，便于调度先作废
     *
     * @param id 编号
     */
    @VisibleForTesting
    void validateOrderNoActiveTrip(Long id) {
        List<TmsTripOrderDO> tripOrders = tripService.getActiveTripOrderListByOrderIds(Collections.singleton(id));
        if (CollUtil.isNotEmpty(tripOrders)) {
            List<TmsTripDO> trips = tripService.getTripList(convertSet(tripOrders, TmsTripOrderDO::getTripId));
            throw exception(ORDER_CANCEL_FAIL_TRIP, String.join("、", convertList(trips, TmsTripDO::getNo)));
        }
    }

    private void cancelOrder0(TmsOrderDO order, List<Integer> allowStatuses, String cancelReason) {
        // 1. 校验状态
        if (!allowStatuses.contains(order.getStatus())) {
            throw exception(ORDER_CANCEL_FAIL_STATUS);
        }

        // 2.1 作废应收运费，已入账时报错
        feeService.deleteOrderFreightFee(order.getId());
        // 2.2 更新订单
        TmsOrderDO updateObj = new TmsOrderDO().setCancelReason(cancelReason)
                .setStatus(TmsOrderStatusEnum.CANCELED.getStatus());
        updateOrderByIdAndStatus(order.getId(), order.getStatus(), updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = TMS_ORDER_TYPE, subType = TMS_ORDER_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = TMS_ORDER_DELETE_SUCCESS)
    public void deleteOrder(Long id) {
        // 1.1 锁定订单
        TmsOrderDO order = lockOrder(id);
        // 1.2 校验没有被派车单引用
        if (CollUtil.isNotEmpty(tripService.getTripOrderListByOrderIds(Collections.singleton(id)))) {
            throw exception(ORDER_DELETE_FAIL_TRIP_EXISTS);
        }
        // 1.3 校验没有被异常单引用
        if (CollUtil.isNotEmpty(exceptionService.getExceptionListByOrderId(id))) {
            throw exception(ORDER_DELETE_FAIL_EXCEPTION_EXISTS);
        }

        // 2.1 删除费用，已入账时报错
        feeService.deleteFeeListByOrderId(id);
        // 2.2 删除订单
        orderMapper.deleteById(id);
        // 2.3 删除货物明细
        orderItemMapper.deleteListByOrderId(id);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("order", order);
    }

    @Override
    public TmsOrderImportRespVO importOrderList(List<TmsOrderImportExcelVO> importOrders) {
        // 1.1 校验非空
        if (CollUtil.isEmpty(importOrders)) {
            throw exception(ORDER_IMPORT_LIST_IS_EMPTY);
        }
        // 1.2 校验行数上限
        if (importOrders.size() > IMPORT_MAX_ROW_COUNT) {
            throw exception(ORDER_IMPORT_COUNT_EXCEED, IMPORT_MAX_ROW_COUNT);
        }
        // 1.3 按“货主编码 + 外部单号”合并为订单；没有外部单号的，一行一单
        Map<String, List<TmsOrderImportExcelVO>> groupMap = new LinkedHashMap<>();
        for (int i = 0; i < importOrders.size(); i++) {
            TmsOrderImportExcelVO row = importOrders.get(i).setRowNo(i + 2); // 首行为表头，Excel 行号从 2 开始
            String key = StrUtil.isEmpty(row.getSourceNo()) ? "ROW_" + row.getRowNo()
                    : row.getCustomerCode() + "_" + row.getSourceNo();
            groupMap.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }
        // 1.4 批量查询货主、已存在的外部单号
        Map<String, TmsCustomerDO> customerMap = customerService.getCustomerMapByCodes(
                convertSet(importOrders, TmsOrderImportExcelVO::getCustomerCode));
        Set<String> existKeys = getExistSourceKeys(customerMap.values(), importOrders);

        // 2. 逐个订单导入，互不影响
        TmsOrderImportRespVO respVO = new TmsOrderImportRespVO().setSuccessOrderCount(0).setSuccessRowCount(0)
                .setSkipOrderCount(0).setFailureReasons(new TreeMap<>());
        for (List<TmsOrderImportExcelVO> rows : groupMap.values()) {
            TmsCustomerDO customer = customerMap.get(rows.get(0).getCustomerCode());
            if (customer != null && existKeys.contains(customer.getId() + "_" + rows.get(0).getSourceNo())) {
                respVO.setSkipOrderCount(respVO.getSkipOrderCount() + 1);
                continue;
            }
            String failureReason = importOrder(customer, rows);
            if (failureReason == null) {
                respVO.setSuccessOrderCount(respVO.getSuccessOrderCount() + 1)
                        .setSuccessRowCount(respVO.getSuccessRowCount() + rows.size());
            } else {
                rows.forEach(row -> respVO.getFailureReasons().put(row.getRowNo(), failureReason));
            }
        }
        return respVO;
    }

    private Set<String> getExistSourceKeys(Collection<TmsCustomerDO> customers,
                                           List<TmsOrderImportExcelVO> importOrders) {
        Set<String> sourceNos = convertSet(importOrders, TmsOrderImportExcelVO::getSourceNo,
                row -> StrUtil.isNotEmpty(row.getSourceNo()));
        if (CollUtil.isEmpty(customers) || CollUtil.isEmpty(sourceNos)) {
            return Collections.emptySet();
        }
        List<TmsOrderDO> orders = orderMapper.selectListByCustomerIdsAndSourceNos(
                convertSet(customers, TmsCustomerDO::getId), sourceNos);
        return convertSet(orders, order -> order.getCustomerId() + "_" + order.getSourceNo());
    }

    /**
     * 导入单个订单
     *
     * @param customer 货主
     * @param rows 同一订单的数据行
     * @return 失败原因，成功时返回 null
     */
    private String importOrder(TmsCustomerDO customer, List<TmsOrderImportExcelVO> rows) {
        if (customer == null) {
            return StrUtil.format("货主编码【{}】不存在", rows.get(0).getCustomerCode());
        }
        try {
            TmsOrderSaveReqVO reqVO = buildImportOrder(customer, rows);
            ValidationUtils.validate(reqVO);
            getSelf().createOrder(reqVO, TmsOrderSourceTypeEnum.IMPORT);
            return null;
        } catch (ConstraintViolationException ex) {
            return ex.getConstraintViolations().stream().map(ConstraintViolation::getMessage).distinct()
                    .collect(Collectors.joining("；"));
        } catch (ServiceException ex) {
            return ex.getMessage();
        } catch (Exception ex) {
            log.error("[importOrder][货主({}) 外部单号({}) 导入异常]", customer.getId(), rows.get(0).getSourceNo(), ex);
            return "系统异常，请联系管理员";
        }
    }

    private TmsOrderSaveReqVO buildImportOrder(TmsCustomerDO customer, List<TmsOrderImportExcelVO> rows) {
        // 1. 构建订单，表头信息取首行
        TmsOrderImportExcelVO first = rows.get(0);
        TmsOrderSaveReqVO reqVO = BeanUtils.toBean(first, TmsOrderSaveReqVO.class)
                .setCustomerId(customer.getId())
                .setSenderAreaId(parseAreaId(first.getSenderArea()))
                .setReceiverAreaId(parseAreaId(first.getReceiverArea()))
                .setItems(convertList(rows, row -> BeanUtils.toBean(row, TmsOrderSaveReqVO.Item.class)
                        .setCount(ObjUtil.defaultIfNull(row.getCount(), 0))
                        .setWeight(ObjUtil.defaultIfNull(row.getWeight(), BigDecimal.ZERO))
                        .setVolume(ObjUtil.defaultIfNull(row.getVolume(), BigDecimal.ZERO))));
        // 2.1 填写运费的，以填写为准
        if (first.getFreight() != null) {
            reqVO.setReceivableAmount(first.getFreight().movePointRight(2)
                    .setScale(0, RoundingMode.HALF_UP).longValue());
            return reqVO;
        }
        // 2.2 未填写运费的，自动匹配价格协议；没有匹配时为 0，由调度补充
        TmsPriceCalculateReqVO priceReqVO = new TmsPriceCalculateReqVO()
                .setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection()).setPartnerId(customer.getId())
                .setBizDate(ObjUtil.defaultIfNull(first.getRequirePickupTime(), LocalDateTime.now()).toLocalDate())
                .setStartAreaId(reqVO.getSenderAreaId()).setEndAreaId(reqVO.getReceiverAreaId())
                .setGoodsType(reqVO.getGoodsType()).setVehicleType(reqVO.getRequireVehicleType())
                .setCount(reqVO.getItems().stream().mapToInt(TmsOrderSaveReqVO.Item::getCount).sum())
                .setWeight(sumBigDecimal(reqVO.getItems(), TmsOrderSaveReqVO.Item::getWeight))
                .setVolume(sumBigDecimal(reqVO.getItems(), TmsOrderSaveReqVO.Item::getVolume));
        try {
            TmsPriceCalculateRespVO price = priceAgreementService.calculatePrice(priceReqVO);
            reqVO.setPriceAgreementId(price.getAgreementId()).setReceivableAmount(price.getPrice());
        } catch (ServiceException ex) {
            log.info("[buildImportOrder][没有匹配到价格协议 货主({}) 外部单号({}) 原因({})]", customer.getId(),
                    first.getSourceNo(), ex.getMessage());
            reqVO.setReceivableAmount(0L);
        }
        return reqVO;
    }

    private Integer parseAreaId(String areaPath) {
        Area area = StrUtil.isNotEmpty(areaPath) ? AreaUtils.parseArea(areaPath) : null;
        if (area == null) {
            throw exception(AREA_NOT_EXISTS, areaPath);
        }
        return area.getId();
    }

    @Override
    public void updateOrderDispatchedMeasure(Long id, BigDecimal deltaMeasure) {
        int updateCount = orderMapper.updateDispatchedMeasure(id, deltaMeasure);
        if (updateCount == 0) {
            throw exception(ORDER_REMAINING_NOT_ENOUGH, validateOrderExists(id).getNo());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshOrderStatus(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 1. 锁定订单，并批量查询配载、派车单、回单
        List<TmsOrderDO> orders = lockOrderList(ids);
        List<TmsTripOrderDO> tripOrders = tripService.getActiveTripOrderListByOrderIds(ids);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = convertMultiMap(tripOrders, TmsTripOrderDO::getOrderId);
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(convertSet(tripOrders, TmsTripOrderDO::getTripId));
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(ids);
        Set<String> signedKeys = convertSet(receipts, receipt -> receipt.getOrderId() + "_" + receipt.getTripId());

        // 2. 逐个计算状态，有变化时更新
        List<Long> changedBulkIds = new ArrayList<>();
        for (TmsOrderDO order : orders) {
            // 待受理、已取消，不受配载影响
            if (ObjectUtils.equalsAny(order.getStatus(), TmsOrderStatusEnum.PENDING_ACCEPT.getStatus(),
                    TmsOrderStatusEnum.CANCELED.getStatus())) {
                continue;
            }
            Integer status = calculateOrderStatus(order,
                    tripOrderMap.getOrDefault(order.getId(), Collections.emptyList()), tripMap, signedKeys).getStatus();
            if (ObjUtil.notEqual(status, order.getStatus())) {
                TmsOrderDO updateObj = new TmsOrderDO().setId(order.getId()).setStatus(status);
                orderMapper.updateById(updateObj);
                if (TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode())
                        && ObjectUtils.equalsAny(TmsOrderStatusEnum.SIGNED.getStatus(), status, order.getStatus())) {
                    changedBulkIds.add(order.getId());
                }
            }
        }
        // 3. 大宗订单结清余量等操作可能改变是否已全部签收，影响结算状态
        if (!changedBulkIds.isEmpty()) {
            statementService.refreshOrderSettlementStatus(changedBulkIds);
        }
    }

    private TmsOrderStatusEnum calculateOrderStatus(TmsOrderDO order, List<TmsTripOrderDO> tripOrders,
                                                    Map<Long, TmsTripDO> tripMap, Set<String> signedKeys) {
        // 情况一：没有有效的派车单
        if (CollUtil.isEmpty(tripOrders)) {
            return TmsOrderStatusEnum.PENDING_DISPATCH;
        }
        // 情况二：还有剩余未派量
        if (order.getDispatchedMeasure().compareTo(order.getPlannedMeasure()) < 0) {
            return TmsOrderStatusEnum.PART_DISPATCHED;
        }
        // 情况三：全部批次已签收
        if (tripOrders.stream().allMatch(item -> signedKeys.contains(item.getOrderId() + "_" + item.getTripId()))) {
            return TmsOrderStatusEnum.SIGNED;
        }
        // 情况四：任一批次已发车
        return anyMatch(tripOrders, item -> ObjUtil.notEqual(tripMap.get(item.getTripId()).getStatus(),
                TmsTripStatusEnum.PENDING_DEPART.getStatus()))
                ? TmsOrderStatusEnum.IN_TRANSIT : TmsOrderStatusEnum.DISPATCHED;
    }

    @Override
    public void updateOrderSettlementStatus(Long id, Integer settlementStatus) {
        TmsOrderDO updateObj = new TmsOrderDO().setId(id).setSettlementStatus(settlementStatus);
        orderMapper.updateById(updateObj);
    }

    private TmsOrderDO lockOrder(Long id) {
        return CollUtil.getFirst(lockOrderList(Collections.singleton(id)));
    }

    @Override
    public List<TmsOrderDO> lockOrderList(Collection<Long> ids) {
        List<TmsOrderDO> orders = orderMapper.selectListByIdsForUpdate(ids);
        if (orders.size() != new HashSet<>(ids).size()) {
            throw exception(ORDER_NOT_EXISTS);
        }
        return orders;
    }

    @Override
    public TmsOrderDO validateOrderExists(Long id) {
        TmsOrderDO order = orderMapper.selectById(id);
        if (order == null) {
            throw exception(ORDER_NOT_EXISTS);
        }
        return order;
    }

    @Override
    public TmsOrderDO getOrder(Long id) {
        return orderMapper.selectById(id);
    }

    @Override
    public PageResult<TmsOrderDO> getOrderPage(TmsOrderPageReqVO pageReqVO) {
        return orderMapper.selectPage(pageReqVO);
    }

    @Override
    public Map<Integer, Long> getOrderStatusCount(TmsOrderPageReqVO reqVO) {
        Map<Integer, Long> countMap = orderMapper.selectCountGroupByStatus(reqVO);
        Arrays.stream(TmsOrderStatusEnum.ARRAYS).forEach(status -> countMap.putIfAbsent(status, 0L));
        return countMap;
    }

    @Override
    public PageResult<TmsOrderDO> getDispatchOrderPage(TmsDispatchOrderPageReqVO pageReqVO) {
        List<Integer> statuses = TmsOrderStatusEnum.DISPATCHABLE_STATUSES.contains(pageReqVO.getStatus())
                ? Collections.singletonList(pageReqVO.getStatus()) : TmsOrderStatusEnum.DISPATCHABLE_STATUSES;
        return orderMapper.selectDispatchPage(pageReqVO, statuses, getChildAreaIds(pageReqVO.getSenderAreaId()),
                getChildAreaIds(pageReqVO.getReceiverAreaId()));
    }

    /**
     * 获得地区及其全部下级地区的编号
     *
     * @param areaId 地区编号
     * @return 编号数组；地区为空时返回 null
     */
    private List<Integer> getChildAreaIds(Integer areaId) {
        Area area = areaId != null ? AreaUtils.getArea(areaId) : null;
        if (area == null) {
            return null;
        }
        List<Integer> areaIds = new ArrayList<>();
        appendAreaIds(area, areaIds);
        return areaIds;
    }

    private void appendAreaIds(Area area, List<Integer> areaIds) {
        areaIds.add(area.getId());
        if (CollUtil.isNotEmpty(area.getChildren())) {
            area.getChildren().forEach(child -> appendAreaIds(child, areaIds));
        }
    }

    @Override
    public PageResult<TmsOrderDO> getPortalOrderPage(PageParam pageParam, Long customerId, String keyword,
                                                     String receiverName, LocalDateTime[] createTime,
                                                     Collection<Integer> statuses) {
        return orderMapper.selectPortalPage(pageParam, customerId, keyword, receiverName, createTime, statuses);
    }

    @Override
    public List<TmsOrderDO> getOrderList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return orderMapper.selectByIds(ids);
    }

    @Override
    public Set<Long> getOrderIdsByNo(String no) {
        if (StrUtil.isEmpty(no)) {
            return null;
        }
        List<TmsOrderDO> orders = orderMapper.selectListByNoLike(no, NO_LIKE_MAX_COUNT);
        return convertSet(orders, TmsOrderDO::getId);
    }

    @Override
    public List<TmsOrderItemDO> getOrderItemList(Collection<Long> orderIds) {
        if (CollUtil.isEmpty(orderIds)) {
            return Collections.emptyList();
        }
        return orderItemMapper.selectListByOrderIds(orderIds);
    }

    @Override
    public Long getOrderCountByPriceAgreementId(Long priceAgreementId) {
        return orderMapper.selectCount(TmsOrderDO::getPriceAgreementId, priceAgreementId);
    }

    @Override
    public Long getOrderCountByCustomerId(Long customerId) {
        return orderMapper.selectCountByCustomerId(customerId);
    }

    @Override
    public Long getOrderCountByStatuses(Collection<Integer> statuses) {
        return orderMapper.selectCountByStatuses(statuses);
    }

    @Override
    public Long getAcceptedOrderCountByAcceptTime(LocalDateTime beginTime) {
        return orderMapper.selectAcceptedCountByAcceptTime(beginTime);
    }

    @Override
    public PageResult<TmsOrderDO> getProfitOrderPage(PageParam pageParam, String keyword, LocalDateTime startTime,
                                                     LocalDateTime endTime) {
        return orderMapper.selectProfitPage(pageParam, keyword, startTime, endTime);
    }

    @Override
    public List<TmsOrderDO> getProfitOrderList(LocalDateTime startTime, LocalDateTime endTime,
                                               Collection<Long> customerIds) {
        return orderMapper.selectProfitList(startTime, endTime, customerIds);
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private TmsOrderServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
