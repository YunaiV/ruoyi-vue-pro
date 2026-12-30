package cn.iocoder.yudao.module.trade.service.brokerage;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.pay.api.transfer.PayTransferApi;
import cn.iocoder.yudao.module.pay.api.transfer.dto.PayTransferRespDTO;
import cn.iocoder.yudao.module.pay.api.wallet.PayWalletApi;
import cn.iocoder.yudao.module.pay.enums.transfer.PayTransferStatusEnum;
import cn.iocoder.yudao.module.trade.controller.admin.brokerage.vo.withdraw.BrokerageWithdrawPageReqVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.brokerage.BrokerageWithdrawDO;
import cn.iocoder.yudao.module.trade.dal.mysql.brokerage.BrokerageWithdrawMapper;
import cn.iocoder.yudao.module.trade.enums.brokerage.BrokerageWithdrawStatusEnum;
import cn.iocoder.yudao.module.trade.enums.brokerage.BrokerageWithdrawTypeEnum;
import cn.iocoder.yudao.module.trade.framework.order.config.TradeOrderProperties;
import cn.iocoder.yudao.module.trade.service.config.TradeConfigService;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.pay.enums.ErrorCodeConstants.PAY_TRANSFER_NOT_FOUND;
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

// TODO 芋艿：后续 review
/**
 * {@link BrokerageWithdrawServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(BrokerageWithdrawServiceImpl.class)
public class BrokerageWithdrawServiceImplTest extends BaseDbUnitTest {

    @Resource
    private BrokerageWithdrawServiceImpl brokerageWithdrawService;

    @Resource
    private BrokerageWithdrawMapper brokerageWithdrawMapper;

    @MockitoBean
    private BrokerageRecordService brokerageRecordService;
    @MockitoBean
    private TradeConfigService tradeConfigService;

    @MockitoBean
    private PayTransferApi payTransferApi;
    @MockitoBean
    private PayWalletApi payWalletApi;

    @MockitoBean
    private Validator validator;
    @MockitoBean
    private TradeOrderProperties tradeOrderProperties;

    @Test
    public void testGetBrokerageWithdrawPage() {
        // mock 数据
        BrokerageWithdrawDO dbBrokerageWithdraw = randomPojo(BrokerageWithdrawDO.class, o -> { // 等会查询到
            o.setId(null);
            o.setUserId(1L);
            o.setType(BrokerageWithdrawTypeEnum.BANK.getType());
            o.setUserName("芋艿");
            o.setUserAccount("6222021234567890");
            o.setBankName("工商银行");
            o.setStatus(BrokerageWithdrawStatusEnum.AUDITING.getStatus());
            o.setCreateTime(buildTime(2023, 2, 10));
        });
        brokerageWithdrawMapper.insert(dbBrokerageWithdraw);
        // 测试 userId 不匹配
        brokerageWithdrawMapper.insert(cloneIgnoreId(dbBrokerageWithdraw, o -> o.setUserId(2L)));
        // 测试 type 不匹配
        brokerageWithdrawMapper.insert(cloneIgnoreId(dbBrokerageWithdraw, o -> o.setType(BrokerageWithdrawTypeEnum.WALLET.getType())));
        // 测试 userName 不匹配
        brokerageWithdrawMapper.insert(cloneIgnoreId(dbBrokerageWithdraw, o -> o.setUserName("土豆")));
        // 测试 userAccount 不匹配
        brokerageWithdrawMapper.insert(cloneIgnoreId(dbBrokerageWithdraw, o -> o.setUserAccount("6222029876543210")));
        // 测试 bankName 不匹配
        brokerageWithdrawMapper.insert(cloneIgnoreId(dbBrokerageWithdraw, o -> o.setBankName("建设银行")));
        // 测试 status 不匹配
        brokerageWithdrawMapper.insert(cloneIgnoreId(dbBrokerageWithdraw, o -> o.setStatus(BrokerageWithdrawStatusEnum.AUDIT_SUCCESS.getStatus())));
        // 测试 createTime 不匹配
        brokerageWithdrawMapper.insert(cloneIgnoreId(dbBrokerageWithdraw, o -> o.setCreateTime(buildTime(2023, 3, 1))));
        // 准备参数
        BrokerageWithdrawPageReqVO reqVO = new BrokerageWithdrawPageReqVO();
        reqVO.setUserId(1L);
        reqVO.setType(BrokerageWithdrawTypeEnum.BANK.getType());
        reqVO.setUserName("芋");
        reqVO.setUserAccount("1234");
        reqVO.setBankName("工商");
        reqVO.setStatus(BrokerageWithdrawStatusEnum.AUDITING.getStatus());
        reqVO.setCreateTime(buildBetweenTime(2023, 2, 1, 2023, 2, 28));

        // 调用
        PageResult<BrokerageWithdrawDO> pageResult = brokerageWithdrawService.getBrokerageWithdrawPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbBrokerageWithdraw, pageResult.getList().get(0));
    }

    @Test
    public void testCalculateFeePrice() {
        Integer withdrawPrice = 100;
        // 测试手续费比例未设置
        Integer percent = null;
        assertEquals(calculateFeePrice(withdrawPrice, percent), 0);
        // 测试手续费为 0
        percent = 0;
        assertEquals(calculateFeePrice(withdrawPrice, percent), 0);
        // 测试手续费
        percent = 1;
        assertEquals(calculateFeePrice(withdrawPrice, percent), 1);
    }

    /**
     * 调用私有方法 calculateFeePrice，计算提现手续费
     *
     * @param withdrawPrice 提现金额
     * @param percent       手续费百分比
     * @return 提现手续费
     */
    private Integer calculateFeePrice(Integer withdrawPrice, Integer percent) {
        return ReflectionTestUtils.invokeMethod(brokerageWithdrawService, "calculateFeePrice", withdrawPrice, percent);
    }

    private static Stream<Arguments> transferResults() {
        return Stream.of(
                Arguments.of(PayTransferStatusEnum.SUCCESS, BrokerageWithdrawStatusEnum.WITHDRAW_SUCCESS),
                Arguments.of(PayTransferStatusEnum.CLOSED, BrokerageWithdrawStatusEnum.WITHDRAW_FAIL));
    }

    private static Stream<Arguments> invalidPayTransfers() {
        return Stream.of(
                Arguments.of("转账单不存在", (UnaryOperator<PayTransferRespDTO>) payTransfer -> null, PAY_TRANSFER_NOT_FOUND),
                Arguments.of("转账单未结束", (UnaryOperator<PayTransferRespDTO>) payTransfer -> payTransfer
                        .setStatus(PayTransferStatusEnum.PROCESSING.getStatus()),
                        BROKERAGE_WITHDRAW_UPDATE_STATUS_FAIL_PAY_TRANSFER_STATUS_NOT_SUCCESS_OR_CLOSED),
                Arguments.of("转账金额不一致", (UnaryOperator<PayTransferRespDTO>) payTransfer -> payTransfer
                        .setPrice(UpdateTransferredTest.WITHDRAW_PRICE), BROKERAGE_WITHDRAW_UPDATE_STATUS_FAIL_PAY_PRICE_NOT_MATCH),
                Arguments.of("商户转账编号不一致", (UnaryOperator<PayTransferRespDTO>) payTransfer -> payTransfer
                        .setMerchantTransferId(String.valueOf(UpdateTransferredTest.WITHDRAW_ID + 1)),
                        BROKERAGE_WITHDRAW_UPDATE_STATUS_FAIL_PAY_MERCHANT_EXISTS),
                Arguments.of("转账渠道不一致", (UnaryOperator<PayTransferRespDTO>) payTransfer -> payTransfer
                        .setChannelCode("alipay_pc"), BROKERAGE_WITHDRAW_UPDATE_STATUS_FAIL_PAY_CHANNEL_NOT_MATCH));
    }

    /**
     * 重点覆盖 {@link BrokerageWithdrawServiceImpl#updateBrokerageWithdrawTransferred(Long, Long)}：回调传入的转账单编号，
     * 必须等于提现单绑定的转账单编号，避免其它支付应用中，相同商户转账编号、金额的转账单被用于更新状态
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    class UpdateTransferredTest extends BaseMockitoUnitTest {

        /**
         * 提现编号
         */
        private static final long WITHDRAW_ID = 3L;
        /**
         * 提现单绑定的转账单编号
         */
        private static final long PAY_TRANSFER_ID = 300L;
        /**
         * 其它转账单编号，例如说其它支付应用中，相同商户转账编号、金额的转账单
         */
        private static final long OTHER_PAY_TRANSFER_ID = 400L;
        /**
         * 提现金额，单位：分
         */
        private static final int WITHDRAW_PRICE = 1000;
        /**
         * 提现手续费，单位：分
         */
        private static final int WITHDRAW_FEE_PRICE = 100;
        /**
         * 转账渠道编码
         */
        private static final String TRANSFER_CHANNEL_CODE = "wx_lite";

        @InjectMocks
        private BrokerageWithdrawServiceImpl brokerageWithdrawService;

        @Mock
        private BrokerageWithdrawMapper brokerageWithdrawMapper;
        @Mock
        private PayTransferApi payTransferApi;

        @ParameterizedTest
        @NullSource // 绑定的转账单编号尚未回写
        @ValueSource(longs = PAY_TRANSFER_ID) // 绑定的是其它转账单
        public void testUpdateBrokerageWithdrawTransferred_unfinishedBindingMismatch(Long boundPayTransferId) {
            // mock 数据：未结束的提现单
            mockWithdraw(BrokerageWithdrawStatusEnum.AUDIT_SUCCESS, boundPayTransferId);

            // 调用，并断言异常：在查询转账单前失败
            assertServiceException(() -> brokerageWithdrawService.updateBrokerageWithdrawTransferred(WITHDRAW_ID, OTHER_PAY_TRANSFER_ID),
                    BROKERAGE_WITHDRAW_UPDATE_STATUS_FAIL_PAY_TRANSFER_ID_ERROR);
            // 断言
            assertNoSideEffect();
        }

        @ParameterizedTest
        @MethodSource("cn.iocoder.yudao.module.trade.service.brokerage.BrokerageWithdrawServiceImplTest#transferResults")
        public void testUpdateBrokerageWithdrawTransferred_success(PayTransferStatusEnum transferStatus,
                                                                   BrokerageWithdrawStatusEnum expectedStatus) {
            // mock 数据：未结束的提现单，绑定的转账单与回调一致
            mockWithdraw(BrokerageWithdrawStatusEnum.AUDIT_SUCCESS, PAY_TRANSFER_ID);
            // mock 方法
            when(payTransferApi.getTransfer(PAY_TRANSFER_ID)).thenReturn(buildPayTransfer().setStatus(transferStatus.getStatus()));

            // 调用
            brokerageWithdrawService.updateBrokerageWithdrawTransferred(WITHDRAW_ID, PAY_TRANSFER_ID);
            // 断言：转账成功时提现成功，转账关闭时提现失败
            verify(brokerageWithdrawMapper).updateByIdAndStatus(eq(WITHDRAW_ID), eq(BrokerageWithdrawStatusEnum.AUDIT_SUCCESS.getStatus()),
                    argThat(update -> Objects.equals(update.getStatus(), expectedStatus.getStatus())));
        }

        @ParameterizedTest
        @EnumSource(value = BrokerageWithdrawStatusEnum.class, names = {"WITHDRAW_SUCCESS", "WITHDRAW_FAIL"})
        public void testUpdateBrokerageWithdrawTransferred_finishedDuplicate(BrokerageWithdrawStatusEnum status) {
            // mock 数据：已结束的提现单
            mockWithdraw(status, PAY_TRANSFER_ID);

            // 调用：重复回调，直接返回
            brokerageWithdrawService.updateBrokerageWithdrawTransferred(WITHDRAW_ID, PAY_TRANSFER_ID);
            // 断言
            assertNoSideEffect();
        }

        @Test
        public void testUpdateBrokerageWithdrawTransferred_finishedBindingMismatch() {
            // mock 数据：已结束的提现单
            mockWithdraw(BrokerageWithdrawStatusEnum.WITHDRAW_SUCCESS, PAY_TRANSFER_ID);

            // 调用，并断言异常
            assertServiceException(() -> brokerageWithdrawService.updateBrokerageWithdrawTransferred(WITHDRAW_ID, OTHER_PAY_TRANSFER_ID),
                    BROKERAGE_WITHDRAW_UPDATE_STATUS_FAIL_PAY_TRANSFER_ID_ERROR);
            // 断言
            assertNoSideEffect();
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("cn.iocoder.yudao.module.trade.service.brokerage.BrokerageWithdrawServiceImplTest#invalidPayTransfers")
        public void testUpdateBrokerageWithdrawTransferred_payTransferInvalid(String name,
                                                                              UnaryOperator<PayTransferRespDTO> payTransferModifier,
                                                                              ErrorCode errorCode) {
            // mock 数据：未结束的提现单，绑定的转账单与回调一致
            mockWithdraw(BrokerageWithdrawStatusEnum.AUDIT_SUCCESS, PAY_TRANSFER_ID);
            // mock 方法
            when(payTransferApi.getTransfer(PAY_TRANSFER_ID)).thenReturn(payTransferModifier.apply(buildPayTransfer()));

            // 调用，并断言异常：绑定一致时，原有的转账单校验仍然执行
            assertServiceException(() -> brokerageWithdrawService.updateBrokerageWithdrawTransferred(WITHDRAW_ID, PAY_TRANSFER_ID),
                    errorCode);
            verify(brokerageWithdrawMapper).selectById(WITHDRAW_ID);
            verifyNoMoreInteractions(brokerageWithdrawMapper);
        }

        private void mockWithdraw(BrokerageWithdrawStatusEnum status, Long payTransferId) {
            BrokerageWithdrawDO withdraw = new BrokerageWithdrawDO().setId(WITHDRAW_ID).setStatus(status.getStatus())
                    .setPayTransferId(payTransferId).setPrice(WITHDRAW_PRICE).setFeePrice(WITHDRAW_FEE_PRICE)
                    .setTransferChannelCode(TRANSFER_CHANNEL_CODE);
            when(brokerageWithdrawMapper.selectById(WITHDRAW_ID)).thenReturn(withdraw);
        }

        private PayTransferRespDTO buildPayTransfer() {
            return new PayTransferRespDTO().setId(PAY_TRANSFER_ID).setStatus(PayTransferStatusEnum.SUCCESS.getStatus())
                    .setPrice(WITHDRAW_PRICE - WITHDRAW_FEE_PRICE).setMerchantTransferId(String.valueOf(WITHDRAW_ID))
                    .setChannelCode(TRANSFER_CHANNEL_CODE);
        }

        /**
         * 断言：只查询了提现单，没有查询转账单或更新提现单
         */
        private void assertNoSideEffect() {
            verify(brokerageWithdrawMapper).selectById(WITHDRAW_ID);
            verifyNoMoreInteractions(brokerageWithdrawMapper);
            verifyNoInteractions(payTransferApi);
        }

    }

}
