package cn.iocoder.yudao.module.tms.controller.admin.order;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderAcceptReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCustomerCreditRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderDetailRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportExcelVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.enums.PermissionConstants;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.IMPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - TMS 运输订单")
@RestController
@RequestMapping("/tms/order")
@Validated
public class TmsOrderController {

    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsPriceAgreementService priceAgreementService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsExceptionService exceptionService;
    @Resource
    private TmsProfitService profitService;
    @Resource
    private TmsFeeService feeService;

    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @PostMapping("/create")
    @Operation(summary = "新增运输订单")
    @PreAuthorize("@ss.hasPermission('tms:order:create')")
    public CommonResult<Long> createOrder(@Valid @RequestBody TmsOrderSaveReqVO createReqVO) {
        return success(orderService.createOrder(createReqVO, TmsOrderSourceTypeEnum.MANUAL));
    }

    @PutMapping("/update")
    @Operation(summary = "更新运输订单")
    @PreAuthorize("@ss.hasPermission('tms:order:update')")
    public CommonResult<Boolean> updateOrder(@Valid @RequestBody TmsOrderSaveReqVO updateReqVO) {
        orderService.updateOrder(updateReqVO);
        return success(true);
    }

    @PutMapping("/accept")
    @Operation(summary = "受理货主自建订单")
    @PreAuthorize("@ss.hasPermission('tms:order:accept')")
    public CommonResult<Boolean> acceptOrder(@Valid @RequestBody TmsOrderAcceptReqVO reqVO) {
        orderService.acceptOrder(reqVO);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "取消运输订单", description = "部分调度时，结清剩余未派量")
    @PreAuthorize("@ss.hasPermission('tms:order:cancel')")
    public CommonResult<Boolean> cancelOrder(@Valid @RequestBody TmsOrderCancelReqVO reqVO) {
        orderService.cancelOrder(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除运输订单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:order:delete')")
    public CommonResult<Boolean> deleteOrder(@RequestParam("id") Long id) {
        orderService.deleteOrder(id);
        return success(true);
    }

    @GetMapping("/get-customer-credit")
    @Operation(summary = "查询货主授信使用情况", description = "超额只预警，不拦截下单")
    @Parameter(name = "customerId", description = "货主编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('tms:order:create', 'tms:order:accept')")
    public CommonResult<TmsOrderCustomerCreditRespVO> getCustomerCredit(@RequestParam("customerId") Long customerId) {
        return success(feeService.getCustomerCredit(customerId));
    }

    @GetMapping("/get")
    @Operation(summary = "查询运输订单", description = "包含货物明细、派车单、异常；毛利需要额外权限")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:order:query')")
    public CommonResult<TmsOrderDetailRespVO> getOrder(@RequestParam("id") Long id) {
        TmsOrderDO order = orderService.getOrder(id);
        return success(buildOrderDetail(order));
    }

    @GetMapping("/page")
    @Operation(summary = "查询运输订单分页")
    @PreAuthorize("@ss.hasPermission('tms:order:query')")
    public CommonResult<PageResult<TmsOrderRespVO>> getOrderPage(@Valid TmsOrderPageReqVO pageReqVO) {
        PageResult<TmsOrderDO> pageResult = orderService.getOrderPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, TmsOrderRespVO.class, this::fillAreaName));
    }

