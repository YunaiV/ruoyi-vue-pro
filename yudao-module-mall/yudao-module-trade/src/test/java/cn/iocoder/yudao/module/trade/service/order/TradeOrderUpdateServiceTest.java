package cn.iocoder.yudao.module.trade.service.order;

import cn.iocoder.yudao.framework.common.enums.TerminalEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.module.member.api.address.MemberAddressApi;
import cn.iocoder.yudao.module.member.api.address.dto.MemberAddressRespDTO;
import cn.iocoder.yudao.module.pay.api.order.PayOrderApi;
import cn.iocoder.yudao.module.pay.api.order.dto.PayOrderRespDTO;
import cn.iocoder.yudao.module.pay.api.refund.PayRefundApi;
import cn.iocoder.yudao.module.pay.enums.order.PayOrderStatusEnum;
import cn.iocoder.yudao.module.product.api.comment.ProductCommentApi;
import cn.iocoder.yudao.module.promotion.api.combination.CombinationRecordApi;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.trade.controller.admin.order.vo.TradeOrderDeliveryReqVO;
import cn.iocoder.yudao.module.trade.controller.app.order.vo.AppTradeOrderCreateReqVO;
import cn.iocoder.yudao.module.trade.controller.app.order.vo.AppTradeOrderSettlementReqVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.cart.CartDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.delivery.DeliveryExpressDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderItemDO;
import cn.iocoder.yudao.module.trade.dal.mysql.order.TradeOrderItemMapper;
import cn.iocoder.yudao.module.trade.dal.mysql.order.TradeOrderMapper;
import cn.iocoder.yudao.module.trade.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.trade.dal.redis.no.TradeNoRedisDAO;
import cn.iocoder.yudao.module.trade.enums.delivery.DeliveryTypeEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderItemAfterSaleStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderRefundStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderTypeEnum;
import cn.iocoder.yudao.module.trade.framework.order.config.TradeOrderProperties;
import cn.iocoder.yudao.module.trade.framework.order.core.aop.TradeOrderLogAspect;
import cn.iocoder.yudao.module.trade.framework.order.core.utils.TradeOrderLogUtils;
import cn.iocoder.yudao.module.trade.service.cart.CartService;
import cn.iocoder.yudao.module.trade.service.delivery.DeliveryExpressService;
import cn.iocoder.yudao.module.trade.service.delivery.DeliveryPickUpStoreService;
import cn.iocoder.yudao.module.trade.service.message.TradeMessageService;
import cn.iocoder.yudao.module.trade.service.order.handler.TradeOrderHandler;
import cn.iocoder.yudao.module.trade.service.price.TradePriceService;
import cn.iocoder.yudao.module.trade.service.price.bo.TradePriceCalculateRespBO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link TradeOrderUpdateServiceImpl} 的单元测试类
 *
 * @author LeeYan9
 * @since 2022-09-07
 */
public class TradeOrderUpdateServiceTest {

    @Nested
    @Import({TradeOrderUpdateServiceImpl.class, TradeNoRedisDAO.class})
    class DbAndRedisTest extends BaseDbAndRedisUnitTest {

        @Resource
        private TradeOrderUpdateServiceImpl tradeOrderUpdateService;

        @Resource
        private TradeOrderMapper tradeOrderMapper;
        @Resource
        private TradeOrderItemMapper tradeOrderItemMapper;

        @Resource
        private PlatformTransactionManager transactionManager;
        @Resource
        private StringRedisTemplate stringRedisTemplate;

        @MockitoBean
        private TradeOrderHandler tradeOrderHandler;
        @MockitoBean
        private CartService cartService;
        @MockitoBean
        private TradePriceService tradePriceService;
        @MockitoBean
        private DeliveryExpressService deliveryExpressService;
        @MockitoBean
        private TradeMessageService tradeMessageService;
        @MockitoBean
        private DeliveryPickUpStoreService pickUpStoreService;
        @MockitoBean
        private PayOrderApi payOrderApi;
        @MockitoBean
        private MemberAddressApi addressApi;
        @MockitoBean
        private ProductCommentApi productCommentApi;
        @MockitoBean
        private SocialClientApi socialClientApi;
        @MockitoBean
        private PayRefundApi payRefundApi;
        @MockitoBean
        private CombinationRecordApi combinationRecordApi;
        @MockitoBean
        private TradeOrderProperties tradeOrderProperties;

        @BeforeEach
        public void setUp() {
            when(tradeOrderProperties.getPayAppKey()).thenReturn("mall");
            when(tradeOrderProperties.getPayExpireTime()).thenReturn(Duration.ofDays(1));
        }

