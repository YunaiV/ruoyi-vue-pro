package cn.iocoder.yudao.module.promotion.service.coupon;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.promotion.controller.admin.coupon.vo.coupon.CouponPageReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.coupon.CouponDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.coupon.CouponTemplateDO;
import cn.iocoder.yudao.module.promotion.enums.coupon.CouponTakeTypeEnum;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 优惠券 Service 接口
 *
 * @author 芋道源码
 */
public interface CouponService {

    /**
     * 使用优惠券
     *
     * @param id      优惠券编号
     * @param userId  用户编号
     * @param orderId 订单编号
     */
    void useCoupon(Long id, Long userId, Long orderId);

    /**
     * 退还已使用的优惠券
     *
     * @param id 优惠券编号
     */
    void returnUsedCoupon(Long id);

    /**
     * 回收优惠券
     *
     * @param id 优惠券编号
     */
    void deleteCoupon(Long id);

    /**
     * 领取优惠券
     *
     * @param templateId 优惠券模板编号
     * @param userIds    用户编号列表
     * @param takeType   领取方式
     * @return key: userId, value: 优惠券编号列表
     */
    Map<Long, List<Long>> takeCoupon(Long templateId, Set<Long> userIds, CouponTakeTypeEnum takeType);

    /**
     * 【管理员】给用户发送优惠券
     *
     * @param templateId 优惠券模板编号
     * @param userIds    用户编号列表
     * @return key: userId, value: 优惠券编号列表
     */
    default Map<Long, List<Long>> takeCouponByAdmin(Long templateId, Set<Long> userIds) {
        return takeCoupon(templateId, userIds, CouponTakeTypeEnum.ADMIN);
    }

    /**
     * 【管理员】给指定用户批量发送优惠券
     *
     * @param giveCoupons key: 优惠券模板编号，value：对应的数量
     * @param userId      用户编号
     * @return 优惠券编号列表
     */
    List<Long> takeCouponsByAdmin(Map<Long, Integer> giveCoupons, Long userId);

    /**
     * 【管理员】作废指定用户的指定优惠券
     *
     * @param giveCouponIds  赠送的优惠券编号
     * @param userId         用户编号
     */
    void invalidateCouponsByAdmin(List<Long> giveCouponIds, Long userId);

    /**
     * 【会员】领取优惠券
     *
     * @param templateId 优惠券模板编号
     * @param userId     用户编号
     */
    default void takeCouponByUser(Long templateId, Long userId) {
        takeCoupon(templateId, CollUtil.newHashSet(userId), CouponTakeTypeEnum.USER);
    }

    /**
     * 【系统】给用户发送新人券
     *
     * @param userId 用户编号
     */
    void takeCouponByRegister(Long userId);

    /**
     * 过期优惠券
     *
     * @return 过期数量
     */
    int expireCoupon();

    // ======================= 查询相关 =======================

    /**
     * 查询未使用的优惠券数量
     *
     * @param userId 用户编号
     * @return 未使用的优惠券数量
     */
    Long getUnusedCouponCount(Long userId);

    /**
     * 查询优惠券分页
     *
     * @param pageReqVO 分页查询
     * @return 优惠券分页
     */
    PageResult<CouponDO> getCouponPage(CouponPageReqVO pageReqVO);

    /**
     * 查询指定用户和状态的优惠券列表
     *
     * @param userId 用户编号
     * @param status 优惠券状态
     * @return 优惠券列表
     */
    List<CouponDO> getCouponList(Long userId, Integer status);

    /**
     * 查询会员领取各优惠券模板的数量 Map
     *
     * @param templateIds 优惠券模板编号数组
     * @param userId      用户编号
     * @return key: 优惠券模板编号，value: 领取数量
     */
    Map<Long, Integer> getTakeCountMapByTemplateIds(Collection<Long> templateIds, Long userId);

    /**
     * 查询会员领取指定优惠券模板的数量
     *
     * @param templateId 优惠券模板编号
     * @param userId     用户编号
     * @return 领取优惠券的数量
     */
    default Integer getTakeCount(Long templateId, Long userId) {
        Map<Long, Integer> map = getTakeCountMapByTemplateIds(Collections.singleton(templateId), userId);
        return MapUtil.getInt(map, templateId, 0);
    }

    /**
     * 查询用户是否可以领取各优惠券模板
     *
     * @param userId    用户编号，未登录时为空
     * @param templates 优惠券模板列表
     * @return key: 优惠券模板编号，value: 是否可以领取
     */
    Map<Long, Boolean> getUserCanTakeMap(Long userId, List<CouponTemplateDO> templates);

    /**
     * 【会员】查询优惠券
     *
     * @param userId 用户编号
     * @param id     编号
     * @return 优惠券
     */
    CouponDO getCoupon(Long userId, Long id);

    /**
     * 【管理员】查询优惠券
     *
     * @param id 编号
     * @return 优惠券
     */
    CouponDO getCoupon(Long id);

}
