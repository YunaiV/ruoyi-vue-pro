package cn.iocoder.yudao.module.tms.service.finance.fee;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeSourceTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.bo.TmsProfitStatRespBO;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.util.TmsFeeUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * TMS 毛利 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsProfitServiceImpl implements TmsProfitService {

    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsCustomerService customerService;
    @Resource
    private TmsFeeService feeService;

    @Override
    public TmsProfitRespVO getOrderProfit(Long orderId) {
        TmsOrderDO order = orderService.validateOrderExists(orderId);
        List<TmsProfitRespVO> profits = buildOrderProfits(Collections.singletonList(order));
        return CollUtil.getFirst(profits);
    }

    @Override
    public PageResult<TmsProfitRespVO> getProfitPage(TmsProfitPageReqVO pageReqVO) {
        LocalDateTime startTime = ArrayUtil.get(pageReqVO.getCreateTime(), 0);
        LocalDateTime endTime = ArrayUtil.get(pageReqVO.getCreateTime(), 1);
        String keyword = pageReqVO.getKeyword();
        // 情况一：按派车单
        if ("trip".equals(pageReqVO.getDimension())) {
            PageResult<TmsTripDO> pageResult = tripService.getProfitTripPage(pageReqVO, keyword, startTime, endTime);
            return new PageResult<>(buildTripProfits(pageResult.getList()), pageResult.getTotal());
        }
        // 情况二：按货主
        if ("customer".equals(pageReqVO.getDimension())) {
            TmsCustomerPageReqVO customerReqVO = new TmsCustomerPageReqVO().setKeyword(keyword);
            customerReqVO.setPageNo(pageReqVO.getPageNo()).setPageSize(pageReqVO.getPageSize());
            PageResult<TmsCustomerDO> pageResult = customerService.getCustomerPage(customerReqVO);
            return new PageResult<>(buildCustomerProfits(pageResult.getList(), startTime, endTime),
                    pageResult.getTotal());
        }
        // 情况三：按订单
        PageResult<TmsOrderDO> pageResult = orderService.getProfitOrderPage(pageReqVO, keyword, startTime, endTime);
        return new PageResult<>(buildOrderProfits(pageResult.getList()), pageResult.getTotal());
    }

    private List<TmsProfitRespVO> buildOrderProfits(List<TmsOrderDO> orders) {
        // 1.1 批量查询直属费用、有效配载
        Set<Long> orderIds = convertSet(orders, TmsOrderDO::getId);
        Map<Long, List<TmsFeeDO>> feeMap = feeService.getFeeMapByOrderIds(orderIds, null);
        List<TmsTripOrderDO> tripOrders = tripService.getActiveTripOrderListByOrderIds(orderIds);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = convertMultiMap(tripOrders, TmsTripOrderDO::getOrderId);
        // 1.2 批量查询派车单的共享应付、均摊成本
        Set<Long> tripIds = convertSet(tripOrders, TmsTripOrderDO::getTripId);
        List<TmsFeeDO> sharedFees = feeService.getSharedFeeListByTripIds(tripIds);
        Set<Long> costedTripIds = convertSet(sharedFees, TmsFeeDO::getTripId, this::isCostFee);
        Map<Long, Map<Long, Long>> allocatedCostMap = getAllocatedCostMap(tripIds);
        // 2. 拼接结果
        return convertList(orders, order -> {
            List<TmsFeeDO> fees = feeMap.getOrDefault(order.getId(), Collections.emptyList());
            List<TmsTripOrderDO> orderTripOrders = tripOrderMap.getOrDefault(order.getId(), Collections.emptyList());
            return buildProfit(sumFee(fees, TmsFeeDirectionEnum.RECEIVABLE),
                    sumFee(fees, TmsFeeDirectionEnum.PAYABLE),
                    CollectionUtils.sum(orderTripOrders,
                            item -> allocatedCostMap.get(item.getTripId()).get(order.getId())))
                    .setId(order.getId()).setNo(order.getNo()).setName(order.getCustomerName())
                    .setTransportMode(order.getTransportMode())
                    .setCosted(anyMatch(fees, this::isCostFee)
                            || anyMatch(orderTripOrders, item -> costedTripIds.contains(item.getTripId())));
        });
    }

    /**
     * 判断是否成本费用，异常扣款不视为成本已归集
     *
     * @param fee 费用
     * @return 是否成本费用
     */
    private boolean isCostFee(TmsFeeDO fee) {
        return TmsFeeDirectionEnum.PAYABLE.getDirection().equals(fee.getDirection())
                && ObjUtil.notEqual(fee.getSourceType(), TmsFeeSourceTypeEnum.EXCEPTION.getType());
    }

    private long sumFee(List<TmsFeeDO> fees, TmsFeeDirectionEnum direction) {
        return CollectionUtils.sum(filterList(fees, fee -> direction.getDirection().equals(fee.getDirection())),
                TmsFeeDO::getAmount);
    }

    private TmsProfitRespVO buildProfit(long receivableAmount, long directCost, long allocatedCost) {
        long profit = receivableAmount - directCost - allocatedCost;
        // 应收为 0 时，毛利率没有意义
        BigDecimal profitRate = receivableAmount == 0 ? null : BigDecimal.valueOf(profit)
                .multiply(NumberUtils.ONE_HUNDRED)
                .divide(BigDecimal.valueOf(receivableAmount), 2, RoundingMode.HALF_UP);
        return new TmsProfitRespVO().setReceivableAmount(receivableAmount).setDirectCost(directCost)
                .setAllocatedCost(allocatedCost).setProfit(profit).setProfitRate(profitRate);
    }

    private List<TmsProfitRespVO> buildTripProfits(List<TmsTripDO> trips) {
        // 1. 批量查询配载、订单、直属费用、共享应付
        Set<Long> tripIds = convertSet(trips, TmsTripDO::getId);
        List<TmsTripOrderDO> tripOrders = tripService.getTripOrderListByTripIds(tripIds);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = convertMultiMap(tripOrders, TmsTripOrderDO::getTripId);
        Set<Long> orderIds = convertSet(tripOrders, TmsTripOrderDO::getOrderId);
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(orderIds);
        Map<Long, List<TmsFeeDO>> feeMap = feeService.getFeeMapByOrderIds(orderIds, null);
        Map<Long, List<TmsFeeDO>> sharedFeeMap = feeService.getSharedFeeMapByTripIds(tripIds);
        // 2. 拼接结果；订单拆多车时，未指定车次的费用按本车实装量占比计入
        return convertList(trips, trip -> {
            long receivableAmount = 0L;
            long directCost = 0L;
            List<TmsTripOrderDO> items = tripOrderMap.getOrDefault(trip.getId(), Collections.emptyList());
            for (TmsTripOrderDO item : items) {
                BigDecimal dispatchedMeasure = orderMap.get(item.getOrderId()).getDispatchedMeasure();
                List<TmsFeeDO> fees = feeMap.getOrDefault(item.getOrderId(), Collections.emptyList());
                for (TmsFeeDO fee : fees) {
                    long amount = getTripFeeAmount(fee, item, dispatchedMeasure);
                    if (TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(fee.getDirection())) {
                        receivableAmount += amount;
                    } else {
                        directCost += amount;
                    }
                }
            }
            long sharedCost = CollectionUtils.sum(sharedFeeMap.get(trip.getId()), TmsFeeDO::getAmount);
            return buildProfit(receivableAmount, directCost, sharedCost).setId(trip.getId()).setNo(trip.getNo())
                    .setName(trip.getVehicleNo()).setCosted(sharedCost != 0 || directCost != 0);
        });
    }

    private long getTripFeeAmount(TmsFeeDO fee, TmsTripOrderDO tripOrder, BigDecimal dispatchedMeasure) {
        if (fee.getTripId() != null) {
            return fee.getTripId().equals(tripOrder.getTripId()) ? fee.getAmount() : 0L;
        }
        if (dispatchedMeasure.signum() == 0) {
            return 0L;
        }
        return BigDecimal.valueOf(fee.getAmount()).multiply(tripOrder.getLoadedMeasure())
                .divide(dispatchedMeasure, 0, RoundingMode.HALF_UP).longValueExact();
    }

    // TODO DONE @AI：TmsProfitMapper 5 处 @Select 原生 SQL 已全部消除并删除该 Mapper，统一通过 TmsOrderService#getProfitOrderList 与 buildOrderProfits 在 Service 层聚合，保证与 TmsFeeUtils#allocateSharedCost 单一口径并自动生效多租户与逻辑删除
    private List<TmsProfitRespVO> buildCustomerProfits(List<TmsCustomerDO> customers, LocalDateTime startTime,
                                                       LocalDateTime endTime) {
        if (CollUtil.isEmpty(customers)) {
            return Collections.emptyList();
        }
        // 1. 查询范围内已受理订单，按货主分组汇总毛利
        Set<Long> customerIds = convertSet(customers, TmsCustomerDO::getId);
        List<TmsOrderDO> orders = orderService.getProfitOrderList(startTime, endTime, customerIds);
        Map<Long, List<TmsOrderDO>> orderMap = convertMultiMap(orders, TmsOrderDO::getCustomerId);
        Map<Long, TmsProfitRespVO> orderProfitMap = convertMap(buildOrderProfits(orders), TmsProfitRespVO::getId);
        // 2. 拼接货主维度毛利
        return convertList(customers, customer -> {
            List<TmsOrderDO> customerOrders = orderMap.getOrDefault(customer.getId(), Collections.emptyList());
            if (CollUtil.isEmpty(customerOrders)) {
                return buildProfit(0L, 0L, 0L).setId(customer.getId()).setNo(customer.getName())
                        .setName(customer.getCode()).setCosted(false);
            }
            TmsProfitStatRespBO stat = buildProfitStat(convertList(customerOrders,
                    order -> orderProfitMap.get(order.getId())));
            return buildProfit(stat.getReceivableAmount(), stat.getDirectCost(), stat.getAllocatedCost())
                    .setId(customer.getId()).setNo(customer.getName()).setName(customer.getCode())
                    .setCosted(stat.getCostedOrderCount().equals(stat.getOrderCount()));
        });
    }

    @Override
    public Map<Long, Map<Long, Long>> getAllocatedCostMap(Collection<Long> tripIds) {
        Map<Long, List<TmsFeeDO>> sharedFeeMap = feeService.getSharedFeeMapByTripIds(tripIds);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = tripService.getTripOrderMapByTripIds(tripIds);
        return convertMap(tripOrderMap.entrySet(), Map.Entry::getKey, entry -> TmsFeeUtils.allocateSharedCost(
                CollectionUtils.sum(sharedFeeMap.get(entry.getKey()), TmsFeeDO::getAmount),
                convertSet(entry.getValue(), TmsTripOrderDO::getOrderId)));
    }

    @Override
    public TmsProfitStatRespBO getProfitStat(LocalDateTime startTime, LocalDateTime endTime) {
        List<TmsOrderDO> orders = orderService.getProfitOrderList(startTime, endTime, null);
        return buildProfitStat(buildOrderProfits(orders));
    }

    private TmsProfitStatRespBO buildProfitStat(List<TmsProfitRespVO> profits) {
        int costedOrderCount = 0;
        long receivableAmount = 0L;
        long directCost = 0L;
        long allocatedCost = 0L;
        long costedProfit = 0L;
        for (TmsProfitRespVO profit : profits) {
            receivableAmount += profit.getReceivableAmount();
            directCost += profit.getDirectCost();
            allocatedCost += profit.getAllocatedCost();
            if (Boolean.TRUE.equals(profit.getCosted())) {
                costedOrderCount++;
                costedProfit += profit.getProfit();
            }
        }
        return new TmsProfitStatRespBO().setOrderCount(profits.size())
                .setCostedOrderCount(costedOrderCount).setReceivableAmount(receivableAmount)
                .setDirectCost(directCost).setAllocatedCost(allocatedCost).setCostedProfit(costedProfit);
    }

}