        @AfterEach
        public void tearDown() {
            RequestContextHolder.resetRequestAttributes();
            // 清理订单日志的上下文，单测没有 TradeOrderLogAspect 切面清理
            ReflectionTestUtils.invokeMethod(TradeOrderLogAspect.class, "clear");
        }

        @Test
        public void testCreateOrder_success() {
            // 准备参数
            Long userId = 100L;
            String userIp = "127.0.0.1";
            AppTradeOrderCreateReqVO reqVO = new AppTradeOrderCreateReqVO();
            reqVO.setRemark("我是备注");
            reqVO.setItems(Arrays.asList(new AppTradeOrderSettlementReqVO.Item().setCartId(1L),
                    new AppTradeOrderSettlementReqVO.Item().setCartId(2L)));
            reqVO.setCouponId(101L);
            reqVO.setPointStatus(false);
            reqVO.setDeliveryType(DeliveryTypeEnum.EXPRESS.getType());
            reqVO.setAddressId(10L);
            // mock 请求（用户 IP、终端）
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setRemoteAddr(userIp);
            request.addHeader(WebFrameworkUtils.HEADER_TERMINAL, TerminalEnum.H5.getTerminal());
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            // mock 方法（购物车）
            when(cartService.getCartList(eq(userId), eq(asSet(1L, 2L)))).thenReturn(Arrays.asList(
                    new CartDO().setId(1L).setUserId(userId).setSpuId(11L).setSkuId(1L).setCount(3).setSelected(true),
                    new CartDO().setId(2L).setUserId(userId).setSpuId(21L).setSkuId(2L).setCount(4).setSelected(true)));
            // mock 方法（价格计算）
            TradePriceCalculateRespBO.OrderItem priceOrderItem01 = new TradePriceCalculateRespBO.OrderItem()
                    .setSpuId(11L).setSkuId(1L).setCount(3).setCartId(1L).setSelected(true).setSpuName("商品 1")
                    .setPrice(50).setDiscountPrice(20).setDeliveryPrice(10).setCouponPrice(10).setPointPrice(5)
                    .setVipPrice(0).setPayPrice(105);
            TradePriceCalculateRespBO.OrderItem priceOrderItem02 = new TradePriceCalculateRespBO.OrderItem()
                    .setSpuId(21L).setSkuId(2L).setCount(4).setCartId(2L).setSelected(true).setSpuName("商品 2")
                    .setPrice(20).setDiscountPrice(10).setDeliveryPrice(10).setCouponPrice(20).setPointPrice(5)
                    .setVipPrice(0).setPayPrice(55);
            TradePriceCalculateRespBO.Price price = new TradePriceCalculateRespBO.Price()
                    .setTotalPrice(230).setDiscountPrice(30).setDeliveryPrice(20).setCouponPrice(30)
                    .setPointPrice(10).setVipPrice(0).setPayPrice(160);
            when(tradePriceService.calculateOrderPrice(argThat(calculateReqBO -> {
                assertEquals(userId, calculateReqBO.getUserId());
                assertEquals(101L, calculateReqBO.getCouponId());
                assertEquals(2, calculateReqBO.getItems().size());
                assertEquals(1L, calculateReqBO.getItems().get(0).getSkuId());
                assertEquals(3, calculateReqBO.getItems().get(0).getCount());
                assertEquals(2L, calculateReqBO.getItems().get(1).getSkuId());
                assertEquals(4, calculateReqBO.getItems().get(1).getCount());
                return true;
            }))).thenReturn(new TradePriceCalculateRespBO().setType(TradeOrderTypeEnum.NORMAL.getType())
                    .setPrice(price).setItems(Arrays.asList(priceOrderItem01, priceOrderItem02)));
            // mock 方法（用户收件地址）
            when(addressApi.getAddress(eq(10L), eq(userId))).thenReturn(new MemberAddressRespDTO().setId(10L)
                    .setUserId(userId).setName("芋艿").setMobile("15601691300").setAreaId(3306).setDetailAddress("土豆村"));
            // mock 方法（创建支付单）
            when(payOrderApi.createOrder(argThat(createReqDTO -> {
                assertEquals("mall", createReqDTO.getAppKey());
                assertEquals(userIp, createReqDTO.getUserIp());
                assertEquals(userId, createReqDTO.getUserId());
                assertNotNull(createReqDTO.getMerchantOrderId()); // 由于 tradeOrderId 后生成，只能校验非空
                assertEquals("商品 1", createReqDTO.getSubject());
                assertEquals(160, createReqDTO.getPrice());
                assertNotNull(createReqDTO.getExpireTime());
                return true;
            }))).thenReturn(1000L);

            // 调用
            TradeOrderDO order = tradeOrderUpdateService.createOrder(userId, reqVO);
            // 断言：TradeOrderDO 订单
            List<TradeOrderDO> tradeOrderDOs = tradeOrderMapper.selectList();
            assertEquals(1, tradeOrderDOs.size());
            TradeOrderDO tradeOrderDO = tradeOrderDOs.get(0);
            assertEquals(order.getId(), tradeOrderDO.getId());
            assertEquals(order.getNo(), tradeOrderDO.getNo());
            assertTrue(tradeOrderDO.getNo().matches("o\\d{15,}"), tradeOrderDO.getNo());
            assertEquals(TradeOrderTypeEnum.NORMAL.getType(), tradeOrderDO.getType());
            assertEquals(TerminalEnum.H5.getTerminal(), tradeOrderDO.getTerminal());
            assertEquals(userId, tradeOrderDO.getUserId());
            assertEquals(userIp, tradeOrderDO.getUserIp());
            assertEquals(TradeOrderStatusEnum.UNPAID.getStatus(), tradeOrderDO.getStatus());
            assertEquals(7, tradeOrderDO.getProductCount());
            assertEquals("我是备注", tradeOrderDO.getUserRemark());
            assertFalse(tradeOrderDO.getPayStatus());
            assertNull(tradeOrderDO.getPayTime());
            assertEquals(1000L, tradeOrderDO.getPayOrderId());
            assertEquals(230, tradeOrderDO.getTotalPrice());
            assertEquals(30, tradeOrderDO.getDiscountPrice());
            assertEquals(20, tradeOrderDO.getDeliveryPrice());
            assertEquals(0, tradeOrderDO.getAdjustPrice());
            assertEquals(160, tradeOrderDO.getPayPrice());
            assertEquals(DeliveryTypeEnum.EXPRESS.getType(), tradeOrderDO.getDeliveryType());
            assertEquals("芋艿", tradeOrderDO.getReceiverName());
            assertEquals("15601691300", tradeOrderDO.getReceiverMobile());
            assertEquals(3306, tradeOrderDO.getReceiverAreaId());
            assertEquals("土豆村", tradeOrderDO.getReceiverDetailAddress());
            assertEquals(TradeOrderRefundStatusEnum.NONE.getStatus(), tradeOrderDO.getRefundStatus());
            assertEquals(0, tradeOrderDO.getRefundPrice());
            assertEquals(101L, tradeOrderDO.getCouponId());
            assertEquals(30, tradeOrderDO.getCouponPrice());
            assertEquals(10, tradeOrderDO.getPointPrice());
            // 断言 TradeOrderItemDO 订单项
            List<TradeOrderItemDO> tradeOrderItemDOs = tradeOrderItemMapper.selectListByOrderId(order.getId());
            assertEquals(2, tradeOrderItemDOs.size());
            assertOrderItem(tradeOrderItemDOs.get(0), order, priceOrderItem01);
            assertOrderItem(tradeOrderItemDOs.get(1), order, priceOrderItem02);
            // 断言：订单号为「o + 下单时间（yyyyMMddHHmmss）+ 当秒序号」，序号记在 Redis，1 分钟后过期
            String noPrefix = tradeOrderDO.getNo().substring(0, 15);
            assertDoesNotThrow(() -> LocalDateTime.parse(noPrefix.substring(1), DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
            String noKey = RedisKeyConstants.TRADE_NO + noPrefix;
            assertEquals(tradeOrderDO.getNo().substring(15), stringRedisTemplate.opsForValue().get(noKey));
            Long noExpire = stringRedisTemplate.getExpire(noKey);
            assertTrue(noExpire != null && noExpire > 0 && noExpire <= 60, "过期秒数：" + noExpire);
            // 断言调用
            verify(tradeOrderHandler).beforeOrderCreate(any(), any());
            verify(tradeOrderHandler).afterOrderCreate(any(), any());
            verify(cartService).deleteCartList(eq(userId), eq(asSet(1L, 2L)));
        }

        private void assertOrderItem(TradeOrderItemDO orderItem, TradeOrderDO order,
                                     TradePriceCalculateRespBO.OrderItem priceOrderItem) {
            assertNotNull(orderItem.getId());
            assertEquals(order.getUserId(), orderItem.getUserId());
            assertEquals(order.getId(), orderItem.getOrderId());
            assertEquals(priceOrderItem.getSpuId(), orderItem.getSpuId());
            assertEquals(priceOrderItem.getSpuName(), orderItem.getSpuName());
            assertEquals(priceOrderItem.getSkuId(), orderItem.getSkuId());
            assertEquals(priceOrderItem.getCartId(), orderItem.getCartId());
            assertEquals(priceOrderItem.getCount(), orderItem.getCount());
            assertEquals(priceOrderItem.getPrice(), orderItem.getPrice());
            assertEquals(priceOrderItem.getDiscountPrice(), orderItem.getDiscountPrice());
            assertEquals(priceOrderItem.getPayPrice(), orderItem.getPayPrice());
            assertEquals(TradeOrderItemAfterSaleStatusEnum.NONE.getStatus(), orderItem.getAfterSaleStatus());
            assertFalse(orderItem.getCommentStatus());
        }

        @Test
        public void testUpdateOrderPaid() {
            // mock 数据（TradeOrder）
            TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> {
                o.setId(1L).setStatus(TradeOrderStatusEnum.UNPAID.getStatus());
                o.setPayOrderId(10L).setPayStatus(false).setPayPrice(100).setPayTime(null);
            });
            tradeOrderMapper.insert(order);
            // 准备参数
            Long id = 1L;
            Long payOrderId = 10L;
            // mock 方法（支付单）
            when(payOrderApi.getOrder(eq(10L))).thenReturn(randomPojo(PayOrderRespDTO.class,
                    o -> o.setStatus(PayOrderStatusEnum.SUCCESS.getStatus()).setChannelCode("wx_pub")
                            .setMerchantOrderId("1")).setPrice(100));

            // 调用
            tradeOrderUpdateService.updateOrderPaid(id, payOrderId);
            // 断言
            TradeOrderDO dbOrder = tradeOrderMapper.selectById(id);
            assertEquals(dbOrder.getStatus(), TradeOrderStatusEnum.UNDELIVERED.getStatus());
            assertTrue(dbOrder.getPayStatus());
            assertNotNull(dbOrder.getPayTime());
            assertEquals(dbOrder.getPayChannelCode(), "wx_pub");
            verify(tradeOrderHandler).afterPayOrder(argThat(o -> o.getId().equals(id)), anyList());
        }

        @Test
        public void testDeliveryOrder() {
            // mock 数据（TradeOrder）
            TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> {
                o.setId(1L).setStatus(TradeOrderStatusEnum.UNDELIVERED.getStatus());
                o.setLogisticsId(null).setLogisticsNo(null).setDeliveryTime(null);
                o.setRefundStatus(TradeOrderRefundStatusEnum.NONE.getStatus());
                o.setDeliveryType(DeliveryTypeEnum.EXPRESS.getType());
            });
            tradeOrderMapper.insert(order);
            // 准备参数
            TradeOrderDeliveryReqVO deliveryReqVO = new TradeOrderDeliveryReqVO().setId(1L)
                    .setLogisticsId(20L).setLogisticsNo("100");
            // mock 方法（物流公司）
            when(deliveryExpressService.validateDeliveryExpress(eq(20L))).thenReturn(
                    randomPojo(DeliveryExpressDO.class, o -> o.setId(20L)));

            // 调用
            tradeOrderUpdateService.deliveryOrder(deliveryReqVO);
            // 断言
            TradeOrderDO dbOrder = tradeOrderMapper.selectById(1L);
            assertEquals(dbOrder.getStatus(), TradeOrderStatusEnum.DELIVERED.getStatus());
            assertPojoEquals(dbOrder, deliveryReqVO);
            assertNotNull(dbOrder.getDeliveryTime());
            // 断言调用（站内信）
            verify(tradeMessageService).sendMessageWhenDeliveryOrder(argThat(reqBO ->
                    reqBO.getOrderId().equals(1L) && reqBO.getUserId().equals(order.getUserId())));
        }

