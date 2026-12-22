package cn.iocoder.yudao.module.erp.service.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.purchase.ErpPurchaseTimeSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.mysql.statistics.ErpPurchaseStatisticsMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.hutool.core.date.DatePattern.NORM_MONTH_PATTERN;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * ERP 采购统计 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpPurchaseStatisticsServiceImpl implements ErpPurchaseStatisticsService {

    @Resource
    private ErpPurchaseStatisticsMapper purchaseStatisticsMapper;

    @Override
    public BigDecimal getPurchasePrice(LocalDateTime beginTime, LocalDateTime endTime) {
        return purchaseStatisticsMapper.selectPurchasePrice(beginTime, endTime);
    }

    @Override
    public List<ErpPurchaseTimeSummaryRespVO> getPurchaseTimeSummaryList(LocalDateTime endMonth, Integer count) {
        // 1. 计算每个月的时间范围
        List<LocalDateTimeUtils.TimeRange> timeRanges = new ArrayList<>();
        for (int i = count - 1; i >= 0; i--) {
            LocalDateTime startTime = LocalDateTimeUtils.beginOfMonth(endMonth.minusMonths(i));
            timeRanges.add(new LocalDateTimeUtils.TimeRange(startTime, LocalDateTimeUtils.endOfMonth(startTime)));
        }
        if (CollUtil.isEmpty(timeRanges)) {
            return Collections.emptyList();
        }

        // 2. 按月查询采购金额：每 100 个月一批，避免月份过多时，超过 SQL Server 等数据库的参数数量上限
        List<ErpPurchaseTimeSummaryRespVO> summaryList = new ArrayList<>();
        CollUtil.split(timeRanges, 100).forEach(batchTimeRanges ->
                summaryList.addAll(purchaseStatisticsMapper.selectPurchaseTimeSummaryList(batchTimeRanges)));
        Map<String, BigDecimal> priceMap = convertMap(summaryList,
                ErpPurchaseTimeSummaryRespVO::getTime, ErpPurchaseTimeSummaryRespVO::getPrice);

        // 3. 按月份顺序拼接，没有数据的月份补 0
        return convertList(timeRanges, timeRange -> {
            String time = LocalDateTimeUtil.format(timeRange.getStartTime(), NORM_MONTH_PATTERN);
            return new ErpPurchaseTimeSummaryRespVO().setTime(time)
                    .setPrice(priceMap.getOrDefault(time, BigDecimal.ZERO));
        });
    }

}
