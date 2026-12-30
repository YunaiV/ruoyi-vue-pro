package cn.iocoder.yudao.module.trade.service.order;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.api.user.MemberUserApi;
import cn.iocoder.yudao.module.trade.controller.admin.order.vo.TradeOrderPageReqVO;
import cn.iocoder.yudao.module.trade.controller.admin.order.vo.TradeOrderSummaryRespVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderItemDO;
import cn.iocoder.yudao.module.trade.dal.mysql.order.TradeOrderItemMapper;
import cn.iocoder.yudao.module.trade.dal.mysql.order.TradeOrderMapper;
import cn.iocoder.yudao.module.trade.enums.delivery.DeliveryTypeEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderItemAfterSaleStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderRefundStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderTypeEnum;
import cn.iocoder.yudao.module.trade.framework.delivery.core.client.ExpressClientFactory;
import cn.iocoder.yudao.module.trade.service.delivery.DeliveryExpressService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link TradeOrderQueryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(TradeOrderQueryServiceImpl.class)
public class TradeOrderQueryServiceImplTest extends BaseDbUnitTest {

    @Resource
    private TradeOrderQueryServiceImpl tradeOrderQueryService;

    @Resource
    private TradeOrderMapper tradeOrderMapper;
    @Resource
    private TradeOrderItemMapper tradeOrderItemMapper;

    @MockitoBean
    private ExpressClientFactory expressClientFactory;
    @MockitoBean
    private DeliveryExpressService deliveryExpressService;
    @MockitoBean
    private MemberUserApi memberUserApi;

    @Test
    public void testGetOrder_otherUser() {
        // mock 数据
        insertOrder(1L, 10L, TradeOrderStatusEnum.UNPAID.getStatus(), false, null);

        // 调用
        TradeOrderDO order = tradeOrderQueryService.getOrder(10L, 1L);
        TradeOrderDO otherUserOrder = tradeOrderQueryService.getOrder(20L, 1L);
        // 断言
        assertNotNull(order);
        assertNull(otherUserOrder);
    }

    @Test
    public void testGetActivityProductCount() {
        // mock 数据（用户 10 在秒杀活动 100 下：一笔有效订单买了 2 + 3 件，一笔已取消订单买了 7 件）
        insertOrder(1L, 10L, TradeOrderStatusEnum.UNPAID.getStatus(), false, 100L);
        insertOrderItem(11L, 1L, 10L, 2);
        insertOrderItem(12L, 1L, 10L, 3);
        insertOrder(2L, 10L, TradeOrderStatusEnum.CANCELED.getStatus(), false, 100L);
        insertOrderItem(21L, 2L, 10L, 7);
        // mock 数据（别的用户、别的活动）
        insertOrder(3L, 20L, TradeOrderStatusEnum.UNPAID.getStatus(), false, 100L);
        insertOrderItem(31L, 3L, 20L, 11);
        insertOrder(4L, 10L, TradeOrderStatusEnum.UNPAID.getStatus(), false, 200L);
        insertOrderItem(41L, 4L, 10L, 13);

        // 调用
        int count = tradeOrderQueryService.getActivityProductCount(10L, 100L, TradeOrderTypeEnum.SECKILL);
        // 断言：只统计自己在该活动下未取消订单的购买数量
        assertEquals(5, count);
    }

    @Test
    public void testGetActivityProductCount_allCanceled() {
        // mock 数据
        insertOrder(1L, 10L, TradeOrderStatusEnum.CANCELED.getStatus(), false, 100L);
        insertOrderItem(11L, 1L, 10L, 2);

        // 调用
        int count = tradeOrderQueryService.getActivityProductCount(10L, 100L, TradeOrderTypeEnum.SECKILL);
        // 断言
        assertEquals(0, count);
    }

    @Test
    public void testGetOrderSummary() {
        // mock 数据（自提订单：已支付未退款 2 笔，部分退款、全部退款各 1 笔）
        insertSummaryOrder(1L, DeliveryTypeEnum.PICK_UP, true, TradeOrderRefundStatusEnum.NONE, 100);
        insertSummaryOrder(2L, DeliveryTypeEnum.PICK_UP, true, TradeOrderRefundStatusEnum.NONE, 200);
        insertSummaryOrder(3L, DeliveryTypeEnum.PICK_UP, true, TradeOrderRefundStatusEnum.PART, 400);
        insertSummaryOrder(4L, DeliveryTypeEnum.PICK_UP, true, TradeOrderRefundStatusEnum.ALL, 800);
        // mock 数据（未支付、配送方式不匹配）
        insertSummaryOrder(5L, DeliveryTypeEnum.PICK_UP, false, TradeOrderRefundStatusEnum.NONE, 1600);
        insertSummaryOrder(6L, DeliveryTypeEnum.EXPRESS, true, TradeOrderRefundStatusEnum.NONE, 3200);
        // 准备参数
        TradeOrderPageReqVO reqVO = new TradeOrderPageReqVO();
        reqVO.setDeliveryType(DeliveryTypeEnum.PICK_UP.getType());

        // 调用
        TradeOrderSummaryRespVO summary = tradeOrderQueryService.getOrderSummary(reqVO);
        // 断言
        assertEquals(2L, summary.getOrderCount());
        assertEquals(300L, summary.getOrderPayPrice());
        assertEquals(2L, summary.getAfterSaleCount());
        assertEquals(1200L, summary.getAfterSalePrice());
    }

