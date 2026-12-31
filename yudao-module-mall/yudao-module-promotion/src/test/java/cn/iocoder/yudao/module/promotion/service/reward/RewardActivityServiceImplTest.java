package cn.iocoder.yudao.module.promotion.service.reward;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.api.category.ProductCategoryApi;
import cn.iocoder.yudao.module.product.api.spu.ProductSpuApi;
import cn.iocoder.yudao.module.promotion.controller.admin.reward.vo.RewardActivityPageReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.reward.vo.RewardActivitySaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.coupon.CouponTemplateDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.reward.RewardActivityDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.reward.RewardActivityMapper;
import cn.iocoder.yudao.module.promotion.enums.common.PromotionConditionTypeEnum;
import cn.iocoder.yudao.module.promotion.enums.common.PromotionProductScopeEnum;
import cn.iocoder.yudao.module.promotion.service.coupon.CouponTemplateService;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.annotation.Resource;

import static cn.hutool.core.util.RandomUtil.randomEle;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_TEMPLATE_IS_DISABLE;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.REWARD_ACTIVITY_NOT_EXISTS;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RewardActivityServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(RewardActivityServiceImpl.class)
public class RewardActivityServiceImplTest extends BaseDbUnitTest {

    @Resource
    private RewardActivityServiceImpl rewardActivityServiceImpl;

    @Resource
    private RewardActivityMapper rewardActivityMapper;

    @MockBean
    private CouponTemplateService couponTemplateService;
    @MockBean
    private ProductCategoryApi productCategoryApi;
    @MockBean
    private ProductSpuApi productSpuApi;