        @Test // 已发货的订单，允许修改物流信息
        public void testDeliveryOrder_delivered() {
            // mock 数据（TradeOrder）
            TradeOrderDO order = randomDeliveryOrder(TradeOrderStatusEnum.DELIVERED.getStatus());
            tradeOrderMapper.insert(order);
            // 准备参数
            TradeOrderDeliveryReqVO deliveryReqVO = new TradeOrderDeliveryReqVO().setId(1L)
                    .setLogisticsId(20L).setLogisticsNo("200");
            // mock 方法（物流公司）
            when(deliveryExpressService.validateDeliveryExpress(eq(20L))).thenReturn(
                    randomPojo(DeliveryExpressDO.class, o -> o.setId(20L)));

            // 调用
            tradeOrderUpdateService.deliveryOrder(deliveryReqVO);
            // 断言
            TradeOrderDO dbOrder = tradeOrderMapper.selectById(1L);
            assertEquals(TradeOrderStatusEnum.DELIVERED.getStatus(), dbOrder.getStatus());
            assertEquals(20L, dbOrder.getLogisticsId());
            assertEquals("200", dbOrder.getLogisticsNo());
            assertNotNull(dbOrder.getDeliveryTime());
            verify(tradeOrderHandler).afterDeliveryOrder(argThat(o -> o.getId().equals(1L)));
        }

