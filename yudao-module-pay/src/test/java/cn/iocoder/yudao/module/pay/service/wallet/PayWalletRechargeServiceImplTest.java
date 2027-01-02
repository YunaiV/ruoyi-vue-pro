package cn.iocoder.yudao.module.pay.service.wallet;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.pay.api.refund.PayRefundApi;
import cn.iocoder.yudao.module.pay.api.refund.dto.PayRefundCreateReqDTO;
import cn.iocoder.yudao.module.pay.api.refund.dto.PayRefundRespDTO;
import cn.iocoder.yudao.module.pay.dal.dataobject.order.PayOrderDO;
import cn.iocoder.yudao.module.pay.dal.dataobject.wallet.PayWalletDO;
import cn.iocoder.yudao.module.pay.dal.dataobject.wallet.PayWalletRechargeDO;
import cn.iocoder.yudao.module.pay.dal.mysql.wallet.PayWalletRechargeMapper;
import cn.iocoder.yudao.module.pay.enums.order.PayOrderStatusEnum;
import cn.iocoder.yudao.module.pay.enums.refund.PayRefundStatusEnum;
import cn.iocoder.yudao.module.pay.enums.wallet.PayWalletBizTypeEnum;
import cn.iocoder.yudao.module.pay.framework.pay.config.PayProperties;
import cn.iocoder.yudao.module.pay.service.order.PayOrderService;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.pay.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link PayWalletRechargeServiceImpl} 的单元测试类
 *
 * 重点覆盖 {@link PayWalletRechargeServiceImpl#updateWalletRechargePaid(Long, Long)}：回调传入的支付单编号，
 * 必须等于充值记录绑定的支付单编号，避免其它支付应用中，相同商户订单编号、金额的支付单被用于串单
 *
 * 以及 {@link PayWalletRechargeServiceImpl#updateWalletRechargeRefunded(Long, String, Long)}：回调传入的退款单编号，
 * 必须等于充值记录绑定的退款单编号；已是退款终态的重复回调直接返回；先基于【未退款】状态更新退款字段成功，才操作一次钱包
 *
 * 以及 {@link PayWalletRechargeServiceImpl#refundWalletRecharge(Long, String)}：使用 FOR UPDATE 加锁读取充值记录后，
 * 再校验、冻结余额、创建退款单，避免并发发起时重复冻结余额。注意：行锁、事务回滚的实际效果，需要在真实数据库中验证
 *
 * @author 芋道源码
 */
public class PayWalletRechargeServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 充值记录编号
     */
    private static final long RECHARGE_ID = 41L;
    /**
     * 钱包编号
     */
    private static final long WALLET_ID = 1L;
    /**
     * 充值记录绑定的支付单编号
     */
    private static final long PAY_ORDER_ID = 100L;
    /**
     * 其它支付单编号，例如说其它支付应用中，相同商户订单编号、金额的支付单
     */
    private static final long OTHER_PAY_ORDER_ID = 200L;
    /**
     * 实付金额，单位：分
     */
    private static final int PAY_PRICE = 500;
    /**
     * 到账总金额，包含赠送金额，单位：分
     */
    private static final int TOTAL_PRICE = 600;
    /**
     * 支付渠道编码
     */
    private static final String CHANNEL_CODE = "wx_lite";
    /**
     * 充值记录绑定的退款单编号
     */
    private static final long PAY_REFUND_ID = 300L;
    /**
     * 其它退款单编号
     */
    private static final long OTHER_PAY_REFUND_ID = 400L;
    /**
     * 商户退款单号
     */
    private static final String MERCHANT_REFUND_ID = RECHARGE_ID + "-refund";
    /**
     * 用户编号
     */
    private static final long USER_ID = 10L;
    /**
     * 用户类型
     */
    private static final Integer USER_TYPE = UserTypeEnum.MEMBER.getValue();
    /**
     * 用户 IP
     */
    private static final String USER_IP = "127.0.0.1";
    /**
     * 钱包支付的应用标识
     */
    private static final String WALLET_PAY_APP_KEY = "wallet";

    @InjectMocks
    private PayWalletRechargeServiceImpl walletRechargeService;

    @Mock
    private PayWalletRechargeMapper walletRechargeMapper;
    @Mock
    private PayWalletService payWalletService;
    @Mock
    private PayOrderService payOrderService;
    @Mock
    private PayRefundApi payRefundApi;
    @Mock
    private PayProperties payProperties;

    private MockedStatic<SpringUtil> springUtilMockedStatic;

    @BeforeEach
    public void setUp() {
        // mock getSelf() 使用的 SpringUtil，在正常路径中按需 mock 返回值
        springUtilMockedStatic = mockStatic(SpringUtil.class);
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
    }

    @ParameterizedTest
    @NullSource // 绑定的支付单编号尚未回写
    @ValueSource(longs = PAY_ORDER_ID) // 绑定的是其它支付单
    public void testUpdateWalletRechargePaid_unpaidBindingMismatch(Long boundPayOrderId) {
        // mock 数据：未支付的充值记录
        mockRecharge(false, boundPayOrderId);

        // 调用，并断言异常：在查询支付单前失败
        assertServiceException(() -> walletRechargeService.updateWalletRechargePaid(RECHARGE_ID, OTHER_PAY_ORDER_ID),
                WALLET_RECHARGE_UPDATE_PAID_PAY_ORDER_ID_ERROR);
        // 断言
        assertNoSideEffect();
    }

    @Test
    public void testUpdateWalletRechargePaid_success() {
        // mock 数据：未支付的充值记录，绑定的支付单与回调一致
        PayWalletRechargeDO recharge = mockRecharge(false, PAY_ORDER_ID);
        // mock 方法（支付单）
        when(payOrderService.getOrder(PAY_ORDER_ID)).thenReturn(buildPayOrder());
        // mock 方法（更新支付状态）
        when(walletRechargeMapper.updateByIdAndPayStatus(eq(RECHARGE_ID), eq(false), argThat(update ->
                Boolean.TRUE.equals(update.getPayStatus()) && update.getPayTime() != null
                        && Objects.equals(update.getPayChannelCode(), CHANNEL_CODE)))).thenReturn(1);
        // mock 方法（订阅消息，异步执行，这里只断言被调用）
        PayWalletRechargeServiceImpl self = mock(PayWalletRechargeServiceImpl.class);
        springUtilMockedStatic.when(() -> SpringUtil.getBean(PayWalletRechargeServiceImpl.class)).thenReturn(self);

        // 调用
        walletRechargeService.updateWalletRechargePaid(RECHARGE_ID, PAY_ORDER_ID);
        // 断言：增加钱包余额；发送订阅消息
        verify(payWalletService).addWalletBalance(WALLET_ID, String.valueOf(RECHARGE_ID),
                PayWalletBizTypeEnum.RECHARGE, TOTAL_PRICE);
        verify(self).sendWalletRechargePaidMessage(PAY_ORDER_ID, recharge);
    }

    @Test
    public void testUpdateWalletRechargePaid_paidDuplicate() {
        // mock 数据：已支付的充值记录
        mockRecharge(true, PAY_ORDER_ID);

        // 调用：重复回调，直接返回
        walletRechargeService.updateWalletRechargePaid(RECHARGE_ID, PAY_ORDER_ID);
        // 断言
        assertNoSideEffect();
    }

    @Test
    public void testUpdateWalletRechargePaid_paidBindingMismatch() {
        // mock 数据：已支付的充值记录
        mockRecharge(true, PAY_ORDER_ID);

        // 调用，并断言异常
        assertServiceException(() -> walletRechargeService.updateWalletRechargePaid(RECHARGE_ID, OTHER_PAY_ORDER_ID),
                WALLET_RECHARGE_UPDATE_PAID_PAY_ORDER_ID_ERROR);
        // 断言
        assertNoSideEffect();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPayOrders")
    public void testUpdateWalletRechargePaid_payOrderInvalid(String name, UnaryOperator<PayOrderDO> payOrderModifier,
                                                              ErrorCode errorCode) {
        // mock 数据：未支付的充值记录，绑定的支付单与回调一致
        mockRecharge(false, PAY_ORDER_ID);
        // mock 方法（支付单）
        when(payOrderService.getOrder(PAY_ORDER_ID)).thenReturn(payOrderModifier.apply(buildPayOrder()));

        // 调用，并断言异常：绑定一致时，原有的支付单校验仍然执行
        assertServiceException(() -> walletRechargeService.updateWalletRechargePaid(RECHARGE_ID, PAY_ORDER_ID),
                errorCode);
        verify(walletRechargeMapper).selectById(RECHARGE_ID);
        verifyNoMoreInteractions(walletRechargeMapper);
        verifyNoInteractions(payWalletService);
        springUtilMockedStatic.verifyNoInteractions();
    }

    private static Stream<Arguments> invalidPayOrders() {
        return Stream.of(
                Arguments.of("支付单不存在", (UnaryOperator<PayOrderDO>) payOrder -> null,
                        PAY_ORDER_NOT_FOUND),
                Arguments.of("支付单未支付", (UnaryOperator<PayOrderDO>) payOrder -> payOrder
                        .setStatus(PayOrderStatusEnum.WAITING.getStatus()), WALLET_RECHARGE_UPDATE_PAID_PAY_ORDER_STATUS_NOT_SUCCESS),
                Arguments.of("支付金额不一致", (UnaryOperator<PayOrderDO>) payOrder -> payOrder
                        .setPrice(PAY_PRICE - 1), WALLET_RECHARGE_UPDATE_PAID_PAY_PRICE_NOT_MATCH),
                Arguments.of("商户订单编号不一致", (UnaryOperator<PayOrderDO>) payOrder -> payOrder
                        .setMerchantOrderId(String.valueOf(RECHARGE_ID + 1)), WALLET_RECHARGE_UPDATE_PAID_PAY_ORDER_ID_ERROR));
    }

    @Test
    public void testRefundWalletRecharge_success() {
        // mock 方法：已支付、未退款的充值记录；钱包余额刚好足够
        mockRefundableRecharge(true, null);
        when(payWalletService.getWallet(WALLET_ID)).thenReturn(buildWallet(TOTAL_PRICE));
        // mock 方法（创建退款单）
        when(payProperties.getWalletPayAppKey()).thenReturn(WALLET_PAY_APP_KEY);
        when(payRefundApi.createRefund(argThat(reqDTO -> Objects.equals(reqDTO.getAppKey(), WALLET_PAY_APP_KEY)
                && Objects.equals(reqDTO.getUserIp(), USER_IP)
                && Objects.equals(reqDTO.getUserId(), USER_ID) && Objects.equals(reqDTO.getUserType(), USER_TYPE)
                && Objects.equals(reqDTO.getMerchantOrderId(), String.valueOf(RECHARGE_ID))
                && Objects.equals(reqDTO.getMerchantRefundId(), MERCHANT_REFUND_ID)
                && Objects.equals(reqDTO.getPrice(), PAY_PRICE)))).thenReturn(PAY_REFUND_ID);

        // 调用
        walletRechargeService.refundWalletRecharge(RECHARGE_ID, USER_IP);
        // 断言：加锁读取充值记录 -> 校验钱包 -> 冻结余额 -> 创建退款单 -> 回写退款单编号、未退款状态
        InOrder inOrder = inOrder(walletRechargeMapper, payWalletService, payRefundApi);
        inOrder.verify(walletRechargeMapper).selectOneForUpdate(any(SFunction.class), eq(RECHARGE_ID));
        inOrder.verify(payWalletService).getWallet(WALLET_ID);
        inOrder.verify(payWalletService).freezePrice(WALLET_ID, TOTAL_PRICE);
        inOrder.verify(payRefundApi).createRefund(any(PayRefundCreateReqDTO.class));
        inOrder.verify(walletRechargeMapper).updateById(argThat((PayWalletRechargeDO update) ->
                Objects.equals(update.getId(), RECHARGE_ID) && Objects.equals(update.getPayRefundId(), PAY_REFUND_ID)
                        && Objects.equals(update.getRefundStatus(), PayRefundStatusEnum.WAITING.getStatus())));
        // 断言：没有使用普通（不加锁）的查询，也没有其它调用
        verify(walletRechargeMapper, never()).selectById(any(Serializable.class));
        verifyNoMoreInteractions(walletRechargeMapper, payWalletService, payRefundApi);
    }

    @Test
    public void testRefundWalletRecharge_refunded() {
        // mock 数据：已绑定退款单的充值记录，例如说并发发起时，前一个请求已提交
        mockRefundableRecharge(true, PAY_REFUND_ID);

        // 调用，并断言异常
        assertServiceException(() -> walletRechargeService.refundWalletRecharge(RECHARGE_ID, USER_IP),
                WALLET_RECHARGE_REFUND_FAIL_REFUNDED);
        // 断言
        assertNoRefundWalletRechargeSideEffect();
    }

    @Test
    public void testRefundWalletRecharge_notPaid() {
        // mock 数据：未支付的充值记录
        mockRefundableRecharge(false, null);

        // 调用，并断言异常
        assertServiceException(() -> walletRechargeService.refundWalletRecharge(RECHARGE_ID, USER_IP),
                WALLET_RECHARGE_REFUND_FAIL_NOT_PAID);
        // 断言
        assertNoRefundWalletRechargeSideEffect();
    }

    @Test
    public void testRefundWalletRecharge_notFound() {
        // 调用，并断言异常（充值记录不存在），并断言异常
        assertServiceException(() -> walletRechargeService.refundWalletRecharge(RECHARGE_ID, USER_IP),
                WALLET_RECHARGE_NOT_FOUND);
        // 断言
        assertNoRefundWalletRechargeSideEffect();
    }

    @Test
    public void testRefundWalletRecharge_walletNotFound() {
        // mock 方法：已支付、未退款的充值记录；钱包不存在
        mockRefundableRecharge(true, null);
        when(payWalletService.getWallet(WALLET_ID)).thenReturn(null);

        // 调用，并断言异常
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> walletRechargeService.refundWalletRecharge(RECHARGE_ID, USER_IP));
        // 断言：提示中带充值记录的钱包编号
        assertEquals("用户钱包(" + WALLET_ID + ") 不存在", ex.getMessage());
        // 断言：不冻结余额、不创建退款单、不回写充值记录
        verify(walletRechargeMapper).selectOneForUpdate(any(SFunction.class), eq(RECHARGE_ID));
        verifyNoMoreInteractions(walletRechargeMapper);
        verify(payWalletService).getWallet(WALLET_ID);
        verifyNoMoreInteractions(payWalletService);
        verifyNoInteractions(payRefundApi);
    }

    @Test
    public void testRefundWalletRecharge_balanceNotEnough() {
        // mock 方法：已支付、未退款的充值记录；钱包余额不足
        mockRefundableRecharge(true, null);
        when(payWalletService.getWallet(WALLET_ID)).thenReturn(buildWallet(TOTAL_PRICE - 1));

        // 调用，并断言异常
        assertServiceException(() -> walletRechargeService.refundWalletRecharge(RECHARGE_ID, USER_IP),
                WALLET_RECHARGE_REFUND_BALANCE_NOT_ENOUGH);
        // 断言：不冻结余额、不创建退款单、不回写充值记录
        verify(walletRechargeMapper).selectOneForUpdate(any(SFunction.class), eq(RECHARGE_ID));
        verifyNoMoreInteractions(walletRechargeMapper);
        verify(payWalletService).getWallet(WALLET_ID);
        verifyNoMoreInteractions(payWalletService);
        verifyNoInteractions(payRefundApi);
    }

    @Test
    public void testRefundWalletRecharge_createRefundFail() {
        // mock 方法：已支付、未退款的充值记录
        mockRefundableRecharge(true, null);
        when(payWalletService.getWallet(WALLET_ID)).thenReturn(buildWallet(TOTAL_PRICE));
        // mock 方法（创建退款单失败）
        when(payProperties.getWalletPayAppKey()).thenReturn(WALLET_PAY_APP_KEY);
        when(payRefundApi.createRefund(any(PayRefundCreateReqDTO.class))).thenThrow(exception(REFUND_HAS_REFUNDING));

        // 调用，并断言异常
        assertServiceException(() -> walletRechargeService.refundWalletRecharge(RECHARGE_ID, USER_IP),
                REFUND_HAS_REFUNDING);
        // 断言：异常向上抛出，不回写退款单编号。注意：冻结余额的撤销依赖 @Transactional 回滚，此处 mock 环境不验证
        verify(walletRechargeMapper).selectOneForUpdate(any(SFunction.class), eq(RECHARGE_ID));
        verifyNoMoreInteractions(walletRechargeMapper);
        verify(payWalletService).freezePrice(WALLET_ID, TOTAL_PRICE);
    }

    @ParameterizedTest
    @EnumSource(value = PayRefundStatusEnum.class, names = {"SUCCESS", "FAILURE"})
    public void testUpdateWalletRechargeRefunded_refundedDuplicate(PayRefundStatusEnum refundStatus) {
        // mock 数据：已是退款终态的充值记录
        mockRefundRecharge(refundStatus, PAY_REFUND_ID);

        // 调用：重复回调，直接返回
        walletRechargeService.updateWalletRechargeRefunded(RECHARGE_ID, MERCHANT_REFUND_ID, PAY_REFUND_ID);
        // 断言：不查询退款单、不更新充值记录、不操作钱包
        assertNoRefundSideEffect();
    }

    @ParameterizedTest
    @EnumSource(value = PayRefundStatusEnum.class, names = {"SUCCESS", "FAILURE"})
    public void testUpdateWalletRechargeRefunded_refundedBindingMismatch(PayRefundStatusEnum refundStatus) {
        // mock 数据：已是退款终态的充值记录
        mockRefundRecharge(refundStatus, PAY_REFUND_ID);

        // 调用，并断言异常
        assertServiceException(() -> walletRechargeService.updateWalletRechargeRefunded(
                RECHARGE_ID, MERCHANT_REFUND_ID, OTHER_PAY_REFUND_ID), WALLET_RECHARGE_REFUND_FAIL_REFUND_ORDER_ID_ERROR);
        // 断言
        assertNoRefundSideEffect();
    }

    @ParameterizedTest
    @NullSource // 绑定的退款单编号尚未回写
    @ValueSource(longs = PAY_REFUND_ID) // 绑定的是其它退款单
    public void testUpdateWalletRechargeRefunded_waitingBindingMismatch(Long boundPayRefundId) {
        // mock 数据：未退款的充值记录
        mockRefundRecharge(PayRefundStatusEnum.WAITING, boundPayRefundId);

        // 调用，并断言异常：在查询退款单前失败
        assertServiceException(() -> walletRechargeService.updateWalletRechargeRefunded(
                RECHARGE_ID, MERCHANT_REFUND_ID, OTHER_PAY_REFUND_ID), WALLET_RECHARGE_REFUND_FAIL_REFUND_ORDER_ID_ERROR);
        // 断言
        assertNoRefundSideEffect();
    }

    @Test
    public void testUpdateWalletRechargeRefunded_success() {
        // mock 数据：未退款的充值记录
        mockRefundRecharge(PayRefundStatusEnum.WAITING, PAY_REFUND_ID);
        // mock 方法（退款单）
        LocalDateTime successTime = LocalDateTime.of(2026, 10, 28, 12, 0);
        when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(buildPayRefund(PayRefundStatusEnum.SUCCESS)
                .setSuccessTime(successTime));
        // mock 方法（更新退款状态）
        when(walletRechargeMapper.updateByIdAndRefundStatus(eq(RECHARGE_ID), eq(PayRefundStatusEnum.WAITING.getStatus()),
                argThat(update -> Objects.equals(update.getId(), RECHARGE_ID)
                        && Objects.equals(update.getRefundStatus(), PayRefundStatusEnum.SUCCESS.getStatus())
                        && Objects.equals(update.getRefundTime(), successTime)
                        && Objects.equals(update.getRefundTotalPrice(), TOTAL_PRICE)
                        && Objects.equals(update.getRefundPayPrice(), PAY_PRICE)
                        && Objects.equals(update.getRefundBonusPrice(), TOTAL_PRICE - PAY_PRICE)))).thenReturn(1);

        // 调用
        walletRechargeService.updateWalletRechargeRefunded(RECHARGE_ID, MERCHANT_REFUND_ID, PAY_REFUND_ID);
        // 断言：先认领退款状态，再扣减钱包余额，且只扣减一次
        InOrder inOrder = inOrder(walletRechargeMapper, payWalletService);
        inOrder.verify(walletRechargeMapper).updateByIdAndRefundStatus(eq(RECHARGE_ID),
                eq(PayRefundStatusEnum.WAITING.getStatus()), any(PayWalletRechargeDO.class));
        inOrder.verify(payWalletService).reduceWalletBalance(WALLET_ID, RECHARGE_ID,
                PayWalletBizTypeEnum.RECHARGE_REFUND, TOTAL_PRICE);
        verifyNoMoreInteractions(payWalletService);
    }

    @Test
    public void testUpdateWalletRechargeRefunded_failure() {
        // mock 数据：未退款的充值记录
        mockRefundRecharge(PayRefundStatusEnum.WAITING, PAY_REFUND_ID);
        // mock 方法（退款单）
        when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(buildPayRefund(PayRefundStatusEnum.FAILURE));
        // mock 方法（更新退款状态）
        when(walletRechargeMapper.updateByIdAndRefundStatus(eq(RECHARGE_ID), eq(PayRefundStatusEnum.WAITING.getStatus()),
                argThat(update -> Objects.equals(update.getId(), RECHARGE_ID)
                        && Objects.equals(update.getRefundStatus(), PayRefundStatusEnum.FAILURE.getStatus())
                        && update.getRefundTime() == null && update.getRefundTotalPrice() == null
                        && update.getRefundPayPrice() == null && update.getRefundBonusPrice() == null))).thenReturn(1);

        // 调用
        walletRechargeService.updateWalletRechargeRefunded(RECHARGE_ID, MERCHANT_REFUND_ID, PAY_REFUND_ID);
        // 断言：先认领退款状态，再解冻余额，且只解冻一次
        InOrder inOrder = inOrder(walletRechargeMapper, payWalletService);
        inOrder.verify(walletRechargeMapper).updateByIdAndRefundStatus(eq(RECHARGE_ID),
                eq(PayRefundStatusEnum.WAITING.getStatus()), any(PayWalletRechargeDO.class));
        inOrder.verify(payWalletService).unfreezePrice(WALLET_ID, TOTAL_PRICE);
        verifyNoMoreInteractions(payWalletService);
    }

    @ParameterizedTest
    @EnumSource(value = PayRefundStatusEnum.class, names = {"SUCCESS", "FAILURE"})
    public void testUpdateWalletRechargeRefunded_updateStatusFail(PayRefundStatusEnum payRefundStatus) {
        // mock 数据：未退款的充值记录
        mockRefundRecharge(PayRefundStatusEnum.WAITING, PAY_REFUND_ID);
        // mock 方法（退款单）
        when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(buildPayRefund(payRefundStatus));
        // mock 方法（更新退款状态失败，例如说被并发的重复回调处理）
        when(walletRechargeMapper.updateByIdAndRefundStatus(eq(RECHARGE_ID), eq(PayRefundStatusEnum.WAITING.getStatus()),
                any(PayWalletRechargeDO.class))).thenReturn(0);

        // 调用
        walletRechargeService.updateWalletRechargeRefunded(RECHARGE_ID, MERCHANT_REFUND_ID, PAY_REFUND_ID);
        // 断言：不操作钱包
        verify(walletRechargeMapper).updateByIdAndRefundStatus(eq(RECHARGE_ID),
                eq(PayRefundStatusEnum.WAITING.getStatus()), any(PayWalletRechargeDO.class));
        verifyNoInteractions(payWalletService);
    }

    @Test
    public void testUpdateWalletRechargeRefunded_refundNotFinished() {
        // mock 数据：未退款的充值记录
        mockRefundRecharge(PayRefundStatusEnum.WAITING, PAY_REFUND_ID);
        // mock 方法（退款单未结束）
        when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(buildPayRefund(PayRefundStatusEnum.WAITING));

        // 调用
        walletRechargeService.updateWalletRechargeRefunded(RECHARGE_ID, MERCHANT_REFUND_ID, PAY_REFUND_ID);
        // 断言：不更新退款状态、不操作钱包
        verify(walletRechargeMapper).selectById(RECHARGE_ID);
        verifyNoMoreInteractions(walletRechargeMapper);
        verifyNoInteractions(payWalletService);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPayRefunds")
    public void testUpdateWalletRechargeRefunded_payRefundInvalid(String name,
                                                                  UnaryOperator<PayRefundRespDTO> payRefundModifier,
                                                                  ErrorCode errorCode) {
        // mock 数据：未退款的充值记录，绑定的退款单与回调一致
        mockRefundRecharge(PayRefundStatusEnum.WAITING, PAY_REFUND_ID);
        // mock 方法（退款单）
        when(payRefundApi.getRefund(PAY_REFUND_ID)).thenReturn(
                payRefundModifier.apply(buildPayRefund(PayRefundStatusEnum.SUCCESS)));

        // 调用，并断言异常：绑定一致时，原有的退款单校验仍然执行
        assertServiceException(() -> walletRechargeService.updateWalletRechargeRefunded(
                RECHARGE_ID, MERCHANT_REFUND_ID, PAY_REFUND_ID), errorCode);
        verify(walletRechargeMapper).selectById(RECHARGE_ID);
        verifyNoMoreInteractions(walletRechargeMapper);
        verifyNoInteractions(payWalletService);
    }

    private static Stream<Arguments> invalidPayRefunds() {
        return Stream.of(
                Arguments.of("退款单不存在", (UnaryOperator<PayRefundRespDTO>) payRefund -> null,
                        WALLET_RECHARGE_REFUND_FAIL_REFUND_NOT_FOUND),
                Arguments.of("退款金额不一致", (UnaryOperator<PayRefundRespDTO>) payRefund -> payRefund
                        .setRefundPrice(PAY_PRICE - 1), WALLET_RECHARGE_REFUND_FAIL_REFUND_PRICE_NOT_MATCH),
                Arguments.of("商户退款单编号不一致", (UnaryOperator<PayRefundRespDTO>) payRefund -> payRefund
                        .setMerchantRefundId((RECHARGE_ID + 1) + "-refund"), WALLET_RECHARGE_REFUND_FAIL_REFUND_ORDER_ID_ERROR));
    }

    private PayWalletRechargeDO mockRecharge(boolean payStatus, Long payOrderId) {
        PayWalletRechargeDO recharge = new PayWalletRechargeDO().setId(RECHARGE_ID).setWalletId(WALLET_ID)
                .setPayStatus(payStatus).setPayOrderId(payOrderId)
                .setPayPrice(PAY_PRICE).setBonusPrice(TOTAL_PRICE - PAY_PRICE).setTotalPrice(TOTAL_PRICE);
        when(walletRechargeMapper.selectById(RECHARGE_ID)).thenReturn(recharge);
        return recharge;
    }

    private static PayOrderDO buildPayOrder() {
        return new PayOrderDO().setId(PAY_ORDER_ID).setStatus(PayOrderStatusEnum.SUCCESS.getStatus())
                .setPrice(PAY_PRICE).setMerchantOrderId(String.valueOf(RECHARGE_ID)).setChannelCode(CHANNEL_CODE);
    }

    private void mockRefundRecharge(PayRefundStatusEnum refundStatus, Long payRefundId) {
        PayWalletRechargeDO recharge = new PayWalletRechargeDO().setId(RECHARGE_ID).setWalletId(WALLET_ID)
                .setPayStatus(true).setPayOrderId(PAY_ORDER_ID)
                .setPayPrice(PAY_PRICE).setBonusPrice(TOTAL_PRICE - PAY_PRICE).setTotalPrice(TOTAL_PRICE)
                .setPayRefundId(payRefundId).setRefundStatus(refundStatus.getStatus());
        when(walletRechargeMapper.selectById(RECHARGE_ID)).thenReturn(recharge);
    }

    private void mockRefundableRecharge(boolean payStatus, Long payRefundId) {
        PayWalletRechargeDO recharge = new PayWalletRechargeDO().setId(RECHARGE_ID).setWalletId(WALLET_ID)
                .setPayStatus(payStatus).setPayOrderId(PAY_ORDER_ID)
                .setPayPrice(PAY_PRICE).setBonusPrice(TOTAL_PRICE - PAY_PRICE).setTotalPrice(TOTAL_PRICE)
                .setPayRefundId(payRefundId);
        when(walletRechargeMapper.selectOneForUpdate(any(SFunction.class), eq(RECHARGE_ID))).thenReturn(recharge);
    }

    private static PayWalletDO buildWallet(int balance) {
        return new PayWalletDO().setId(WALLET_ID).setUserId(USER_ID).setUserType(USER_TYPE).setBalance(balance);
    }

    private static PayRefundRespDTO buildPayRefund(PayRefundStatusEnum status) {
        return new PayRefundRespDTO().setId(PAY_REFUND_ID).setStatus(status.getStatus())
                .setRefundPrice(PAY_PRICE).setMerchantOrderId(String.valueOf(RECHARGE_ID))
                .setMerchantRefundId(MERCHANT_REFUND_ID);
    }

    /**
     * 断言：只查询了充值记录，没有查询支付单、写入充值记录、增加余额或发送消息
     */
    private void assertNoSideEffect() {
        verify(walletRechargeMapper).selectById(RECHARGE_ID);
        verifyNoMoreInteractions(walletRechargeMapper);
        verifyNoInteractions(payOrderService, payWalletService);
        springUtilMockedStatic.verifyNoInteractions();
    }

    /**
     * 断言：只加锁查询了充值记录，没有查询钱包、冻结余额、创建退款单或写入充值记录
     */
    private void assertNoRefundWalletRechargeSideEffect() {
        verify(walletRechargeMapper).selectOneForUpdate(any(SFunction.class), eq(RECHARGE_ID));
        verifyNoMoreInteractions(walletRechargeMapper);
        verifyNoInteractions(payWalletService, payRefundApi);
    }

    /**
     * 断言：只查询了充值记录，没有查询退款单、写入充值记录或操作钱包
     */
    private void assertNoRefundSideEffect() {
        verify(walletRechargeMapper).selectById(RECHARGE_ID);
        verifyNoMoreInteractions(walletRechargeMapper);
        verifyNoInteractions(payRefundApi, payWalletService);
    }

}
