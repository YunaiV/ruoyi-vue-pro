package cn.iocoder.yudao.module.trade.service.aftersale;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.module.pay.api.refund.PayRefundApi;
import cn.iocoder.yudao.module.pay.api.refund.dto.PayRefundRespDTO;
import cn.iocoder.yudao.module.pay.enums.refund.PayRefundStatusEnum;
import cn.iocoder.yudao.module.promotion.api.combination.CombinationRecordApi;
import cn.iocoder.yudao.module.trade.controller.admin.aftersale.vo.AfterSalePageReqVO;
import cn.iocoder.yudao.module.trade.controller.app.aftersale.vo.AppAfterSaleCreateReqVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.aftersale.AfterSaleDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.aftersale.AfterSaleLogDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderItemDO;
import cn.iocoder.yudao.module.trade.dal.mysql.aftersale.AfterSaleLogMapper;
import cn.iocoder.yudao.module.trade.dal.mysql.aftersale.AfterSaleMapper;
import cn.iocoder.yudao.module.trade.dal.redis.no.TradeNoRedisDAO;
import cn.iocoder.yudao.module.trade.enums.aftersale.AfterSaleOperateTypeEnum;
import cn.iocoder.yudao.module.trade.enums.aftersale.AfterSaleStatusEnum;
import cn.iocoder.yudao.module.trade.enums.aftersale.AfterSaleTypeEnum;
import cn.iocoder.yudao.module.trade.enums.aftersale.AfterSaleWayEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderItemAfterSaleStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderStatusEnum;
import cn.iocoder.yudao.module.trade.enums.order.TradeOrderTypeEnum;
import cn.iocoder.yudao.module.trade.framework.aftersale.config.AfterSaleLogConfiguration;
import cn.iocoder.yudao.module.trade.framework.aftersale.core.utils.AfterSaleLogUtils;
import cn.iocoder.yudao.module.trade.framework.order.config.TradeOrderProperties;
import cn.iocoder.yudao.module.trade.service.delivery.DeliveryExpressService;
import cn.iocoder.yudao.module.trade.service.order.TradeOrderQueryService;
import cn.iocoder.yudao.module.trade.service.order.TradeOrderUpdateService;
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
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.*;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AfterSaleService} 的单元测试
 *
 * @author 芋道源码
 */
public class AfterSaleServiceTest {

    @Nested
    @Import({AfterSaleServiceImpl.class, TradeNoRedisDAO.class,
            // 售后日志切面：创建售后后，由切面写入售后日志
            AfterSaleLogServiceImpl.class, AfterSaleLogConfiguration.class, AopAutoConfiguration.class})
    class DbAndRedisTest extends BaseDbAndRedisUnitTest {

        @Resource
        private AfterSaleServiceImpl tradeAfterSaleService;

        @Resource
        private AfterSaleMapper tradeAfterSaleMapper;
        @Resource
        private AfterSaleLogMapper tradeAfterSaleLogMapper;

        @MockitoBean
        private TradeOrderUpdateService tradeOrderUpdateService;
        @MockitoBean
        private TradeOrderQueryService tradeOrderQueryService;
        @MockitoBean
        private DeliveryExpressService deliveryExpressService;

        @MockitoBean
        private PayRefundApi payRefundApi;
        @MockitoBean
        private CombinationRecordApi combinationRecordApi;

        @MockitoBean
        private TradeOrderProperties tradeOrderProperties;

        @AfterEach
        public void tearDown() {
            RequestContextHolder.resetRequestAttributes();
        }

