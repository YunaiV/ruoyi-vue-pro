package cn.iocoder.yudao.module.wms.service.md.item;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.sku.WmsItemSkuPageReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.sku.WmsItemSkuSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemSkuDO;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemMapper;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemSkuMapper;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.service.inventory.WmsInventoryService;
import cn.iocoder.yudao.module.wms.service.order.check.WmsCheckOrderDetailService;
import cn.iocoder.yudao.module.wms.service.order.movement.WmsMovementOrderDetailService;
import cn.iocoder.yudao.module.wms.service.order.receipt.WmsReceiptOrderDetailService;
import cn.iocoder.yudao.module.wms.service.order.shipment.WmsShipmentOrderDetailService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_SKU_HAS_INVENTORY;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_SKU_HAS_ORDER;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_SKU_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_SKU_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_SKU_REQUIRED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * {@link WmsItemSkuServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsItemSkuServiceImpl.class)
public class WmsItemSkuServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsItemSkuServiceImpl itemSkuService;

    @Resource
    private WmsItemSkuMapper itemSkuMapper;
    @Resource
    private WmsItemMapper itemMapper;

    @MockitoBean
    private WmsInventoryService inventoryService;
    @MockitoBean
    private WmsReceiptOrderDetailService receiptOrderDetailService;
    @MockitoBean
    private WmsShipmentOrderDetailService shipmentOrderDetailService;
    @MockitoBean
    private WmsMovementOrderDetailService movementOrderDetailService;
    @MockitoBean
    private WmsCheckOrderDetailService checkOrderDetailService;

    @Test
    public void testCreateItemSkuList_success() {
        // 准备参数：第一个 SKU 带了不存在的编号
        List<WmsItemSkuSaveReqVO> skus = Arrays.asList(buildSaveReqVO(999L, "黑色"), buildSaveReqVO(null, "白色"));

        // 调用
        itemSkuService.createItemSkuList(10L, skus);
        // 断言：都挂在商品 10 下，传入的编号不被采用
        List<WmsItemSkuDO> dbSkus = itemSkuMapper.selectListByItemId(10L);
        assertEquals(2, dbSkus.size());
        assertEquals("黑色", dbSkus.get(0).getName());
        assertEquals("白色", dbSkus.get(1).getName());
        assertNull(itemSkuMapper.selectById(999L));
    }

    @Test
    public void testCreateItemSkuList_required() {
        // 调用，并断言异常
        assertServiceException(() -> itemSkuService.createItemSkuList(10L,
                Collections.<WmsItemSkuSaveReqVO>emptyList()), ITEM_SKU_REQUIRED);
    }

    @Test
    public void testCreateItemSkuList_nameDuplicate() {
        // 准备参数
        List<WmsItemSkuSaveReqVO> skus = Arrays.asList(buildSaveReqVO(null, "黑色"), buildSaveReqVO(null, "黑色"));

        // 调用，并断言异常
        assertServiceException(() -> itemSkuService.createItemSkuList(10L, skus), ITEM_SKU_NAME_DUPLICATE, "黑色");
        // 断言：没有创建 SKU
        assertEquals(0L, itemSkuMapper.selectCount());
    }

    @Test
    public void testUpdateItemSkuList_diff() {
        // mock 数据（商品 10 有黑色、白色两个 SKU，商品 20 有一个金色 SKU）
        WmsItemSkuDO sku1 = createSku(10L, "黑色");
        WmsItemSkuDO sku2 = createSku(10L, "白色");
        WmsItemSkuDO otherSku = createSku(20L, "金色");
        // 准备参数：修改黑色，删除白色，新增红色（新增的 SKU 不带编号）
        List<WmsItemSkuSaveReqVO> skus = Arrays.asList(buildSaveReqVO(sku1.getId(), "深黑色"),
                buildSaveReqVO(null, "红色"));

        // 调用
        itemSkuService.updateItemSkuList(10L, skus);
        // 断言：商品 10 的 SKU 是深黑色、红色
        Map<String, WmsItemSkuDO> skuMap = convertMap(itemSkuMapper.selectListByItemId(10L), WmsItemSkuDO::getName);
        assertEquals(2, skuMap.size());
        assertEquals(sku1.getId(), skuMap.get("深黑色").getId());
        assertNotNull(skuMap.get("红色"));
        // 断言：白色被删除
        assertNull(itemSkuMapper.selectById(sku2.getId()));
        // 断言：商品 20 的 SKU 不受影响
        List<WmsItemSkuDO> otherSkus = itemSkuMapper.selectListByItemId(20L);
        assertEquals(1, otherSkus.size());
        assertEquals(otherSku.getId(), otherSkus.get(0).getId());
        assertEquals(20L, otherSkus.get(0).getItemId());
        assertEquals("金色", otherSkus.get(0).getName());
    }

    @Test
    public void testUpdateItemSkuList_deleteUsedByInventory() {
        // mock 数据
        WmsItemSkuDO sku1 = createSku(10L, "黑色");
        WmsItemSkuDO sku2 = createSku(10L, "白色");
        // mock 方法（白色已有库存）
        when(inventoryService.getInventoryCountBySkuId(sku2.getId())).thenReturn(1L);
        // 准备参数：修改黑色，删除白色
        List<WmsItemSkuSaveReqVO> skus = Collections.singletonList(buildSaveReqVO(sku1.getId(), "深黑色"));

        // 调用，并断言异常
        assertServiceException(() -> itemSkuService.updateItemSkuList(10L, skus), ITEM_SKU_HAS_INVENTORY, "白色");
        // 断言：白色未被删除，黑色也没有被修改
        assertNotNull(itemSkuMapper.selectById(sku2.getId()));
        assertEquals("黑色", itemSkuMapper.selectById(sku1.getId()).getName());
    }

    @Test
    public void testUpdateItemSkuList_deleteUsedByOrder() {
        // mock 数据
        WmsItemSkuDO sku1 = createSku(10L, "黑色");
        WmsItemSkuDO sku2 = createSku(10L, "白色");
        // mock 方法（白色已被出库单明细使用）
        when(shipmentOrderDetailService.getShipmentOrderDetailCountBySkuId(sku2.getId())).thenReturn(1L);
        // 准备参数：只保留黑色
        List<WmsItemSkuSaveReqVO> skus = Collections.singletonList(buildSaveReqVO(sku1.getId(), "黑色"));

        // 调用，并断言异常
        assertServiceException(() -> itemSkuService.updateItemSkuList(10L, skus), ITEM_SKU_HAS_ORDER,
                "白色", WmsOrderTypeEnum.SHIPMENT.getName());
        // 断言：白色未被删除
        assertNotNull(itemSkuMapper.selectById(sku2.getId()));
    }

    @Test
    public void testDeleteItemSkuByItemId_success() {
        // mock 数据
        WmsItemSkuDO sku1 = createSku(10L, "黑色");
        WmsItemSkuDO sku2 = createSku(10L, "白色");
        WmsItemSkuDO otherSku = createSku(20L, "金色");

        // 调用
        itemSkuService.deleteItemSkuByItemId(10L);
        // 断言：只删除商品 10 的 SKU
        assertNull(itemSkuMapper.selectById(sku1.getId()));
        assertNull(itemSkuMapper.selectById(sku2.getId()));
        assertNotNull(itemSkuMapper.selectById(otherSku.getId()));
    }

    @Test
    public void testDeleteItemSkuByItemId_usedByOrder() {
        // mock 数据
        WmsItemSkuDO sku1 = createSku(10L, "黑色");
        WmsItemSkuDO sku2 = createSku(10L, "白色");
        // mock 方法（白色已被入库单明细使用）
        when(receiptOrderDetailService.getReceiptOrderDetailCountBySkuId(sku2.getId())).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> itemSkuService.deleteItemSkuByItemId(10L), ITEM_SKU_HAS_ORDER,
                "白色", WmsOrderTypeEnum.RECEIPT.getName());
        // 断言：两个 SKU 都未被删除
        assertNotNull(itemSkuMapper.selectById(sku1.getId()));
        assertNotNull(itemSkuMapper.selectById(sku2.getId()));
    }

    @Test
    public void testValidateItemSkuExists_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> itemSkuService.validateItemSkuExists(999L), ITEM_SKU_NOT_EXISTS);
    }

    @Test
    public void testGetItemSkuPage() {
        // mock 数据（完全匹配的商品和 SKU）
        WmsItemDO item = createItem("ITEM-001", "红富士苹果", 10L, 20L);
        WmsItemSkuDO sku = createSku(item.getId(), "10kg 箱装");
        // mock 数据（同一个商品下，规格名称不匹配）
        createSku(item.getId(), "5kg 袋装");
        // mock 数据（商品名称不匹配）
        createSku(createItem("ITEM-002", "香蕉", 10L, 20L).getId(), "10kg 箱装");
        // mock 数据（商品分类不匹配）
        createSku(createItem("ITEM-003", "黄元帅苹果", 11L, 20L).getId(), "10kg 箱装");
        // mock 数据（商品品牌不匹配）
        createSku(createItem("ITEM-004", "青苹果", 10L, 21L).getId(), "10kg 箱装");
        // 准备参数
        WmsItemSkuPageReqVO reqVO = new WmsItemSkuPageReqVO();
        reqVO.setItemName("苹果");
        reqVO.setCategoryId(10L);
        reqVO.setBrandId(20L);
        reqVO.setName("箱装");

        // 调用
        PageResult<WmsItemSkuDO> pageResult = itemSkuService.getItemSkuPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(sku.getId(), pageResult.getList().get(0).getId());
        assertEquals(item.getId(), pageResult.getList().get(0).getItemId());
    }

    @Test
    public void testGetItemSkuList() {
        // mock 数据
        WmsItemSkuDO sku1 = createSku(10L, "黑色");
        createSku(10L, "白色");
        createSku(20L, "黑色");

        // 调用：指定商品和规格名称
        List<WmsItemSkuDO> list = itemSkuService.getItemSkuList(Collections.singletonList(10L), null, "黑");
        // 断言
        assertEquals(1, list.size());
        assertEquals(sku1.getId(), list.get(0).getId());

        // 调用：商品编号集合为空集合
        list = itemSkuService.getItemSkuList(Collections.<Long>emptyList(), null, "黑");
        // 断言：没有可查的商品，直接返回空列表
        assertEquals(0, list.size());

        // 调用：不限商品
        list = itemSkuService.getItemSkuList(null, null, "黑");
        // 断言
        assertEquals(2, list.size());
    }

    private WmsItemDO createItem(String code, String name, Long categoryId, Long brandId) {
        WmsItemDO item = WmsItemDO.builder().code(code).name(name).unit("箱")
                .categoryId(categoryId).brandId(brandId).build();
        itemMapper.insert(item);
        return item;
    }

    private WmsItemSkuDO createSku(Long itemId, String name) {
        WmsItemSkuDO sku = WmsItemSkuDO.builder().itemId(itemId).name(name).build();
        itemSkuMapper.insert(sku);
        return sku;
    }

    private static WmsItemSkuSaveReqVO buildSaveReqVO(Long id, String name) {
        WmsItemSkuSaveReqVO reqVO = new WmsItemSkuSaveReqVO();
        reqVO.setId(id);
        reqVO.setName(name);
        return reqVO;
    }

}
