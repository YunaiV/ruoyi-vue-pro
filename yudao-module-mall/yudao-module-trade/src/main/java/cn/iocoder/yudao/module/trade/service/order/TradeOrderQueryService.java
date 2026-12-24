package cn.iocoder.yudao.module.trade.service.order;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.trade.controller.admin.order.vo.TradeOrderPageReqVO;
import cn.iocoder.yudao.module.trade.controller.admin.order.vo.TradeOrderSummaryRespVO;
import cn.iocoder.yudao.module.trade.controller.app.order.vo.AppTradeOrderPageReqVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderItemDO;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderTypeEnum;
import cn.iocoder.yudao.module.trade.framework.delivery.core.client.dto.ExpressTrackRespDTO;

import java.util.Collection;
import java.util.List;

import static java.util.Collections.singleton;

/**
 * 交易订单【读】 Service 接口
 *
 * @author 芋道源码
 */
public interface TradeOrderQueryService {

    // =================== Order ===================

    /**
     * 查询指定编号的交易订单
     *
     * @param id 交易订单编号
     * @return 交易订单
     */
    TradeOrderDO getOrder(Long id);

    /**
     * 查询指定用户的交易订单
     *
     * @param userId 用户编号
     * @param id     交易订单编号
     * @return 交易订单
     */
    TradeOrderDO getOrder(Long userId, Long id);

    /**
     * 查询指定用户、拼团活动、状态的交易订单
     *
     * @param userId                用户编号
     * @param combinationActivityId 活动编号
     * @param status                订单状态
     * @return 交易订单
     */
    TradeOrderDO getOrderByUserIdAndCombinationActivityIdAndStatus(Long userId, Long combinationActivityId, Integer status);

    /**
     * 【管理员】查询核销码对应的订单
     *
     * @param pickUpVerifyCode 自提核销码
     * @return 交易订单，不存在时返回 null
     */
    TradeOrderDO getOrderByPickUpVerifyCode(String pickUpVerifyCode);

    /**
     * 按编号查询交易订单列表
     *
     * @param ids 订单编号数组
     * @return 交易订单列表
     */
    List<TradeOrderDO> getOrderList(Collection<Long> ids);

    /**
     * 【管理员】查询交易订单分页
     *
     * @param pageReqVO 分页请求
     * @return 交易订单分页
     */
    PageResult<TradeOrderDO> getOrderPage(TradeOrderPageReqVO pageReqVO);

    /**
     * 查询交易订单统计
     *
     * @param reqVO 请求参数
     * @return 订单统计
     */
    TradeOrderSummaryRespVO getOrderSummary(TradeOrderPageReqVO reqVO);

    /**
     * 【会员】查询交易订单分页
     *
     * @param userId    用户编号
     * @param pageReqVO 分页请求
     * @return 交易订单分页
     */
    PageResult<TradeOrderDO> getOrderPage(Long userId, AppTradeOrderPageReqVO pageReqVO);

    /**
     * 【会员】查询交易订单数量
     *
     * @param userId       用户编号
     * @param status       订单状态。如果为空，则不进行筛选
     * @param commentStatus 评价状态。如果为空，则不进行筛选
     * @return 订单数量
     */
    Long getOrderCount(Long userId, Integer status, Boolean commentStatus);

    /**
     * 【前台】查询交易订单的物流轨迹列表
     *
     * @param id     订单编号
     * @param userId 用户编号
     * @return 物流轨迹列表
     */
    List<ExpressTrackRespDTO> getExpressTrackList(Long id, Long userId);

    /**
     * 【后台】查询交易订单的物流轨迹列表
     *
     * @param id 订单编号
     * @return 物流轨迹列表
     */
    List<ExpressTrackRespDTO> getExpressTrackList(Long id);

    /**
     * 【会员】查询用户在指定活动下购买的商品数量
     *
     * @param userId     用户编号
     * @param activityId 活动编号
     * @param type       订单类型
     * @return 活动商品数量
     */
    int getActivityProductCount(Long userId, Long activityId, TradeOrderTypeEnum type);

    // =================== Order Item ===================

    /**
     * 查询指定用户的交易订单项
     *
     * @param userId 用户编号
     * @param itemId 交易订单项编号
     * @return 交易订单项
     */
    TradeOrderItemDO getOrderItem(Long userId, Long itemId);

    /**
     * 查询交易订单项
     *
     * @param id 交易订单项编号
     * @return 交易订单项
     */
    TradeOrderItemDO getOrderItem(Long id);

    /**
     * 查询指定交易订单的交易订单项列表
     *
     * @param orderId 交易订单编号
     * @return 交易订单项列表
     */
    default List<TradeOrderItemDO> getOrderItemListByOrderId(Long orderId) {
        return getOrderItemListByOrderIds(singleton(orderId));
    }

    /**
     * 查询指定交易订单的交易订单项列表
     *
     * @param orderIds 交易订单编号数组
     * @return 交易订单项列表
     */
    List<TradeOrderItemDO> getOrderItemListByOrderIds(Collection<Long> orderIds);

}