        @Test
        public void testDeliveryOrder_statusInvalid() {
            // 准备参数：待支付、已完成、已取消、无效状态
            List<Integer> statuses = Arrays.asList(TradeOrderStatusEnum.UNPAID.getStatus(),
                    TradeOrderStatusEnum.COMPLETED.getStatus(), TradeOrderStatusEnum.CANCELED.getStatus(), 99);
            for (int i = 0; i < statuses.size(); i++) {
                // mock 数据（TradeOrder）
                Long id = i + 1L;
                Integer status = statuses.get(i);
                tradeOrderMapper.insert(randomDeliveryOrder(status).setId(id));
                TradeOrderDeliveryReqVO deliveryReqVO = new TradeOrderDeliveryReqVO().setId(id)
                        .setLogisticsId(20L).setLogisticsNo("200");

                // 调用，并断言异常
                assertServiceException(() -> tradeOrderUpdateService.deliveryOrder(deliveryReqVO),
                        ORDER_DELIVERY_FAIL_STATUS_NOT_UNDELIVERED);
                // 断言：订单未变更
                assertDeliveryOrderUnchanged(id, status);
            }
            // 断言：前置处理、物流公司、消息都未执行
            verifyNoInteractions(tradeOrderHandler, deliveryExpressService, tradeMessageService, socialClientApi);
        }

