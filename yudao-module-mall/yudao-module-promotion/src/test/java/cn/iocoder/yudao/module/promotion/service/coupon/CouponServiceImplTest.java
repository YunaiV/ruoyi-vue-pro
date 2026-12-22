package cn.iocoder.yudao.module.promotion.service.coupon;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.api.user.MemberUserApi;
import cn.iocoder.yudao.module.member.api.user.dto.MemberUserRespDTO;
import cn.iocoder.yudao.module.product.api.category.ProductCategoryApi;
import cn.iocoder.yudao.module.product.api.spu.ProductSpuApi;
import cn.iocoder.yudao.module.promotion.controller.admin.coupon.vo.coupon.CouponPageReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.coupon.CouponDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.coupon.CouponTemplateDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.coupon.CouponMapper;
import cn.iocoder.yudao.module.promotion.dal.mysql.coupon.CouponTemplateMapper;
import cn.iocoder.yudao.module.promotion.enums.coupon.CouponStatusEnum;
import cn.iocoder.yudao.module.promotion.enums.coupon.CouponTakeTypeEnum;
import cn.iocoder.yudao.module.promotion.enums.coupon.CouponTemplateValidityTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_DELETE_FAIL_USED;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_NOT_EXISTS;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_STATUS_NOT_UNUSED;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_STATUS_NOT_USED;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_TEMPLATE_CANNOT_TAKE;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_TEMPLATE_EXPIRED;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_TEMPLATE_NOT_ENOUGH;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_TEMPLATE_USER_ALREADY_TAKE;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.COUPON_VALID_TIME_NOT_NOW;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link CouponServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({CouponServiceImpl.class, CouponTemplateServiceImpl.class})
public class CouponServiceImplTest extends BaseDbUnitTest {

    @Resource
    private CouponServiceImpl couponService;

    @Resource
    private CouponMapper couponMapper;
    @Resource
    private CouponTemplateMapper couponTemplateMapper;

    @Resource
    private DataSource dataSource;

    @MockitoBean
    private MemberUserApi memberUserApi;
    @MockitoBean
    private ProductCategoryApi productCategoryApi;
    @MockitoBean
    private ProductSpuApi productSpuApi;

    @Test
    public void testDeleteCoupon_success() {
        // mock 数据
        CouponTemplateDO dbTemplate = randomCouponTemplateDO(o -> o.setTakeCount(5));
        couponTemplateMapper.insert(dbTemplate);
        CouponDO dbCoupon = randomCouponDO(o -> o.setTemplateId(dbTemplate.getId())
                .setStatus(CouponStatusEnum.UNUSED.getStatus()));
        couponMapper.insert(dbCoupon);

        // 调用
        couponService.deleteCoupon(dbCoupon.getId());
        // 断言：优惠券被删除，模板领取数量 -1
        assertNull(couponMapper.selectById(dbCoupon.getId()));
        assertEquals(4, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testDeleteCoupon_templateDeleted() {
        // mock 数据（模板已删除）
        CouponTemplateDO dbTemplate = randomCouponTemplateDO(o -> o.setTakeCount(5));
        couponTemplateMapper.insert(dbTemplate);
        couponTemplateMapper.deleteById(dbTemplate.getId());
        CouponDO dbCoupon = randomCouponDO(o -> o.setTemplateId(dbTemplate.getId())
                .setStatus(CouponStatusEnum.UNUSED.getStatus()));
        couponMapper.insert(dbCoupon);

        // 调用
        couponService.deleteCoupon(dbCoupon.getId());
        // 断言：优惠券被删除，已删除模板的领取数量不变
        assertNull(couponMapper.selectById(dbCoupon.getId()));
        assertEquals(5, selectTemplateTakeCount(dbTemplate.getId()));
    }

    @Test
    public void testDeleteCoupon_templateNotExists() {
        // mock 数据（模板不存在）
        CouponDO dbCoupon = randomCouponDO(o -> o.setTemplateId(randomLongId())
                .setStatus(CouponStatusEnum.EXPIRE.getStatus()));
        couponMapper.insert(dbCoupon);

        // 调用
        couponService.deleteCoupon(dbCoupon.getId());
        // 断言：优惠券被删除
        assertNull(couponMapper.selectById(dbCoupon.getId()));
    }

    @Test
    public void testDeleteCoupon_used() {
        // mock 数据
        CouponTemplateDO dbTemplate = randomCouponTemplateDO(o -> o.setTakeCount(5));
        couponTemplateMapper.insert(dbTemplate);
        CouponDO dbCoupon = randomCouponDO(o -> o.setTemplateId(dbTemplate.getId())
                .setStatus(CouponStatusEnum.USED.getStatus()));
        couponMapper.insert(dbCoupon);

        // 调用，并断言异常
        assertServiceException(() -> couponService.deleteCoupon(dbCoupon.getId()), COUPON_DELETE_FAIL_USED);
        // 断言：优惠券未删除，模板领取数量不变
        CouponDO coupon = couponMapper.selectById(dbCoupon.getId());
        assertNotNull(coupon);
        assertEquals(CouponStatusEnum.USED.getStatus(), coupon.getStatus());
        assertEquals(5, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testDeleteCoupon_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> couponService.deleteCoupon(id), COUPON_NOT_EXISTS);
    }

    @Test
    public void testUseCoupon_success() {
        // mock 数据
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponDO dbCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.UNUSED.getStatus())
                .setValidStartTime(now.minusDays(1)).setValidEndTime(now.plusDays(1))
                .setUseOrderId(null).setUseTime(null));
        couponMapper.insert(dbCoupon);
        // 准备参数
        Long orderId = randomLongId();

        // 调用
        couponService.useCoupon(dbCoupon.getId(), dbCoupon.getUserId(), orderId);
        // 断言：优惠券已使用，并记录使用的订单
        CouponDO coupon = couponMapper.selectById(dbCoupon.getId());
        assertEquals(CouponStatusEnum.USED.getStatus(), coupon.getStatus());
        assertEquals(orderId, coupon.getUseOrderId());
        assertNotNull(coupon.getUseTime());
    }