        @Test
        public void testCreateAfterSale() {
            // 准备参数
            Long userId = 1024L;
            AppAfterSaleCreateReqVO createReqVO = new AppAfterSaleCreateReqVO()
                    .setOrderItemId(1L).setRefundPrice(100).setWay(AfterSaleWayEnum.RETURN_AND_REFUND.getWay())
                    .setApplyReason("退钱").setApplyDescription("快退")
                    .setApplyPicUrls(asList("https://www.baidu.com/1.png", "https://www.baidu.com/2.png"));
            // mock 请求（会员登录）
            MockHttpServletRequest request = new MockHttpServletRequest();
            WebFrameworkUtils.setLoginUserId(request, userId);
            WebFrameworkUtils.setLoginUserType(request, UserTypeEnum.MEMBER.getValue());
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            // mock 方法（交易订单项）
            TradeOrderItemDO orderItem = randomPojo(TradeOrderItemDO.class, o -> {
                o.setId(1L).setOrderId(111L).setUserId(userId).setPayPrice(200);
                o.setAfterSaleStatus(TradeOrderItemAfterSaleStatusEnum.NONE.getStatus());
            });
            when(tradeOrderQueryService.getOrderItem(eq(1024L), eq(1L)))
                    .thenReturn(orderItem);
            // mock 方法（交易订单）
            TradeOrderDO order = randomPojo(TradeOrderDO.class, o -> o.setId(111L).setUserId(userId)
                    .setType(TradeOrderTypeEnum.NORMAL.getType()).setStatus(TradeOrderStatusEnum.DELIVERED.getStatus())
                    .setNo("202211301234"));
            when(tradeOrderQueryService.getOrder(eq(1024L), eq(111L))).thenReturn(order);

            // 调用
            Long afterSaleId = tradeAfterSaleService.createAfterSale(userId, createReqVO);
            // 断言（TradeAfterSaleDO）
            AfterSaleDO afterSale = tradeAfterSaleMapper.selectById(afterSaleId);
            // 售后编号为「r + 申请时间（yyyyMMddHHmmss）+ 当秒序号」
            assertTrue(afterSale.getNo().matches("r\\d{15,}"), afterSale.getNo());
            assertDoesNotThrow(() -> LocalDateTime.parse(afterSale.getNo().substring(1, 15),
                    DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
            assertEquals(afterSale.getStatus(), AfterSaleStatusEnum.APPLY.getStatus());
            assertEquals(afterSale.getType(), AfterSaleTypeEnum.IN_SALE.getType());
            assertPojoEquals(afterSale, createReqVO);
            assertEquals(afterSale.getUserId(), 1024L);
            assertPojoEquals(afterSale, orderItem, "id", "creator", "createTime", "updater", "updateTime");
            assertEquals(afterSale.getOrderNo(), "202211301234");
            assertNull(afterSale.getPayRefundId());
            assertNull(afterSale.getRefundTime());
            assertNull(afterSale.getLogisticsId());
            assertNull(afterSale.getLogisticsNo());
            assertNull(afterSale.getDeliveryTime());
            assertNull(afterSale.getReceiveReason());
            // 断言（交易订单项更新为售后中）
            verify(tradeOrderUpdateService).updateOrderItemWhenAfterSaleCreate(eq(1L), eq(afterSaleId));
            // 断言（TradeAfterSaleLogDO）
            List<AfterSaleLogDO> afterSaleLogs = tradeAfterSaleLogMapper.selectList();
            assertEquals(1, afterSaleLogs.size());
            AfterSaleLogDO afterSaleLog = afterSaleLogs.get(0);
            assertEquals(afterSaleLog.getUserId(), userId);
            assertEquals(afterSaleLog.getUserType(), UserTypeEnum.MEMBER.getValue());
            assertEquals(afterSaleLog.getAfterSaleId(), afterSaleId);
            assertNull(afterSaleLog.getBeforeStatus());
            assertEquals(afterSaleLog.getAfterStatus(), AfterSaleStatusEnum.APPLY.getStatus());
            assertEquals(afterSaleLog.getOperateType(), AfterSaleOperateTypeEnum.MEMBER_CREATE.getType());
            assertEquals(afterSaleLog.getContent(), AfterSaleOperateTypeEnum.MEMBER_CREATE.getContent());
        }

        @Test
        public void testGetAfterSalePage() {
            // mock 数据
            AfterSaleDO dbAfterSale = randomPojo(AfterSaleDO.class, o -> { // 等会查询到
                o.setId(null);
                o.setUserId(1024L);
                o.setNo("202211190847450020500077");
                o.setStatus(AfterSaleStatusEnum.APPLY.getStatus());
                o.setWay(AfterSaleWayEnum.RETURN_AND_REFUND.getWay());
                o.setType(AfterSaleTypeEnum.IN_SALE.getType());
                o.setOrderNo("202211190847450020500011");
                o.setSpuName("芋艿");
                o.setCreateTime(buildTime(2022, 1, 15));
            });
            tradeAfterSaleMapper.insert(dbAfterSale);
            // 测试 userId 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setUserId(2048L)));
            // 测试 no 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setNo("202211190847450020500066")));
            // 测试 status 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setStatus(AfterSaleStatusEnum.SELLER_REFUSE.getStatus())));
            // 测试 way 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setWay(AfterSaleWayEnum.REFUND.getWay())));
            // 测试 type 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setType(AfterSaleTypeEnum.AFTER_SALE.getType())));
            // 测试 orderNo 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setOrderNo("202211190847450020500022")));
            // 测试 spuName 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setSpuName("土豆")));
            // 测试 createTime 不匹配
            tradeAfterSaleMapper.insert(cloneIgnoreId(dbAfterSale, o -> o.setCreateTime(buildTime(2022, 1, 20))));
            // 准备参数
            AfterSalePageReqVO reqVO = new AfterSalePageReqVO();
            reqVO.setUserId(1024L);
            reqVO.setNo("20221119084745002050007");
            reqVO.setStatus(AfterSaleStatusEnum.APPLY.getStatus());
            reqVO.setWay(AfterSaleWayEnum.RETURN_AND_REFUND.getWay());
            reqVO.setType(AfterSaleTypeEnum.IN_SALE.getType());
            reqVO.setOrderNo("20221119084745002050001");
            reqVO.setSpuName("芋");
            reqVO.setCreateTime(new LocalDateTime[]{buildTime(2022, 1, 1), buildTime(2022, 1, 16)});

            // 调用
            PageResult<AfterSaleDO> pageResult = tradeAfterSaleService.getAfterSalePage(reqVO);
            // 断言
            assertEquals(1, pageResult.getTotal());
            assertEquals(1, pageResult.getList().size());
            assertPojoEquals(dbAfterSale, pageResult.getList().get(0));
        }

    }

    /**
     * 重点覆盖 {@link AfterSaleServiceImpl#updateAfterSaleRefunded(Long, Long, Long)}：回调传入的退款单编号，
     * 必须等于售后单绑定的退款单编号，避免其它支付应用、或重新退款前的退款单被用于更新状态
     */
    @Nested
    class MockitoTest extends BaseMockitoUnitTest {

        /**
         * 售后订单编号
         */
        private static final long AFTER_SALE_ID = 5L;
        /**
         * 订单编号
         */
        private static final long ORDER_ID = 1L;
        /**
         * 订单项编号
         */
        private static final long ORDER_ITEM_ID = 50L;
        /**
         * 售后单绑定的退款单编号
         */
        private static final long PAY_REFUND_ID = 500L;
        /**
         * 其它退款单编号，例如说其它支付应用中，相同商户退款编号、金额的退款单
         */
        private static final long OTHER_PAY_REFUND_ID = 600L;
        /**
         * 退款金额，单位：分
         */
        private static final int REFUND_PRICE = 300;

        @InjectMocks
        private AfterSaleServiceImpl afterSaleService;

        @Mock
        private AfterSaleMapper tradeAfterSaleMapper;
        @Mock
        private PayRefundApi payRefundApi;
        @Mock
        private TradeOrderUpdateService tradeOrderUpdateService;

        /**
         * 售后日志工具类的静态 Mock
         */
        private MockedStatic<AfterSaleLogUtils> afterSaleLogUtilsMockedStatic;

        @BeforeEach
        public void setUp() {
            // mock 售后操作日志的上下文，用于断言是否记录日志
            afterSaleLogUtilsMockedStatic = mockStatic(AfterSaleLogUtils.class);
        }

        @AfterEach
        public void tearDown() {
            afterSaleLogUtilsMockedStatic.close();
        }

        @ParameterizedTest
        @NullSource // 绑定的退款单编号尚未回写
        @ValueSource(longs = PAY_REFUND_ID) // 绑定的是其它退款单
        public void testUpdateAfterSaleRefunded_bindingMismatch(Long boundPayRefundId) {
            // mock 数据：待退款的售后单
            mockAfterSale(AfterSaleStatusEnum.WAIT_REFUND, boundPayRefundId);

            // 调用，并断言异常：在查询退款单前失败
            assertServiceException(() -> afterSaleService.updateAfterSaleRefunded(AFTER_SALE_ID, ORDER_ID, OTHER_PAY_REFUND_ID),
                    AFTER_SALE_REFUND_FAIL_REFUND_ORDER_ID_ERROR);
            // 断言
            assertNoSideEffect();
        }

        @Test
        public void testUpdateAfterSaleRefunded_refundSuccess() {
            // mock 数据：待退款的售后单，绑定的退款单与回调一致
            mockAfterSale(AfterSaleStatusEnum.WAIT_REFUND, PAY_REFUND_ID);
            // mock 方法
            when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(buildPayRefund());
            when(tradeAfterSaleMapper.updateByIdAndStatus(eq(AFTER_SALE_ID), eq(AfterSaleStatusEnum.WAIT_REFUND.getStatus()),
                    argThat(update -> Objects.equals(update.getStatus(), AfterSaleStatusEnum.COMPLETE.getStatus())
                            && update.getRefundTime() != null))).thenReturn(1);

            // 调用
            afterSaleService.updateAfterSaleRefunded(AFTER_SALE_ID, ORDER_ID, PAY_REFUND_ID);
            // 断言：更新订单项的售后状态；记录售后日志
            verify(tradeOrderUpdateService).updateOrderItemWhenAfterSaleSuccess(ORDER_ITEM_ID, REFUND_PRICE);
            afterSaleLogUtilsMockedStatic.verify(() -> AfterSaleLogUtils.setAfterSaleInfo(AFTER_SALE_ID,
                    AfterSaleStatusEnum.WAIT_REFUND.getStatus(), AfterSaleStatusEnum.COMPLETE.getStatus()));
        }

        @Test
        public void testUpdateAfterSaleRefunded_refundFailure() {
            // mock 数据：待退款的售后单，绑定的退款单与回调一致
            mockAfterSale(AfterSaleStatusEnum.WAIT_REFUND, PAY_REFUND_ID);
            // mock 方法
            when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(buildPayRefund()
                    .setStatus(PayRefundStatusEnum.FAILURE.getStatus()));

            // 调用
            afterSaleService.updateAfterSaleRefunded(AFTER_SALE_ID, ORDER_ID, PAY_REFUND_ID);
            // 断言：售后单状态不变，只记录退款失败日志
            verify(tradeAfterSaleMapper).selectById(AFTER_SALE_ID);
            verifyNoMoreInteractions(tradeAfterSaleMapper);
            verifyNoInteractions(tradeOrderUpdateService);
            afterSaleLogUtilsMockedStatic.verify(() -> AfterSaleLogUtils.setAfterSaleOperateType(
                    AfterSaleOperateTypeEnum.SYSTEM_REFUND_FAIL));
            afterSaleLogUtilsMockedStatic.verify(() -> AfterSaleLogUtils.setAfterSaleInfo(AFTER_SALE_ID,
                    AfterSaleStatusEnum.WAIT_REFUND.getStatus(), AfterSaleStatusEnum.WAIT_REFUND.getStatus()));
        }

        @Test
        public void testUpdateAfterSaleRefunded_completedRepeat() {
            // mock 数据：已完成的售后单，绑定的退款单与回调一致
            mockAfterSale(AfterSaleStatusEnum.COMPLETE, PAY_REFUND_ID);

            // 调用，并断言异常：重复回调仍是原有的状态错误
            assertServiceException(() -> afterSaleService.updateAfterSaleRefunded(AFTER_SALE_ID, ORDER_ID, PAY_REFUND_ID),
                    AFTER_SALE_REFUND_FAIL_STATUS_NOT_WAIT_REFUND);
            // 断言
            assertNoSideEffect();
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("cn.iocoder.yudao.module.trade.service.aftersale.AfterSaleServiceTest#invalidPayRefunds")
        public void testUpdateAfterSaleRefunded_payRefundInvalid(String name, UnaryOperator<PayRefundRespDTO> payRefundModifier,
                                                                 ErrorCode errorCode) {
            // mock 数据：待退款的售后单，绑定的退款单与回调一致
            mockAfterSale(AfterSaleStatusEnum.WAIT_REFUND, PAY_REFUND_ID);
            // mock 方法
            when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(payRefundModifier.apply(buildPayRefund()));

            // 调用，并断言异常：绑定一致时，原有的退款单校验仍然执行
            assertServiceException(() -> afterSaleService.updateAfterSaleRefunded(AFTER_SALE_ID, ORDER_ID, PAY_REFUND_ID),
                    errorCode);
            verify(tradeAfterSaleMapper).selectById(AFTER_SALE_ID);
            verifyNoMoreInteractions(tradeAfterSaleMapper);
            verifyNoInteractions(tradeOrderUpdateService);
            afterSaleLogUtilsMockedStatic.verifyNoInteractions();
        }

        private void mockAfterSale(AfterSaleStatusEnum status, Long payRefundId) {
            AfterSaleDO afterSale = new AfterSaleDO().setId(AFTER_SALE_ID).setStatus(status.getStatus())
                    .setOrderId(ORDER_ID).setOrderItemId(ORDER_ITEM_ID)
                    .setPayRefundId(payRefundId).setRefundPrice(REFUND_PRICE);
            when(tradeAfterSaleMapper.selectById(AFTER_SALE_ID)).thenReturn(afterSale);
        }

        private PayRefundRespDTO buildPayRefund() {
            return new PayRefundRespDTO().setId(PAY_REFUND_ID).setStatus(PayRefundStatusEnum.SUCCESS.getStatus())
                    .setRefundPrice(REFUND_PRICE).setMerchantRefundId(String.valueOf(AFTER_SALE_ID));
        }

        /**
         * 断言：只查询了售后单，没有查询退款单、更新售后单、更新订单项或记录日志
         */
        private void assertNoSideEffect() {
            verify(tradeAfterSaleMapper).selectById(AFTER_SALE_ID);
            verifyNoMoreInteractions(tradeAfterSaleMapper);
            verifyNoInteractions(payRefundApi, tradeOrderUpdateService);
            afterSaleLogUtilsMockedStatic.verifyNoInteractions();
        }

    }

    private static Stream<Arguments> invalidPayRefunds() {
        return Stream.of(
                Arguments.of("退款单不存在", (UnaryOperator<PayRefundRespDTO>) payRefund -> null,
                        AFTER_SALE_REFUND_FAIL_REFUND_NOT_FOUND),
                Arguments.of("退款单无退款结果", (UnaryOperator<PayRefundRespDTO>) payRefund -> payRefund
                        .setStatus(PayRefundStatusEnum.WAITING.getStatus()), AFTER_SALE_REFUND_FAIL_REFUND_NOT_SUCCESS_OR_FAILURE),
                Arguments.of("退款金额不一致", (UnaryOperator<PayRefundRespDTO>) payRefund -> payRefund
                        .setRefundPrice(MockitoTest.REFUND_PRICE - 1), AFTER_SALE_REFUND_FAIL_REFUND_PRICE_NOT_MATCH),
                Arguments.of("商户退款编号不一致", (UnaryOperator<PayRefundRespDTO>) payRefund -> payRefund
                        .setMerchantRefundId(String.valueOf(MockitoTest.AFTER_SALE_ID + 1)), AFTER_SALE_REFUND_FAIL_REFUND_ORDER_ID_ERROR));
    }

}