        @Test
        public void testDeliveryOrder_refundStatusNotNone() {
            // mock 数据（TradeOrder）
            TradeOrderDO order = randomDeliveryOrder(TradeOrderStatusEnum.UNDELIVERED.getStatus())
                    .setRefundStatus(TradeOrderRefundStatusEnum.PART.getStatus());
            tradeOrderMapper.insert(order);
            // 准备参数
            TradeOrderDeliveryReqVO deliveryReqVO = new TradeOrderDeliveryReqVO().setId(1L)
                    .setLogisticsId(20L).setLogisticsNo("200");

            // 调用，并断言异常
            assertServiceException(() -> tradeOrderUpdateService.deliveryOrder(deliveryReqVO),
                    ORDER_DELIVERY_FAIL_REFUND_STATUS_NOT_NONE);
            // 断言
            assertDeliveryOrderUnchanged(1L, TradeOrderStatusEnum.UNDELIVERED.getStatus());
            verifyNoInteractions(tradeOrderHandler, deliveryExpressService, tradeMessageService, socialClientApi);
        }

        @Test // 读取订单后，订单被并发取消
        public void testDeliveryOrder_concurrentCancel() {
            assertDeliveryOrderConcurrentStatusChanged(TradeOrderStatusEnum.UNDELIVERED.getStatus(),
                    TradeOrderStatusEnum.CANCELED.getStatus());
        }

        @Test // 读取订单后，订单被并发收货
        public void testDeliveryOrder_concurrentReceive() {
            assertDeliveryOrderConcurrentStatusChanged(TradeOrderStatusEnum.DELIVERED.getStatus(),
                    TradeOrderStatusEnum.COMPLETED.getStatus());
        }

        private void assertDeliveryOrderConcurrentStatusChanged(Integer status, Integer newStatus) {
            // mock 数据（TradeOrder）
            TradeOrderDO order = randomDeliveryOrder(status);
            tradeOrderMapper.insert(order);
            // 准备参数
            TradeOrderDeliveryReqVO deliveryReqVO = new TradeOrderDeliveryReqVO().setId(1L)
                    .setLogisticsId(20L).setLogisticsNo("200");
            // mock 方法（物流公司）：校验物流公司时，订单状态被其它事务修改并提交
            TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
            transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            when(deliveryExpressService.validateDeliveryExpress(eq(20L))).thenAnswer(invocation -> {
                transactionTemplate.executeWithoutResult(transactionStatus ->
                        tradeOrderMapper.updateById(new TradeOrderDO().setId(1L).setStatus(newStatus)));
                return randomPojo(DeliveryExpressDO.class, o -> o.setId(20L));
            });

            // 调用，并断言异常
            assertServiceException(() -> tradeOrderUpdateService.deliveryOrder(deliveryReqVO),
                    ORDER_DELIVERY_FAIL_STATUS_NOT_UNDELIVERED);
            // 断言：保留并发修改后的状态，物流信息未被覆盖
            assertDeliveryOrderUnchanged(1L, newStatus);
            // 断言：发货后的消息、后置处理都未执行
            verify(tradeMessageService, never()).sendMessageWhenDeliveryOrder(any());
            verify(socialClientApi, never()).sendWxaSubscribeMessage(any());
            verify(tradeOrderHandler, never()).afterDeliveryOrder(any());
        }

