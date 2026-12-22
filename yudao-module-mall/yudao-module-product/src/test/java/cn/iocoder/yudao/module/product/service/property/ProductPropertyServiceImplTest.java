package cn.iocoder.yudao.module.product.service.property;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.controller.admin.property.vo.property.ProductPropertySaveReqVO;
import cn.iocoder.yudao.module.product.dal.dataobject.property.ProductPropertyDO;
import cn.iocoder.yudao.module.product.dal.mysql.property.ProductPropertyMapper;
import cn.iocoder.yudao.module.product.service.sku.ProductSkuService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.*;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link ProductPropertyServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(ProductPropertyServiceImpl.class)
public class ProductPropertyServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ProductPropertyServiceImpl productPropertyService;

    @Resource
    private ProductPropertyMapper productPropertyMapper;

    @MockitoBean
    private ProductPropertyValueService productPropertyValueService;
    @MockitoBean
    private ProductSkuService productSkuService;

    @Test
    public void testCreateProperty_success() {
        // 准备参数
        ProductPropertySaveReqVO reqVO = randomPojo(ProductPropertySaveReqVO.class, o -> o.setId(null));

        // 调用
        Long id = productPropertyService.createProperty(reqVO);
        // 断言
        assertNotNull(id);
        ProductPropertyDO property = productPropertyMapper.selectById(id);
        assertPojoEquals(reqVO, property, "id");
    }

    @Test
    public void testCreateProperty_nameExists() {
        // mock 数据
        ProductPropertyDO dbProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(dbProperty);
        // 准备参数：同名属性项
        ProductPropertySaveReqVO reqVO = randomPojo(ProductPropertySaveReqVO.class, o -> o.setId(null)
                .setName(dbProperty.getName()));

        // 调用
        Long id = productPropertyService.createProperty(reqVO);
        // 断言：返回已有属性项的编号，不新增也不修改
        assertEquals(dbProperty.getId(), id);
        assertEquals(1L, productPropertyMapper.selectCount());
        assertPojoEquals(dbProperty, productPropertyMapper.selectById(id));
    }

    @Test
    public void testUpdateProperty_success() {
        // mock 数据
        ProductPropertyDO dbProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(dbProperty);
        // 准备参数
        ProductPropertySaveReqVO reqVO = randomPojo(ProductPropertySaveReqVO.class, o -> o.setId(dbProperty.getId()));

        // 调用
        productPropertyService.updateProperty(reqVO);
        // 断言
        ProductPropertyDO property = productPropertyMapper.selectById(reqVO.getId());
        assertPojoEquals(reqVO, property);
        verify(productSkuService).updateSkuListPropertyNameByPropertyId(eq(reqVO.getId()), eq(reqVO.getName()));
    }

    @Test
    public void testUpdateProperty_sameName() {
        // mock 数据
        ProductPropertyDO dbProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(dbProperty);
        // 准备参数：名称不变，只改备注
        ProductPropertySaveReqVO reqVO = randomPojo(ProductPropertySaveReqVO.class, o -> o.setId(dbProperty.getId())
                .setName(dbProperty.getName()));

        // 调用
        productPropertyService.updateProperty(reqVO);
        // 断言
        ProductPropertyDO property = productPropertyMapper.selectById(reqVO.getId());
        assertPojoEquals(reqVO, property);
        verify(productSkuService).updateSkuListPropertyNameByPropertyId(eq(reqVO.getId()), eq(dbProperty.getName()));
    }

    @Test
    public void testUpdateProperty_notExists() {
        // 准备参数
        ProductPropertySaveReqVO reqVO = randomPojo(ProductPropertySaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> productPropertyService.updateProperty(reqVO), PROPERTY_NOT_EXISTS);
        // 断言：未回刷 SKU
        verify(productSkuService, never()).updateSkuListPropertyNameByPropertyId(any(), anyString());
    }

    @Test
    public void testUpdateProperty_nameExists() {
        // mock 数据
        ProductPropertyDO dbProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(dbProperty);
        ProductPropertyDO otherProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(otherProperty);
        // 准备参数：改成其它属性项的名称
        ProductPropertySaveReqVO reqVO = randomPojo(ProductPropertySaveReqVO.class, o -> o.setId(dbProperty.getId())
                .setName(otherProperty.getName()));

        // 调用，并断言异常
        assertServiceException(() -> productPropertyService.updateProperty(reqVO), PROPERTY_EXISTS);
        // 断言：属性项未被修改，也未回刷 SKU
        assertPojoEquals(dbProperty, productPropertyMapper.selectById(dbProperty.getId()));
        verify(productSkuService, never()).updateSkuListPropertyNameByPropertyId(any(), anyString());
    }

    @Test
    public void testDeleteProperty_success() {
        // mock 数据
        ProductPropertyDO dbProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(dbProperty);
        ProductPropertyDO otherProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(otherProperty);
        // 准备参数
        Long id = dbProperty.getId();
        // mock 方法（属性项下没有属性值）
        when(productPropertyValueService.getPropertyValueCountByPropertyId(eq(id))).thenReturn(0);

        // 调用
        productPropertyService.deleteProperty(id);
        // 断言
        assertNull(productPropertyMapper.selectById(id));
        assertNotNull(productPropertyMapper.selectById(otherProperty.getId()));
        verify(productPropertyValueService).deletePropertyValueListByPropertyId(eq(id));
    }

    @Test
    public void testDeleteProperty_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> productPropertyService.deleteProperty(id), PROPERTY_NOT_EXISTS);
        // 断言：未删除属性值
        verify(productPropertyValueService, never()).deletePropertyValueListByPropertyId(any());
    }

    @Test
    public void testDeleteProperty_valueExists() {
        // mock 数据
        ProductPropertyDO dbProperty = randomPojo(ProductPropertyDO.class, o -> o.setId(null));
        productPropertyMapper.insert(dbProperty);
        // 准备参数
        Long id = dbProperty.getId();
        // mock 方法（属性项下存在属性值）
        when(productPropertyValueService.getPropertyValueCountByPropertyId(eq(id))).thenReturn(1);

        // 调用，并断言异常
        assertServiceException(() -> productPropertyService.deleteProperty(id), PROPERTY_DELETE_FAIL_VALUE_EXISTS);
        // 断言：属性项未被删除，也未删除属性值
        assertNotNull(productPropertyMapper.selectById(id));
        verify(productPropertyValueService, never()).deletePropertyValueListByPropertyId(any());
    }

}