    @GetMapping("/get-status-count")
    @Operation(summary = "查询各状态的运输订单数量")
    @PreAuthorize("@ss.hasPermission('tms:order:query')")
    public CommonResult<Map<Integer, Long>> getOrderStatusCount(@Valid TmsOrderPageReqVO reqVO) {
        return success(orderService.getOrderStatusCount(reqVO));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出运输订单 Excel")
    @PreAuthorize("@ss.hasPermission('tms:order:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportOrderExcel(@Valid TmsOrderPageReqVO pageReqVO, HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsOrderDO> list = orderService.getOrderPage(pageReqVO).getList();
        ExcelUtils.write(response, "运输订单.xls", "数据", TmsOrderRespVO.class,
                BeanUtils.toBean(list, TmsOrderRespVO.class, this::fillAreaName));
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "查询运输订单的导入模板")
    @PreAuthorize("@ss.hasPermission('tms:order:import')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        TmsOrderImportExcelVO example = new TmsOrderImportExcelVO().setCustomerCode("CU001").setSourceNo("CK2612091")
                .setTransportMode(TmsTransportModeEnum.FTL.getMode())
                .setMeasureType(TmsMeasureTypeEnum.WEIGHT.getType())
                .setSenderName("发货单位").setSenderContact("张工").setSenderMobile("15601691300")
                .setSenderArea("上海市/上海市/宝山区").setSenderAddress("富锦路 888 号")
                .setReceiverName("收货单位").setReceiverContact("李经理").setReceiverMobile("15601691301")
                .setReceiverArea("江苏省/苏州市/虎丘区").setReceiverAddress("科技城 1 号").setGoodsName("热轧卷板")
                .setCount(10).setWeight(new BigDecimal("12.500")).setVolume(new BigDecimal("8.000"))
                .setFreight(new BigDecimal("4375.00"));
        ExcelUtils.write(response, "运输订单导入模板.xls", "运输订单", TmsOrderImportExcelVO.class,
                Collections.singletonList(example));
    }

    @PostMapping("/import")
    @Operation(summary = "导入运输订单")
    @Parameter(name = "file", description = "Excel 文件", required = true)
    @PreAuthorize("@ss.hasPermission('tms:order:import')")
    @ApiAccessLog(operateType = IMPORT)
    public CommonResult<TmsOrderImportRespVO> importExcel(@RequestParam("file") MultipartFile file)
            throws IOException {
        List<TmsOrderImportExcelVO> list = ExcelUtils.read(file, TmsOrderImportExcelVO.class);
        return success(orderService.importOrderList(list));
    }

    @GetMapping("/exception-simple-list")
    @Operation(summary = "查询异常上报可选订单精简列表")
    @Parameters({
            @Parameter(name = "orderNo", description = "订单号"),
            @Parameter(name = "id", description = "回显订单编号")
    })
    @PreAuthorize("@ss.hasPermission('tms:exception:create')")
    public CommonResult<List<TmsOrderRespVO>> getExceptionOrderSimpleList(
            @RequestParam(value = "orderNo", required = false) String orderNo,
            @RequestParam(value = "id", required = false) Long id) {
        List<TmsOrderDO> orders;
        if (id != null) {
            orders = orderService.getOrderList(Collections.singleton(id));
        } else {
            TmsOrderPageReqVO reqVO = new TmsOrderPageReqVO().setOrderNo(orderNo);
            reqVO.setPageSize(20);
            orders = orderService.getOrderPage(reqVO).getList();
        }
        return success(convertList(orders, order -> new TmsOrderRespVO().setId(order.getId())
                .setNo(order.getNo()).setCustomerName(order.getCustomerName())));
    }

    // ========== VO 拼装 ==========

    private void fillAreaName(TmsOrderRespVO vo) {
        vo.setSenderAreaName(AreaUtils.format(vo.getSenderAreaId(), "/"))
                .setReceiverAreaName(AreaUtils.format(vo.getReceiverAreaId(), "/"));
    }

    private TmsOrderDetailRespVO buildOrderDetail(TmsOrderDO order) {
        if (order == null) {
            return null;
        }
        // 1. 查询货物明细、价格协议
        TmsOrderDetailRespVO vo = BeanUtils.toBean(order, TmsOrderDetailRespVO.class);
        fillAreaName(vo);
        List<TmsOrderItemDO> items = orderService.getOrderItemList(Collections.singleton(order.getId()));
        vo.setItems(BeanUtils.toBean(items, TmsOrderDetailRespVO.Item.class));
        if (order.getPriceAgreementId() != null) {
            TmsPriceAgreementDO agreement = priceAgreementService.getPriceAgreement(order.getPriceAgreementId());
            vo.setPriceAgreementNo(agreement != null ? agreement.getNo() : null);
        }
        // 2. 查询派车单、异常
        boolean profitVisible = securityFrameworkService.hasPermission(PermissionConstants.FEE_PROFIT);
        vo.setTrips(buildTripVOList(order.getId(), profitVisible));
        List<TmsExceptionDO> exceptions = exceptionService.getExceptionListByOrderId(order.getId());
        vo.setExceptions(BeanUtils.toBean(exceptions, TmsOrderDetailRespVO.ExceptionItem.class));
        // 3. 查询单票毛利，需要额外权限
        vo.setProfitVisible(profitVisible);
        if (profitVisible) {
            TmsProfitRespVO profit = profitService.getOrderProfit(order.getId());
            vo.setProfit(BeanUtils.toBean(profit, TmsOrderDetailRespVO.Profit.class));
        }
        return vo;
    }

    private List<TmsOrderDetailRespVO.Trip> buildTripVOList(Long orderId, boolean costVisible) {
        List<TmsTripOrderDO> tripOrders = tripService.getTripOrderListByOrderIds(Collections.singleton(orderId));
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(convertSet(tripOrders, TmsTripOrderDO::getTripId));
        Map<Long, TmsCarrierDO> carrierMap = carrierService.getCarrierMap(
                convertSet(tripMap.values(), TmsTripDO::getCarrierId, trip -> trip.getCarrierId() != null));
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(Collections.singleton(orderId));
        Map<Long, TmsReceiptDO> receiptMap = convertMap(receipts, TmsReceiptDO::getTripId);
        Map<Long, Map<Long, Long>> allocatedCostMap = costVisible
                ? profitService.getAllocatedCostMap(tripMap.keySet()) : Collections.emptyMap();
        return convertList(tripOrders, tripOrder -> {
            TmsTripDO trip = tripMap.get(tripOrder.getTripId());
            TmsOrderDetailRespVO.Trip vo = BeanUtils.toBean(trip, TmsOrderDetailRespVO.Trip.class)
                    .setTripId(trip.getId()).setLoadedMeasure(tripOrder.getLoadedMeasure());
            // 已作废的派车单不计入订单成本
            if (costVisible) {
                vo.setAllocatedCost(TmsTripStatusEnum.CANCELED.getStatus().equals(trip.getStatus()) ? 0L
                        : allocatedCostMap.get(trip.getId()).get(orderId));
            }
            MapUtils.findAndThen(carrierMap, trip.getCarrierId(), carrier -> vo.setCarrierName(carrier.getName()));
            MapUtils.findAndThen(receiptMap, trip.getId(), receipt -> vo.setReceiptStatus(receipt.getStatus()));
            return vo;
        });
    }

}
