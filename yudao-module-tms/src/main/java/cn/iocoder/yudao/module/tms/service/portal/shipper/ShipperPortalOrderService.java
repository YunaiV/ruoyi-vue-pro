package cn.iocoder.yudao.module.tms.service.portal.shipper;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerAddressDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 货主端托运订单 Service 接口
 *
 * 货主由登录账号的绑定关系确定，不信任前端传入
 *
 * @author 芋道源码
 */
public interface ShipperPortalOrderService {

    /**
     * 创建托运订单，待内部受理
     *
     * @param createReqVO 订单信息
     * @param userId 登录用户编号
     * @return 编号
     */
    Long createOrder(@Valid ShipperPortalOrderSaveReqVO createReqVO, Long userId);

    /**
     * 更新托运订单，仅支持待受理
     *
     * @param updateReqVO 订单信息
     * @param userId 登录用户编号
     */
    void updateOrder(@Valid ShipperPortalOrderSaveReqVO updateReqVO, Long userId);

    /**
     * 取消托运订单，仅支持待受理
     *
     * @param reqVO 取消信息
     * @param userId 登录用户编号
     */
    void cancelOrder(@Valid ShipperPortalOrderCancelReqVO reqVO, Long userId);

    /**
     * 获得自己的订单；其他货主的订单与不存在时一致
     *
     * @param id 订单编号
     * @param userId 登录用户编号
     * @return 订单
     */
    TmsOrderDO getOrder(Long id, Long userId);

    /**
     * 获得自己的订单分页
     *
     * @param pageReqVO 分页查询
     * @param userId 登录用户编号
     * @return 订单分页
     */
    PageResult<TmsOrderDO> getOrderPage(ShipperPortalOrderPageReqVO pageReqVO, Long userId);

    /**
     * 获得自己的常用地址列表
     *
     * @param userId 登录用户编号
     * @return 常用地址列表
     */
    List<TmsCustomerAddressDO> getAddressList(Long userId);

}
