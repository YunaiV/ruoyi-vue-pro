package cn.iocoder.yudao.module.tms.service.finance.statement;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementAddAdjustReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementItemReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TmsStatementServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsStatementServiceImpl.class, TmsCustomerServiceImpl.class, TmsCarrierServiceImpl.class,
        TmsDriverServiceImpl.class, TmsOrderServiceImpl.class, TmsTripServiceImpl.class, TmsReceiptServiceImpl.class,
        TmsFeeServiceImpl.class, TmsNoRedisDAO.class})
public class TmsStatementServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 操作人用户编号
     */
    private static final Long USER_ID = 1L;
    /**
     * 上海市宝山区
     */
    private static final Integer AREA_LOAD = 310113;
    /**
     * 江苏省昆山市
     */
    private static final Integer AREA_UNLOAD = 320583;

    @Resource
    private TmsStatementServiceImpl statementService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsOrderServiceImpl orderService;
    @Resource
    private TmsFeeServiceImpl feeService;

    @Resource
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCertService certService;
    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsExceptionService exceptionService;
    @MockitoBean
    private TmsPartyUserService partyUserService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private TmsVehicleService vehicleService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testCreateStatement_receiptGate() {
        // 准备参数：月结货主，回单未核收
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);
        Long orderId = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        List<Long> feeIds = convertList(getFees(orderId, null), TmsFeeDO::getId);

        // 调用，并断言异常：不能入账，也不留下空对账单
        assertServiceException(() -> createStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER,
                customerId, feeIds), STATEMENT_FEE_RECEIPT_NOT_AUDITED, feeIds.get(0));
        // 断言
        assertEquals(0L, statementService.getStatementPage(new TmsStatementPageReqVO()).getTotal());
        assertNull(feeService.getFee(feeIds.get(0)).getStatementId());
        // 断言：候选列表标记不可选
        TmsStatementCandidateFeeRespVO candidate = statementService.getCandidateFeeList(
                new TmsStatementCandidateFeeReqVO().setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                        .setPartyType(TmsPartyTypeEnum.CUSTOMER.getType()).setPartyId(customerId)
                        .setPeriodEnd(LocalDate.now())).get(0);
        assertFalse(candidate.getSelectable());
    }

    @Test
    public void testCreateStatement_concurrent() throws Exception {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        List<Long> feeIds = convertList(getFees(orderId, null), TmsFeeDO::getId);

        // 调用：同一费用并发入账
        int successCount = runConcurrently(Collections.nCopies(4, () -> createStatement(
                TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER, customerId, feeIds)));
        // 断言：只进入一张对账单
        assertEquals(1, successCount);
        assertEquals(1L, statementService.getStatementPage(new TmsStatementPageReqVO()).getTotal());
    }

    @Test
    public void testValidateStatementNoUnique() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        Long id = createStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER, customerId,
                convertList(getFees(orderId, null), TmsFeeDO::getId));
        String no = statementService.getStatement(id).getNo();

        // 调用：排除自身时，不报错
        statementService.validateStatementNoUnique(id, no);
        // 调用，并断言异常：单号重复
        assertServiceException(() -> statementService.validateStatementNoUnique(null, no),
                STATEMENT_NO_DUPLICATE, no);
    }

    @Test
    public void testCreateStatement_partyMismatch() {
        // 准备参数：混入其它货主的费用
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long otherCustomerId = createCustomer("其它货主", TmsSettlementMethodEnum.CASH);
        Long orderId = createOrder(otherCustomerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);

        // 调用，并断言异常
        assertServiceException(() -> createStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER,
                customerId, convertList(getFees(orderId, null), TmsFeeDO::getId)), STATEMENT_FEE_PARTY_MISMATCH);
    }

    @Test
    public void testStatementAdjustAndRemove() {
        // 准备参数：两笔应收
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 100000L);
        List<Long> feeIds = Arrays.asList(getFees(orderId1, null).get(0).getId(),
                getFees(orderId2, null).get(0).getId());
        Long id = createStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER, customerId, feeIds);

        // 调用：抹零 5 元，再移除第二笔费用
        statementService.addStatementAdjust(new TmsStatementAddAdjustReqVO().setId(id).setAmount(-500L)
                .setAdjustReason(1).setRemark("抹零"));
        assertEquals(359500L, statementService.getStatement(id).getNetAmount());
        Long itemId = statementService.getStatementItemList(Collections.singleton(id)).stream()
                .filter(item -> feeIds.get(1).equals(item.getFeeId())).findFirst().get().getId();
        statementService.removeStatementFee(new TmsStatementItemReqVO().setId(id).setItemId(itemId));
        // 断言：费用释放，金额重算；页面金额过期时不能确认
        assertNull(feeService.getFee(feeIds.get(1)).getStatementId());
        assertEquals(259500L, statementService.getStatement(id).getNetAmount());
        assertServiceException(() -> statementService.confirmStatement(
                new TmsStatementConfirmReqVO().setId(id).setExpectedNetAmount(359500L), USER_ID),
                STATEMENT_NET_AMOUNT_CHANGED);
        // 断言：删除草稿后，费用全部释放
        statementService.deleteStatement(id);
        assertNull(feeService.getFee(feeIds.get(0)).getStatementId());
    }

    private Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
    }

    private TmsOrderSaveReqVO buildOrder(Long customerId, TmsTransportModeEnum mode, String weight, String volume,
                                         Integer count, Long receivableAmount) {
        return new TmsOrderSaveReqVO().setCustomerId(customerId).setTransportMode(mode.getMode())
                .setMeasureType(TmsMeasureTypeEnum.WEIGHT.getType()).setGoodsType(1)
                .setSenderName("宝钢一号库").setSenderContact("张工").setSenderMobile("13800001024")
                .setSenderAreaId(AREA_LOAD).setSenderAddress("富锦路 888 号")
                .setReceiverName("昆山总装厂").setReceiverContact("李经理").setReceiverMobile("13800002048")
                .setReceiverAreaId(AREA_UNLOAD).setReceiverAddress("花桥大道 1 号")
                .setReceivableAmount(receivableAmount)
                .setItems(CollUtil.newArrayList(new TmsOrderSaveReqVO.Item().setGoodsName("热轧卷板").setCount(count)
                        .setWeight(new BigDecimal(weight)).setVolume(new BigDecimal(volume))));
    }

    private Long createOrder(Long customerId, TmsTransportModeEnum mode, String weight, String volume, Integer count,
                             Long receivableAmount) {
        return orderService.createOrder(buildOrder(customerId, mode, weight, volume, count, receivableAmount),
                TmsOrderSourceTypeEnum.MANUAL);
    }

    private List<TmsFeeDO> getFees(Long orderId, Long tripId) {
        return feeMapper.selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eqIfPresent(TmsFeeDO::getOrderId, orderId).eqIfPresent(TmsFeeDO::getTripId, tripId)
                .orderByAsc(TmsFeeDO::getId));
    }

    private Long createStatement(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                 Collection<Long> feeIds) {
        return statementService.createStatement(new TmsStatementCreateReqVO().setDirection(direction.getDirection())
                .setPartyType(partyType.getType()).setPartyId(partyId).setPeriodStart(LocalDate.now().minusMonths(1))
                .setPeriodEnd(LocalDate.now().plusDays(1)).setFeeIds(new ArrayList<>(feeIds)));
    }

    /**
     * 并发执行多个任务，返回成功的数量
     *
     * @param tasks 任务数组
     * @return 成功的数量
     */
    private int runConcurrently(List<Runnable> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (Runnable task : tasks) {
                futures.add(executor.submit(() -> {
                    startLatch.await();
                    task.run();
                    return successCount.incrementAndGet();
                }));
            }
            startLatch.countDown();
            for (Future<?> future : futures) {
                try {
                    future.get(60, TimeUnit.SECONDS);
                } catch (ExecutionException ex) {
                    // 只允许业务异常，其它异常需要暴露
                    assertTrue(ex.getCause() instanceof ServiceException,
                            () -> "并发执行出现非预期异常：" + ex.getCause());
                }
            }
        } finally {
            // 断言失败、等待超时也要中断剩余线程，避免影响后续用例
            executor.shutdownNow();
        }
        return successCount.get();
    }

}
