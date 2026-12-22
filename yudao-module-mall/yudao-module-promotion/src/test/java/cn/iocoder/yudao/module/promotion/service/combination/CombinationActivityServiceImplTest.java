package cn.iocoder.yudao.module.promotion.service.combination;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.api.sku.ProductSkuApi;
import cn.iocoder.yudao.module.product.api.sku.dto.ProductSkuRespDTO;
import cn.iocoder.yudao.module.product.api.spu.ProductSpuApi;
import cn.iocoder.yudao.module.product.api.spu.dto.ProductSpuRespDTO;
import cn.iocoder.yudao.module.promotion.controller.admin.combination.vo.activity.CombinationActivityPageReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.combination.vo.activity.CombinationActivitySaveReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.combination.vo.product.CombinationProductSaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.combination.CombinationActivityDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.combination.CombinationProductDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.combination.CombinationActivityMapper;
import cn.iocoder.yudao.module.promotion.dal.mysql.combination.CombinationProductMapper;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COMBINATION_ACTIVITY_NOT_EXISTS;
import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

// TODO 芋艿：等完成后，在补全单测
/**
 * {@link CombinationActivityServiceImpl} 的单元测试类
 *
 * @author HUIHUI
 */
@Import(CombinationActivityServiceImpl.class)
public class CombinationActivityServiceImplTest extends BaseDbUnitTest {

    @Resource
    private CombinationActivityServiceImpl combinationActivityService;

    @Resource
    private CombinationActivityMapper combinationActivityMapper;
    @Resource
    private CombinationProductMapper combinationProductMapper;

    @MockitoBean
    private ProductSpuApi productSpuApi;
    @MockitoBean
    private ProductSkuApi productSkuApi;

