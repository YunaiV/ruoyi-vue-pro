package cn.iocoder.yudao.module.wms.service.md.item;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.category.WmsItemCategorySaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemCategoryDO;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemCategoryMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_HAS_CHILDREN;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_HAS_ITEM;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_PARENT_ERROR;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_PARENT_IS_CHILD;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_CATEGORY_PARENT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * {@link WmsItemCategoryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsItemCategoryServiceImpl.class)
public class WmsItemCategoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsItemCategoryServiceImpl categoryService;

    @Resource
    private WmsItemCategoryMapper categoryMapper;

    @MockitoBean
    private WmsItemService itemService;

    @Test
    public void testCreateItemCategory_success() {
        // mock 数据（父分类；另一个父分类下已有同名的子分类）
        WmsItemCategoryDO parent = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        WmsItemCategoryDO otherParent = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C002", "蔬菜");
        createCategory(otherParent.getId(), "C003", "进口");
        // 准备参数
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(null, parent.getId(), "C004", "进口");

        // 调用
        Long categoryId = categoryService.createItemCategory(reqVO);
        // 断言：名称只要求在同一个父分类下唯一
        WmsItemCategoryDO category = categoryMapper.selectById(categoryId);
        assertNotNull(category);
        assertEquals(parent.getId(), category.getParentId());
        assertEquals("C004", category.getCode());
        assertEquals("进口", category.getName());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), category.getStatus());
    }

    @Test
    public void testCreateItemCategory_codeDuplicate() {
        // mock 数据
        createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        // 准备参数
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(null, WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "蔬菜");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.createItemCategory(reqVO), ITEM_CATEGORY_CODE_DUPLICATE);
    }

    @Test
    public void testCreateItemCategory_nameDuplicate() {
        // mock 数据
        createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        // 准备参数
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(null, WmsItemCategoryDO.PARENT_ID_ROOT, "C002", "水果");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.createItemCategory(reqVO), ITEM_CATEGORY_NAME_DUPLICATE);
    }

    @Test
    public void testCreateItemCategory_parentNotExists() {
        // 准备参数
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(null, 999L, "C001", "水果");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.createItemCategory(reqVO), ITEM_CATEGORY_PARENT_NOT_EXISTS);
    }

    @Test
    public void testUpdateItemCategory_success() {
        // mock 数据
        WmsItemCategoryDO parent = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        WmsItemCategoryDO category = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C002", "苹果");
        // 准备参数：编号、名称不变，只调整父分类
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(category.getId(), parent.getId(), "C002", "苹果");

        // 调用
        categoryService.updateItemCategory(reqVO);
        // 断言：和自己的编号、名称相同，不算重复
        assertEquals(parent.getId(), categoryMapper.selectById(category.getId()).getParentId());
    }

    @Test
    public void testUpdateItemCategory_notExists() {
        // 准备参数
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(999L, WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.updateItemCategory(reqVO), ITEM_CATEGORY_NOT_EXISTS);
    }

    @Test
    public void testUpdateItemCategory_parentIsSelf() {
        // mock 数据
        WmsItemCategoryDO category = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        // 准备参数
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(category.getId(), category.getId(), "C001", "水果");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.updateItemCategory(reqVO), ITEM_CATEGORY_PARENT_ERROR);
    }

    @Test
    public void testUpdateItemCategory_parentIsChild() {
        // mock 数据（水果 → 苹果 → 红富士）
        WmsItemCategoryDO category = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        WmsItemCategoryDO child = createCategory(category.getId(), "C002", "苹果");
        WmsItemCategoryDO grandchild = createCategory(child.getId(), "C003", "红富士");
        // 准备参数：把水果挂到自己的孙分类下
        WmsItemCategorySaveReqVO reqVO = buildSaveReqVO(category.getId(), grandchild.getId(), "C001", "水果");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.updateItemCategory(reqVO), ITEM_CATEGORY_PARENT_IS_CHILD);
        // 断言：父分类没有被修改
        assertEquals(WmsItemCategoryDO.PARENT_ID_ROOT, categoryMapper.selectById(category.getId()).getParentId());
    }

    @Test
    public void testDeleteItemCategory_success() {
        // mock 数据
        WmsItemCategoryDO category = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        WmsItemCategoryDO otherCategory = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C002", "蔬菜");

        // 调用
        categoryService.deleteItemCategory(category.getId());
        // 断言：只删除指定的分类
        assertNull(categoryMapper.selectById(category.getId()));
        assertNotNull(categoryMapper.selectById(otherCategory.getId()));
    }

    @Test
    public void testDeleteItemCategory_hasChildren() {
        // mock 数据
        WmsItemCategoryDO category = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        createCategory(category.getId(), "C002", "苹果");

        // 调用，并断言异常
        assertServiceException(() -> categoryService.deleteItemCategory(category.getId()), ITEM_CATEGORY_HAS_CHILDREN);
        // 断言：分类未被删除
        assertNotNull(categoryMapper.selectById(category.getId()));
    }

    @Test
    public void testDeleteItemCategory_hasItem() {
        // mock 数据
        WmsItemCategoryDO category = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        // mock 方法（分类下存在商品）
        when(itemService.getItemCountByCategoryId(category.getId())).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> categoryService.deleteItemCategory(category.getId()), ITEM_CATEGORY_HAS_ITEM);
        // 断言：分类未被删除
        assertNotNull(categoryMapper.selectById(category.getId()));
    }

    @Test
    public void testGetSelfAndChildItemCategoryIdList() {
        // mock 数据（水果 → 苹果 → 红富士，水果 → 香蕉；蔬菜是另一棵树）
        WmsItemCategoryDO category = createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C001", "水果");
        WmsItemCategoryDO child1 = createCategory(category.getId(), "C002", "苹果");
        WmsItemCategoryDO child2 = createCategory(category.getId(), "C003", "香蕉");
        WmsItemCategoryDO grandchild = createCategory(child1.getId(), "C004", "红富士");
        createCategory(WmsItemCategoryDO.PARENT_ID_ROOT, "C005", "蔬菜");

        // 调用
        Set<Long> ids = categoryService.getSelfAndChildItemCategoryIdList(category.getId());
        // 断言：包含自己和所有层级的子分类，不包含其它分类
        assertEquals(new HashSet<>(Arrays.asList(category.getId(), child1.getId(), child2.getId(),
                grandchild.getId())), ids);

        // 调用：分类编号为空
        ids = categoryService.getSelfAndChildItemCategoryIdList(null);
        // 断言：返回 null，表示不按分类筛选
        assertNull(ids);
    }

    private WmsItemCategoryDO createCategory(Long parentId, String code, String name) {
        WmsItemCategoryDO category = WmsItemCategoryDO.builder().parentId(parentId).code(code).name(name)
                .sort(1).status(CommonStatusEnum.ENABLE.getStatus()).build();
        categoryMapper.insert(category);
        return category;
    }

    private static WmsItemCategorySaveReqVO buildSaveReqVO(Long id, Long parentId, String code, String name) {
        WmsItemCategorySaveReqVO reqVO = new WmsItemCategorySaveReqVO();
        reqVO.setId(id);
        reqVO.setParentId(parentId);
        reqVO.setCode(code);
        reqVO.setName(name);
        reqVO.setSort(1);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

}
