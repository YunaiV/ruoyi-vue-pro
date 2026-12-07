package cn.iocoder.yudao.module.trade.service.order;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.api.user.MemberUserApi;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderItemDO;
import cn.iocoder.yudao.module.trade.dal.mysql.order.TradeOrderItemMapper;
import cn.iocoder.yudao.module.trade.dal.mysql.order.TradeOrderMapper;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderItemAfterSaleStatusEnum;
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

    private void insertOrderItem(Long id, Long orderId, Long userId, Integer count) {
        TradeOrderItemDO orderItem = new TradeOrderItemDO().setId(id).setUserId(userId).setOrderId(orderId)
                .setSpuId(1L).setSpuName("测试商品").setSkuId(1L).setCount(count)
                .setPrice(100).setDiscountPrice(0).setPayPrice(100 * count)
                .setAfterSaleStatus(TradeOrderItemAfterSaleStatusEnum.NONE.getStatus());
        tradeOrderItemMapper.insert(orderItem);
    }

}