    @Test
    public void testUseCoupon_statusNotUnused() {
        // mock 数据（已被其它订单使用）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponDO dbCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.USED.getStatus())
                .setValidStartTime(now.minusDays(1)).setValidEndTime(now.plusDays(1)));
        couponMapper.insert(dbCoupon);

        // 调用，并断言异常
        assertServiceException(() -> couponService.useCoupon(dbCoupon.getId(), dbCoupon.getUserId(), randomLongId()),
                COUPON_STATUS_NOT_UNUSED);
        // 断言：使用信息未被覆盖
        CouponDO coupon = couponMapper.selectById(dbCoupon.getId());
        assertEquals(CouponStatusEnum.USED.getStatus(), coupon.getStatus());
        assertEquals(dbCoupon.getUseOrderId(), coupon.getUseOrderId());
    }

    @Test
    public void testUseCoupon_notStarted() {
        // mock 数据（未到生效时间）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponDO dbCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.UNUSED.getStatus())
                .setValidStartTime(now.plusDays(1)).setValidEndTime(now.plusDays(2))
                .setUseOrderId(null).setUseTime(null));
        couponMapper.insert(dbCoupon);

        // 调用，并断言异常
        assertServiceException(() -> couponService.useCoupon(dbCoupon.getId(), dbCoupon.getUserId(), randomLongId()),
                COUPON_VALID_TIME_NOT_NOW);
        // 断言：优惠券仍未使用
        CouponDO coupon = couponMapper.selectById(dbCoupon.getId());
        assertEquals(CouponStatusEnum.UNUSED.getStatus(), coupon.getStatus());
        assertNull(coupon.getUseOrderId());
    }

    @Test
    public void testUseCoupon_expired() {
        // mock 数据（已过有效期，但过期任务尚未把状态改为已过期）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponDO dbCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.UNUSED.getStatus())
                .setValidStartTime(now.minusDays(2)).setValidEndTime(now.minusDays(1))
                .setUseOrderId(null).setUseTime(null));
        couponMapper.insert(dbCoupon);

        // 调用，并断言异常
        assertServiceException(() -> couponService.useCoupon(dbCoupon.getId(), dbCoupon.getUserId(), randomLongId()),
                COUPON_VALID_TIME_NOT_NOW);
        // 断言：优惠券仍未使用
        CouponDO coupon = couponMapper.selectById(dbCoupon.getId());
        assertEquals(CouponStatusEnum.UNUSED.getStatus(), coupon.getStatus());
        assertNull(coupon.getUseOrderId());
    }

    @Test
    public void testReturnUsedCoupon_success() {
        // mock 数据（仍在有效期内）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponDO dbCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.USED.getStatus())
                .setValidStartTime(now.minusDays(1)).setValidEndTime(now.plusDays(1)));
        couponMapper.insert(dbCoupon);

        // 调用
        couponService.returnUsedCoupon(dbCoupon.getId());
        // 断言：恢复为未使用
        assertEquals(CouponStatusEnum.UNUSED.getStatus(), couponMapper.selectById(dbCoupon.getId()).getStatus());
    }

    @Test
    public void testReturnUsedCoupon_expired() {
        // mock 数据（退还时已过有效期）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponDO dbCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.USED.getStatus())
                .setValidStartTime(now.minusDays(2)).setValidEndTime(now.minusDays(1)));
        couponMapper.insert(dbCoupon);

        // 调用
        couponService.returnUsedCoupon(dbCoupon.getId());
        // 断言：直接置为已过期
        assertEquals(CouponStatusEnum.EXPIRE.getStatus(), couponMapper.selectById(dbCoupon.getId()).getStatus());
    }

    @Test
    public void testReturnUsedCoupon_statusNotUsed() {
        // mock 数据
        CouponDO dbCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.UNUSED.getStatus()));
        couponMapper.insert(dbCoupon);

        // 调用，并断言异常
        assertServiceException(() -> couponService.returnUsedCoupon(dbCoupon.getId()), COUPON_STATUS_NOT_USED);
        // 断言：状态不变
        assertEquals(CouponStatusEnum.UNUSED.getStatus(), couponMapper.selectById(dbCoupon.getId()).getStatus());
    }

    @Test
    public void testReturnUsedCoupon_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> couponService.returnUsedCoupon(id), COUPON_NOT_EXISTS);
    }

    @Test
    public void testTakeCoupon_success() {
        // mock 数据（每人限领 1 张，已发出 1 张）
        CouponTemplateDO dbTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.USER,
                o -> o.setTotalCount(10).setTakeCount(1).setTakeLimitCount(1));
        couponTemplateMapper.insert(dbTemplate);
        // mock 数据（用户 1 已领满）
        Long userId1 = randomLongId();
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(dbTemplate.getId()).setUserId(userId1)));
        // 准备参数
        Long userId2 = randomLongId();
        Set<Long> userIds = CollUtil.newHashSet(userId1, userId2);

        // 调用
        Map<Long, List<Long>> result = couponService.takeCoupon(dbTemplate.getId(), userIds, CouponTakeTypeEnum.USER);
        // 断言：只给未领满的用户 2 发券
        assertEquals(1, result.size());
        List<Long> couponIds = result.get(userId2);
        assertEquals(1, couponIds.size());
        CouponDO coupon = couponMapper.selectById(couponIds.get(0));
        assertEquals(dbTemplate.getId(), coupon.getTemplateId());
        assertEquals(userId2, coupon.getUserId());
        assertEquals(CouponStatusEnum.UNUSED.getStatus(), coupon.getStatus());
        assertEquals(dbTemplate.getValidStartTime(), coupon.getValidStartTime());
        assertEquals(dbTemplate.getValidEndTime(), coupon.getValidEndTime());
        // 断言：模板领取数量 +1
        assertEquals(2, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testTakeCoupon_takeTypeNotMatch() {
        // mock 数据（只能后台指定发放）
        CouponTemplateDO dbTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.ADMIN);
        couponTemplateMapper.insert(dbTemplate);
        // 准备参数
        Set<Long> userIds = CollUtil.newHashSet(randomLongId());

        // 调用，并断言异常
        assertServiceException(() -> couponService.takeCoupon(dbTemplate.getId(), userIds, CouponTakeTypeEnum.USER),
                COUPON_TEMPLATE_CANNOT_TAKE);
        // 断言：没有发券，领取数量不变
        assertEquals(0L, couponMapper.selectCount(CouponDO::getTemplateId, dbTemplate.getId()));
        assertEquals(0, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testTakeCoupon_templateExpired() {
        // mock 数据（固定日期已过期）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponTemplateDO dbTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.USER,
                o -> o.setValidStartTime(now.minusDays(10)).setValidEndTime(now.minusDays(1)));
        couponTemplateMapper.insert(dbTemplate);
        // 准备参数
        Set<Long> userIds = CollUtil.newHashSet(randomLongId());

        // 调用，并断言异常
        assertServiceException(() -> couponService.takeCoupon(dbTemplate.getId(), userIds, CouponTakeTypeEnum.USER),
                COUPON_TEMPLATE_EXPIRED);
        // 断言：没有发券，领取数量不变
        assertEquals(0L, couponMapper.selectCount(CouponDO::getTemplateId, dbTemplate.getId()));
        assertEquals(0, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testTakeCoupon_userAlreadyTake() {
        // mock 数据（每人限领 1 张，用户已领满）
        CouponTemplateDO dbTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.USER,
                o -> o.setTotalCount(10).setTakeCount(1).setTakeLimitCount(1));
        couponTemplateMapper.insert(dbTemplate);
        Long userId = randomLongId();
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(dbTemplate.getId()).setUserId(userId)));
        // 准备参数
        Set<Long> userIds = CollUtil.newHashSet(userId);

        // 调用，并断言异常
        assertServiceException(() -> couponService.takeCoupon(dbTemplate.getId(), userIds, CouponTakeTypeEnum.USER),
                COUPON_TEMPLATE_USER_ALREADY_TAKE);
        // 断言：没有再发券，领取数量不变
        assertEquals(1L, couponMapper.selectCount(CouponDO::getTemplateId, dbTemplate.getId()));
        assertEquals(1, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testTakeCoupon_notEnough() {
        // mock 数据（总量 5 张已全部发出）
        CouponTemplateDO dbTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.USER,
                o -> o.setTotalCount(5).setTakeCount(5));
        couponTemplateMapper.insert(dbTemplate);
        // 准备参数
        Set<Long> userIds = CollUtil.newHashSet(randomLongId());

        // 调用，并断言异常
        assertServiceException(() -> couponService.takeCoupon(dbTemplate.getId(), userIds, CouponTakeTypeEnum.USER),
                COUPON_TEMPLATE_NOT_ENOUGH);
        // 断言：没有留下优惠券，领取数量不变
        assertEquals(0L, couponMapper.selectCount(CouponDO::getTemplateId, dbTemplate.getId()));
        assertEquals(5, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testTakeCouponsByAdmin() {
        // mock 数据
        CouponTemplateDO dbTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.ADMIN);
        couponTemplateMapper.insert(dbTemplate);
        // 准备参数（不存在的模板排在前面）
        Long userId = randomLongId();
        Map<Long, Integer> giveCoupons = new LinkedHashMap<>();
        giveCoupons.put(randomLongId(), 1);
        giveCoupons.put(dbTemplate.getId(), 2);

        // 调用
        List<Long> couponIds = couponService.takeCouponsByAdmin(giveCoupons, userId);
        // 断言：不存在的模板不影响其余模板按数量发放
        assertEquals(2, couponIds.size());
        List<CouponDO> coupons = couponMapper.selectListByUserIdAndStatus(userId, CouponStatusEnum.UNUSED.getStatus());
        assertEquals(new HashSet<>(couponIds), convertSet(coupons, CouponDO::getId));
        coupons.forEach(coupon -> assertEquals(dbTemplate.getId(), coupon.getTemplateId()));
        assertEquals(2, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testInvalidateCouponsByAdmin() {
        // mock 数据（模板已发出 3 张）
        CouponTemplateDO dbTemplate = randomCouponTemplateDO(o -> o.setTakeCount(3));
        couponTemplateMapper.insert(dbTemplate);
        Long userId = randomLongId();
        // mock 数据（其它用户的券）
        CouponDO otherUserCoupon = randomCouponDO(o -> o.setTemplateId(dbTemplate.getId()).setUserId(randomLongId())
                .setStatus(CouponStatusEnum.UNUSED.getStatus()));
        couponMapper.insert(otherUserCoupon);
        // mock 数据（已使用的券）
        CouponDO usedCoupon = randomCouponDO(o -> o.setTemplateId(dbTemplate.getId()).setUserId(userId)
                .setStatus(CouponStatusEnum.USED.getStatus()));
        couponMapper.insert(usedCoupon);
        // mock 数据（未使用的券）
        CouponDO unusedCoupon = randomCouponDO(o -> o.setTemplateId(dbTemplate.getId()).setUserId(userId)
                .setStatus(CouponStatusEnum.UNUSED.getStatus()));
        couponMapper.insert(unusedCoupon);
        // 准备参数（含空编号和 0）
        List<Long> couponIds = Arrays.asList(null, 0L, otherUserCoupon.getId(), usedCoupon.getId(), unusedCoupon.getId());

        // 调用
        couponService.invalidateCouponsByAdmin(couponIds, userId);
        // 断言：只收回该用户未使用的券，模板领取数量 -1
        assertNull(couponMapper.selectById(unusedCoupon.getId()));
        assertNotNull(couponMapper.selectById(usedCoupon.getId()));
        assertNotNull(couponMapper.selectById(otherUserCoupon.getId()));
        assertEquals(2, couponTemplateMapper.selectById(dbTemplate.getId()).getTakeCount());
    }

    @Test
    public void testTakeCouponByRegister() {
        // 准备参数
        Long userId = randomLongId();
        // mock 数据（可发放的新人券）
        CouponTemplateDO validTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.REGISTER);
        couponTemplateMapper.insert(validTemplate);
        // mock 数据（已过期的新人券）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponTemplateDO expiredTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.REGISTER,
                o -> o.setValidStartTime(now.minusDays(10)).setValidEndTime(now.minusDays(1)));
        couponTemplateMapper.insert(expiredTemplate);
        // mock 数据（已禁用的新人券）
        CouponTemplateDO disabledTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.REGISTER,
                o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        couponTemplateMapper.insert(disabledTemplate);
        // mock 数据（用户已领满的新人券，发放时失败）
        CouponTemplateDO takenTemplate = randomTakeableTemplateDO(CouponTakeTypeEnum.REGISTER,
                o -> o.setTakeCount(1).setTakeLimitCount(1));
        couponTemplateMapper.insert(takenTemplate);
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(takenTemplate.getId()).setUserId(userId)));

        // 调用
        couponService.takeCouponByRegister(userId);
        // 断言：只发放可用的新人券，单张失败不影响其余
        assertEquals(1L, couponMapper.selectCount(CouponDO::getTemplateId, validTemplate.getId()));
        assertEquals(1, couponTemplateMapper.selectById(validTemplate.getId()).getTakeCount());
        assertEquals(0L, couponMapper.selectCount(CouponDO::getTemplateId, expiredTemplate.getId()));
        assertEquals(0, couponTemplateMapper.selectById(expiredTemplate.getId()).getTakeCount());
        assertEquals(0L, couponMapper.selectCount(CouponDO::getTemplateId, disabledTemplate.getId()));
        assertEquals(0, couponTemplateMapper.selectById(disabledTemplate.getId()).getTakeCount());
        assertEquals(1L, couponMapper.selectCount(CouponDO::getTemplateId, takenTemplate.getId()));
        assertEquals(1, couponTemplateMapper.selectById(takenTemplate.getId()).getTakeCount());
    }

    @Test
    public void testExpireCoupon() {
        // mock 数据（未使用且已过期：会被更新）
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponDO expiredCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.UNUSED.getStatus())
                .setValidStartTime(now.minusDays(2)).setValidEndTime(now.minusDays(1)));
        couponMapper.insert(expiredCoupon);
        // mock 数据（未使用且未过期）
        CouponDO validCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.UNUSED.getStatus())
                .setValidStartTime(now.minusDays(1)).setValidEndTime(now.plusDays(1)));
        couponMapper.insert(validCoupon);
        // mock 数据（已使用且已过期）
        CouponDO usedCoupon = randomCouponDO(o -> o.setStatus(CouponStatusEnum.USED.getStatus())
                .setValidStartTime(now.minusDays(2)).setValidEndTime(now.minusDays(1)));
        couponMapper.insert(usedCoupon);

        // 调用
        int count = couponService.expireCoupon();
        // 断言：只过期未使用且已过有效期的券
        assertEquals(1, count);
        assertEquals(CouponStatusEnum.EXPIRE.getStatus(), couponMapper.selectById(expiredCoupon.getId()).getStatus());
        assertEquals(CouponStatusEnum.UNUSED.getStatus(), couponMapper.selectById(validCoupon.getId()).getStatus());
        assertEquals(CouponStatusEnum.USED.getStatus(), couponMapper.selectById(usedCoupon.getId()).getStatus());
    }

    @Test
    public void testGetUserCanTakeMap() {
        // 准备参数
        Long userId = randomLongId();
        CouponTemplateDO reachedTemplate = randomCouponTemplateDO(o -> o.setTakeLimitCount(1));
        CouponTemplateDO notReachedTemplate = randomCouponTemplateDO(o -> o.setTakeLimitCount(2));
        CouponTemplateDO unlimitedTemplate = randomCouponTemplateDO(o -> o.setTakeLimitCount(CouponTemplateDO.TAKE_LIMIT_COUNT_MAX));
        List<CouponTemplateDO> templates = Arrays.asList(reachedTemplate, notReachedTemplate, unlimitedTemplate);
        // mock 数据（用户各领 1 张；其它用户的券不计入）
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(reachedTemplate.getId()).setUserId(userId)));
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(notReachedTemplate.getId()).setUserId(userId)));
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(notReachedTemplate.getId()).setUserId(randomLongId())));
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(unlimitedTemplate.getId()).setUserId(userId)));

        // 调用
        Map<Long, Boolean> result = couponService.getUserCanTakeMap(userId, templates);
        // 断言
        assertEquals(3, result.size());
        assertFalse(result.get(reachedTemplate.getId()));
        assertTrue(result.get(notReachedTemplate.getId()));
        assertTrue(result.get(unlimitedTemplate.getId()));
    }

    @Test
    public void testGetUserCanTakeMap_notLogin() {
        // 准备参数
        CouponTemplateDO template = randomCouponTemplateDO(o -> o.setTakeLimitCount(1));
        // mock 数据
        couponMapper.insert(randomCouponDO(o -> o.setTemplateId(template.getId())));

        // 调用
        Map<Long, Boolean> result = couponService.getUserCanTakeMap(null, Collections.singletonList(template));
        // 断言：未登录时都显示可以领取
        assertEquals(1, result.size());
        assertTrue(result.get(template.getId()));
    }

    @Test
    public void testGetCouponPage_nickname() {
        // mock 数据
        Long userId = randomLongId();
        CouponDO dbCoupon = randomCouponDO(o -> o.setUserId(userId));
        couponMapper.insert(dbCoupon);
        couponMapper.insert(randomCouponDO(o -> o.setUserId(randomLongId()))); // 测试 userId 不匹配
        // 准备参数
        CouponPageReqVO reqVO = new CouponPageReqVO();
        reqVO.setNickname("芋艿");
        // mock 方法
        when(memberUserApi.getUserListByNickname(eq("芋艿")))
                .thenReturn(Collections.singletonList(randomPojo(MemberUserRespDTO.class, o -> o.setId(userId))));

        // 调用
        PageResult<CouponDO> pageResult = couponService.getCouponPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(dbCoupon.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetCouponPage_nicknameNotMatch() {
        // mock 数据
        couponMapper.insert(randomCouponDO());
        // 准备参数
        CouponPageReqVO reqVO = new CouponPageReqVO();
        reqVO.setNickname("芋艿");
        // mock 方法
        when(memberUserApi.getUserListByNickname(eq("芋艿"))).thenReturn(Collections.emptyList());

        // 调用
        PageResult<CouponDO> pageResult = couponService.getCouponPage(reqVO);
        // 断言：昵称没有匹配的会员时返回空页
        assertEquals(0, pageResult.getTotal());
        assertTrue(pageResult.getList().isEmpty());
    }

    /**
     * 查询模板的领取数量，包括已删除的模板
     *
     * @param id 模板编号
     * @return 领取数量
     */
    private Integer selectTemplateTakeCount(Long id) {
        return new JdbcTemplate(dataSource).queryForObject(
                "SELECT take_count FROM promotion_coupon_template WHERE id = ?", Integer.class, id);
    }

    @SafeVarargs
    private static CouponTemplateDO randomCouponTemplateDO(Consumer<CouponTemplateDO>... consumers) {
        return randomPojo(CouponTemplateDO.class, consumers);
    }

    @SafeVarargs
    private static CouponDO randomCouponDO(Consumer<CouponDO>... consumers) {
        return randomPojo(CouponDO.class, consumers);
    }

    /**
     * 构造可领取的优惠券模板：启用、固定日期且在有效期内、不限总量与每人限领、尚未发出
     *
     * @param takeType  领取方式
     * @param consumers 在默认值之上的覆盖
     * @return 优惠券模板
     */
    @SafeVarargs
    private static CouponTemplateDO randomTakeableTemplateDO(CouponTakeTypeEnum takeType,
                                                             Consumer<CouponTemplateDO>... consumers) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        CouponTemplateDO template = randomCouponTemplateDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setTakeType(takeType.getType())
                .setTotalCount(CouponTemplateDO.TOTAL_COUNT_MAX).setTakeCount(0)
                .setTakeLimitCount(CouponTemplateDO.TAKE_LIMIT_COUNT_MAX)
                .setValidityType(CouponTemplateValidityTypeEnum.DATE.getType())
                .setValidStartTime(now.minusDays(1)).setValidEndTime(now.plusDays(10)));
        Arrays.stream(consumers).forEach(consumer -> consumer.accept(template));
        return template;
    }

}