        private void assertDeliveryOrderUnchanged(Long id, Integer status) {
            TradeOrderDO dbOrder = tradeOrderMapper.selectById(id);
            assertEquals(status, dbOrder.getStatus());
            assertEquals(10L, dbOrder.getLogisticsId());
            assertEquals("100", dbOrder.getLogisticsNo());
            assertEquals(buildTime(2023, 2, 10), dbOrder.getDeliveryTime());
        }

        private TradeOrderDO randomDeliveryOrder(Integer status) {
            return randomPojo(TradeOrderDO.class, o -> {
                o.setId(1L).setStatus(status);
                o.setLogisticsId(10L).setLogisticsNo("100").setDeliveryTime(buildTime(2023, 2, 10));
                o.setRefundStatus(TradeOrderRefundStatusEnum.NONE.getStatus());
                o.setDeliveryType(DeliveryTypeEnum.EXPRESS.getType());
            });
        }

        @Test
        public void testReceiveOrder() {
            // mock 数据（TradeOrder）
            TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> {
                o.setId(1L).setUserId(10L).setStatus(TradeOrderStatusEnum.DELIVERED.getStatus());
                o.setReceiveTime(null);
            });
            tradeOrderMapper.insert(order);
            // 准备参数
            Long id = 1L;
            Long userId = 10L;

            // 调用
            tradeOrderUpdateService.receiveOrderByMember(userId, id);
            // 断言
            TradeOrderDO dbOrder = tradeOrderMapper.selectById(1L);
            assertEquals(dbOrder.getStatus(), TradeOrderStatusEnum.COMPLETED.getStatus());
            assertNotNull(dbOrder.getReceiveTime());
            verify(tradeOrderHandler).afterReceiveOrder(argThat(o -> o.getId().equals(id)));
        }

        @Test
        public void testReceiveOrderByMember_otherUser() {
            // mock 数据（别人的已发货订单）
            TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> {
                o.setId(1L).setUserId(10L).setStatus(TradeOrderStatusEnum.DELIVERED.getStatus());
                o.setReceiveTime(null);
            });
            tradeOrderMapper.insert(order);

