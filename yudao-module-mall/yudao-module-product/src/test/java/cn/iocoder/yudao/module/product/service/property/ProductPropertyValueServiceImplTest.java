package cn.iocoder.yudao.module.product.service.property;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.controller.admin.property.vo.value.ProductPropertyValueSaveReqVO;
import cn.iocoder.yudao.module.product.dal.dataobject.property.ProductPropertyValueDO;
import cn.iocoder.yudao.module.product.dal.mysql.property.ProductPropertyValueMapper;
import cn.iocoder.yudao.module.product.service.sku.ProductSkuService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.PROPERTY_VALUE_EXISTS;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.PROPERTY_VALUE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link ProductPropertyValueServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(ProductPropertyValueServiceImpl.class)
public class ProductPropertyValueServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ProductPropertyValueServiceImpl productPropertyValueService;

    @Resource
    private ProductPropertyValueMapper productPropertyValueMapper;

    @MockitoBean
    private ProductSkuService productSkuService;

    @Test
    public void testCreatePropertyValue_success() {
        // 准备参数
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class, o -> o.setId(null));

        // 调用
        Long id = productPropertyValueService.createPropertyValue(reqVO);
        // 断言
        assertNotNull(id);
        assertPojoEquals(reqVO, productPropertyValueMapper.selectById(id), "id");
    }

    @Test
    public void testCreatePropertyValue_sameNameReuse() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        // 准备参数：同一属性项下的同名属性值
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class, o -> o.setId(null)
                .setPropertyId(dbValue.getPropertyId()).setName(dbValue.getName()));

        // 调用
        Long id = productPropertyValueService.createPropertyValue(reqVO);
        // 断言：复用已有属性值，不新增也不修改
        assertEquals(dbValue.getId(), id);
        assertEquals(1L, productPropertyValueMapper.selectCount());
        assertPojoEquals(dbValue, productPropertyValueMapper.selectById(id));
    }

    @Test
    public void testCreatePropertyValue_sameNameOtherProperty() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        // 准备参数：其它属性项下的同名属性值
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class, o -> o.setId(null)
                .setPropertyId(dbValue.getPropertyId() + 1).setName(dbValue.getName()));

        // 调用
        Long id = productPropertyValueService.createPropertyValue(reqVO);
        // 断言：按属性项隔离，新增一条
        assertNotEquals(dbValue.getId(), id);
        assertEquals(2L, productPropertyValueMapper.selectCount());
        assertPojoEquals(reqVO, productPropertyValueMapper.selectById(id), "id");
    }

    @Test
    public void testUpdatePropertyValue_success() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        // 准备参数：重命名
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class, o -> o.setId(dbValue.getId())
                .setPropertyId(dbValue.getPropertyId()));

        // 调用
        productPropertyValueService.updatePropertyValue(reqVO);
        // 断言：属性值已更新，并按新名称回刷 SKU
        assertPojoEquals(reqVO, productPropertyValueMapper.selectById(reqVO.getId()));
        verify(productSkuService).updateSkuListValueNameByValueId(eq(reqVO.getId()), eq(reqVO.getName()));
    }

    @Test
    public void testUpdatePropertyValue_sameName() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        // 准备参数：名称不变，只改备注
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class, o -> o.setId(dbValue.getId())
                .setPropertyId(dbValue.getPropertyId()).setName(dbValue.getName()));

        // 调用
        productPropertyValueService.updatePropertyValue(reqVO);
        // 断言：命中的是自己，不算重名
        assertPojoEquals(reqVO, productPropertyValueMapper.selectById(reqVO.getId()));
        verify(productSkuService).updateSkuListValueNameByValueId(eq(reqVO.getId()), eq(dbValue.getName()));
    }

    @Test
    public void testUpdatePropertyValue_sameNameOtherProperty() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        ProductPropertyValueDO otherPropertyValue = cloneIgnoreId(dbValue, o -> o.setPropertyId(dbValue.getPropertyId() + 1)
                .setName(dbValue.getName() + "_other"));
        productPropertyValueMapper.insert(otherPropertyValue);
        // 准备参数：改成其它属性项下已有的名称
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class, o -> o.setId(dbValue.getId())
                .setPropertyId(dbValue.getPropertyId()).setName(otherPropertyValue.getName()));

        // 调用
        productPropertyValueService.updatePropertyValue(reqVO);
        // 断言：按属性项隔离，允许更新并回刷 SKU；其它属性项的属性值不受影响
        assertPojoEquals(reqVO, productPropertyValueMapper.selectById(reqVO.getId()));
        assertPojoEquals(otherPropertyValue, productPropertyValueMapper.selectById(otherPropertyValue.getId()));
        verify(productSkuService).updateSkuListValueNameByValueId(eq(reqVO.getId()), eq(otherPropertyValue.getName()));
    }

    @Test
    public void testUpdatePropertyValue_nameExists() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        ProductPropertyValueDO sameProperty = cloneIgnoreId(dbValue, o -> o.setName(dbValue.getName() + "_other"));
        productPropertyValueMapper.insert(sameProperty);
        // 准备参数：改成同一属性项下另一属性值的名称
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class, o -> o.setId(dbValue.getId())
                .setPropertyId(dbValue.getPropertyId()).setName(sameProperty.getName()));

        // 调用，并断言异常
        assertServiceException(() -> productPropertyValueService.updatePropertyValue(reqVO), PROPERTY_VALUE_EXISTS);
        // 断言：属性值未被修改，也未回刷 SKU
        assertPojoEquals(dbValue, productPropertyValueMapper.selectById(dbValue.getId()));
        verify(productSkuService, never()).updateSkuListValueNameByValueId(any(), anyString());
    }

    @Test
    public void testUpdatePropertyValue_notExists() {
        // 准备参数
        ProductPropertyValueSaveReqVO reqVO = randomPojo(ProductPropertyValueSaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> productPropertyValueService.updatePropertyValue(reqVO), PROPERTY_VALUE_NOT_EXISTS);
        // 断言：未回刷 SKU
        verify(productSkuService, never()).updateSkuListValueNameByValueId(any(), anyString());
    }

    @Test
    public void testDeletePropertyValue_success() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        // 准备参数
        Long id = dbValue.getId();

        // 调用
        productPropertyValueService.deletePropertyValue(id);
        // 断言
        assertNull(productPropertyValueMapper.selectById(id));
    }

    @Test
    public void testDeletePropertyValue_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> productPropertyValueService.deletePropertyValue(randomLongId()),
                PROPERTY_VALUE_NOT_EXISTS);
    }

    @Test
    public void testDeletePropertyValueListByPropertyId() {
        // mock 数据
        ProductPropertyValueDO dbValue = randomPojo(ProductPropertyValueDO.class, o -> o.setId(null));
        productPropertyValueMapper.insert(dbValue);
        ProductPropertyValueDO sameProperty = cloneIgnoreId(dbValue, o -> o.setName(dbValue.getName() + "_other"));
        productPropertyValueMapper.insert(sameProperty);
        ProductPropertyValueDO otherPropertyValue = cloneIgnoreId(dbValue, o -> o.setPropertyId(dbValue.getPropertyId() + 1));
        productPropertyValueMapper.insert(otherPropertyValue);

        // 调用
        productPropertyValueService.deletePropertyValueListByPropertyId(dbValue.getPropertyId());
        // 断言：只删除该属性项下的属性值
        assertNull(productPropertyValueMapper.selectById(dbValue.getId()));
        assertNull(productPropertyValueMapper.selectById(sameProperty.getId()));
        assertNotNull(productPropertyValueMapper.selectById(otherPropertyValue.getId()));
    }

}
