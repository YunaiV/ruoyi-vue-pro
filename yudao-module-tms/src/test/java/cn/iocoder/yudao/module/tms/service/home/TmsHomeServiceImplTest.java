package cn.iocoder.yudao.module.tms.service.home;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeFinanceRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeLicenseRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeSummaryRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderAcceptReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.mysql.order.TmsOrderMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link TmsHomeServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsHomeServiceImpl.class, TmsCustomerServiceImpl.class, TmsCarrierServiceImpl.class, TmsCertServiceImpl.class,
        TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class, TmsOrderServiceImpl.class, TmsTripServiceImpl.class,
        TmsReceiptServiceImpl.class, TmsExceptionServiceImpl.class, TmsFeeServiceImpl.class, TmsProfitServiceImpl.class,
        TmsStatementServiceImpl.class, TmsNoRedisDAO.class})
public class TmsHomeServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 上海市宝山区
     */
    private static final Integer AREA_LOAD = 310113;
    /**
     * 江苏省昆山市
     */
    private static final Integer AREA_UNLOAD = 320583;
    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsHomeServiceImpl homeService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsCarrierServiceImpl carrierService;
    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsVehicleServiceImpl vehicleService;
    @Resource
    private TmsOrderServiceImpl orderService;

    @Resource
    private TmsOrderMapper orderMapper;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsPartyUserService partyUserService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testGetHomeSummary_withoutTenant() {
        // 关闭多租户时，请求没有租户上下文
        TenantContextHolder.clear();

        // 调用，并断言：首页数据可用，重复查询结果一致
        TmsHomeSummaryRespVO summary = homeService.getHomeSummary();
        assertEquals(0L, summary.getTodayOrderCount());
        assertEquals(summary.getTodayOrderCount(), homeService.getHomeSummary().getTodayOrderCount());
        assertEquals(0, summary.getLicenseWarnings().size());
        assertEquals(0, homeService.getFinanceTrend(1).get(0).getTicketCount());
        assertEquals(3, homeService.getFinanceTrend(3).size());
    }

    @Test
    public void testGetHomeSummary_acceptYesterdayOrder() {
        // 准备参数：昨天提交的货主单和今天仍在等待受理的订单
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId = orderService.createOrder(buildOrder(customerId, TmsTransportModeEnum.FTL, "10", "20", 5, null),
                TmsOrderSourceTypeEnum.SHIPPER);
        orderMapper.update(null, new LambdaUpdateWrapper<TmsOrderDO>().eq(TmsOrderDO::getId, orderId)
                .set(TmsOrderDO::getCreateTime, LocalDate.now().minusDays(1).atStartOfDay()));
        orderService.createOrder(buildOrder(customerId, TmsTransportModeEnum.FTL, "5", "10", 3, null),
                TmsOrderSourceTypeEnum.SHIPPER);

        // 调用：今天受理昨天的订单，另录入一笔内部订单
        orderService.acceptOrder(new TmsOrderAcceptReqVO().setId(orderId).setReceivableAmount(300000L));
        createOrder(customerId, TmsTransportModeEnum.FTL, "6", "8", 1, 100000L);
        TmsHomeSummaryRespVO summary = homeService.getHomeSummary();
        // 断言：两笔已受理的订单均计入，未受理的除外
        assertEquals(2L, summary.getTodayOrderCount());
        assertEquals(2L, summary.getPendingDispatchCount());
    }

    @Test
    public void testGetHomeSummary_licenseWarnings() {
        // 准备参数：车辆证照分别于昨天、今天、30 天后和 31 天后到期，承运商经营许可证也已过期
        LocalDate today = LocalDate.now();
        Long vehicleId = createVehicleWithoutCert(null, "30");
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_LICENSE, today.minusDays(1));
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_TRANSPORT, today);
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_COMPULSORY, today.plusDays(30));
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_COMMERCIAL, today.plusDays(31));
        Long carrierId = carrierService.createCarrier(new TmsCarrierSaveReqVO().setName("华运物流")
                .setCarrierType(1).setContactName("陈经理")
                .setContactMobile("13800000000").setSettlementMethod(TmsSettlementMethodEnum.CASH.getMethod())
                .setAccountPeriodDays(0));
        createCert(TmsCertOwnerTypeEnum.CARRIER, carrierId, TmsCertTypeEnum.CARRIER_LICENSE, today.minusDays(2));

        // 调用
        TmsHomeSummaryRespVO summary = homeService.getHomeSummary();
        List<TmsHomeLicenseRespVO> list = summary.getLicenseWarnings();
        // 断言：首页只预警车辆和司机，含第 30 天，排除第 31 天
        assertEquals(1L, summary.getLicenseExpiredCount());
        assertEquals(2L, summary.getLicenseExpiringCount());
        assertEquals(3, list.size());
        assertEquals(-1, list.get(0).getRemainDays());
        assertEquals(30, list.get(2).getRemainDays());
    }

    @Test
    public void testGetFinanceTrend_noCost() {
        // 准备参数：只有一笔未归集成本的订单
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        createOrder(customerId, TmsTransportModeEnum.FTL, "6", "8", 1, 100000L);

        // 调用
        TmsHomeFinanceRespVO finance = homeService.getFinanceTrend(1).get(0);
        // 断言：单票毛利不以应收替代，空值供页面显示破折号
        assertEquals(1, finance.getTicketCount());
        assertEquals(0, finance.getCostedTicketCount());
        assertNull(finance.getAvgProfitPerTicket());
    }

    private Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
    }

    private Long createVehicleWithoutCert(Long carrierId, String loadWeight) {
        return vehicleService.createVehicle(new TmsVehicleSaveReqVO().setPlateNo("沪B8" + SEQUENCE.incrementAndGet())
                .setPlateColor(2)
                .setVehicleCategory(TmsVehicleCategoryEnum.MAIN.getCategory())
                .setOwnershipType(getOwnershipType(carrierId)).setCarrierId(carrierId)
                .setVehicleType(4).setLoadWeight(new BigDecimal(loadWeight))
                .setLoadVolume(new BigDecimal("100")));
    }

    private Long createCert(TmsCertOwnerTypeEnum ownerType, Long ownerId, TmsCertTypeEnum type, LocalDate expireDate) {
        return certService.createCert(new TmsCertSaveReqVO().setOwnerType(ownerType.getType()).setOwnerId(ownerId)
                .setCertificateType(type.getType()).setStartDate(LocalDate.now().minusYears(2))
                .setExpireDate(expireDate));
    }

    private Integer getOwnershipType(Long carrierId) {
        return (carrierId == null ? TmsOwnershipTypeEnum.SELF : TmsOwnershipTypeEnum.OUTSOURCE).getType();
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

}
