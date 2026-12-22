package cn.iocoder.yudao.module.promotion.service.discount;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.api.sku.ProductSkuApi;
import cn.iocoder.yudao.module.product.api.sku.dto.ProductSkuRespDTO;
import cn.iocoder.yudao.module.promotion.controller.admin.discount.vo.DiscountActivityPageReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.discount.vo.DiscountActivitySaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.discount.DiscountActivityDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.discount.DiscountProductDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.discount.DiscountActivityMapper;
import cn.iocoder.yudao.module.promotion.dal.mysql.discount.DiscountProductMapper;
import cn.iocoder.yudao.module.promotion.enums.common.PromotionDiscountTypeEnum;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.DISCOUNT_ACTIVITY_NOT_EXISTS;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
* {@link DiscountActivityServiceImpl} 的单元测试类
*
* @author 芋道源码
*/
@Import(DiscountActivityServiceImpl.class)
public class DiscountActivityServiceImplTest extends BaseDbUnitTest {

    @Resource
    private DiscountActivityServiceImpl discountActivityService;

    @Resource
    private DiscountActivityMapper discountActivityMapper;
    @MockitoSpyBean // 真实读写 H2，同时模拟更新、删除商品失败
    private DiscountProductMapper discountProductMapper;

    @MockitoBean
    private ProductSkuApi productSkuApi;

