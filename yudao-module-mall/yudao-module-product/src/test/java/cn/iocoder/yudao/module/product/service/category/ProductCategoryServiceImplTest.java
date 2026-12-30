package cn.iocoder.yudao.module.product.service.category;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.controller.admin.category.vo.ProductCategoryListReqVO;
import cn.iocoder.yudao.module.product.controller.admin.category.vo.ProductCategorySaveReqVO;
import cn.iocoder.yudao.module.product.dal.dataobject.category.ProductCategoryDO;
import cn.iocoder.yudao.module.product.dal.mysql.category.ProductCategoryMapper;
import cn.iocoder.yudao.module.product.service.spu.ProductSpuService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomCommonStatus;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.product.dal.dataobject.category.ProductCategoryDO.PARENT_ID_NULL;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.CATEGORY_DISABLED;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.CATEGORY_EXISTS_CHILDREN;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.CATEGORY_HAVE_BIND_SPU;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.CATEGORY_NOT_EXISTS;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.CATEGORY_PARENT_IS_SELF;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.CATEGORY_PARENT_NOT_FIRST_LEVEL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link ProductCategoryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(ProductCategoryServiceImpl.class)
public class ProductCategoryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ProductCategoryServiceImpl productCategoryService;

    @Resource
    private ProductCategoryMapper productCategoryMapper;

    @MockitoBean
    private ProductSpuService productSpuService;

    @Test
    public void testCreateCategory_success() {
        // mock 数据（一级父分类）
        ProductCategoryDO parentCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(PARENT_ID_NULL);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        productCategoryMapper.insert(parentCategory);
        // 准备参数
        ProductCategorySaveReqVO reqVO = randomPojo(ProductCategorySaveReqVO.class, o -> {
            o.setStatus(randomCommonStatus());
            o.setId(null);
            o.setParentId(parentCategory.getId());
        });

        // 调用
        Long categoryId = productCategoryService.createCategory(reqVO);
        // 断言
        assertNotNull(categoryId);
        // 校验记录的属性是否正确
        ProductCategoryDO category = productCategoryMapper.selectById(categoryId);
        assertPojoEquals(reqVO, category, "id");
    }

    @Test
    public void testCreateCategory_parentNotFirstLevel() {
        // mock 数据（一级分类及其二级分类）
        ProductCategoryDO rootCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(PARENT_ID_NULL);
        });
        productCategoryMapper.insert(rootCategory);
        ProductCategoryDO childCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(rootCategory.getId());
        });
        productCategoryMapper.insert(childCategory);
        // 准备参数：以二级分类为父分类
        ProductCategorySaveReqVO reqVO = randomPojo(ProductCategorySaveReqVO.class, o -> {
            o.setStatus(randomCommonStatus());
            o.setId(null);
            o.setParentId(childCategory.getId());
        });

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.createCategory(reqVO), CATEGORY_PARENT_NOT_FIRST_LEVEL);
        // 断言：未新增分类
        assertEquals(2L, productCategoryMapper.selectCount());
    }

    @Test
    public void testCreateCategory_parentDisabled() {
        // mock 数据（停用的一级父分类）
        ProductCategoryDO parentCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(PARENT_ID_NULL);
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        });
        productCategoryMapper.insert(parentCategory);
        // 准备参数
        ProductCategorySaveReqVO reqVO = randomPojo(ProductCategorySaveReqVO.class, o -> {
            o.setStatus(randomCommonStatus());
            o.setId(null);
            o.setParentId(parentCategory.getId());
        });

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.createCategory(reqVO),
                CATEGORY_DISABLED, parentCategory.getName());
        // 断言：未新增分类
        assertEquals(1L, productCategoryMapper.selectCount());
    }

    @Test
    public void testUpdateCategory_success() {
        // mock 数据
        ProductCategoryDO dbCategory = randomPojo(ProductCategoryDO.class, o -> o.setId(null));
        productCategoryMapper.insert(dbCategory);// @Sql: 先插入出一条存在的数据
        // mock 数据（一级父分类）
        ProductCategoryDO parentCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(PARENT_ID_NULL);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        productCategoryMapper.insert(parentCategory);
        // 准备参数
        ProductCategorySaveReqVO reqVO = randomPojo(ProductCategorySaveReqVO.class, o -> {
            o.setStatus(randomCommonStatus());
            o.setId(dbCategory.getId()); // 设置更新的 ID
            o.setParentId(parentCategory.getId());
        });

        // 调用
        productCategoryService.updateCategory(reqVO);
        // 断言：校验是否更新正确
        ProductCategoryDO category = productCategoryMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, category);
    }

    @Test
    public void testUpdateCategory_parentDisabled() {
        // mock 数据（停用的一级父分类及其二级分类）
        ProductCategoryDO parentCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(PARENT_ID_NULL);
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        });
        productCategoryMapper.insert(parentCategory);
        ProductCategoryDO dbCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(parentCategory.getId());
        });
        productCategoryMapper.insert(dbCategory);
        // 准备参数：父分类保持不变
        ProductCategorySaveReqVO reqVO = randomPojo(ProductCategorySaveReqVO.class, o -> {
            o.setStatus(randomCommonStatus());
            o.setId(dbCategory.getId());
            o.setParentId(parentCategory.getId());
        });

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.updateCategory(reqVO),
                CATEGORY_DISABLED, parentCategory.getName());
        // 断言：分类未被修改
        assertPojoEquals(dbCategory, productCategoryMapper.selectById(dbCategory.getId()));
    }

    @Test
    public void testUpdateCategory_notExists() {
        // 准备参数
        ProductCategorySaveReqVO reqVO = randomPojo(ProductCategorySaveReqVO.class, o -> o.setStatus(randomCommonStatus()));

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.updateCategory(reqVO), CATEGORY_NOT_EXISTS);
    }

    @Test
    public void testUpdateCategory_parentIsSelf() {
        // mock 数据
        ProductCategoryDO dbCategory = randomPojo(ProductCategoryDO.class, o -> o.setId(null));
        productCategoryMapper.insert(dbCategory);
        // 准备参数：父分类设为自身
        ProductCategorySaveReqVO reqVO = randomPojo(ProductCategorySaveReqVO.class, o -> {
            o.setStatus(randomCommonStatus());
            o.setId(dbCategory.getId());
            o.setParentId(dbCategory.getId());
        });

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.updateCategory(reqVO), CATEGORY_PARENT_IS_SELF);
        // 断言：分类未被修改
        assertPojoEquals(dbCategory, productCategoryMapper.selectById(dbCategory.getId()));
    }

    @Test
    public void testDeleteCategory_success() {
        // mock 数据
        ProductCategoryDO dbCategory = randomPojo(ProductCategoryDO.class, o -> o.setId(null));
        productCategoryMapper.insert(dbCategory);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbCategory.getId();
        // mock 方法（分类未绑定 SPU）
        when(productSpuService.getSpuCountByCategoryId(eq(id))).thenReturn(0L);

        // 调用
        productCategoryService.deleteCategory(id);
        // 断言：校验数据不存在了
        assertNull(productCategoryMapper.selectById(id));
    }

    @Test
    public void testDeleteCategory_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.deleteCategory(id), CATEGORY_NOT_EXISTS);
    }

    @Test
    public void testDeleteCategory_existsChildren() {
        // mock 数据（一级分类及其子分类）
        ProductCategoryDO parentCategory = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(PARENT_ID_NULL);
        });
        productCategoryMapper.insert(parentCategory);
        productCategoryMapper.insert(randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(parentCategory.getId());
        }));
        // 准备参数
        Long id = parentCategory.getId();

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.deleteCategory(id), CATEGORY_EXISTS_CHILDREN);
        // 断言：分类未被删除
        assertNotNull(productCategoryMapper.selectById(id));
    }

    @Test
    public void testDeleteCategory_haveBindSpu() {
        // mock 数据
        ProductCategoryDO dbCategory = randomPojo(ProductCategoryDO.class, o -> o.setId(null));
        productCategoryMapper.insert(dbCategory);
        // 准备参数
        Long id = dbCategory.getId();
        // mock 方法（分类已绑定 SPU）
        when(productSpuService.getSpuCountByCategoryId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> productCategoryService.deleteCategory(id), CATEGORY_HAVE_BIND_SPU);
        // 断言：分类未被删除
        assertNotNull(productCategoryMapper.selectById(id));
    }

    @Test
    public void testGetCategoryLevel() {
        // mock 数据
        ProductCategoryDO category1 = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(PARENT_ID_NULL);
        });
        productCategoryMapper.insert(category1);
        ProductCategoryDO category2 = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(category1.getId());
        });
        productCategoryMapper.insert(category2);
        ProductCategoryDO category3 = randomPojo(ProductCategoryDO.class, o -> {
            o.setId(null);
            o.setParentId(category2.getId());
        });
        productCategoryMapper.insert(category3);

        // 调用，并断言
        assertEquals(1, productCategoryService.getCategoryLevel(category1.getId()));
        assertEquals(2, productCategoryService.getCategoryLevel(category2.getId()));
        assertEquals(3, productCategoryService.getCategoryLevel(category3.getId()));
    }

    @Test
    public void testGetCategoryList() {
        // mock 数据
        ProductCategoryDO dbCategory = randomPojo(ProductCategoryDO.class, o -> { // 等会查询到
            o.setId(null);
            o.setName("奥特曼");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setParentId(PARENT_ID_NULL);
        });
        productCategoryMapper.insert(dbCategory);
        // 测试 name 不匹配
        productCategoryMapper.insert(cloneIgnoreId(dbCategory, o -> o.setName("奥特块")));
        // 测试 status 不匹配
        productCategoryMapper.insert(cloneIgnoreId(dbCategory, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 测试 parentId 不匹配
        productCategoryMapper.insert(cloneIgnoreId(dbCategory, o -> o.setParentId(3333L)));
        // 测试 parentIds 不匹配（编号不在 parentIds 中）
        productCategoryMapper.insert(cloneIgnoreId(dbCategory, o -> {}));
        // 准备参数
        ProductCategoryListReqVO reqVO = new ProductCategoryListReqVO();
        reqVO.setName("特曼");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setParentId(PARENT_ID_NULL);
        reqVO.setParentIds(Collections.singletonList(dbCategory.getId()));

        // 调用
        List<ProductCategoryDO> list = productCategoryService.getCategoryList(reqVO);
        List<ProductCategoryDO> all = productCategoryService.getCategoryList(new ProductCategoryListReqVO());
        // 断言
        assertEquals(1, list.size());
        assertEquals(5, all.size());
        assertPojoEquals(dbCategory, list.get(0));
    }

}
