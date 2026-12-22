package cn.iocoder.yudao.module.wms.service.home;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.wms.controller.admin.home.vo.WmsHomeInventorySummaryRespVO;
import cn.iocoder.yudao.module.wms.controller.admin.home.vo.WmsHomeOrderStatusRespVO;
import cn.iocoder.yudao.module.wms.controller.admin.home.vo.WmsHomeOrderSummaryRespVO;
import cn.iocoder.yudao.module.wms.controller.admin.home.vo.WmsHomeOrderTrendRespVO;
import cn.iocoder.yudao.module.wms.dal.mysql.home.WmsHomeStatisticsMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.service.md.warehouse.WmsWarehouseService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.getSumValue;
import static cn.iocoder.yudao.framework.common.util.collection.MapUtils.getBigDecimal;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.getDateList;

/**
 * WMS 首页统计 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class WmsHomeStatisticsServiceImpl implements WmsHomeStatisticsService {

    @Resource
    private WmsHomeStatisticsMapper homeStatisticsMapper;

    @Resource
    private WmsWarehouseService warehouseService;

    @Override
    public List<WmsHomeOrderSummaryRespVO> getOrderSummary(Long warehouseId) {
        validateWarehouseIfPresent(warehouseId);
        // 查询单据数量
        List<Map<String, Object>> stats = homeStatisticsMapper.selectOrderCountGroupByTypeAndStatus(warehouseId);
        // 按照单据类型 + 单据状态分组
        return convertList(WmsOrderTypeEnum.values(), orderTypeEnum -> {
            List<WmsHomeOrderStatusRespVO> statuses = convertList(WmsOrderStatusEnum.values(), statusEnum ->
                    new WmsHomeOrderStatusRespVO().setStatus(statusEnum.getStatus())
                            .setCount(getOrderCount(stats, orderTypeEnum.getType(), statusEnum.getStatus())));
            Long total = getSumValue(statuses, WmsHomeOrderStatusRespVO::getCount, Long::sum, 0L);
            return new WmsHomeOrderSummaryRespVO().setType(orderTypeEnum.getType()).setTotal(total).setStatuses(statuses);
        });
    }

    @Override
    public List<WmsHomeOrderTrendRespVO> getOrderTrend(Integer days, Long warehouseId) {
        validateWarehouseIfPresent(warehouseId);
        // 统计区间为 [今天 - days + 1, 明天)，保证最近 days 天包含今天。
        LocalDate endDate = LocalDate.now().plusDays(1);
        LocalDate startDate = endDate.minusDays(days);
        LocalDateTime beginTime = startDate.atStartOfDay();
        LocalDateTime endTime = endDate.atStartOfDay();
        // 查询每天的单据数量
        List<Map<String, Object>> dbData = homeStatisticsMapper.selectDailyOrderTrend(beginTime, endTime, warehouseId);
        Map<String, Map<Integer, Long>> dateMap = new LinkedHashMap<>();
        for (Map<String, Object> row : dbData) {
            String date = MapUtil.getStr(row, "statDate");
            Integer orderType = MapUtil.getInt(row, "orderType");
            Long count = MapUtil.getLong(row, "count", 0L);
            dateMap.computeIfAbsent(date, key -> new HashMap<>()).put(orderType, count);
        }
        // 构造结果，保证每天都有数据
        return convertList(getDateList(startDate, days), d -> {
            String dateStr = DatePattern.NORM_DATE_FORMATTER.format(d);
            Map<Integer, Long> row = dateMap.getOrDefault(dateStr, Collections.emptyMap());
            return new WmsHomeOrderTrendRespVO().setTime(d.atStartOfDay())
                    .setReceiptCount(row.getOrDefault(WmsOrderTypeEnum.RECEIPT.getType(), 0L))
                    .setShipmentCount(row.getOrDefault(WmsOrderTypeEnum.SHIPMENT.getType(), 0L))
                    .setMovementCount(row.getOrDefault(WmsOrderTypeEnum.MOVEMENT.getType(), 0L))
                    .setCheckCount(row.getOrDefault(WmsOrderTypeEnum.CHECK.getType(), 0L));
        });
    }

    @Override
    public WmsHomeInventorySummaryRespVO getInventorySummary(Long warehouseId, Integer goodsLimit, Integer warehouseLimit) {
        validateWarehouseIfPresent(warehouseId);
        BigDecimal totalQuantity = ObjUtil.defaultIfNull(homeStatisticsMapper.selectInventoryTotalQuantity(warehouseId), BigDecimal.ZERO);
        List<Map<String, Object>> itemRows = homeStatisticsMapper.selectInventoryItemRank(warehouseId, goodsLimit);
        List<Map<String, Object>> warehouseRows = homeStatisticsMapper.selectInventoryWarehouseRank(warehouseId, warehouseLimit);
        return new WmsHomeInventorySummaryRespVO().setTotalQuantity(totalQuantity)
                .setGoodsShareList(buildInventoryItemRankList(itemRows))
                .setWarehouseDistributionList(buildInventoryWarehouseRankList(warehouseRows));
    }

    // ==================== 工具方法 ====================

    /**
     * 仓库编号非空时，校验仓库是否存在，避免前端误传任意 id 直接落到 SQL。
     */
    @VisibleForTesting
    void validateWarehouseIfPresent(Long warehouseId) {
        if (warehouseId != null) {
            warehouseService.validateWarehouseExists(warehouseId);
        }
    }

    /**
     * 从统计结果里取出指定单据类型、单据状态的单据数量
     *
     * @param stats 按单据类型和状态统计的单据数量
     * @param orderType 单据类型
     * @param status 单据状态
     * @return 单据数量，没有对应的统计行时返回 0
     */
    private long getOrderCount(List<Map<String, Object>> stats, Integer orderType, Integer status) {
        for (Map<String, Object> stat : stats) {
            if (ObjUtil.equals(MapUtil.getInt(stat, "orderType"), orderType)
                    && ObjUtil.equals(MapUtil.getInt(stat, "status"), status)) {
                return MapUtil.getLong(stat, "count", 0L);
            }
        }
        return 0L;
    }

    /**
     * 把按商品统计的库存数量排行转换成响应 VO
     *
     * @param rows 统计结果
     * @return 商品库存排行
     */
    private List<WmsHomeInventorySummaryRespVO.ItemRank> buildInventoryItemRankList(List<Map<String, Object>> rows) {
        return convertList(rows, row -> new WmsHomeInventorySummaryRespVO.ItemRank()
                .setId(ObjUtil.defaultIfNull(MapUtil.getLong(row, "id"), MapUtil.getLong(row, "itemId")))
                .setName(ObjUtil.defaultIfNull(MapUtil.getStr(row, "name"), MapUtil.getStr(row, "itemName")))
                .setQuantity(getBigDecimal(row, "quantity", BigDecimal.ZERO)));
    }

    /**
     * 把按仓库统计的库存数量排行转换成响应 VO
     *
     * @param rows 统计结果
     * @return 仓库库存排行
     */
    private List<WmsHomeInventorySummaryRespVO.WarehouseRank> buildInventoryWarehouseRankList(List<Map<String, Object>> rows) {
        return convertList(rows, row -> new WmsHomeInventorySummaryRespVO.WarehouseRank()
                .setId(ObjUtil.defaultIfNull(MapUtil.getLong(row, "id"), MapUtil.getLong(row, "warehouseId")))
                .setName(ObjUtil.defaultIfNull(MapUtil.getStr(row, "name"), MapUtil.getStr(row, "warehouseName")))
                .setQuantity(getBigDecimal(row, "quantity", BigDecimal.ZERO)));
    }

}
