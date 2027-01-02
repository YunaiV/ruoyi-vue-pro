package cn.iocoder.yudao.module.pay.service.wallet;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.pay.controller.admin.wallet.vo.transaction.PayWalletTransactionPageReqVO;
import cn.iocoder.yudao.module.pay.controller.app.wallet.vo.transaction.AppPayWalletTransactionPageReqVO;
import cn.iocoder.yudao.module.pay.controller.app.wallet.vo.transaction.AppPayWalletTransactionSummaryRespVO;
import cn.iocoder.yudao.module.pay.dal.dataobject.wallet.PayWalletDO;
import cn.iocoder.yudao.module.pay.dal.dataobject.wallet.PayWalletTransactionDO;
import cn.iocoder.yudao.module.pay.dal.mysql.wallet.PayWalletTransactionMapper;
import cn.iocoder.yudao.module.pay.dal.redis.no.PayNoRedisDAO;
import cn.iocoder.yudao.module.pay.enums.wallet.PayWalletBizTypeEnum;
import cn.iocoder.yudao.module.pay.service.wallet.bo.WalletTransactionCreateReqBO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static cn.iocoder.yudao.module.pay.controller.app.wallet.vo.transaction.AppPayWalletTransactionPageReqVO.TYPE_EXPENSE;
import static cn.iocoder.yudao.module.pay.controller.app.wallet.vo.transaction.AppPayWalletTransactionPageReqVO.TYPE_INCOME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PayWalletTransactionServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({PayWalletTransactionServiceImpl.class, PayNoRedisDAO.class})
public class PayWalletTransactionServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 用户编号
     */
    private static final Long USER_ID = 1024L;
    /**
     * 用户类型
     */
    private static final Integer USER_TYPE = UserTypeEnum.MEMBER.getValue();
    /**
     * 用户（USER_ID + USER_TYPE）对应的钱包编号
     */
    private static final Long USER_WALLET_ID = 10L;
    /**
     * 其它钱包编号，管理后台也会直接指定它查询
     */
    private static final Long OTHER_WALLET_ID = 888L;
    /**
     * 查询时间范围：2026-12-01 00:00:00 至 2026-12-31 23:59:59
     */
    private static final LocalDateTime BEGIN_TIME = LocalDateTime.of(2026, 12, 1, 0, 0, 0);
    /**
     * 查询的结束时间
     */
    private static final LocalDateTime END_TIME = LocalDateTime.of(2026, 12, 31, 23, 59, 59);
    /**
     * 查询范围内的交易时间
     */
    private static final LocalDateTime IN_RANGE_TIME = LocalDateTime.of(2026, 12, 15, 12, 0, 0);

    @Resource
    private PayWalletTransactionServiceImpl walletTransactionService;

    @Resource
    private PayWalletTransactionMapper walletTransactionMapper;

    @MockitoBean
    private PayWalletService walletService;

    /**
     * 收入、支出流水：金额符号原样保存，余额为变化后的余额，带上业务关联和以 W 为前缀的流水号
     */
    @ParameterizedTest
    @CsvSource({
            "3, -500, 1500, 支付扣款", // 支出：钱包支付
            "1, 600, 2100, 钱包充值" // 收入：充值到账
    })
    public void testCreateWalletTransaction(Integer bizType, Integer price, Integer balance, String title) {
        // 准备参数
        WalletTransactionCreateReqBO reqBO = new WalletTransactionCreateReqBO();
        reqBO.setWalletId(USER_WALLET_ID);
        reqBO.setPrice(price);
        reqBO.setBalance(balance);
        reqBO.setBizType(bizType);
        reqBO.setBizId("2048");
        reqBO.setTitle(title);

        // 调用
        PayWalletTransactionDO result = walletTransactionService.createWalletTransaction(reqBO);
        // 断言：流水号为 W + 时间 + 序号
        assertNotNull(result.getId());
        assertTrue(result.getNo().matches("W\\d{15,}"), result.getNo());
        // 断言：按流水号查回落库记录，字段与入参一致，金额符号不被改写
        PayWalletTransactionDO dbTransaction = walletTransactionService.getWalletTransactionByNo(result.getNo());
        assertEquals(result.getId(), dbTransaction.getId());
        assertPojoEquals(reqBO, dbTransaction);
    }

    /**
     * 锁定读要求在事务中执行（ForUpdateInnerInterceptor 校验连接非自动提交），由测试事务承载，结束后回滚
     */
    @Test
    @Transactional
    public void testGetWalletTransactionForUpdate() {
        // mock 数据：目标流水，以及只差业务类型、只差业务编号的流水
        PayWalletTransactionDO target = insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.TRANSFER, "2048",
                100, IN_RANGE_TIME);
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, "2048", -100, IN_RANGE_TIME);
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.TRANSFER, "4096", 100, IN_RANGE_TIME);

        // 调用：加锁读取
        PayWalletTransactionDO result = walletTransactionService.getWalletTransactionForUpdate(
                "2048", PayWalletBizTypeEnum.TRANSFER);
        // 断言：同时按业务编号和业务类型取值
        assertEquals(target.getId(), result.getId());

        // 调用：不存在的业务编号
        PayWalletTransactionDO notExists = walletTransactionService.getWalletTransactionForUpdate(
                "8192", PayWalletBizTypeEnum.TRANSFER);
        // 断言
        assertNull(notExists);
    }

    /**
     * 无事务时锁定读被拦截，而普通查询可以读到同一条流水：证明 ForUpdate 走的是加锁查询，没有误用普通查询
     */
    @Test
    public void testGetWalletTransactionForUpdate_withoutTransaction() {
        // mock 数据
        PayWalletTransactionDO target = insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.TRANSFER, "2048",
                100, IN_RANGE_TIME);

        // 调用，并断言异常：自动提交的连接上执行锁定读
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> walletTransactionService.getWalletTransactionForUpdate("2048", PayWalletBizTypeEnum.TRANSFER));
        // 断言：异常链中有锁定读的事务校验异常，而不是其它数据库错误
        Throwable cause = ex;
        while (cause != null && !(cause instanceof IllegalStateException
                && "锁定读需要在事务中执行，当前连接为自动提交".equals(cause.getMessage()))) {
            cause = cause.getCause();
        }
        assertNotNull(cause, "异常链中没有锁定读的事务校验异常：" + ex);

        // 调用：同样无事务，普通查询
        PayWalletTransactionDO result = walletTransactionService.getWalletTransaction(
                "2048", PayWalletBizTypeEnum.TRANSFER);
        // 断言：数据存在且可读，上面的异常只来自锁定读
        assertEquals(target.getId(), result.getId());
    }

    @Test
    public void testGetWalletTransactionPage_app() {
        // mock 数据：用户钱包、范围内的两笔支出和一笔收入
        PayWalletTransactionDO expense1 = insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT,
                -100, LocalDateTime.of(2026, 12, 5, 12, 0, 0));
        PayWalletTransactionDO expense2 = insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT,
                -200, LocalDateTime.of(2026, 12, 20, 12, 0, 0));
        PayWalletTransactionDO income = insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE,
                300, IN_RANGE_TIME);
        // mock 数据：用户钱包范围外的收支，其它钱包范围内的收支
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, -400, BEGIN_TIME.minusSeconds(1));
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 400, END_TIME.plusSeconds(1));
        insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, -500, IN_RANGE_TIME);
        insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 500, IN_RANGE_TIME);
        // mock 方法（用户钱包）
        when(walletService.getOrCreateWallet(eq(USER_ID), eq(USER_TYPE)))
                .thenReturn(new PayWalletDO().setId(USER_WALLET_ID));

        // 调用：查询支出
        AppPayWalletTransactionPageReqVO expenseReqVO = new AppPayWalletTransactionPageReqVO();
        expenseReqVO.setType(TYPE_EXPENSE);
        expenseReqVO.setCreateTime(new LocalDateTime[]{BEGIN_TIME, END_TIME});
        PageResult<PayWalletTransactionDO> expensePage = walletTransactionService.getWalletTransactionPage(
                USER_ID, USER_TYPE, expenseReqVO);
        // 断言：只有用户钱包范围内的支出，按编号倒序
        assertEquals(2, expensePage.getTotal());
        assertEquals(Arrays.asList(expense2.getId(), expense1.getId()),
                convertList(expensePage.getList(), PayWalletTransactionDO::getId));

        // 调用：查询收入
        AppPayWalletTransactionPageReqVO incomeReqVO = new AppPayWalletTransactionPageReqVO();
        incomeReqVO.setType(TYPE_INCOME);
        incomeReqVO.setCreateTime(new LocalDateTime[]{BEGIN_TIME, END_TIME});
        PageResult<PayWalletTransactionDO> incomePage = walletTransactionService.getWalletTransactionPage(
                USER_ID, USER_TYPE, incomeReqVO);
        // 断言：只有用户钱包范围内的收入
        assertEquals(1, incomePage.getTotal());
        assertEquals(Collections.singletonList(income.getId()),
                convertList(incomePage.getList(), PayWalletTransactionDO::getId));
    }

    @Test
    public void testGetWalletTransactionPage_admin_walletIdFirst() {
        // mock 数据：用户钱包、其它钱包各一笔
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 100, IN_RANGE_TIME);
        PayWalletTransactionDO otherTransaction = insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE,
                200, IN_RANGE_TIME);
        // 准备参数：同时传了其它钱包编号和用户
        PayWalletTransactionPageReqVO reqVO = new PayWalletTransactionPageReqVO();
        reqVO.setWalletId(OTHER_WALLET_ID);
        reqVO.setUserId(USER_ID);
        reqVO.setUserType(USER_TYPE);

        // 调用
        PageResult<PayWalletTransactionDO> result = walletTransactionService.getWalletTransactionPage(reqVO);
        // 断言：以明确的钱包编号为准，不按用户查（或创建）钱包
        assertEquals(1, result.getTotal());
        assertEquals(otherTransaction.getId(), result.getList().get(0).getId());
        assertEquals(OTHER_WALLET_ID, reqVO.getWalletId());
        verify(walletService, never()).getOrCreateWallet(any(), any());
    }

    @Test
    public void testGetWalletTransactionPage_admin_byUser() {
        // mock 数据：用户钱包、其它钱包各一笔
        PayWalletTransactionDO userTransaction = insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE,
                100, IN_RANGE_TIME);
        insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 200, IN_RANGE_TIME);
        // 准备参数：没有钱包编号，按用户查
        PayWalletTransactionPageReqVO reqVO = new PayWalletTransactionPageReqVO();
        reqVO.setUserId(USER_ID);
        reqVO.setUserType(USER_TYPE);
        // mock 方法（用户钱包）
        when(walletService.getOrCreateWallet(eq(USER_ID), eq(USER_TYPE)))
                .thenReturn(new PayWalletDO().setId(USER_WALLET_ID));

        // 调用
        PageResult<PayWalletTransactionDO> result = walletTransactionService.getWalletTransactionPage(reqVO);
        // 断言：回填用户钱包编号，只返回该钱包的流水
        assertEquals(USER_WALLET_ID, reqVO.getWalletId());
        assertEquals(1, result.getTotal());
        assertEquals(userTransaction.getId(), result.getList().get(0).getId());
    }

    @Test
    public void testGetWalletTransactionPage_admin_noFilter() {
        // mock 数据：用户钱包、其它钱包各一笔
        PayWalletTransactionDO userTransaction = insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE,
                100, IN_RANGE_TIME);
        PayWalletTransactionDO otherTransaction = insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE,
                200, IN_RANGE_TIME);
        // 准备参数：钱包编号、用户都没有传
        PayWalletTransactionPageReqVO reqVO = new PayWalletTransactionPageReqVO();

        // 调用
        PageResult<PayWalletTransactionDO> result = walletTransactionService.getWalletTransactionPage(reqVO);
        // 断言：不按钱包过滤，按编号倒序；不会为空用户查（或创建）钱包
        assertEquals(2, result.getTotal());
        assertEquals(Arrays.asList(otherTransaction.getId(), userTransaction.getId()),
                convertList(result.getList(), PayWalletTransactionDO::getId));
        assertNull(reqVO.getWalletId());
        verify(walletService, never()).getOrCreateWallet(any(), any());
    }

    @Test
    public void testGetWalletTransactionSummary_incomeAndExpense() {
        // mock 数据：同一钱包、范围内，收入 600 + 200，支出 500 + 150
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 600, IN_RANGE_TIME);
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT_REFUND, 200, IN_RANGE_TIME);
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, -500, IN_RANGE_TIME);
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE_REFUND, -150, IN_RANGE_TIME);
        // mock 方法（用户钱包）
        when(walletService.getOrCreateWallet(eq(USER_ID), eq(USER_TYPE)))
                .thenReturn(new PayWalletDO().setId(USER_WALLET_ID));

        // 调用
        AppPayWalletTransactionSummaryRespVO result = walletTransactionService.getWalletTransactionSummary(
                USER_ID, USER_TYPE, new LocalDateTime[]{BEGIN_TIME, END_TIME});
        // 断言：收入只汇总正数，支出只汇总负数并取正值
        assertEquals(800, result.getTotalIncome());
        assertEquals(650, result.getTotalExpense());
    }

    @Test
    public void testGetWalletTransactionSummary_filterWalletAndCreateTime() {
        // mock 数据：同一钱包，正好落在起止时间上的收入 100、支出 40
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 100, BEGIN_TIME);
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, -40, END_TIME);
        // mock 数据：同一钱包，范围外前后各一秒
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 1000, BEGIN_TIME.minusSeconds(1));
        insertTransaction(USER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, -1000, END_TIME.plusSeconds(1));
        // mock 数据：其它钱包，范围内
        insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 3000, IN_RANGE_TIME);
        insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, -3000, IN_RANGE_TIME);
        // mock 方法（用户钱包）
        when(walletService.getOrCreateWallet(eq(USER_ID), eq(USER_TYPE)))
                .thenReturn(new PayWalletDO().setId(USER_WALLET_ID));

        // 调用
        AppPayWalletTransactionSummaryRespVO result = walletTransactionService.getWalletTransactionSummary(
                USER_ID, USER_TYPE, new LocalDateTime[]{BEGIN_TIME, END_TIME});
        // 断言：起止时间都包含，范围外和其它钱包的流水不计入
        assertEquals(100, result.getTotalIncome());
        assertEquals(40, result.getTotalExpense());
    }

    @Test
    public void testGetWalletTransactionSummary_noTransaction() {
        // mock 数据：只有其它钱包有流水
        insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.RECHARGE, 3000, IN_RANGE_TIME);
        insertTransaction(OTHER_WALLET_ID, PayWalletBizTypeEnum.PAYMENT, -3000, IN_RANGE_TIME);
        // mock 方法（用户钱包）
        when(walletService.getOrCreateWallet(eq(USER_ID), eq(USER_TYPE)))
                .thenReturn(new PayWalletDO().setId(USER_WALLET_ID));

        // 调用
        AppPayWalletTransactionSummaryRespVO result = walletTransactionService.getWalletTransactionSummary(
                USER_ID, USER_TYPE, new LocalDateTime[]{BEGIN_TIME, END_TIME});
        // 断言：没有流水时汇总为 0，而不是 null
        assertEquals(0, result.getTotalIncome());
        assertEquals(0, result.getTotalExpense());
    }

    /**
     * 插入一条钱包流水，业务编号随机
     */
    private PayWalletTransactionDO insertTransaction(Long walletId, PayWalletBizTypeEnum bizType, Integer price,
                                                     LocalDateTime createTime) {
        return insertTransaction(walletId, bizType, randomString(), price, createTime);
    }

    /**
     * 插入一条钱包流水，固定钱包编号、业务关联、金额和创建时间；不用 randomPojo，避免逻辑删除标记被随机置为已删除
     */
    private PayWalletTransactionDO insertTransaction(Long walletId, PayWalletBizTypeEnum bizType, String bizId,
                                                     Integer price, LocalDateTime createTime) {
        PayWalletTransactionDO transaction = new PayWalletTransactionDO().setNo(randomString())
                .setWalletId(walletId).setBizType(bizType.getType()).setBizId(bizId)
                .setTitle(bizType.getDescription()).setPrice(price).setBalance(0);
        transaction.setCreateTime(createTime);
        walletTransactionMapper.insert(transaction);
        return transaction;
    }

}
