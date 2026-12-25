package cn.iocoder.yudao.module.wms.service.md.item;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.item.WmsItemListReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.item.WmsItemPageReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.item.WmsItemSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.sku.WmsItemSkuSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemCategoryDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemDO;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_IS_DISABLE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_SKU_HAS_INVENTORY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link WmsItemServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsItemServiceImpl.class)
public class WmsItemServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsItemServiceImpl itemService;

    @Resource
    private WmsItemMapper itemMapper;

    @MockitoBean
    private WmsItemCategoryService categoryService;
    @MockitoBean
    private WmsItemBrandService brandService;
    @MockitoBean
    private WmsItemSkuService itemSkuService;

    @Test
    public void testCreateItem_success() {
        // 准备参数
        WmsItemSaveReqVO reqVO = buildSaveReqVO(null, "ITEM-001", "红富士苹果", 10L, 20L);
        // mock 方法（商品分类启用）
        mockCategory(10L, CommonStatusEnum.ENABLE.getStatus());

        // 调用
        Long itemId = itemService.createItem(reqVO);
        // 断言：商品
        WmsItemDO item = itemMapper.selectById(itemId);
        assertNotNull(item);
        assertEquals("ITEM-001", item.getCode());
        assertEquals("红富士苹果", item.getName());
        assertEquals(10L, item.getCategoryId());
        assertEquals(20L, item.getBrandId());
        // 断言：校验了分类、品牌，并用新商品的编号创建 SKU
        verify(categoryService).validateItemCategoryExists(10L);
        verify(brandService).validateItemBrandExists(20L);
        verify(itemSkuService).createItemSkuList(itemId, reqVO.getSkus());
    }

    @Test
    public void testCreateItem_withoutBrand() {
        // 准备参数
        WmsItemSaveReqVO reqVO = buildSaveReqVO(null, "ITEM-001", "红富士苹果", 10L, null);
        // mock 方法（商品分类启用）
        mockCategory(10L, CommonStatusEnum.ENABLE.getStatus());

        // 调用
        Long itemId = itemService.createItem(reqVO);
        // 断言：品牌为空时不校验品牌
        assertNull(itemMapper.selectById(itemId).getBrandId());
        verify(brandService, never()).validateItemBrandExists(any());
    }

    @Test
    public void testCreateItem_codeDuplicate() {
        // mock 数据
        createItem("ITEM-001", "红富士苹果", 10L);
        // 准备参数
        WmsItemSaveReqVO reqVO = buildSaveReqVO(null, "ITEM-001", "香蕉", 10L, null);

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), ITEM_CODE_DUPLICATE);
        // 断言：没有创建 SKU
        verify(itemSkuService, never()).createItemSkuList(any(), any());
    }

    @Test
    public void testCreateItem_nameDuplicate() {
        // mock 数据
        createItem("ITEM-001", "红富士苹果", 10L);
        // 准备参数
        WmsItemSaveReqVO reqVO = buildSaveReqVO(null, "ITEM-002", "红富士苹果", 10L, null);

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), ITEM_NAME_DUPLICATE);
    }

    @Test
    public void testCreateItem_categoryNotExists() {
        // 准备参数
        WmsItemSaveReqVO reqVO = buildSaveReqVO(null, "ITEM-001", "红富士苹果", 999L, null);
        // mock 方法（商品分类不存在）
        when(categoryService.validateItemCategoryExists(999L)).thenThrow(exception(ITEM_CATEGORY_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), ITEM_CATEGORY_NOT_EXISTS);
        // 断言：没有创建商品
        assertEquals(0L, itemMapper.selectCount());
    }

    @Test
    public void testCreateItem_categoryDisable() {
        // 准备参数
        WmsItemSaveReqVO reqVO = buildSaveReqVO(null, "ITEM-001", "红富士苹果", 10L, null);
        // mock 方法（商品分类停用）
        mockCategory(10L, CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), ITEM_CATEGORY_IS_DISABLE);
        // 断言：没有创建商品和 SKU
        assertEquals(0L, itemMapper.selectCount());
        verify(itemSkuService, never()).createItemSkuList(any(), any());
    }

    @Test
    public void testUpdateItem_success() {
        // mock 数据
        WmsItemDO item = createItem("ITEM-001", "红富士苹果", 10L);
        // 准备参数：编号、名称不变，调整分类
        WmsItemSaveReqVO reqVO = buildSaveReqVO(item.getId(), "ITEM-001", "红富士苹果", 11L, null);
        // mock 方法（商品分类启用）
        mockCategory(11L, CommonStatusEnum.ENABLE.getStatus());

        // 调用
        itemService.updateItem(reqVO);
        // 断言：和自己的编号、名称相同，不算重复
        assertEquals(11L, itemMapper.selectById(item.getId()).getCategoryId());
        // 断言：同步更新 SKU
        verify(itemSkuService).updateItemSkuList(item.getId(), reqVO.getSkus());
    }

    @Test
    public void testUpdateItem_categoryDisable() {
        // mock 数据
        WmsItemDO item = createItem("ITEM-001", "红富士苹果", 10L);
        // 准备参数：分类不变，调整名称
        WmsItemSaveReqVO reqVO = buildSaveReqVO(item.getId(), "ITEM-001", "黄元帅苹果", 10L, null);
        // mock 方法（商品分类停用）
        mockCategory(10L, CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), ITEM_CATEGORY_IS_DISABLE);
        // 断言：没有更新商品和 SKU
        assertEquals("红富士苹果", itemMapper.selectById(item.getId()).getName());
        verify(itemSkuService, never()).updateItemSkuList(any(), any());
    }

    @Test
    public void testUpdateItem_notExists() {
        // 准备参数
        WmsItemSaveReqVO reqVO = buildSaveReqVO(999L, "ITEM-001", "红富士苹果", 10L, null);

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), ITEM_NOT_EXISTS);
    }

    @Test
    public void testDeleteItem_success() {
        // mock 数据
        WmsItemDO item = createItem("ITEM-001", "红富士苹果", 10L);
        WmsItemDO otherItem = createItem("ITEM-002", "香蕉", 10L);

        // 调用
        itemService.deleteItem(item.getId());
        // 断言：删除商品，并删除它的 SKU
        assertNull(itemMapper.selectById(item.getId()));
        assertNotNull(itemMapper.selectById(otherItem.getId()));
        verify(itemSkuService).deleteItemSkuByItemId(item.getId());
    }

    @Test
    public void testDeleteItem_skuUsed() {
        // mock 数据
        WmsItemDO item = createItem("ITEM-001", "红富士苹果", 10L);
        // mock 方法（SKU 已被库存使用）
        doThrow(exception(ITEM_SKU_HAS_INVENTORY, "10kg 箱装")).when(itemSkuService).deleteItemSkuByItemId(item.getId());

        // 调用，并断言异常
        assertServiceException(() -> itemService.deleteItem(item.getId()), ITEM_SKU_HAS_INVENTORY, "10kg 箱装");
        // 断言：商品未被删除
        assertNotNull(itemMapper.selectById(item.getId()));
    }

    @Test
    public void testGetItemPage() {
        // mock 数据（分类 10 及其子分类 11 下各一个商品，分类 12 下一个商品）
        WmsItemDO item1 = createItem("ITEM-001", "红富士苹果", 10L);
        WmsItemDO item2 = createItem("ITEM-002", "黄元帅苹果", 11L);
        createItem("ITEM-003", "香蕉", 12L);
        // mock 方法（分类 10 及其子分类）
        when(categoryService.getSelfAndChildItemCategoryIdList(10L)).thenReturn(new HashSet<>(Arrays.asList(10L, 11L)));
        when(categoryService.getSelfAndChildItemCategoryIdList(null)).thenReturn(null);

        // 调用：按分类筛选
        WmsItemPageReqVO reqVO = new WmsItemPageReqVO();
        reqVO.setCategoryId(10L);
        PageResult<WmsItemDO> pageResult = itemService.getItemPage(reqVO);
        // 断言：包含子分类下的商品，按编号倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(item2.getId(), pageResult.getList().get(0).getId());
        assertEquals(item1.getId(), pageResult.getList().get(1).getId());

        // 调用：不按分类筛选
        pageResult = itemService.getItemPage(new WmsItemPageReqVO());
        // 断言：返回全部商品
        assertEquals(3, pageResult.getTotal());
    }

    @Test
    public void testGetItemList() {
        // mock 数据
        WmsItemDO item = createItem("ITEM-001", "红富士苹果", 10L);
        createItem("ITEM-002", "香蕉", 10L);
        // mock 方法（不按分类筛选）
        when(categoryService.getSelfAndChildItemCategoryIdList(null)).thenReturn(null);
        // 准备参数
        WmsItemListReqVO reqVO = new WmsItemListReqVO();
        reqVO.setName("苹果");

        // 调用
        List<WmsItemDO> list = itemService.getItemList(reqVO);
        // 断言
        assertEquals(1, list.size());
        assertEquals(item.getId(), list.get(0).getId());
    }

    private void mockCategory(Long id, Integer status) {
        WmsItemCategoryDO category = WmsItemCategoryDO.builder().id(id).status(status).build();
        when(categoryService.validateItemCategoryExists(id)).thenReturn(category);
    }

    private WmsItemDO createItem(String code, String name, Long categoryId) {
        WmsItemDO item = WmsItemDO.builder().code(code).name(name).unit("箱").categoryId(categoryId).build();
        itemMapper.insert(item);
        return item;
    }

    private static WmsItemSaveReqVO buildSaveReqVO(Long id, String code, String name, Long categoryId, Long brandId) {
        WmsItemSkuSaveReqVO sku = new WmsItemSkuSaveReqVO();
        sku.setName("10kg 箱装");
        WmsItemSaveReqVO reqVO = new WmsItemSaveReqVO();
        reqVO.setId(id);
        reqVO.setCode(code);
        reqVO.setName(name);
        reqVO.setUnit("箱");
        reqVO.setCategoryId(categoryId);
        reqVO.setBrandId(brandId);
        reqVO.setSkus(Collections.singletonList(sku));
        return reqVO;
    }

}