    @Test
    public void testCreateDiscountActivity_success() {
        // 准备参数
        DiscountActivitySaveReqVO reqVO = randomPojo(DiscountActivitySaveReqVO.class, o -> {
            o.setStartTime(buildTime(2024, 1, 1)).setEndTime(buildTime(2024, 1, 31));
            // 设置商品
            o.setProducts(asList(new DiscountActivitySaveReqVO.Product().setSpuId(1L).setSkuId(2L)
                            .setDiscountType(PromotionDiscountTypeEnum.PRICE.getType()).setDiscountPrice(3),
                    new DiscountActivitySaveReqVO.Product().setSpuId(10L).setSkuId(20L)
                            .setDiscountType(PromotionDiscountTypeEnum.PERCENT.getType()).setDiscountPercent(30)));
        });
        // mock 方法（商品 SKU 存在）
        when(productSkuApi.getSkuListBySpuId(eq(asList(1L, 10L)))).thenReturn(asList(
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(2L)),
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(20L))));

        // 调用
        Long discountActivityId = discountActivityService.createDiscountActivity(reqVO);
        // 断言
        assertNotNull(discountActivityId);
        // 校验活动
        DiscountActivityDO discountActivity = discountActivityMapper.selectById(discountActivityId);
        assertPojoEquals(reqVO, discountActivity, "id");
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), discountActivity.getStatus());
        // 校验商品
        Map<Long, DiscountProductDO> discountProductMap = convertMap(
                discountProductMapper.selectList(DiscountProductDO::getActivityId, discountActivity.getId()),
                DiscountProductDO::getSkuId);
        assertEquals(reqVO.getProducts().size(), discountProductMap.size());
        reqVO.getProducts().forEach(product -> {
            DiscountProductDO discountProduct = discountProductMap.get(product.getSkuId());
            assertNotNull(discountProduct);
            assertEquals(discountActivity.getId(), discountProduct.getActivityId());
            assertEquals(product.getSpuId(), discountProduct.getSpuId());
            assertEquals(product.getDiscountType(), discountProduct.getDiscountType());
            assertEquals(product.getDiscountPrice(), discountProduct.getDiscountPrice());
            assertEquals(product.getDiscountPercent(), discountProduct.getDiscountPercent());
            assertEquals(reqVO.getName(), discountProduct.getActivityName());
            assertEquals(CommonStatusEnum.ENABLE.getStatus(), discountProduct.getActivityStatus());
            assertEquals(reqVO.getStartTime(), discountProduct.getActivityStartTime());
            assertEquals(reqVO.getEndTime(), discountProduct.getActivityEndTime());
        });
    }

    @Test
    public void testUpdateDiscountActivity_success() {
        // mock 数据（活动）
        DiscountActivityDO dbDiscountActivity = randomPojo(DiscountActivityDO.class, o -> {
            o.setId(null);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        discountActivityMapper.insert(dbDiscountActivity);// @Sql: 先插入出一条存在的数据
        // mock 数据（商品：sku 2 保留并更新，sku 20 被移除）
        DiscountProductDO dbDiscountProduct01 = randomPojo(DiscountProductDO.class, o -> o.setId(null).setActivityId(dbDiscountActivity.getId())
                .setSpuId(1L).setSkuId(2L).setDiscountType(PromotionDiscountTypeEnum.PRICE.getType()).setDiscountPrice(3).setDiscountPercent(null));
        DiscountProductDO dbDiscountProduct02 = randomPojo(DiscountProductDO.class, o -> o.setId(null).setActivityId(dbDiscountActivity.getId())
                .setSpuId(10L).setSkuId(20L).setDiscountType(PromotionDiscountTypeEnum.PERCENT.getType()).setDiscountPercent(30).setDiscountPrice(null));
        discountProductMapper.insert(dbDiscountProduct01);
        discountProductMapper.insert(dbDiscountProduct02);
        // 准备参数
        DiscountActivitySaveReqVO reqVO = randomPojo(DiscountActivitySaveReqVO.class, o -> {
            o.setId(dbDiscountActivity.getId()); // 设置更新的 ID
            o.setStartTime(buildTime(2024, 2, 1)).setEndTime(buildTime(2024, 2, 29));
            // 设置商品
            o.setProducts(asList(new DiscountActivitySaveReqVO.Product().setSpuId(1L).setSkuId(2L)
                            .setDiscountType(PromotionDiscountTypeEnum.PRICE.getType()).setDiscountPrice(5).setDiscountPercent(null),
                    new DiscountActivitySaveReqVO.Product().setSpuId(100L).setSkuId(200L)
                            .setDiscountType(PromotionDiscountTypeEnum.PERCENT.getType()).setDiscountPercent(30).setDiscountPrice(null)));
        });
        // mock 方法（商品 SKU 存在）
        when(productSkuApi.getSkuListBySpuId(eq(asList(1L, 100L)))).thenReturn(asList(
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(2L)),
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(200L))));

        // 调用
        discountActivityService.updateDiscountActivity(reqVO);
        // 断言：校验活动
        DiscountActivityDO discountActivity = discountActivityMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, discountActivity);
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), discountActivity.getStatus());
        // 断言：商品 sku 2 沿用原记录，sku 200 新增，sku 20 被删除
        Map<Long, DiscountProductDO> discountProductMap = convertMap(
                discountProductMapper.selectList(DiscountProductDO::getActivityId, discountActivity.getId()),
                DiscountProductDO::getSkuId);
        assertEquals(reqVO.getProducts().size(), discountProductMap.size());
        assertEquals(dbDiscountProduct01.getId(), discountProductMap.get(2L).getId());
        assertNull(discountProductMapper.selectById(dbDiscountProduct02.getId()));
        reqVO.getProducts().forEach(product -> {
            DiscountProductDO discountProduct = discountProductMap.get(product.getSkuId());
            assertNotNull(discountProduct);
            assertEquals(discountActivity.getId(), discountProduct.getActivityId());
            assertEquals(product.getSpuId(), discountProduct.getSpuId());
            assertEquals(product.getDiscountType(), discountProduct.getDiscountType());
            assertEquals(product.getDiscountPrice(), discountProduct.getDiscountPrice());
            assertEquals(product.getDiscountPercent(), discountProduct.getDiscountPercent());
            assertEquals(reqVO.getName(), discountProduct.getActivityName());
            assertEquals(reqVO.getStartTime(), discountProduct.getActivityStartTime());
            assertEquals(reqVO.getEndTime(), discountProduct.getActivityEndTime());
        });
        // 断言：新增的 sku 200 继承原活动的开启状态
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), discountProductMap.get(200L).getActivityStatus());
    }

    @Test
    public void testCloseDiscountActivity() {
        // mock 数据（活动）
        DiscountActivityDO dbDiscountActivity = randomPojo(DiscountActivityDO.class,
                o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        discountActivityMapper.insert(dbDiscountActivity);// @Sql: 先插入出一条存在的数据
        // mock 数据（商品：本活动一条，其它活动一条）
        DiscountProductDO dbDiscountProduct = randomPojo(DiscountProductDO.class, o -> o.setId(null)
                .setActivityId(dbDiscountActivity.getId()).setActivityStatus(CommonStatusEnum.ENABLE.getStatus()));
        discountProductMapper.insert(dbDiscountProduct);
        DiscountProductDO otherDiscountProduct = cloneIgnoreId(dbDiscountProduct, o -> o.setActivityId(dbDiscountActivity.getId() + 1));
        discountProductMapper.insert(otherDiscountProduct);
        // 准备参数
        Long id = dbDiscountActivity.getId();

        // 调用
        discountActivityService.closeDiscountActivity(id);
        // 断言：校验状态
        DiscountActivityDO discountActivity = discountActivityMapper.selectById(id);
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), discountActivity.getStatus());
        // 断言：本活动的商品状态同步关闭，其它活动的商品不受影响
        assertEquals(CommonStatusEnum.DISABLE.getStatus(),
                discountProductMapper.selectById(dbDiscountProduct.getId()).getActivityStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(),
                discountProductMapper.selectById(otherDiscountProduct.getId()).getActivityStatus());
    }

    @Test
    public void testCloseDiscountActivity_productUpdateFails() {
        // mock 数据（活动）
        DiscountActivityDO dbDiscountActivity = randomPojo(DiscountActivityDO.class,
                o -> o.setId(null).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        discountActivityMapper.insert(dbDiscountActivity);
        // mock 数据（商品）
        DiscountProductDO dbDiscountProduct = randomPojo(DiscountProductDO.class, o -> o.setId(null)
                .setActivityId(dbDiscountActivity.getId()).setActivityStatus(CommonStatusEnum.ENABLE.getStatus()));
        discountProductMapper.insert(dbDiscountProduct);
        // 准备参数
        Long id = dbDiscountActivity.getId();
        // mock 方法（商品真实更新后抛出异常）
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("更新活动商品失败");
        }).when(discountProductMapper).updateListByActivityId(any(DiscountProductDO.class));

        // 调用，并断言异常
        assertThrows(IllegalStateException.class, () -> discountActivityService.closeDiscountActivity(id));
        // 断言：活动和商品的状态都已回滚
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), discountActivityMapper.selectById(id).getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(),
                discountProductMapper.selectById(dbDiscountProduct.getId()).getActivityStatus());
    }

    @Test
    public void testUpdateDiscountActivity_notExists() {
        // 准备参数
        DiscountActivitySaveReqVO reqVO = randomPojo(DiscountActivitySaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> discountActivityService.updateDiscountActivity(reqVO), DISCOUNT_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testDeleteDiscountActivity_success() {
        // mock 数据（活动）
        DiscountActivityDO dbDiscountActivity = randomPojo(DiscountActivityDO.class,
                o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        discountActivityMapper.insert(dbDiscountActivity);// @Sql: 先插入出一条存在的数据
        // mock 数据（商品：本活动一条，其它活动一条）
        DiscountProductDO dbDiscountProduct = randomPojo(DiscountProductDO.class, o -> o.setId(null)
                .setActivityId(dbDiscountActivity.getId()));
        discountProductMapper.insert(dbDiscountProduct);
        DiscountProductDO otherDiscountProduct = cloneIgnoreId(dbDiscountProduct, o -> o.setActivityId(dbDiscountActivity.getId() + 1));
        discountProductMapper.insert(otherDiscountProduct);
        // 准备参数
        Long id = dbDiscountActivity.getId();

        // 调用
        discountActivityService.deleteDiscountActivity(id);
        // 断言：校验数据不存在了
        assertNull(discountActivityMapper.selectById(id));
        // 断言：本活动的商品被删除，其它活动的商品保留
        assertNull(discountProductMapper.selectById(dbDiscountProduct.getId()));
        assertNotNull(discountProductMapper.selectById(otherDiscountProduct.getId()));
    }

    @Test
    public void testDeleteDiscountActivity_productDeleteFails() {
        // mock 数据（活动）
        DiscountActivityDO dbDiscountActivity = randomPojo(DiscountActivityDO.class,
                o -> o.setId(null).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        discountActivityMapper.insert(dbDiscountActivity);
        // mock 数据（商品）
        DiscountProductDO dbDiscountProduct = randomPojo(DiscountProductDO.class, o -> o.setId(null)
                .setActivityId(dbDiscountActivity.getId()));
        discountProductMapper.insert(dbDiscountProduct);
        // 准备参数
        Long id = dbDiscountActivity.getId();
        // mock 方法（商品真实删除后抛出异常）
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("删除活动商品失败");
        }).when(discountProductMapper).deleteListByActivityId(eq(id));

        // 调用，并断言异常
        assertThrows(IllegalStateException.class, () -> discountActivityService.deleteDiscountActivity(id));
        // 断言：活动和商品的删除都已回滚
        assertNotNull(discountActivityMapper.selectById(id));
        assertNotNull(discountProductMapper.selectById(dbDiscountProduct.getId()));
    }

    @Test
    public void testDeleteDiscountActivity_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> discountActivityService.deleteDiscountActivity(id), DISCOUNT_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testGetDiscountActivityPage() {
        // mock 数据
        DiscountActivityDO dbDiscountActivity = randomPojo(DiscountActivityDO.class, o -> { // 等会查询到
            o.setName("芋艿");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setCreateTime(buildTime(2021, 1, 15));
        });
        discountActivityMapper.insert(dbDiscountActivity);
        // 测试 name 不匹配
        discountActivityMapper.insert(cloneIgnoreId(dbDiscountActivity, o -> o.setName("土豆")));
        // 测试 status 不匹配
        discountActivityMapper.insert(cloneIgnoreId(dbDiscountActivity, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 测试 createTime 不匹配
        discountActivityMapper.insert(cloneIgnoreId(dbDiscountActivity, o -> o.setCreateTime(buildTime(2021, 2, 10))));
        // 准备参数
        DiscountActivityPageReqVO reqVO = new DiscountActivityPageReqVO();
        reqVO.setName("芋艿");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setCreateTime((new LocalDateTime[]{buildTime(2021, 1, 1), buildTime(2021, 1, 31)}));

        // 调用
        PageResult<DiscountActivityDO> pageResult = discountActivityService.getDiscountActivityPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbDiscountActivity, pageResult.getList().get(0));
    }

}
