package cn.iocoder.yudao.module.tms.service.home;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeFinanceRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeLicenseRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeSummaryRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitService;
import cn.iocoder.yudao.module.tms.service.finance.fee.bo.TmsProfitStatRespBO;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * TMS 首页 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsHomeServiceImpl implements TmsHomeService {

    /**
     * 证照预警的最大条数
     */
    private static final int LICENSE_LIMIT = 10;

    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsExceptionService exceptionService;
    @Resource
    private TmsCertService certService;
    @Resource
    private TmsProfitService profitService;

    @Override
    public TmsHomeSummaryRespVO getHomeSummary() {
        // 1. 查询证照预警，不含承运商
        List<TmsCertExpireRespVO> certs = filterList(certService.getCertExpireList(new TmsCertExpirePageReqVO()),
                item -> ObjUtil.notEqual(item.getOwnerType(), TmsCertOwnerTypeEnum.CARRIER.getType()));
        Map<Integer, Long> certCountMap = certs.stream().collect(
                Collectors.groupingBy(TmsCertExpireRespVO::getState, Collectors.counting()));
        // 2. 拼接 VO
        return new TmsHomeSummaryRespVO()
                .setTodayOrderCount(orderService.getAcceptedOrderCountByAcceptTime(LocalDate.now().atStartOfDay()))
                .setPendingDispatchCount(orderService.getOrderCountByStatuses(Arrays.asList(
                        TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(),
                        TmsOrderStatusEnum.PART_DISPATCHED.getStatus())))
                .setInTransitTripCount(tripService.getTripCountByStatus(TmsTripStatusEnum.RUNNING.getStatus()))
                .setPendingPodCount(receiptService.getReceiptCountByStatus(
                        TmsReceiptStatusEnum.PENDING_AUDIT.getStatus()))
                .setOpenExceptionCount(exceptionService.getExceptionCountByStatus(
                        TmsExceptionStatusEnum.PENDING.getStatus()))
                .setLicenseExpiringCount(certCountMap.getOrDefault(TmsCertStateEnum.EXPIRING.getState(), 0L))
                .setLicenseExpiredCount(certCountMap.getOrDefault(TmsCertStateEnum.EXPIRED.getState(), 0L))
                .setLicenseWarnings(convertList(CollUtil.sub(certs, 0, LICENSE_LIMIT), item -> new TmsHomeLicenseRespVO()
                        .setOwnerType(item.getOwnerType()).setOwnerName(item.getOwnerName())
                        .setLicenseType(item.getCertificateType()).setExpireDate(item.getExpireDate())
                        .setRemainDays(item.getRemainDays())))
                .setStatTime(LocalDateTime.now());
    }

    @Override
    public List<TmsHomeFinanceRespVO> getFinanceTrend(Integer months) {
        List<TmsHomeFinanceRespVO> list = new ArrayList<>();
        for (int i = months - 1; i >= 0; i--) {
            list.add(buildFinance(YearMonth.now().minusMonths(i)));
        }
        return list;
    }

    private TmsHomeFinanceRespVO buildFinance(YearMonth month) {
        TmsProfitStatRespBO stat = profitService.getProfitStat(month.atDay(1).atStartOfDay(),
                month.atEndOfMonth().atTime(LocalTime.of(23, 59, 59)));
        // 单票毛利只统计成本已归集的订单，没有时为空
        Long avgProfit = stat.getCostedOrderCount() == 0 ? null : BigDecimal.valueOf(stat.getCostedProfit())
                .divide(BigDecimal.valueOf(stat.getCostedOrderCount()), 0, RoundingMode.HALF_UP).longValueExact();
        return new TmsHomeFinanceRespVO().setMonth(month.toString()).setReceivableAmount(stat.getReceivableAmount())
                .setPayableAmount(stat.getDirectCost() + stat.getAllocatedCost()).setAvgProfitPerTicket(avgProfit)
                .setTicketCount(stat.getOrderCount()).setCostedTicketCount(stat.getCostedOrderCount())
                .setStatTime(LocalDateTime.now());
    }

}