            // 调用，并断言异常
            assertServiceException(() -> tradeOrderUpdateService.receiveOrderByMember(20L, 1L), ORDER_NOT_FOUND);
            // 断言：订单没有被收货
            TradeOrderDO dbOrder = tradeOrderMapper.selectById(1L);
            assertEquals(TradeOrderStatusEnum.DELIVERED.getStatus(), dbOrder.getStatus());
            assertNull(dbOrder.getReceiveTime());
            verify(tradeOrderHandler, never()).afterReceiveOrder(any());
        }

        @Test
        public void testCancelOrderByMember_otherUser() {
            // mock 数据（别人的待支付订单）
            TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> {
                o.setId(1L).setUserId(10L).setStatus(TradeOrderStatusEnum.UNPAID.getStatus());
            });
            tradeOrderMapper.insert(order);

            // 调用，并断言异常
            assertServiceException(() -> tradeOrderUpdateService.cancelOrderByMember(20L, 1L), ORDER_NOT_FOUND);
            // 断言：订单没有被取消，也没有查询支付单
            assertEquals(TradeOrderStatusEnum.UNPAID.getStatus(), tradeOrderMapper.selectById(1L).getStatus());
            verify(payOrderApi, never()).getOrder(any());
            verify(tradeOrderHandler, never()).afterCancelOrder(any(), any());
        }

    }

    /**
     * 重点覆盖 {@link TradeOrderUpdateServiceImpl#updateOrderPaid(Long, Long)}：回调传入的支付单编号，
     * 必须等于订单绑定的支付单编号，避免其它支付应用中，相同商户订单编号、金额的支付单被用于串单
     */
    @Nested
    class MockitoTest extends BaseMockitoUnitTest {

        /**
         * 订单编号
         */
        private static final long ORDER_ID = 1L;
        /**
         * 下单用户编号
         */
        private static final long ORDER_USER_ID = 10L;
        /**
         * 订单项编号
         */
        private static final long ORDER_ITEM_ID = 50L;
        /**
         * 订单绑定的支付单编号
         */
        private static final long PAY_ORDER_ID = 100L;
        /**
         * 其它支付单编号，例如说其它支付应用中，相同商户订单编号、金额的支付单
         */
        private static final long OTHER_PAY_ORDER_ID = 200L;
        /**
         * 订单支付金额，单位：分
         */
        private static final int ORDER_PAY_PRICE = 500;
        /**
         * 支付渠道编码
         */
        private static final String PAY_CHANNEL_CODE = "wx_lite";

        @InjectMocks
        private TradeOrderUpdateServiceImpl tradeOrderUpdateService;

        @Mock
        private TradeOrderMapper tradeOrderMapper;
        @Mock
        private TradeOrderItemMapper tradeOrderItemMapper;
        @Mock
        private TradeOrderHandler tradeOrderHandler;
        @Mock
        private PayOrderApi payOrderApi;

        /**
         * 订单日志工具类的静态 Mock
         */
        private MockedStatic<TradeOrderLogUtils> tradeOrderLogUtilsMockedStatic;

        @BeforeEach
        public void setUp() {
            ReflectionTestUtils.setField(tradeOrderUpdateService, "tradeOrderHandlers",
                    Collections.singletonList(tradeOrderHandler));
            // mock 订单操作日志的上下文，用于断言是否记录日志
            tradeOrderLogUtilsMockedStatic = mockStatic(TradeOrderLogUtils.class);
        }

        @AfterEach
        public void tearDown() {
            tradeOrderLogUtilsMockedStatic.close();
        }

        @ParameterizedTest
        @NullSource // 绑定的支付单编号尚未回写
        @ValueSource(longs = PAY_ORDER_ID) // 绑定的是其它支付单
        public void testUpdateOrderPaid_unpaidBindingMismatch(Long boundPayOrderId) {
            // mock 数据：未支付的订单
            mockOrder(TradeOrderStatusEnum.UNPAID, false, boundPayOrderId);

            // 调用，并断言异常：在查询支付单前失败
            assertServiceException(() -> tradeOrderUpdateService.updateOrderPaid(ORDER_ID, OTHER_PAY_ORDER_ID),
                    ORDER_UPDATE_PAID_FAIL_PAY_ORDER_ID_ERROR);
            // 断言
            assertNoSideEffect();
        }

        @Test
        public void testUpdateOrderPaid_success() {
            // mock 数据：未支付的订单，绑定的支付单与回调一致
            TradeOrderDO order = mockOrder(TradeOrderStatusEnum.UNPAID, false, PAY_ORDER_ID);
            List<TradeOrderItemDO> orderItems = Collections.singletonList(new TradeOrderItemDO().setId(ORDER_ITEM_ID));
            // mock 方法
            when(payOrderApi.getOrder(PAY_ORDER_ID)).thenReturn(buildPayOrder());
            when(tradeOrderMapper.updateByIdAndStatus(eq(ORDER_ID), eq(TradeOrderStatusEnum.UNPAID.getStatus()),
                    argThat(update -> Objects.equals(update.getStatus(), TradeOrderStatusEnum.UNDELIVERED.getStatus())
                            && Boolean.TRUE.equals(update.getPayStatus()) && update.getPayTime() != null
                            && Objects.equals(update.getPayChannelCode(), PAY_CHANNEL_CODE)))).thenReturn(1);
            when(tradeOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(orderItems);

            // 调用
            tradeOrderUpdateService.updateOrderPaid(ORDER_ID, PAY_ORDER_ID);
            // 断言：执行后置处理；记录订单日志
            verify(tradeOrderHandler).afterPayOrder(order, orderItems);
            tradeOrderLogUtilsMockedStatic.verify(() -> TradeOrderLogUtils.setOrderInfo(ORDER_ID,
                    TradeOrderStatusEnum.UNPAID.getStatus(), TradeOrderStatusEnum.UNDELIVERED.getStatus()));
            tradeOrderLogUtilsMockedStatic.verify(() -> TradeOrderLogUtils.setUserInfo(ORDER_USER_ID,
                    UserTypeEnum.MEMBER.getValue()));
        }

        @Test
        public void testUpdateOrderPaid_paidDuplicate() {
            // mock 数据：已支付的订单
            mockOrder(TradeOrderStatusEnum.UNDELIVERED, true, PAY_ORDER_ID);

            // 调用：重复回调，直接返回
            tradeOrderUpdateService.updateOrderPaid(ORDER_ID, PAY_ORDER_ID);
            // 断言
            assertNoSideEffect();
        }

        @Test
        public void testUpdateOrderPaid_paidBindingMismatch() {
            // mock 数据：已支付的订单
            mockOrder(TradeOrderStatusEnum.UNDELIVERED, true, PAY_ORDER_ID);

            // 调用，并断言异常
            assertServiceException(() -> tradeOrderUpdateService.updateOrderPaid(ORDER_ID, OTHER_PAY_ORDER_ID),
                    ORDER_UPDATE_PAID_FAIL_PAY_ORDER_ID_ERROR);
            // 断言
            assertNoSideEffect();
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("cn.iocoder.yudao.module.trade.service.order.TradeOrderUpdateServiceTest#invalidPayOrders")
        public void testUpdateOrderPaid_payOrderInvalid(String name, UnaryOperator<PayOrderRespDTO> payOrderModifier,
                                                        ErrorCode errorCode) {
            // mock 数据：未支付的订单，绑定的支付单与回调一致
            mockOrder(TradeOrderStatusEnum.UNPAID, false, PAY_ORDER_ID);
            // mock 方法
            when(payOrderApi.getOrder(PAY_ORDER_ID)).thenReturn(payOrderModifier.apply(buildPayOrder()));

            // 调用，并断言异常：绑定一致时，原有的支付单校验仍然执行
            assertServiceException(() -> tradeOrderUpdateService.updateOrderPaid(ORDER_ID, PAY_ORDER_ID), errorCode);
            verify(tradeOrderMapper).selectById(ORDER_ID);
            verifyNoMoreInteractions(tradeOrderMapper);
            verifyNoInteractions(tradeOrderItemMapper, tradeOrderHandler);
            tradeOrderLogUtilsMockedStatic.verifyNoInteractions();
        }

        private TradeOrderDO mockOrder(TradeOrderStatusEnum status, boolean payStatus, Long payOrderId) {
            TradeOrderDO order = new TradeOrderDO().setId(ORDER_ID).setUserId(ORDER_USER_ID)
                    .setStatus(status.getStatus()).setPayStatus(payStatus).setPayOrderId(payOrderId)
                    .setPayPrice(ORDER_PAY_PRICE);
            when(tradeOrderMapper.selectById(ORDER_ID)).thenReturn(order);
            return order;
        }

        private PayOrderRespDTO buildPayOrder() {
            return new PayOrderRespDTO().setId(PAY_ORDER_ID).setStatus(PayOrderStatusEnum.SUCCESS.getStatus())
                    .setPrice(ORDER_PAY_PRICE).setMerchantOrderId(String.valueOf(ORDER_ID)).setChannelCode(PAY_CHANNEL_CODE);
        }

        /**
         * 断言：只查询了订单，没有查询支付单、更新订单、执行后置处理或记录日志
         */
        private void assertNoSideEffect() {
            verify(tradeOrderMapper).selectById(ORDER_ID);
            verifyNoMoreInteractions(tradeOrderMapper);
            verifyNoInteractions(payOrderApi, tradeOrderItemMapper, tradeOrderHandler);
            tradeOrderLogUtilsMockedStatic.verifyNoInteractions();
        }

    }

    private static Stream<Arguments> invalidPayOrders() {
        return Stream.of(
                Arguments.of("支付单不存在", (UnaryOperator<PayOrderRespDTO>) payOrder -> null, ORDER_NOT_FOUND),
                Arguments.of("支付单未支付", (UnaryOperator<PayOrderRespDTO>) payOrder -> payOrder
                        .setStatus(PayOrderStatusEnum.WAITING.getStatus()), ORDER_UPDATE_PAID_FAIL_PAY_ORDER_STATUS_NOT_SUCCESS),
                Arguments.of("支付金额不一致", (UnaryOperator<PayOrderRespDTO>) payOrder -> payOrder
                        .setPrice(MockitoTest.ORDER_PAY_PRICE - 1), ORDER_UPDATE_PAID_FAIL_PAY_PRICE_NOT_MATCH),
                Arguments.of("商户订单编号不一致", (UnaryOperator<PayOrderRespDTO>) payOrder -> payOrder
                        .setMerchantOrderId(String.valueOf(MockitoTest.ORDER_ID + 1)), ORDER_UPDATE_PAID_FAIL_PAY_ORDER_ID_ERROR));
    }

}
