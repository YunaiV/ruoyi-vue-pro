package cn.iocoder.yudao.module.promotion.service.seckill;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.ArrayUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.product.api.sku.ProductSkuApi;
import cn.iocoder.yudao.module.product.api.sku.dto.ProductSkuRespDTO;
import cn.iocoder.yudao.module.product.api.spu.ProductSpuApi;
import cn.iocoder.yudao.module.product.api.spu.dto.ProductSpuRespDTO;
import cn.iocoder.yudao.module.promotion.controller.admin.seckill.vo.activity.SeckillActivityPageReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.seckill.vo.activity.SeckillActivitySaveReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.seckill.vo.product.SeckillProductSaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.seckill.SeckillActivityDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.seckill.SeckillProductDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.seckill.seckillactivity.SeckillActivityMapper;
import cn.iocoder.yudao.module.promotion.dal.mysql.seckill.seckillactivity.SeckillProductMapper;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.SECKILL_ACTIVITY_NOT_EXISTS;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
* {@link SeckillActivityServiceImpl} 的单元测试类
*
* @author 芋道源码
*/
@Import({SeckillActivityServiceImpl.class, ValidationAutoConfiguration.class})
public class SeckillActivityServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SeckillActivityServiceImpl seckillActivityService;

    @Resource
    private SeckillActivityMapper seckillActivityMapper;
    @Resource
    private SeckillProductMapper seckillProductMapper;

    @MockitoBean
    private SeckillConfigService seckillConfigService;
    @MockitoBean
    private ProductSpuApi productSpuApi;
    @MockitoBean
    private ProductSkuApi productSkuApi;

    @Test
    public void testCreateSeckillActivity_success() {
        // 准备参数
        SeckillActivitySaveReqVO reqVO = randomPojo(SeckillActivitySaveReqVO.class, o -> {
            o.setConfigIds(Arrays.asList(1L, 2L));
            o.setProducts(Arrays.asList(buildProductReqVO(11L, 3), buildProductReqVO(12L, 5)));
        });
        // mock 方法（SPU 与 SKU 存在）
        mockSpuAndSkus(reqVO.getSpuId(), 11L, 12L);

        // 调用
        Long seckillActivityId = seckillActivityService.createSeckillActivity(reqVO);
        // 断言
        assertNotNull(seckillActivityId);
        // 校验记录的属性是否正确
        SeckillActivityDO seckillActivity = seckillActivityMapper.selectById(seckillActivityId);
        assertPojoEquals(reqVO, seckillActivity, "id");
        // 断言：活动默认开启，库存与总库存为各 SKU 库存之和
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), seckillActivity.getStatus());
        assertEquals(8, seckillActivity.getStock());
        assertEquals(8, seckillActivity.getTotalStock());
        // 断言：秒杀商品挂到新活动下
        List<SeckillProductDO> products = seckillProductMapper.selectListByActivityId(seckillActivityId);
        assertEquals(new HashSet<>(Arrays.asList(11L, 12L)), convertSet(products, SeckillProductDO::getSkuId));
        products.forEach(product -> {
            assertEquals(reqVO.getSpuId(), product.getSpuId());
            assertEquals(reqVO.getConfigIds(), product.getConfigIds());
            assertEquals(CommonStatusEnum.ENABLE.getStatus(), product.getActivityStatus());
        });
        // 断言：校验了秒杀时段
        verify(seckillConfigService).validateSeckillConfigExists(eq(reqVO.getConfigIds()));
    }

    @Test
    public void testCreateSeckillActivity_productsEmpty() {
        // 准备参数：一个没有传商品，一个传了空列表
        SeckillActivitySaveReqVO nullReqVO = randomPojo(SeckillActivitySaveReqVO.class, o -> o.setProducts(null));
        SeckillActivitySaveReqVO emptyReqVO = randomPojo(SeckillActivitySaveReqVO.class, o -> o.setProducts(new ArrayList<>()));

        // 调用，并断言异常
        assertCreateViolation(nullReqVO, "products");
        assertCreateViolation(emptyReqVO, "products");
        // 断言：没有新增活动
        assertEquals(0, seckillActivityMapper.selectCount());
    }

    @Test
    public void testCreateSeckillActivity_productNull() {
        // 准备参数：商品列表里有空元素
        SeckillActivitySaveReqVO reqVO = randomPojo(SeckillActivitySaveReqVO.class, o -> o.setProducts(singletonList(null)));

        // 调用，并断言异常
        assertCreateViolation(reqVO, "products[0].<list element>");
        // 断言：没有新增活动
        assertEquals(0, seckillActivityMapper.selectCount());
    }

    @Test
    public void testCreateSeckillActivity_productStockNull() {
        // 准备参数：第二个商品没有库存
        SeckillActivitySaveReqVO reqVO = randomPojo(SeckillActivitySaveReqVO.class,
                o -> o.setProducts(Arrays.asList(buildProductReqVO(11L, 3), buildProductReqVO(12L, null))));

        // 调用，并断言异常
        assertCreateViolation(reqVO, "products[1].stock");
        // 断言：没有新增活动
        assertEquals(0, seckillActivityMapper.selectCount());
    }

    @Test
    public void testUpdateSeckillActivity_success() {
        // mock 数据（开启中的活动，原总库存 5；原商品为 SKU 11、12）
        SeckillActivityDO dbSeckillActivity = randomSeckillActivityDO(o -> o.setStock(5).setTotalStock(5));
        seckillActivityMapper.insert(dbSeckillActivity);// @Sql: 先插入出一条存在的数据
        SeckillProductDO dbProduct = randomSeckillProductDO(dbSeckillActivity.getId(), 11L);
        seckillProductMapper.insert(dbProduct);
        seckillProductMapper.insert(randomSeckillProductDO(dbSeckillActivity.getId(), 12L));
        // 准备参数：保留 SKU 11、新增 SKU 13、移除 SKU 12
        SeckillActivitySaveReqVO reqVO = randomPojo(SeckillActivitySaveReqVO.class, o -> {
            o.setId(dbSeckillActivity.getId()); // 设置更新的 ID
            o.setSpuId(dbSeckillActivity.getSpuId());
            o.setConfigIds(dbSeckillActivity.getConfigIds()); // 与自身时段重叠，更新时应排除自己
            o.setProducts(Arrays.asList(buildProductReqVO(11L, 4), buildProductReqVO(13L, 3)));
        });
        // mock 方法（SPU 与 SKU 存在）
        mockSpuAndSkus(reqVO.getSpuId(), 11L, 12L, 13L);

        // 调用
        seckillActivityService.updateSeckillActivity(reqVO);
        // 断言：校验是否更新正确
        SeckillActivityDO seckillActivity = seckillActivityMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, seckillActivity);
        // 断言：新库存 7 大于原总库存 5，总库存随之上调
        assertEquals(7, seckillActivity.getStock());
        assertEquals(7, seckillActivity.getTotalStock());
        // 断言：SKU 11 按原编号更新，SKU 13 新增，SKU 12 删除
        List<SeckillProductDO> products = seckillProductMapper.selectListByActivityId(reqVO.getId());
        assertEquals(new HashSet<>(Arrays.asList(11L, 13L)), convertSet(products, SeckillProductDO::getSkuId));
        SeckillProductDO keptProduct = findFirst(products, product -> product.getSkuId().equals(11L));
        assertEquals(dbProduct.getId(), keptProduct.getId());
        assertEquals(4, keptProduct.getStock());
        SeckillProductDO addedProduct = findFirst(products, product -> product.getSkuId().equals(13L));
        assertEquals(3, addedProduct.getStock());
        // 断言：新增的 SKU 13 继承原活动的开启状态
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), addedProduct.getActivityStatus());
    }

    @Test
    public void testUpdateSeckillActivity_notExists() {
        // 准备参数
        SeckillActivitySaveReqVO reqVO = randomPojo(SeckillActivitySaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> seckillActivityService.updateSeckillActivity(reqVO), SECKILL_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testDeleteSeckillActivity_success() {
        // mock 数据（已关闭的活动，带一个秒杀商品）
        SeckillActivityDO dbSeckillActivity = randomSeckillActivityDO(o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        seckillActivityMapper.insert(dbSeckillActivity);// @Sql: 先插入出一条存在的数据
        SeckillProductDO dbProduct = randomSeckillProductDO(dbSeckillActivity.getId(), 11L);
        seckillProductMapper.insert(dbProduct);
        // mock 数据（其它活动的秒杀商品，不应被删除）
        SeckillActivityDO otherActivity = randomSeckillActivityDO(o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        seckillActivityMapper.insert(otherActivity);
        SeckillProductDO otherProduct = randomSeckillProductDO(otherActivity.getId(), 11L);
        seckillProductMapper.insert(otherProduct);
        // 准备参数
        Long id = dbSeckillActivity.getId();

        // 调用
        seckillActivityService.deleteSeckillActivity(id);
        // 断言：校验数据不存在了
        assertNull(seckillActivityMapper.selectById(id));
        // 断言：活动商品一并删除，其它活动的商品保留
        assertNull(seckillProductMapper.selectById(dbProduct.getId()));
        assertNotNull(seckillProductMapper.selectById(otherProduct.getId()));
    }

    @Test
    public void testDeleteSeckillActivity_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> seckillActivityService.deleteSeckillActivity(id), SECKILL_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testGetSeckillActivityPage() {
        // mock 数据
        SeckillActivityDO dbSeckillActivity = randomSeckillActivityDO(o -> { // 等会查询到
            o.setName("芋道秒杀");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setConfigIds(Arrays.asList(1L, 2L));
            o.setCreateTime(buildTime(2023, 2, 2));
        });
        seckillActivityMapper.insert(dbSeckillActivity);
        // 测试 name 不匹配
        seckillActivityMapper.insert(cloneIgnoreId(dbSeckillActivity, o -> o.setName("土豆秒杀")));
        // 测试 status 不匹配
        seckillActivityMapper.insert(cloneIgnoreId(dbSeckillActivity, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 测试 configId 不匹配（12、21 只是包含数字 2，不算参与时段 2）
        seckillActivityMapper.insert(cloneIgnoreId(dbSeckillActivity, o -> o.setConfigIds(Arrays.asList(12L, 21L))));
        // 测试 createTime 不匹配
        seckillActivityMapper.insert(cloneIgnoreId(dbSeckillActivity, o -> o.setCreateTime(buildTime(2023, 1, 1))));
        // 准备参数
        SeckillActivityPageReqVO reqVO = new SeckillActivityPageReqVO();
        reqVO.setName("芋道");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setConfigId(2L);
        reqVO.setCreateTime((new LocalDateTime[]{buildTime(2023, 2, 1), buildTime(2023, 2, 3)}));

        // 调用
        PageResult<SeckillActivityDO> pageResult = seckillActivityService.getSeckillActivityPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbSeckillActivity, pageResult.getList().get(0));
    }

    @Test
    public void testGetSeckillActivityList() {
        // mock 数据
        SeckillActivityDO dbSeckillActivity01 = randomSeckillActivityDO(); // 等会查询到
        seckillActivityMapper.insert(dbSeckillActivity01);
        SeckillActivityDO dbSeckillActivity02 = randomSeckillActivityDO(); // 等会查询到
        seckillActivityMapper.insert(dbSeckillActivity02);
        // 测试 id 不匹配
        seckillActivityMapper.insert(randomSeckillActivityDO());
        // 准备参数
        List<Long> ids = Arrays.asList(dbSeckillActivity01.getId(), dbSeckillActivity02.getId());

        // 调用
        List<SeckillActivityDO> list = seckillActivityService.getSeckillActivityList(ids);
        // 断言
        assertEquals(2, list.size());
        assertPojoEquals(dbSeckillActivity01, findFirst(list, activity -> activity.getId().equals(dbSeckillActivity01.getId())));
        assertPojoEquals(dbSeckillActivity02, findFirst(list, activity -> activity.getId().equals(dbSeckillActivity02.getId())));
    }

    /**
     * 断言新增秒杀活动时，只有指定字段校验不通过
     *
     * @param reqVO 新增请求
     * @param field 字段路径，不含方法名、参数名前缀
     */
    private void assertCreateViolation(SeckillActivitySaveReqVO reqVO, String field) {
        ConstraintViolationException exception = assertThrows(ConstraintViolationException.class,
                () -> seckillActivityService.createSeckillActivity(reqVO));
        assertEquals(1, exception.getConstraintViolations().size());
        String path = exception.getConstraintViolations().iterator().next().getPropertyPath().toString();
        assertTrue(path.endsWith("." + field), path);
    }

    /**
     * 构建秒杀活动：编号置空，插入时生成；默认开启，参与时段 1、2，库存 10
     *
     * @param consumers 额外的字段设置
     * @return 秒杀活动
     */
    @SafeVarargs
    private static SeckillActivityDO randomSeckillActivityDO(Consumer<SeckillActivityDO>... consumers) {
        Consumer<SeckillActivityDO> consumer = o -> {
            o.setId(null);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setConfigIds(Arrays.asList(1L, 2L));
            o.setStock(10);
            o.setTotalStock(10);
        };
        return randomPojo(SeckillActivityDO.class, ArrayUtils.append(consumer, consumers));
    }

    /**
     * 构建秒杀商品：编号置空，插入时生成
     *
     * @param activityId 秒杀活动编号
     * @param skuId      商品 SKU 编号
     * @return 秒杀商品
     */
    private static SeckillProductDO randomSeckillProductDO(Long activityId, Long skuId) {
        return randomPojo(SeckillProductDO.class, o -> {
            o.setId(null);
            o.setActivityId(activityId);
            o.setSkuId(skuId);
            o.setConfigIds(Arrays.asList(1L, 2L));
        });
    }

    /**
     * 构建秒杀商品请求
     *
     * @param skuId 商品 SKU 编号
     * @param stock 秒杀库存
     * @return 秒杀商品请求
     */
    private static SeckillProductSaveReqVO buildProductReqVO(Long skuId, Integer stock) {
        return new SeckillProductSaveReqVO().setSkuId(skuId).setSeckillPrice(100).setStock(stock);
    }

    /**
     * 打桩 SPU 存在，且其下有指定的 SKU
     *
     * @param spuId  商品 SPU 编号
     * @param skuIds SPU 下的 SKU 编号
     */
    private void mockSpuAndSkus(Long spuId, Long... skuIds) {
        when(productSpuApi.getSpu(eq(spuId))).thenReturn(new ProductSpuRespDTO().setId(spuId));
        List<ProductSkuRespDTO> skus = new ArrayList<>();
        for (Long skuId : skuIds) {
            skus.add(new ProductSkuRespDTO().setId(skuId).setSpuId(spuId));
        }
        when(productSkuApi.getSkuListBySpuId(eq(singletonList(spuId)))).thenReturn(skus);
    }

    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    class StockTest extends BaseMockitoUnitTest {

        @InjectMocks
        private SeckillActivityServiceImpl seckillActivityService;

        @Mock
        private SeckillActivityMapper seckillActivityMapper;
        @Mock
        private SeckillProductMapper seckillProductMapper;

        @Test
        public void testUpdateSeckillStockIncr_success() {
            // 准备参数
            Long id = randomLongId();
            Long skuId = randomLongId();
            Integer count = 2;
            // mock 方法
            SeckillProductDO product = randomPojo(SeckillProductDO.class, o -> {
                o.setActivityId(id);
                o.setSkuId(skuId);
            });
            when(seckillProductMapper.selectByActivityIdAndSkuId(eq(id), eq(skuId))).thenReturn(product);

            // 调用
            seckillActivityService.updateSeckillStockIncr(id, skuId, count);
            // 断言
            verify(seckillProductMapper).updateStockIncr(eq(product.getId()), eq(count));
            verify(seckillActivityMapper).updateStockIncr(eq(id), eq(count));
        }

        @Test
        public void testUpdateSeckillStockIncr_notExists() {
            // 准备参数
            Long id = randomLongId();
            Long skuId = randomLongId();
            Integer count = 2;
            // mock 方法（活动已删除，或 SKU 已从活动移除）
            when(seckillProductMapper.selectByActivityIdAndSkuId(eq(id), eq(skuId))).thenReturn(null);

            // 调用
            assertDoesNotThrow(() -> seckillActivityService.updateSeckillStockIncr(id, skuId, count));
            // 断言
            verify(seckillProductMapper, never()).updateStockIncr(anyLong(), anyInt());
            verify(seckillActivityMapper, never()).updateStockIncr(anyLong(), anyInt());
        }

    }

}