    @Test
    public void testGetOrderSummary_onlyUnpaid() {
        // mock 数据
        insertSummaryOrder(1L, DeliveryTypeEnum.PICK_UP, false, TradeOrderRefundStatusEnum.NONE, 100);

        // 调用
        TradeOrderSummaryRespVO summary = tradeOrderQueryService.getOrderSummary(new TradeOrderPageReqVO());
        // 断言：没有已支付的订单时，数量和金额都是 0
        assertEquals(0L, summary.getOrderCount());
        assertEquals(0L, summary.getOrderPayPrice());
        assertEquals(0L, summary.getAfterSaleCount());
        assertEquals(0L, summary.getAfterSalePrice());
    }

    @Test
    public void testGetOrderSummary_userMobileNotExists() {
        // mock 数据
        insertSummaryOrder(1L, DeliveryTypeEnum.PICK_UP, true, TradeOrderRefundStatusEnum.NONE, 100);
        // 准备参数
        TradeOrderPageReqVO reqVO = new TradeOrderPageReqVO();
        reqVO.setUserMobile("15601691300");
        // mock 方法
        when(memberUserApi.getUserByMobile(eq("15601691300"))).thenReturn(null);

        // 调用
        TradeOrderSummaryRespVO summary = tradeOrderQueryService.getOrderSummary(reqVO);
        // 断言：查不到用户时，数量和金额都是 0
        assertEquals(0L, summary.getOrderCount());
        assertEquals(0L, summary.getOrderPayPrice());
        assertEquals(0L, summary.getAfterSaleCount());
        assertEquals(0L, summary.getAfterSalePrice());
    }

    @Test
    public void testGetOrderSummary_userNicknameNotExists() {
        // mock 数据
        insertSummaryOrder(1L, DeliveryTypeEnum.PICK_UP, true, TradeOrderRefundStatusEnum.NONE, 100);
        // 准备参数
        TradeOrderPageReqVO reqVO = new TradeOrderPageReqVO();
        reqVO.setUserNickname("小王");
        // mock 方法
        when(memberUserApi.getUserListByNickname(eq("小王"))).thenReturn(Collections.emptyList());

        // 调用
        TradeOrderSummaryRespVO summary = tradeOrderQueryService.getOrderSummary(reqVO);
        // 断言：查不到用户时，数量和金额都是 0
        assertEquals(0L, summary.getOrderCount());
        assertEquals(0L, summary.getOrderPayPrice());
        assertEquals(0L, summary.getAfterSaleCount());
        assertEquals(0L, summary.getAfterSalePrice());
    }

    @Test
    public void testGetOrderItemListByOrderIds_empty() {
        // mock 数据
        insertOrderItem(11L, 1L, 10L, 2);

        // 调用
        List<TradeOrderItemDO> list = tradeOrderQueryService.getOrderItemListByOrderIds(Collections.<Long>emptySet());
        // 断言：空集合返回空列表，库里已有的订单项不会被查出
        assertTrue(list.isEmpty());
    }

    private void insertOrder(Long id, Long userId, Integer status, Boolean commentStatus, Long seckillActivityId) {
        TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> {
            o.setId(id).setUserId(userId).setStatus(status).setCommentStatus(commentStatus);
            o.setType(TradeOrderTypeEnum.SECKILL.getType()).setSeckillActivityId(seckillActivityId);
        });
        tradeOrderMapper.insert(order);
    }

    private void insertSummaryOrder(Long id, DeliveryTypeEnum deliveryType, Boolean payStatus,
                                    TradeOrderRefundStatusEnum refundStatus, Integer payPrice) {
        TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> o.setId(id).setDeliveryType(deliveryType.getType())
                .setPayStatus(payStatus).setRefundStatus(refundStatus.getStatus()).setPayPrice(payPrice));
        tradeOrderMapper.insert(order);
    }

    private void insertOrderItem(Long id, Long orderId, Long userId, Integer count) {
        TradeOrderItemDO orderItem = new TradeOrderItemDO().setId(id).setUserId(userId).setOrderId(orderId)
                .setSpuId(1L).setSpuName("测试商品").setSkuId(1L).setCount(count)
                .setPrice(100).setDiscountPrice(0).setPayPrice(100 * count)
                .setAfterSaleStatus(TradeOrderItemAfterSaleStatusEnum.NONE.getStatus());
        tradeOrderItemMapper.insert(orderItem);
    }

}