    @Test
    public void testCreateRewardActivity_success() {
        // 准备参数
        RewardActivitySaveReqVO reqVO = randomPojo(RewardActivitySaveReqVO.class, o -> {
            o.setConditionType(randomEle(PromotionConditionTypeEnum.values()).getType());
            o.setProductScope(PromotionProductScopeEnum.SPU.getScope()).setProductScopeValues(asList(1L, 2L));
            o.setStartTime(buildTime(2099, 1, 1)).setEndTime(buildTime(2099, 1, 31));
            o.getRules().forEach(rule -> rule.setGiveCouponTemplateCounts(MapUtil.of(100L, 1)));
        });
        // mock 方法（赠送的优惠券模板已启用）
        when(couponTemplateService.getCouponTemplateList(eq(singleton(100L)))).thenReturn(singletonList(
                new CouponTemplateDO().setId(100L).setStatus(CommonStatusEnum.ENABLE.getStatus())));

        // 调用
        Long rewardActivityId = rewardActivityServiceImpl.createRewardActivity(reqVO);
        // 断言
        assertNotNull(rewardActivityId);
        // 校验记录的属性是否正确
        RewardActivityDO rewardActivity = rewardActivityMapper.selectById(rewardActivityId);
        assertPojoEquals(reqVO, rewardActivity, "id", "rules");
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), rewardActivity.getStatus());
        assertEquals(reqVO.getRules().size(), rewardActivity.getRules().size());
        for (int i = 0; i < reqVO.getRules().size(); i++) {
            assertPojoEquals(reqVO.getRules().get(i), rewardActivity.getRules().get(i));
        }
        // 断言：校验了商品 SPU 范围
        verify(productSpuApi).validateSpuList(eq(asList(1L, 2L)));
    }

    @Test
    public void testCreateRewardActivity_withoutCouponTemplate() {
        // 准备参数：规则不赠送优惠券
        RewardActivitySaveReqVO reqVO = randomPojo(RewardActivitySaveReqVO.class, o -> {
            o.setConditionType(randomEle(PromotionConditionTypeEnum.values()).getType());
            o.setProductScope(PromotionProductScopeEnum.ALL.getScope());
            o.setStartTime(buildTime(2099, 1, 1)).setEndTime(buildTime(2099, 1, 31)); // PODAM 7 不支持 LocalDateTime 的 @Future，需要显式设置
            o.getRules().forEach(rule -> rule.setGiveCouponTemplateCounts(null));
        });

        // 调用
        Long rewardActivityId = rewardActivityServiceImpl.createRewardActivity(reqVO);
        // 断言：新增成功，且不查询优惠券模板
        assertNotNull(rewardActivityMapper.selectById(rewardActivityId));
        verify(couponTemplateService, never()).getCouponTemplateList(anyCollection());
    }

    @Test
    public void testCreateRewardActivity_couponTemplateNotExists() {
        // 准备参数
        RewardActivitySaveReqVO reqVO = randomPojo(RewardActivitySaveReqVO.class, o -> {
            o.setProductScope(PromotionProductScopeEnum.ALL.getScope());
            o.getRules().forEach(rule -> rule.setGiveCouponTemplateCounts(MapUtil.of(100L, 1)));
        });
        // mock 方法（赠送的优惠券模板不存在）
        when(couponTemplateService.getCouponTemplateList(eq(singleton(100L)))).thenReturn(emptyList());

        // 调用，并断言异常
        assertServiceException(() -> rewardActivityServiceImpl.createRewardActivity(reqVO), COUPON_TEMPLATE_NOT_EXISTS);
        // 断言：未新增活动
        assertEquals(0, rewardActivityMapper.selectCount());
    }

    @Test
    public void testCreateRewardActivity_couponTemplateDisabled() {
        // 准备参数
        RewardActivitySaveReqVO reqVO = randomPojo(RewardActivitySaveReqVO.class, o -> {
            o.setProductScope(PromotionProductScopeEnum.ALL.getScope());
            o.getRules().forEach(rule -> rule.setGiveCouponTemplateCounts(MapUtil.of(100L, 1)));
        });
        // mock 方法（赠送的优惠券模板已停用）
        when(couponTemplateService.getCouponTemplateList(eq(singleton(100L)))).thenReturn(singletonList(
                new CouponTemplateDO().setId(100L).setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> rewardActivityServiceImpl.createRewardActivity(reqVO), COUPON_TEMPLATE_IS_DISABLE);
        // 断言：未新增活动
        assertEquals(0, rewardActivityMapper.selectCount());
    }

    @Test
    public void testUpdateRewardActivity_success() {
        // mock 数据
        RewardActivityDO dbRewardActivity = randomPojo(RewardActivityDO.class, o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        rewardActivityMapper.insert(dbRewardActivity);// @Sql: 先插入出一条存在的数据
        // 准备参数
        RewardActivitySaveReqVO reqVO = randomPojo(RewardActivitySaveReqVO.class, o -> {
            o.setId(dbRewardActivity.getId()); // 设置更新的 ID
            o.setConditionType(randomEle(PromotionConditionTypeEnum.values()).getType());
            o.setProductScope(PromotionProductScopeEnum.CATEGORY.getScope()).setProductScopeValues(asList(10L, 20L));
            o.setStartTime(buildTime(2099, 2, 1)).setEndTime(buildTime(2099, 2, 28));
            o.getRules().forEach(rule -> rule.setGiveCouponTemplateCounts(MapUtil.of(100L, 1)));
        });
        // mock 方法（赠送的优惠券模板已启用）
        when(couponTemplateService.getCouponTemplateList(eq(singleton(100L)))).thenReturn(singletonList(
                new CouponTemplateDO().setId(100L).setStatus(CommonStatusEnum.ENABLE.getStatus())));

        // 调用
        rewardActivityServiceImpl.updateRewardActivity(reqVO);
        // 断言：校验是否更新正确
        RewardActivityDO rewardActivity = rewardActivityMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, rewardActivity, "rules");
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), rewardActivity.getStatus());
        assertEquals(reqVO.getRules().size(), rewardActivity.getRules().size());
        for (int i = 0; i < reqVO.getRules().size(); i++) {
            assertPojoEquals(reqVO.getRules().get(i), rewardActivity.getRules().get(i));
        }
        // 断言：校验了商品分类范围
        verify(productCategoryApi).validateCategoryList(eq(asList(10L, 20L)));
    }

    @Test
    public void testUpdateRewardActivity_couponTemplateDisabled() {
        // mock 数据
        RewardActivityDO dbRewardActivity = randomPojo(RewardActivityDO.class, o -> {
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.getRules().forEach(rule -> rule.setGiveCouponTemplateCounts(MapUtil.of(100L, 1)));
        });
        rewardActivityMapper.insert(dbRewardActivity);
        // 准备参数
        RewardActivitySaveReqVO reqVO = randomPojo(RewardActivitySaveReqVO.class, o -> {
            o.setId(dbRewardActivity.getId());
            o.setProductScope(PromotionProductScopeEnum.ALL.getScope());
            o.getRules().forEach(rule -> rule.setGiveCouponTemplateCounts(MapUtil.of(100L, 1))); // 模板未变化，也不允许引用停用模板
        });
        // mock 方法（赠送的优惠券模板已停用）
        when(couponTemplateService.getCouponTemplateList(eq(singleton(100L)))).thenReturn(singletonList(
                new CouponTemplateDO().setId(100L).setStatus(CommonStatusEnum.DISABLE.getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> rewardActivityServiceImpl.updateRewardActivity(reqVO), COUPON_TEMPLATE_IS_DISABLE);
        // 断言：原活动未被更改
        assertPojoEquals(dbRewardActivity, rewardActivityMapper.selectById(dbRewardActivity.getId()), "rules");
    }

    @Test
    public void testCloseRewardActivity() {
        // mock 数据
        RewardActivityDO dbRewardActivity = randomPojo(RewardActivityDO.class, o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        rewardActivityMapper.insert(dbRewardActivity);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbRewardActivity.getId();

        // 调用
        rewardActivityServiceImpl.closeRewardActivity(id);
        // 断言：校验状态
        RewardActivityDO rewardActivity = rewardActivityMapper.selectById(id);
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), rewardActivity.getStatus());
    }

    @Test
    public void testUpdateRewardActivity_notExists() {
        // 准备参数
        RewardActivitySaveReqVO reqVO = randomPojo(RewardActivitySaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> rewardActivityServiceImpl.updateRewardActivity(reqVO), REWARD_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testDeleteRewardActivity_success() {
        // mock 数据
        RewardActivityDO dbRewardActivity = randomPojo(RewardActivityDO.class, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        rewardActivityMapper.insert(dbRewardActivity);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbRewardActivity.getId();

        // 调用
        rewardActivityServiceImpl.deleteRewardActivity(id);
        // 断言：校验数据不存在了
        assertNull(rewardActivityMapper.selectById(id));
    }

    @Test
    public void testDeleteRewardActivity_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> rewardActivityServiceImpl.deleteRewardActivity(id), REWARD_ACTIVITY_NOT_EXISTS);
    }

    @Test
    public void testGetRewardActivityPage() {
        // mock 数据
        RewardActivityDO dbRewardActivity = randomPojo(RewardActivityDO.class, o -> { // 等会查询到
            o.setName("芋艿");
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        });
        rewardActivityMapper.insert(dbRewardActivity);
        // 测试 name 不匹配
        rewardActivityMapper.insert(cloneIgnoreId(dbRewardActivity, o -> o.setName("土豆")));
        // 测试 status 不匹配
        rewardActivityMapper.insert(cloneIgnoreId(dbRewardActivity, o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus())));
        // 准备参数
        RewardActivityPageReqVO reqVO = new RewardActivityPageReqVO();
        reqVO.setName("芋艿");
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        PageResult<RewardActivityDO> pageResult = rewardActivityServiceImpl.getRewardActivityPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbRewardActivity, pageResult.getList().get(0), "rules");
    }

    // TODO 芋艿：后续完善单测
