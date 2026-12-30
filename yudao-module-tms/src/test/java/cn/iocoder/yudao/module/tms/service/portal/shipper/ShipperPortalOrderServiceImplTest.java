package cn.iocoder.yudao.module.tms.service.portal.shipper;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderAcceptReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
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

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link ShipperPortalOrderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({ShipperPortalOrderServiceImpl.class, TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsDriverServiceImpl.class, TmsOrderServiceImpl.class, TmsTripServiceImpl.class,
        TmsFeeServiceImpl.class, TmsStatementServiceImpl.class, ShipperPortalTransitServiceImpl.class,
        ShipperPortalStatementServiceImpl.class, TmsNoRedisDAO.class})
public class ShipperPortalOrderServiceImplTest extends BaseDbAndRedisUnitTest {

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
    private ShipperPortalOrderServiceImpl shipperPortalOrderService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsPartyUserServiceImpl partyUserService;
    @Resource
    private TmsOrderServiceImpl orderService;
    @Resource
    private TmsStatementServiceImpl statementService;
    @Resource
    private ShipperPortalTransitServiceImpl shipperPortalTransitService;
    @Resource
    private ShipperPortalStatementServiceImpl shipperPortalStatementService;

    @Resource
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCertService certService;
    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsExceptionService exceptionService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private TmsReceiptService receiptService;
    @MockitoBean
    private TmsTrackEventService trackEventService;
    @MockitoBean
    private TmsVehicleService vehicleService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private FileApi fileApi;

    private Long customerId;

    @BeforeEach
    public void setUpCustomer() {
        customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        bindPartyUser(TmsPartyTypeEnum.CUSTOMER, customerId, 100L);
        bindPartyUser(TmsPartyTypeEnum.CUSTOMER, createCustomer("其它货主", TmsSettlementMethodEnum.CASH), 101L);
    }

    @Test
    public void testCreateOrder_success() {
        // 调用
        Long orderId = shipperPortalOrderService.createOrder(buildOrder(), 100L);
        // 断言：待受理，货主由服务端绑定确定，不产生运费
        TmsOrderDO order = orderService.getOrder(orderId);
        assertEquals(TmsOrderStatusEnum.PENDING_ACCEPT.getStatus(), order.getStatus());
        assertEquals(customerId, order.getCustomerId());
        assertEquals(TmsOrderSourceTypeEnum.SHIPPER.getType(), order.getSourceType());
        assertEquals(0L, order.getReceivableAmount());
        // 断言：受理后，货主不能修改、取消
        orderService.acceptOrder(new TmsOrderAcceptReqVO().setId(orderId).setReceivableAmount(260000L));
        assertServiceException(() -> shipperPortalOrderService.updateOrder(buildOrder().setId(orderId), 100L),
                ORDER_CONCURRENT_UPDATE);
        assertServiceException(() -> shipperPortalOrderService.cancelOrder(new ShipperPortalOrderCancelReqVO()
                .setId(orderId).setReason("计划变更"), 100L), ORDER_CANCEL_FAIL_STATUS);
    }

    @Test
    public void testShipperPortal_otherCustomerForbidden() {
        // 准备参数
        Long orderId = shipperPortalOrderService.createOrder(buildOrder(), 100L);

        // 调用，并断言异常：其它货主不能查看、修改、取消、查轨迹、下载回单
        assertServiceException(() -> shipperPortalOrderService.getOrder(orderId, 101L), ORDER_NOT_EXISTS);
        assertServiceException(() -> shipperPortalOrderService.cancelOrder(new ShipperPortalOrderCancelReqVO()
                .setId(orderId).setReason("越权"), 101L), ORDER_NOT_EXISTS);
        assertServiceException(() -> shipperPortalTransitService.getPodList(orderId, 101L), ORDER_NOT_EXISTS);
        assertServiceException(() -> shipperPortalTransitService.getExceptionList(orderId, 101L), ORDER_NOT_EXISTS);

        // 调用，并断言异常：未绑定货主的账号不能下单
        assertServiceException(() -> shipperPortalOrderService.createOrder(buildOrder(), 102L),
                PARTY_USER_NO_BINDING);
    }

