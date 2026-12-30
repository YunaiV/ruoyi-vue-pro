package cn.iocoder.yudao.module.tms.service.portal.shipper;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementDisputeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementItemPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementItemRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * 货主端运费对账 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ShipperPortalStatementServiceImpl implements ShipperPortalStatementService {

    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    private TmsStatementService statementService;
    @Resource
    private TmsFeeService feeService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsReceiptService receiptService;

    @Override
    public TmsStatementDO getStatement(Long id, Long userId) {
        Long customerId = getCustomerId(userId);
        TmsStatementDO statement = id != null ? statementService.getStatement(id) : null;
        if (statement == null || ObjUtil.notEqual(statement.getPartyId(), customerId)
                || ObjUtil.notEqual(statement.getPartyType(), TmsPartyTypeEnum.CUSTOMER.getType())
                || ObjUtil.notEqual(statement.getDirection(), TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                || ObjUtil.notEqual(statement.getStatus(), TmsStatementStatusEnum.CONFIRMED.getStatus())
                || TmsCustomerConfirmStatusEnum.NOT_SENT.getStatus().equals(statement.getCustomerConfirmStatus())) {
            throw exception(STATEMENT_NOT_EXISTS);
        }
        return statement;
    }

    private Long getCustomerId(Long userId) {
        return partyUserService.validateEnabledPartyUser(userId, TmsPartyTypeEnum.CUSTOMER.getType()).getPartyId();
    }

    @Override
    public PageResult<TmsStatementDO> getStatementPage(ShipperPortalStatementPageReqVO pageReqVO, Long userId) {
        YearMonth month = StrUtil.isNotEmpty(pageReqVO.getMonth()) ? YearMonth.parse(pageReqVO.getMonth()) : null;
        return statementService.getPortalStatementPage(pageReqVO, getCustomerId(userId), pageReqVO.getStatementNo(),
                month, pageReqVO.getPortalStatus());
    }

    @Override
    public PageResult<ShipperPortalStatementItemRespVO> getStatementItemPage(
            ShipperPortalStatementItemPageReqVO pageReqVO, Long userId) {
        // 1. 查询自己对账单的明细
        TmsStatementDO statement = getStatement(pageReqVO.getStatementId(), userId);
        PageResult<TmsStatementItemDO> pageResult = statementService.getStatementItemPage(pageReqVO,
                statement.getId());
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }

        // 2.1 批量查询费用、订单、回单
        Map<Long, TmsFeeDO> feeMap = feeService.getFeeMap(convertSet(pageResult.getList(),
                TmsStatementItemDO::getFeeId, item -> item.getFeeId() != null));
        Set<Long> orderIds = convertSet(feeMap.values(), TmsFeeDO::getOrderId);
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(orderIds);
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(orderIds);
        // 2.2 拼接明细
        return new PageResult<>(convertList(pageResult.getList(), item -> {
            ShipperPortalStatementItemRespVO vo = new ShipperPortalStatementItemRespVO()
                    .setFreightAmount(item.getAmount());
            TmsFeeDO fee = feeMap.get(item.getFeeId());
            if (fee == null) {
                vo.setFeeItemName("优惠调差");
                return vo;
            }
            return fillStatementItem(vo, fee, orderMap.get(fee.getOrderId()), receipts);
        }), pageResult.getTotal());
    }

    /**
     * 填充费用对应的订单、签收、计费信息
     *
     * @param vo 对账单明细
     * @param fee 费用
     * @param order 订单，可为空
     * @param receipts 回单列表
     * @return 对账单明细
     */
    private ShipperPortalStatementItemRespVO fillStatementItem(ShipperPortalStatementItemRespVO vo, TmsFeeDO fee,
                                                               TmsOrderDO order, List<TmsReceiptDO> receipts) {
        if (order == null) {
            vo.setFeeItemName(TmsFeeTypeEnum.getName(fee.getFeeType()));
            return vo;
        }
        // 1. 订单、签收信息；大宗按车计费时，取对应车次的回单
        List<TmsReceiptDO> orderReceipts = filterList(receipts, item -> item.getOrderId().equals(order.getId())
                && (fee.getTripId() == null || fee.getTripId().equals(item.getTripId())));
        TmsReceiptDO receipt = CollUtil.getLast(orderReceipts);
        vo.setOrderNo(order.getNo()).setCustomerOrderNo(order.getSourceNo())
                .setOriginCity(TmsTripUtils.getCityName(order.getSenderAreaId()))
                .setDestinationCity(TmsTripUtils.getCityName(order.getReceiverAreaId()))
                .setSignTime(receipt != null ? receipt.getSignTime() : null)
                .setFeeItemName(TmsFeeTypeEnum.getName(fee.getFeeType()));
        // 2. 运费返回计费数量
        if (TmsFeeSourceTypeEnum.RECEIPT.getType().equals(fee.getSourceType())) {
            vo.setBillingWeight(receipt != null ? receipt.getReceiveWeight() : null);
        } else if (TmsFeeSourceTypeEnum.ORDER.getType().equals(fee.getSourceType())) {
            vo.setBillingWeight(order.getPlannedWeight()).setBillingVolume(order.getPlannedVolume());
        }
        return vo;
    }

    @Override
    public void confirmStatement(ShipperPortalStatementConfirmReqVO reqVO, Long userId) {
        // 1. 校验对账单属于当前货主
        getStatement(reqVO.getId(), userId);
        // 2. 确认对账单
        statementService.confirmStatementByCustomer(reqVO.getId(), reqVO.getNetAmount());
    }

    @Override
    public void disputeStatement(ShipperPortalStatementDisputeReqVO reqVO, Long userId) {
        // 1. 校验对账单属于当前货主
        getStatement(reqVO.getId(), userId);
        // 2. 提出异议
        statementService.disputeStatementByCustomer(reqVO.getId(), reqVO.getNetAmount(), reqVO.getReason());
    }

}
