package cn.iocoder.yudao.module.tms.service.finance.statement;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementAddAdjustReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementAddFeesReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidatePartyReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidatePartyRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementItemReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.statement.TmsStatementItemMapper;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.statement.TmsStatementMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementItemTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 对账单 Service 实现类
 *
 * 确认、货主确认、核销、回滚核销，以及订单结算状态的唯一写入方
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsStatementServiceImpl implements TmsStatementService {

    /**
     * 按单号模糊匹配对账单的最大条数，避免编号集合过大
     */
    private static final int NO_LIKE_MAX_COUNT = 1000;

    @Resource
    private TmsStatementMapper statementMapper;
    @Resource
    private TmsStatementItemMapper statementItemMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    private TmsFeeService feeService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsCustomerService customerService;
    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsReceiptService receiptService;

    // ==================== 待出账 ====================

    @Override
    public List<TmsStatementCandidatePartyRespVO> getCandidatePartyList(TmsStatementCandidatePartyReqVO reqVO) {
        // 1. 查询待出账的费用，并按往来方分组
        List<TmsFeeDO> fees = feeService.getUnbilledFeeList(reqVO.getDirection(), reqVO.getPartyType(), null,
                getPeriodEndTime(reqVO.getPeriodEnd()));
        if (CollUtil.isEmpty(fees)) {
            return Collections.emptyList();
        }
        Map<Long, List<TmsFeeDO>> feeMap = convertMultiMap(fees, TmsFeeDO::getPartyId);
        // 2. 查询已有的草稿对账单，提示追加
        List<TmsStatementDO> drafts = statementMapper.selectListByDraft(reqVO.getDirection(), reqVO.getPartyType(),
                feeMap.keySet());
        Map<Long, List<TmsStatementDO>> draftMap = convertMultiMap(drafts, TmsStatementDO::getPartyId);
        // 3. 拼接结果
        List<TmsStatementCandidatePartyRespVO> list = new ArrayList<>();
        feeMap.forEach((partyId, partyFees) -> {
            TmsStatementDO draft = CollUtil.getLast(draftMap.get(partyId));
            list.add(new TmsStatementCandidatePartyRespVO().setPartyId(partyId)
                    .setPartyName(CollUtil.getLast(partyFees).getPartyName()).setFeeCount(partyFees.size())
                    .setFeeAmount(CollectionUtils.sum(partyFees, TmsFeeDO::getAmount))
                    .setDraftStatementId(draft != null ? draft.getId() : null)
                    .setDraftStatementNo(draft != null ? draft.getNo() : null));
        });
        list.sort(Comparator.comparing(TmsStatementCandidatePartyRespVO::getPartyId));
        return list;
    }

    @Override
    public List<TmsStatementCandidateFeeRespVO> getCandidateFeeList(TmsStatementCandidateFeeReqVO reqVO) {
        List<TmsFeeDO> fees = feeService.getUnbilledFeeList(reqVO.getDirection(), reqVO.getPartyType(),
                reqVO.getPartyId(), getPeriodEndTime(reqVO.getPeriodEnd()));
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(fees, TmsFeeDO::getOrderId, fee -> fee.getOrderId() != null));
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(
                convertSet(fees, TmsFeeDO::getTripId, fee -> fee.getTripId() != null));
        Set<Long> blockedIds = receiptService.getBlockedFeeIds(fees);
        return BeanUtils.toBean(fees, TmsStatementCandidateFeeRespVO.class, vo -> {
            MapUtils.findAndThen(orderMap, vo.getOrderId(), order -> vo.setOrderNo(order.getNo()));
            MapUtils.findAndThen(tripMap, vo.getTripId(), trip -> vo.setTripNo(trip.getNo()));
            boolean blocked = blockedIds.contains(vo.getId());
            vo.setSelectable(!blocked).setBlockReason(blocked ? "电子回单未核收" : null);
        });
    }

    private LocalDateTime getPeriodEndTime(LocalDate periodEnd) {
        return periodEnd.atTime(LocalTime.of(23, 59, 59));
    }

    // ==================== 草稿 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createStatement(TmsStatementCreateReqVO createReqVO) {
        // 1.1 校验往来方存在
        String partyName = feeService.getPartyName(createReqVO.getPartyType(), createReqVO.getPartyId());
        // 1.2 获得到期日，未填写时按往来方的账期天数推算
        LocalDate dueDate = createReqVO.getDueDate();
        if (dueDate == null) {
            dueDate = createReqVO.getPeriodEnd().plusDays(
                    getAccountPeriodDays(createReqVO.getPartyType(), createReqVO.getPartyId()));
        }
        // 1.3 生成对账单号，并校验唯一
        String no = noRedisDAO.generate(TmsNoRedisDAO.STATEMENT_NO_PREFIX);
        validateStatementNoUnique(null, no);

        // 2. 插入对账单
        TmsStatementDO statement = BeanUtils.toBean(createReqVO, TmsStatementDO.class)
                .setNo(no).setPartyName(partyName).setDueDate(dueDate)
                .setFeeAmount(0L).setNetAmount(0L).setPaidAmount(0L)
                .setStatus(TmsStatementStatusEnum.DRAFT.getStatus())
                .setSettlementStatus(TmsSettlementStatusEnum.NONE.getStatus())
                .setCustomerConfirmStatus(TmsCustomerConfirmStatusEnum.NOT_SENT.getStatus());
        statementMapper.insert(statement);

        // 3. 费用入账
        billFees(statement, createReqVO.getFeeIds());
        return statement.getId();
    }

    private int getAccountPeriodDays(Integer partyType, Long partyId) {
        if (TmsPartyTypeEnum.CUSTOMER.getType().equals(partyType)) {
            return customerService.validateCustomerExists(partyId).getAccountPeriodDays();
        }
        if (TmsPartyTypeEnum.CARRIER.getType().equals(partyType)) {
            return carrierService.validateCarrierExists(partyId).getAccountPeriodDays();
        }
        return 0;
    }

    /**
     * 校验对账单号唯一
     *
     * @param id 编号，新增时为空
     * @param no 对账单号
     */
    @VisibleForTesting
    void validateStatementNoUnique(Long id, String no) {
        TmsStatementDO statement = statementMapper.selectByNo(no);
        if (statement != null && ObjUtil.notEqual(statement.getId(), id)) {
            throw exception(STATEMENT_NO_DUPLICATE, no);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void addStatementFees(TmsStatementAddFeesReqVO reqVO) {
        // 1.1 锁定草稿对账单
        TmsStatementDO statement = lockDraftStatement(reqVO.getId());
        // 1.2 校验账期只能延长
        if (reqVO.getPeriodEnd() != null && reqVO.getPeriodEnd().isBefore(statement.getPeriodEnd())) {
            throw exception(STATEMENT_PERIOD_INVALID);
        }

        // 2. 按需延长账期
        if (reqVO.getPeriodEnd() != null) {
            TmsStatementDO updateObj = new TmsStatementDO().setId(statement.getId())
                    .setPeriodEnd(reqVO.getPeriodEnd());
            statementMapper.updateById(updateObj);
            statement.setPeriodEnd(reqVO.getPeriodEnd());
        }

        // 3. 费用入账
        billFees(statement, reqVO.getFeeIds());
    }

    /**
     * 费用入账：锁定派车单，与反核收、作废、改规则互斥；先按未入账占用费用，再读取金额校验，不通过时整体回滚
     *
     * @param statement 对账单
     * @param feeIds 费用编号数组
     */
    private void billFees(TmsStatementDO statement, List<Long> feeIds) {
        // 1.1 锁定费用涉及的派车单
        Set<Long> distinctIds = new HashSet<>(feeIds);
        List<TmsFeeDO> fees = feeService.getFeeList(distinctIds);
        Set<Long> tripIds = convertSet(fees, TmsFeeDO::getTripId, fee -> fee.getTripId() != null);
        List<TmsTripOrderDO> tripOrders = tripService.getActiveTripOrderListByOrderIds(
                convertSet(fees, TmsFeeDO::getOrderId, fee -> fee.getOrderId() != null));
        tripIds.addAll(convertSet(tripOrders, TmsTripOrderDO::getTripId));
        new TreeSet<>(tripIds).forEach(tripService::lockTrip);
        // 1.2 占用费用，防止重复入账
        int updateCount = feeService.updateFeeListStatementId(distinctIds, statement.getId());
        if (updateCount != distinctIds.size()) {
            throw exception(STATEMENT_FEE_NOT_AVAILABLE);
        }
        // 1.3 读取占用后的费用，校验与对账单一致
        fees = feeService.getFeeList(distinctIds);
        if (anyMatch(fees, fee -> ObjUtil.notEqual(fee.getDirection(), statement.getDirection())
                || ObjUtil.notEqual(fee.getPartyType(), statement.getPartyType())
                || ObjUtil.notEqual(fee.getPartyId(), statement.getPartyId())
                || fee.getOccurTime().isAfter(getPeriodEndTime(statement.getPeriodEnd())))) {
            throw exception(STATEMENT_FEE_PARTY_MISMATCH);
        }
        // 1.4 校验电子回单已核收
        Set<Long> blockedIds = receiptService.getBlockedFeeIds(fees);
        if (CollUtil.isNotEmpty(blockedIds)) {
            throw exception(STATEMENT_FEE_RECEIPT_NOT_AUDITED, CollUtil.join(blockedIds, "、"));
        }

        // 2.1 插入对账单明细
        List<TmsStatementItemDO> statementItems = convertList(fees, fee -> new TmsStatementItemDO()
                .setStatementId(statement.getId()).setItemType(TmsStatementItemTypeEnum.FEE.getType())
                .setFeeId(fee.getId()).setAmount(fee.getAmount()));
        statementItemMapper.insertBatch(statementItems);
        // 2.2 重新计算金额
        refreshStatementAmount(statement.getId());
    }

    /**
     * 按明细重新计算对账单的费用合计、净额
     *
     * @param id 编号
     */
    private void refreshStatementAmount(Long id) {
        // 1. 汇总明细
        List<TmsStatementItemDO> items = getStatementItemList(Collections.singleton(id));
        List<TmsStatementItemDO> feeItems = filterList(items,
                item -> TmsStatementItemTypeEnum.FEE.getType().equals(item.getItemType()));
        long feeAmount = CollectionUtils.sum(feeItems, TmsStatementItemDO::getAmount);
        long netAmount = CollectionUtils.sum(items, TmsStatementItemDO::getAmount);
        // 2. 更新对账单
        TmsStatementDO updateObj = new TmsStatementDO().setId(id).setFeeAmount(feeAmount).setNetAmount(netAmount);
        statementMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void removeStatementFee(TmsStatementItemReqVO reqVO) {
        // 1.1 锁定草稿对账单
        lockDraftStatement(reqVO.getId());
        // 1.2 校验费用明细
        TmsStatementItemDO item = validateStatementItem(reqVO, TmsStatementItemTypeEnum.FEE);

        // 2.1 释放费用
        feeService.updateFeeListStatementIdToNull(Collections.singleton(item.getFeeId()), reqVO.getId());
        // 2.2 删除明细
        statementItemMapper.deleteById(item.getId());
        // 2.3 重新计算金额
        refreshStatementAmount(reqVO.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long addStatementAdjust(TmsStatementAddAdjustReqVO reqVO) {
        // 1. 锁定草稿对账单
        lockDraftStatement(reqVO.getId());

        // 2.1 插入调差明细
        TmsStatementItemDO item = new TmsStatementItemDO().setStatementId(reqVO.getId())
                .setItemType(TmsStatementItemTypeEnum.ADJUST.getType()).setAmount(reqVO.getAmount())
                .setAdjustReason(reqVO.getAdjustReason()).setRemark(reqVO.getRemark());
        statementItemMapper.insert(item);
        // 2.2 重新计算金额
        refreshStatementAmount(reqVO.getId());
        return item.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void deleteStatementAdjust(TmsStatementItemReqVO reqVO) {
        // 1.1 锁定草稿对账单
        lockDraftStatement(reqVO.getId());
        // 1.2 校验调差明细
        TmsStatementItemDO item = validateStatementItem(reqVO, TmsStatementItemTypeEnum.ADJUST);

        // 2.1 删除明细
        statementItemMapper.deleteById(item.getId());
        // 2.2 重新计算金额
        refreshStatementAmount(reqVO.getId());
    }

    @VisibleForTesting
    TmsStatementItemDO validateStatementItem(TmsStatementItemReqVO reqVO, TmsStatementItemTypeEnum itemType) {
        TmsStatementItemDO item = statementItemMapper.selectById(reqVO.getItemId());
        if (item == null || ObjUtil.notEqual(item.getStatementId(), reqVO.getId())
                || ObjUtil.notEqual(item.getItemType(), itemType.getType())) {
            throw exception(STATEMENT_ITEM_NOT_EXISTS);
        }
        return item;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void deleteStatement(Long id) {
        // 1. 锁定草稿对账单
        lockDraftStatement(id);

        // 2.1 释放费用
        List<TmsStatementItemDO> items = getStatementItemList(Collections.singleton(id));
        Set<Long> feeIds = convertSet(items, TmsStatementItemDO::getFeeId, item -> item.getFeeId() != null);
        if (CollUtil.isNotEmpty(feeIds)) {
            feeService.updateFeeListStatementIdToNull(feeIds, id);
        }
        // 2.2 删除对账单
        statementMapper.deleteById(id);
        // 2.3 删除明细
        statementItemMapper.deleteListByStatementId(id);
    }

    private TmsStatementDO lockDraftStatement(Long id) {
        TmsStatementDO statement = lockStatement(id);
        if (ObjUtil.notEqual(statement.getStatus(), TmsStatementStatusEnum.DRAFT.getStatus())) {
            throw exception(STATEMENT_NOT_DRAFT);
        }
        return statement;
    }

    private TmsStatementDO lockStatement(Long id) {
        TmsStatementDO statement = statementMapper.selectByIdForUpdate(id);
        if (statement == null) {
            throw exception(STATEMENT_NOT_EXISTS);
        }
        return statement;
    }

    // ==================== 确认 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirmStatement(TmsStatementConfirmReqVO reqVO, Long userId) {
        // 1.1 锁定草稿对账单
        Long id = reqVO.getId();
        TmsStatementDO statement = lockDraftStatement(id);
        // 1.2 校验存在费用
        List<TmsStatementItemDO> items = getStatementItemList(Collections.singleton(id));
        if (!anyMatch(items, item -> TmsStatementItemTypeEnum.FEE.getType().equals(item.getItemType()))) {
            throw exception(STATEMENT_ITEM_EMPTY);
        }
        // 1.3 校验金额与页面一致
        if (ObjUtil.notEqual(statement.getNetAmount(), reqVO.getExpectedNetAmount())) {
            throw exception(STATEMENT_NET_AMOUNT_CHANGED);
        }
        // 1.4 校验净额不为负
        if (statement.getNetAmount() < 0) {
            throw exception(STATEMENT_NET_AMOUNT_NEGATIVE);
        }

        // 2. 更新对账单；货主的应收对账单，确认后立即对货主可见
        boolean settled = statement.getNetAmount() == 0;
        boolean customerReceivable = TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(statement.getDirection())
                && TmsPartyTypeEnum.CUSTOMER.getType().equals(statement.getPartyType());
        TmsStatementDO updateObj = new TmsStatementDO()
                .setStatus(TmsStatementStatusEnum.CONFIRMED.getStatus())
                .setConfirmUserId(userId).setConfirmTime(LocalDateTime.now())
                .setSettlementStatus(settled ? TmsSettlementStatusEnum.ALL.getStatus()
                        : TmsSettlementStatusEnum.NONE.getStatus())
                .setCustomerConfirmStatus(customerReceivable ? TmsCustomerConfirmStatusEnum.PENDING.getStatus()
                        : TmsCustomerConfirmStatusEnum.NOT_SENT.getStatus());
        int updateCount = statementMapper.updateByIdAndStatus(id, TmsStatementStatusEnum.DRAFT.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(STATEMENT_NOT_DRAFT);
        }

        // 3. 直接结清时，更新订单结算状态
        if (settled) {
            refreshOrderSettlementStatusByStatementIds(Collections.singleton(id));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_STATEMENT_TYPE, subType = TMS_STATEMENT_UNCONFIRM_SUB_TYPE, bizNo = "{{#id}}",
            success = TMS_STATEMENT_UNCONFIRM_SUCCESS)
    public void unconfirmStatement(Long id) {
        // 1.1 锁定对账单，并校验已确认
        TmsStatementDO statement = lockStatement(id);
        if (ObjUtil.notEqual(statement.getStatus(), TmsStatementStatusEnum.CONFIRMED.getStatus())) {
            throw exception(STATEMENT_NOT_CONFIRMED);
        }
        // 1.2 校验未核销
        if (statement.getPaidAmount() > 0) {
            throw exception(STATEMENT_UNCONFIRM_FAIL_PAID);
        }

        // 2.1 恢复草稿，货主不再可见
        int updateCount = statementMapper.updateDraftByIdAndStatus(id, TmsStatementStatusEnum.CONFIRMED.getStatus());
        if (updateCount == 0) {
            throw exception(STATEMENT_NOT_CONFIRMED);
        }
        // 2.2 更新订单结算状态
        refreshOrderSettlementStatusByStatementIds(Collections.singleton(id));

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("statement", statement);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirmStatementByCustomer(Long id, Long netAmount) {
        // 1. 锁定对账单，并校验待货主确认
        lockPendingCustomerStatement(id, netAmount);

        // 2. 更新对账单
        TmsStatementDO updateObj = new TmsStatementDO().setCustomerConfirmTime(LocalDateTime.now())
                .setCustomerConfirmStatus(TmsCustomerConfirmStatusEnum.CONFIRMED.getStatus());
        updatePendingCustomerStatement(id, updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void disputeStatementByCustomer(Long id, Long netAmount, String reason) {
        // 1.1 锁定对账单，并校验待货主确认
        TmsStatementDO statement = lockPendingCustomerStatement(id, netAmount);
        // 1.2 校验未核销
        if (statement.getPaidAmount() > 0) {
            throw exception(STATEMENT_PORTAL_STATUS_INVALID);
        }

        // 2. 更新对账单
        TmsStatementDO updateObj = new TmsStatementDO().setDisputeReason(reason).setDisputeTime(LocalDateTime.now())
                .setCustomerConfirmStatus(TmsCustomerConfirmStatusEnum.DISPUTED.getStatus());
        updatePendingCustomerStatement(id, updateObj);
    }

    /**
     * 锁定待货主确认的对账单；先校验状态，再校验净额与货主页面所见一致
     *
     * @param id 编号
     * @param netAmount 页面所见净额，单位：分
     * @return 对账单
     */
    private TmsStatementDO lockPendingCustomerStatement(Long id, Long netAmount) {
        TmsStatementDO statement = lockStatement(id);
        if (ObjUtil.notEqual(statement.getStatus(), TmsStatementStatusEnum.CONFIRMED.getStatus())
                || ObjUtil.notEqual(statement.getCustomerConfirmStatus(),
                TmsCustomerConfirmStatusEnum.PENDING.getStatus())) {
            throw exception(STATEMENT_PORTAL_STATUS_INVALID);
        }
        if (ObjUtil.notEqual(statement.getNetAmount(), netAmount)) {
            throw exception(STATEMENT_NET_AMOUNT_CHANGED);
        }
        return statement;
    }

    /**
     * 更新待货主确认的对账单；按确认状态条件更新，防止重复确认、异议
     *
     * @param id 编号
     * @param updateObj 更新内容
     */
    private void updatePendingCustomerStatement(Long id, TmsStatementDO updateObj) {
        int updateCount = statementMapper.updateByIdAndCustomerConfirmStatus(id,
                TmsCustomerConfirmStatusEnum.PENDING.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(STATEMENT_PORTAL_STATUS_INVALID);
        }
    }

    // ==================== 核销 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleStatement(List<TmsPaymentItemDO> items) {
        // 1. 按编号升序核销，防止多笔收付款互相死锁
        items.stream().sorted(Comparator.comparing(TmsPaymentItemDO::getStatementId)).forEach(item -> {
            int updateCount = statementMapper.updatePaidAmountIncr(item.getStatementId(), item.getAmount());
            if (updateCount == 0) {
                TmsStatementDO statement = statementMapper.selectById(item.getStatementId());
                throw exception(PAYMENT_STATEMENT_NOT_SETTLEABLE,
                        statement != null ? statement.getNo() : item.getStatementId());
            }
        });

        // 2. 更新订单结算状态
        refreshOrderSettlementStatusByStatementIds(convertSet(items, TmsPaymentItemDO::getStatementId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rollbackSettleStatement(List<TmsPaymentItemDO> items) {
        // 1. 按编号升序回滚
        items.stream().sorted(Comparator.comparing(TmsPaymentItemDO::getStatementId)).forEach(item -> {
            int updateCount = statementMapper.updatePaidAmountDecr(item.getStatementId(), item.getAmount());
            if (updateCount == 0) {
                throw exception(PAYMENT_STATEMENT_NOT_SETTLEABLE, item.getStatementId());
            }
        });

        // 2. 更新订单结算状态
        refreshOrderSettlementStatusByStatementIds(convertSet(items, TmsPaymentItemDO::getStatementId));
    }

    /**
     * 刷新对账单关联的应收订单的结算状态
     *
     * @param statementIds 对账单编号数组
     */
    private void refreshOrderSettlementStatusByStatementIds(Collection<Long> statementIds) {
        // 1. 查询对账单关联的费用
        List<TmsStatementItemDO> items = getStatementItemList(statementIds);
        Set<Long> feeIds = convertSet(items, TmsStatementItemDO::getFeeId, item -> item.getFeeId() != null);
        List<TmsFeeDO> fees = feeService.getFeeList(feeIds);
        // 2. 刷新应收费用所属的订单
        Set<Long> orderIds = convertSet(fees, TmsFeeDO::getOrderId, fee -> fee.getOrderId() != null
                && TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(fee.getDirection()));
        refreshOrderSettlementStatus(orderIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshOrderSettlementStatus(Collection<Long> orderIds) {
        if (CollUtil.isEmpty(orderIds)) {
            return;
        }
        // 1. 按编号升序锁定订单，再汇总应收，防止不同账单并发核销时覆盖结算状态
        List<TmsOrderDO> orders = orderService.lockOrderList(orderIds);
        List<TmsFeeDO> fees = feeService.getFeeListByOrderIds(orderIds,
                TmsFeeDirectionEnum.RECEIVABLE.getDirection());
        Map<Long, List<TmsFeeDO>> feeMap = convertMultiMap(fees, TmsFeeDO::getOrderId);
        Map<Long, TmsStatementDO> statementMap = getStatementMap(
                convertSet(fees, TmsFeeDO::getStatementId, fee -> fee.getStatementId() != null));
        // 2. 逐个订单计算，有变化时更新；按编号升序，防止死锁
        orders.stream().sorted(Comparator.comparing(TmsOrderDO::getId)).forEach(order -> {
            Integer status = calculateSettlementStatus(order,
                    feeMap.getOrDefault(order.getId(), Collections.emptyList()), statementMap).getStatus();
            if (ObjUtil.notEqual(status, order.getSettlementStatus())) {
                orderService.updateOrderSettlementStatus(order.getId(), status);
            }
        });
    }

    /**
     * 计算订单的结算状态
     *
     * @param order 订单
     * @param fees 订单的应收费用
     * @param statementMap 对账单 Map，key 为对账单编号
     * @return 结算状态
     */
    private TmsSettlementStatusEnum calculateSettlementStatus(TmsOrderDO order, List<TmsFeeDO> fees,
                                                              Map<Long, TmsStatementDO> statementMap) {
        List<Integer> statuses = convertList(fees, fee -> {
            TmsStatementDO statement = statementMap.get(fee.getStatementId());
            return statement != null ? statement.getSettlementStatus() : TmsSettlementStatusEnum.NONE.getStatus();
        });
        // 情况一：没有任何核销
        if (statuses.stream().allMatch(TmsSettlementStatusEnum.NONE.getStatus()::equals)) {
            return TmsSettlementStatusEnum.NONE;
        }
        // 情况二：全部结清；大宗订单还有未签收的批次时，后续仍会产生应收
        boolean bulkUnsigned = TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode())
                && ObjUtil.notEqual(order.getStatus(), TmsOrderStatusEnum.SIGNED.getStatus());
        return !bulkUnsigned && statuses.stream().allMatch(TmsSettlementStatusEnum.ALL.getStatus()::equals)
                ? TmsSettlementStatusEnum.ALL : TmsSettlementStatusEnum.PART;
    }

    // ==================== 查询 ====================

    @Override
    public TmsStatementDO getStatement(Long id) {
        return statementMapper.selectById(id);
    }

    @Override
    public PageResult<TmsStatementDO> getStatementPage(TmsStatementPageReqVO pageReqVO) {
        return statementMapper.selectPage(pageReqVO);
    }

    @Override
    public List<TmsStatementDO> getStatementList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return statementMapper.selectByIds(ids);
    }

    @Override
    public Set<Long> getStatementIdsByNo(String no) {
        if (StrUtil.isEmpty(no)) {
            return null;
        }
        List<TmsStatementDO> statements = statementMapper.selectListByNoLike(no, NO_LIKE_MAX_COUNT);
        return convertSet(statements, TmsStatementDO::getId);
    }

    @Override
    public List<TmsStatementItemDO> getStatementItemList(Collection<Long> statementIds) {
        if (CollUtil.isEmpty(statementIds)) {
            return Collections.emptyList();
        }
        return statementItemMapper.selectListByStatementIds(statementIds);
    }

    @Override
    public PageResult<TmsStatementItemDO> getStatementItemPage(PageParam pageParam, Long statementId) {
        return statementItemMapper.selectPageByStatementId(pageParam, statementId);
    }

    @Override
    public List<TmsStatementDO> getUnsettledStatementList(Integer direction, Integer partyType, Long partyId) {
        return statementMapper.selectListByUnsettled(direction, partyType, partyId);
    }

    @Override
    public PageResult<TmsStatementDO> getPortalStatementPage(PageParam pageParam, Long customerId, String no,
                                                             YearMonth month, Integer customerConfirmStatus) {
        return statementMapper.selectPortalPage(pageParam, customerId, no, month != null ? month.atDay(1) : null,
                month != null ? month.atEndOfMonth() : null, customerConfirmStatus);
    }

    @Override
    public Long getUnpaidReceivableAmountByCustomerId(Long customerId) {
        return statementMapper.selectUnpaidReceivableSumByCustomerId(customerId);
    }

}