//    @Test
//    public void testGetRewardActivities_all() {
//        LocalDateTime now = LocalDateTime.now();
//        // mock 数据
//        RewardActivityDO allActivity = randomPojo(RewardActivityDO.class, o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus())
//                .setProductScope(PromotionProductScopeEnum.ALL.getScope()).setStartTime(now.minusDays(1)).setEndTime(now.plusDays(1)));
//        rewardActivityMapper.insert(allActivity);
//        RewardActivityDO productActivity = randomPojo(RewardActivityDO.class, o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus())
//                .setProductScope(PromotionProductScopeEnum.SPU.getScope()).setProductScopeValues(asList(1L, 2L))
//                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(1)));
//        rewardActivityMapper.insert(productActivity);
//        // 准备参数
//        Set<Long> spuIds = asSet(1L, 2L);
//
//        // 调用
//        List<RewardActivityDO> activityList = rewardActivityServiceImpl.getRewardActivityListByStatusAndDateTimeLt(
//                CommonStatusEnum.ENABLE.getStatus(), now);
//        List<RewardActivityDO> matchRewardActivityList = filterMatchActivity(spuIds, activityList);
//        // 断言
//        assertEquals(matchRewardActivityList.size(), 1);
//        matchRewardActivityList.forEach((activity) -> {
//            if (activity.getId().equals(productActivity.getId())) {
//                assertPojoEquals(activity, productActivity);
//                assertEquals(activity.getProductScopeValues(), asList(1L, 2L));
//            } else {
//                fail();
//            }
//        });
//    }
//
//    @Test
//    public void testGetRewardActivities_product() {
//        LocalDateTime now = LocalDateTime.now();
//        // mock 数据
//        RewardActivityDO productActivity01 = randomPojo(RewardActivityDO.class, o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus())
//                .setProductScope(PromotionProductScopeEnum.SPU.getScope()).setProductScopeValues(asList(1L, 2L))
//                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(1)));
//        rewardActivityMapper.insert(productActivity01);
//        RewardActivityDO productActivity02 = randomPojo(RewardActivityDO.class, o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus())
//                .setProductScope(PromotionProductScopeEnum.SPU.getScope()).setProductScopeValues(singletonList(3L))
//                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(1)));
//        rewardActivityMapper.insert(productActivity02);
//        // 准备参数
//        Set<Long> spuIds = asSet(1L, 2L, 3L);
//
//        List<RewardActivityDO> activityList = rewardActivityServiceImpl.getRewardActivityListByStatusAndDateTimeLt(
//                CommonStatusEnum.ENABLE.getStatus(), now);
//        List<RewardActivityDO> matchRewardActivityList = filterMatchActivity(spuIds, activityList);
//        // 断言
//        assertEquals(matchRewardActivityList.size(), 2);
//        matchRewardActivityList.forEach((activity) -> {
//            if (activity.getId().equals(productActivity01.getId())) {
//                assertPojoEquals(activity, productActivity01);
//                assertEquals(activity.getProductScopeValues(), asList(1L, 2L));
//            } else if (activity.getId().equals(productActivity02.getId())) {
//                assertPojoEquals(activity, productActivity02);
//                assertEquals(activity.getProductScopeValues(), singletonList(3L));
//            } else {
//                fail();
//            }
//        });
//    }
//
//    /**
//     * 获得满减送的订单项（商品）列表
//     *
//     * @param spuIds       商品编号
//     * @param activityList 活动列表
//     * @return 订单项（商品）列表
//     */
//    private List<RewardActivityDO> filterMatchActivity(Collection<Long> spuIds, List<RewardActivityDO> activityList) {
//        List<RewardActivityDO> resultActivityList = new ArrayList<>();
//        for (RewardActivityDO activity : activityList) {
//            // 情况一：全部商品都可以参与
//            if (PromotionProductScopeEnum.isAll(activity.getProductScope())) {
//                resultActivityList.add(activity);
//            }
//            // 情况二：指定商品参与
//            if (PromotionProductScopeEnum.isSpu(activity.getProductScope()) &&
//                    !intersectionDistinct(activity.getProductScopeValues(), spuIds).isEmpty()) {
//                resultActivityList.add(activity);
//            }
//        }
//        return resultActivityList;
//    }

}