    @Test
    public void testGetOrderPage_statuses() {
        // 准备参数：一笔待受理，一笔已受理
        Long orderId = shipperPortalOrderService.createOrder(buildOrder(), 100L);
        Long acceptedOrderId = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);

        // 调用，并断言：按订单状态数组筛选，为空时返回全部
        assertEquals(orderId, getOrderPageIds(TmsOrderStatusEnum.PENDING_ACCEPT).get(0));
        assertEquals(acceptedOrderId, getOrderPageIds(TmsOrderStatusEnum.PENDING_DISPATCH).get(0));
        assertEquals(2, getOrderPageIds(TmsOrderStatusEnum.PENDING_ACCEPT, TmsOrderStatusEnum.PENDING_DISPATCH).size());
        assertEquals(2, getOrderPageIds().size());
    }

    private List<Long> getOrderPageIds(TmsOrderStatusEnum... statuses) {
        return convertList(shipperPortalOrderService.getOrderPage(new ShipperPortalOrderPageReqVO()
                .setStatuses(convertList(Arrays.asList(statuses), TmsOrderStatusEnum::getStatus)), 100L).getList(),
                TmsOrderDO::getId);
    }

    @Test
    public void testShipperStatement_permission() {
        // 准备参数：草稿对账单
        Long orderId = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        Long statementId = createStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER,
                customerId, convertList(getFees(orderId, null), TmsFeeDO::getId));

        // 调用，并断言异常：草稿时，货主不可见
        assertServiceException(() -> shipperPortalStatementService.getStatement(statementId, 100L),
                STATEMENT_NOT_EXISTS);

        // 调用：确认后，货主可见，其它货主不可见
        confirmStatement(statementId);
        // 断言
        assertEquals(statementId, shipperPortalStatementService.getStatement(statementId, 100L).getId());
        assertServiceException(() -> shipperPortalStatementService.getStatement(statementId, 101L),
                STATEMENT_NOT_EXISTS);
        ShipperPortalStatementConfirmReqVO confirmReqVO = new ShipperPortalStatementConfirmReqVO()
                .setId(statementId).setNetAmount(260000L);
        assertServiceException(() -> shipperPortalStatementService.confirmStatement(confirmReqVO, 101L),
                STATEMENT_NOT_EXISTS);

        // 调用：反确认
        statementService.unconfirmStatement(statementId);
        // 断言：货主不再可见
        assertServiceException(() -> shipperPortalStatementService.getStatement(statementId, 100L),
                STATEMENT_NOT_EXISTS);
    }

    private ShipperPortalOrderSaveReqVO buildOrder() {
        return new ShipperPortalOrderSaveReqVO().setSenderName("宝钢一号库")
                .setSenderMobile("13800001024").setSenderAreaId(AREA_LOAD).setSenderAddress("富锦路 888 号")
                .setReceiverName("昆山总装厂").setReceiverMobile("13800002048").setReceiverAreaId(AREA_UNLOAD)
                .setReceiverAddress("花桥大道 1 号").setGoods(Collections.singletonList(
                        new ShipperPortalOrderSaveReqVO.Goods().setGoodsName("热轧卷板").setCount(10)
                                .setWeight(new BigDecimal("6.5")).setVolume(new BigDecimal("18"))));
    }

    private Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
    }

    private Long bindPartyUser(TmsPartyTypeEnum partyType, Long partyId, Long userId) {
        return partyUserService.bindPartyUser(new TmsPartyUserBindReqVO().setPartyType(partyType.getType())
                .setPartyId(partyId).setUserId(userId));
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

    private void confirmStatement(Long statementId) {
        statementService.confirmStatement(new TmsStatementConfirmReqVO().setId(statementId)
                .setExpectedNetAmount(statementService.getStatement(statementId).getNetAmount()), USER_ID);
    }

    private Long createConfirmedStatement(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                          Collection<Long> feeIds) {
        Long statementId = createStatement(direction, partyType, partyId, feeIds);
        confirmStatement(statementId);
        return statementId;
    }

}