    @Test
    public void testCreateCombinationActivity_success() {
        // 准备参数
        CombinationActivitySaveReqVO reqVO = randomPojo(CombinationActivitySaveReqVO.class, o -> {
            o.setSpuId(1L);
            o.setStartTime(buildTime(2024, 1, 1)).setEndTime(buildTime(2024, 1, 31));
            // 设置商品
            o.setProducts(asList(new CombinationProductSaveReqVO().setSpuId(1L).setSkuId(2L).setCombinationPrice(100),
                    new CombinationProductSaveReqVO().setSpuId(1L).setSkuId(3L).setCombinationPrice(200)));
        });
        // mock 方法（商品 SPU、SKU 存在）
        when(productSpuApi.getSpu(eq(1L))).thenReturn(randomPojo(ProductSpuRespDTO.class, o -> o.setId(1L)));
        when(productSkuApi.getSkuListBySpuId(eq(singletonList(1L)))).thenReturn(asList(
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(2L)),
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(3L))));

        // 调用
        Long combinationActivityId = combinationActivityService.createCombinationActivity(reqVO);
        // 断言
        assertNotNull(combinationActivityId);
        // 校验记录的属性是否正确
        CombinationActivityDO combinationActivity = combinationActivityMapper.selectById(combinationActivityId);
        assertPojoEquals(reqVO, combinationActivity, "id");
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), combinationActivity.getStatus());
        // 校验商品
        Map<Long, CombinationProductDO> productMap = convertMap(combinationProductMapper.selectListByActivityIds(
                singletonList(combinationActivityId)), CombinationProductDO::getSkuId);
        assertEquals(reqVO.getProducts().size(), productMap.size());
        reqVO.getProducts().forEach(product -> {
            CombinationProductDO combinationProduct = productMap.get(product.getSkuId());
            assertNotNull(combinationProduct);
            assertEquals(combinationActivityId, combinationProduct.getActivityId());
            assertEquals(reqVO.getSpuId(), combinationProduct.getSpuId());
            assertEquals(product.getCombinationPrice(), combinationProduct.getCombinationPrice());
            assertEquals(CommonStatusEnum.ENABLE.getStatus(), combinationProduct.getActivityStatus());
            assertEquals(reqVO.getStartTime(), combinationProduct.getActivityStartTime());
            assertEquals(reqVO.getEndTime(), combinationProduct.getActivityEndTime());
        });
    }

    @Test
    public void testUpdateCombinationActivity_success() {
        // mock 数据（活动）
        CombinationActivityDO dbCombinationActivity = randomPojo(CombinationActivityDO.class, o -> {
            o.setId(null);
            o.setSpuId(1L);
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        combinationActivityMapper.insert(dbCombinationActivity);// @Sql: 先插入出一条存在的数据
        // mock 数据（商品：sku 2 保留并更新，sku 3 被移除）
        CombinationProductDO dbCombinationProduct01 = randomPojo(CombinationProductDO.class, o -> o.setId(null)
                .setActivityId(dbCombinationActivity.getId()).setSpuId(1L).setSkuId(2L).setCombinationPrice(100));
        CombinationProductDO dbCombinationProduct02 = randomPojo(CombinationProductDO.class, o -> o.setId(null)
                .setActivityId(dbCombinationActivity.getId()).setSpuId(1L).setSkuId(3L).setCombinationPrice(200));
        combinationProductMapper.insert(dbCombinationProduct01);
        combinationProductMapper.insert(dbCombinationProduct02);
        // 准备参数
        CombinationActivitySaveReqVO reqVO = randomPojo(CombinationActivitySaveReqVO.class, o -> {
            o.setId(dbCombinationActivity.getId()); // 设置更新的 ID
            o.setSpuId(1L);
            o.setStartTime(buildTime(2024, 2, 1)).setEndTime(buildTime(2024, 2, 29));
            // 设置商品
            o.setProducts(asList(new CombinationProductSaveReqVO().setSpuId(1L).setSkuId(2L).setCombinationPrice(150),
                    new CombinationProductSaveReqVO().setSpuId(1L).setSkuId(4L).setCombinationPrice(300)));
        });
        // mock 方法（商品 SPU、SKU 存在）
        when(productSpuApi.getSpu(eq(1L))).thenReturn(randomPojo(ProductSpuRespDTO.class, o -> o.setId(1L)));
        when(productSkuApi.getSkuListBySpuId(eq(singletonList(1L)))).thenReturn(asList(
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(2L)),
                randomPojo(ProductSkuRespDTO.class, o -> o.setId(4L))));

        // 调用
        combinationActivityService.updateCombinationActivity(reqVO);
        // 断言：校验是否更新正确
        CombinationActivityDO combinationActivity = combinationActivityMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, combinationActivity);
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), combinationActivity.getStatus());
        // 断言：商品 sku 2 沿用原记录，sku 4 新增，sku 3 被删除
        Map<Long, CombinationProductDO> productMap = convertMap(combinationProductMapper.selectListByActivityIds(
                singletonList(reqVO.getId())), CombinationProductDO::getSkuId);
        assertEquals(reqVO.getProducts().size(), productMap.size());
        assertEquals(dbCombinationProduct01.getId(), productMap.get(2L).getId());
        assertNull(combinationProductMapper.selectById(dbCombinationProduct02.getId()));
        reqVO.getProducts().forEach(product -> {
            CombinationProductDO combinationProduct = productMap.get(product.getSkuId());
            assertNotNull(combinationProduct);
            assertEquals(reqVO.getId(), combinationProduct.getActivityId());
            assertEquals(reqVO.getSpuId(), combinationProduct.getSpuId());
            assertEquals(product.getCombinationPrice(), combinationProduct.getCombinationPrice());
            assertEquals(reqVO.getStartTime(), combinationProduct.getActivityStartTime());
            assertEquals(reqVO.getEndTime(), combinationProduct.getActivityEndTime());
        });
        // 断言：新增的 sku 4 继承原活动的开启状态
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), productMap.get(4L).getActivityStatus());
    }

    @Test
    public void testUpdateCombinationActivity_notExists() {
        // 准备参数
        CombinationActivitySaveReqVO reqVO = randomPojo(CombinationActivitySaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> combinationActivityService.updateCombinationActivity(reqVO), COMBINATION_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testDeleteCombinationActivity_success() {
        // mock 数据
        CombinationActivityDO dbCombinationActivity = randomPojo(CombinationActivityDO.class,
                o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        combinationActivityMapper.insert(dbCombinationActivity);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbCombinationActivity.getId();

        // 调用
        combinationActivityService.deleteCombinationActivity(id);
        // 断言：校验数据不存在了
        assertNull(combinationActivityMapper.selectById(id));
    }

    @Test
    public void testDeleteCombinationActivity_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> combinationActivityService.deleteCombinationActivity(id), COMBINATION_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testGetCombinationActivityPage() {
        // mock 数据
        CombinationActivityDO dbCombinationActivity = randomPojo(CombinationActivityDO.class, o -> { // 等会查询到
            o.setName("芋艿拼团");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        combinationActivityMapper.insert(dbCombinationActivity);
        // 测试 name 不匹配
        combinationActivityMapper.insert(cloneIgnoreId(dbCombinationActivity, o -> o.setName("土豆")));
        // 测试 status 不匹配
        combinationActivityMapper.insert(cloneIgnoreId(dbCombinationActivity, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 准备参数
        CombinationActivityPageReqVO reqVO = new CombinationActivityPageReqVO();
        reqVO.setName("芋艿");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用
        PageResult<CombinationActivityDO> pageResult = combinationActivityService.getCombinationActivityPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbCombinationActivity, pageResult.getList().get(0));
    }

    @Test
    public void testGetCombinationActivityList() {
        // mock 数据
        CombinationActivityDO dbCombinationActivity01 = randomPojo(CombinationActivityDO.class, o -> o.setId(null)); // 等会查询到
        combinationActivityMapper.insert(dbCombinationActivity01);
        CombinationActivityDO dbCombinationActivity02 = randomPojo(CombinationActivityDO.class, o -> o.setId(null)); // 等会查询到
        combinationActivityMapper.insert(dbCombinationActivity02);
        // 测试 id 不匹配
        combinationActivityMapper.insert(cloneIgnoreId(dbCombinationActivity01, o -> o.setName("土豆")));
        // 准备参数
        List<Long> ids = asList(dbCombinationActivity01.getId(), dbCombinationActivity02.getId());

        // 调用
        List<CombinationActivityDO> list = combinationActivityService.getCombinationActivityList(ids);
        // 断言
        assertEquals(2, list.size());
        Map<Long, CombinationActivityDO> activityMap = convertMap(list, CombinationActivityDO::getId);
        assertPojoEquals(dbCombinationActivity01, activityMap.get(dbCombinationActivity01.getId()));
        assertPojoEquals(dbCombinationActivity02, activityMap.get(dbCombinationActivity02.getId()));
    }

}
