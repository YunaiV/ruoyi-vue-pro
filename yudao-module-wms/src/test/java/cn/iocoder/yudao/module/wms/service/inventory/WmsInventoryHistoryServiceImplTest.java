package cn.iocoder.yudao.module.wms.service.inventory;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.inventory.vo.history.WmsInventoryHistoryPageReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.inventory.WmsInventoryHistoryDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemSkuDO;
import cn.iocoder.yudao.module.wms.dal.mysql.inventory.WmsInventoryHistoryMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemSkuMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link WmsInventoryHistoryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsInventoryHistoryServiceImpl.class)
public class WmsInventoryHistoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsInventoryHistoryServiceImpl inventoryHistoryService;

    @Resource
    private WmsInventoryHistoryMapper inventoryHistoryMapper;
    @Resource
    private WmsItemMapper itemMapper;
    @Resource
    private WmsItemSkuMapper itemSkuMapper;

    @Test
    public void testCreateInventoryHistoryList() {
        // 准备参数
        WmsInventoryHistoryDO history1 = buildHistory(1001L, 100L, "RK202605120001", WmsOrderTypeEnum.RECEIPT);
        WmsInventoryHistoryDO history2 = buildHistory(1002L, 200L, "CK202605120001", WmsOrderTypeEnum.SHIPMENT)
                .setQuantity(new BigDecimal("-3.00")).setBeforeQuantity(new BigDecimal("5.00"))
                .setAfterQuantity(new BigDecimal("2.00"));

        // 调用
        inventoryHistoryService.createInventoryHistoryList(Arrays.asList(history1, history2));
        // 断言
        List<WmsInventoryHistoryDO> histories = inventoryHistoryMapper.selectList();
        histories.sort(Comparator.comparing(WmsInventoryHistoryDO::getId));
        assertEquals(2, histories.size());
        assertEquals(1001L, histories.get(0).getSkuId());
        assertEquals(100L, histories.get(0).getWarehouseId());
        assertEquals("RK202605120001", histories.get(0).getOrderNo());
        assertEquals(WmsOrderTypeEnum.RECEIPT.getType(), histories.get(0).getOrderType());
        assertEquals(1002L, histories.get(1).getSkuId());
        assertEquals(0, new BigDecimal("-3.00").compareTo(histories.get(1).getQuantity()));
        assertEquals(0, new BigDecimal("5.00").compareTo(histories.get(1).getBeforeQuantity()));
        assertEquals(0, new BigDecimal("2.00").compareTo(histories.get(1).getAfterQuantity()));
    }

    @Test
    public void testGetInventoryHistoryPage() {
        // mock 数据（商品、SKU）
        WmsItemDO item = createItem("ITEM-001", "红富士苹果");
        WmsItemSkuDO sku = createSku(item.getId(), "SKU-001", "10kg 箱装");
        WmsItemDO otherItem = createItem("ITEM-002", "香蕉");
        WmsItemSkuDO otherSku = createSku(otherItem.getId(), "SKU-002", "5kg 箱装");
        // mock 数据（完全匹配的库存流水）
        LocalDateTime createTime = LocalDateTime.of(2026, 5, 12, 10, 0);
        WmsInventoryHistoryDO dbHistory = buildHistory(sku.getId(), 100L, "RK202605120001", WmsOrderTypeEnum.RECEIPT);
        dbHistory.setCreateTime(createTime);
        inventoryHistoryMapper.insert(dbHistory);
        // mock 数据（商品不匹配）
        insertHistory(otherSku.getId(), 100L, "RK202605120001", WmsOrderTypeEnum.RECEIPT, createTime);
        // mock 数据（仓库不匹配）
        insertHistory(sku.getId(), 200L, "RK202605120001", WmsOrderTypeEnum.RECEIPT, createTime);
        // mock 数据（单据号不匹配）
        insertHistory(sku.getId(), 100L, "RK202605120002", WmsOrderTypeEnum.RECEIPT, createTime);
        // mock 数据（单据类型不匹配）
        insertHistory(sku.getId(), 100L, "RK202605120001", WmsOrderTypeEnum.SHIPMENT, createTime);
        // mock 数据（创建时间不匹配）
        insertHistory(sku.getId(), 100L, "RK202605120001", WmsOrderTypeEnum.RECEIPT, createTime.plusDays(1));
        // 准备参数
        WmsInventoryHistoryPageReqVO reqVO = new WmsInventoryHistoryPageReqVO();
        reqVO.setItemCode("ITEM-001");
        reqVO.setItemName("苹果");
        reqVO.setSkuId(sku.getId());
        reqVO.setSkuCode("SKU-001");
        reqVO.setSkuName("10kg");
        reqVO.setWarehouseId(100L);
        reqVO.setOrderNo("RK202605120001");
        reqVO.setOrderType(WmsOrderTypeEnum.RECEIPT.getType());
        reqVO.setCreateTime(new LocalDateTime[]{LocalDateTime.of(2026, 5, 12, 0, 0, 0),
                LocalDateTime.of(2026, 5, 12, 23, 59, 59)});

        // 调用
        PageResult<WmsInventoryHistoryDO> pageResult = inventoryHistoryService.getInventoryHistoryPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(dbHistory.getId(), pageResult.getList().get(0).getId());
        assertEquals(sku.getId(), pageResult.getList().get(0).getSkuId());

        // 商品编号、规格编号、规格名称、SKU 各自单独筛选时，都只排除另一个商品的那条流水
        assertInventoryHistoryPageOnlySku(filter -> filter.setItemCode("ITEM-001"), sku.getId(), 5);
        assertInventoryHistoryPageOnlySku(filter -> filter.setSkuCode("SKU-001"), sku.getId(), 5);
        assertInventoryHistoryPageOnlySku(filter -> filter.setSkuName("10kg"), sku.getId(), 5);
        assertInventoryHistoryPageOnlySku(filter -> filter.setSkuId(sku.getId()), sku.getId(), 5);
    }

    @Test
    public void testGetInventoryHistoryPage_skuNotExists() {
        // mock 数据（两条库存流水：较早的一条能关联到商品，较晚的一条 SKU 已不存在）
        WmsItemDO item = createItem("ITEM-001", "红富士苹果");
        WmsItemSkuDO sku = createSku(item.getId(), "SKU-001", "10kg 箱装");
        WmsInventoryHistoryDO history = insertHistory(sku.getId(), 100L, "RK202605120001",
                WmsOrderTypeEnum.RECEIPT, LocalDateTime.of(2026, 5, 12, 10, 0));
        WmsInventoryHistoryDO orphanHistory = insertHistory(999L, 100L, "RK202605120002",
                WmsOrderTypeEnum.RECEIPT, LocalDateTime.of(2026, 5, 13, 10, 0));

        // 调用：不带商品、SKU 的名称条件
        PageResult<WmsInventoryHistoryDO> pageResult = inventoryHistoryService.getInventoryHistoryPage(
                new WmsInventoryHistoryPageReqVO());
        // 断言：SKU 不存在的流水也返回，并按创建时间倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(orphanHistory.getId(), pageResult.getList().get(0).getId());
        assertEquals(history.getId(), pageResult.getList().get(1).getId());

        // 调用：带商品名称条件
        WmsInventoryHistoryPageReqVO reqVO = new WmsInventoryHistoryPageReqVO();
        reqVO.setItemName("苹果");
        pageResult = inventoryHistoryService.getInventoryHistoryPage(reqVO);
        // 断言：只返回能关联到商品的流水
        assertEquals(1, pageResult.getTotal());
        assertEquals(history.getId(), pageResult.getList().get(0).getId());
    }

    /**
     * 只带一个筛选条件查询库存流水分页，断言命中的条数，并且都是指定 SKU 的流水
     */
    private void assertInventoryHistoryPageOnlySku(Consumer<WmsInventoryHistoryPageReqVO> filterSetter,
                                                   Long skuId, long total) {
        WmsInventoryHistoryPageReqVO reqVO = new WmsInventoryHistoryPageReqVO();
        filterSetter.accept(reqVO);
        PageResult<WmsInventoryHistoryDO> pageResult = inventoryHistoryService.getInventoryHistoryPage(reqVO);
        assertEquals(total, pageResult.getTotal());
        assertEquals(Collections.singleton(skuId), convertSet(pageResult.getList(), WmsInventoryHistoryDO::getSkuId));
    }

    private WmsItemDO createItem(String code, String name) {
        WmsItemDO item = WmsItemDO.builder().code(code).name(name).unit("箱").categoryId(1L).build();
        itemMapper.insert(item);
        return item;
    }

    private WmsItemSkuDO createSku(Long itemId, String code, String name) {
        WmsItemSkuDO sku = WmsItemSkuDO.builder().itemId(itemId).code(code).name(name).build();
        itemSkuMapper.insert(sku);
        return sku;
    }

    private WmsInventoryHistoryDO insertHistory(Long skuId, Long warehouseId, String orderNo,
                                                WmsOrderTypeEnum orderType, LocalDateTime createTime) {
        WmsInventoryHistoryDO history = buildHistory(skuId, warehouseId, orderNo, orderType);
        history.setCreateTime(createTime);
        inventoryHistoryMapper.insert(history);
        return history;
    }

    private static WmsInventoryHistoryDO buildHistory(Long skuId, Long warehouseId, String orderNo,
                                                      WmsOrderTypeEnum orderType) {
        return new WmsInventoryHistoryDO().setSkuId(skuId).setWarehouseId(warehouseId)
                .setQuantity(new BigDecimal("5.00")).setBeforeQuantity(BigDecimal.ZERO)
                .setAfterQuantity(new BigDecimal("5.00"))
                .setPrice(new BigDecimal("100.00")).setTotalPrice(new BigDecimal("500.00"))
                .setOrderId(1L).setOrderNo(orderNo).setOrderType(orderType.getType());
    }

}
