package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.system.api.logger.OperateLogApi;
import cn.iocoder.yudao.module.system.api.logger.dto.OperateLogPageReqDTO;
import cn.iocoder.yudao.module.system.api.logger.dto.OperateLogRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripOperateLogPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripOperateLogRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripReassignReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateLoadedReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.enums.PermissionConstants;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.TMS_TRIP_TYPE;

@Tag(name = "管理后台 - TMS 派车单")
@RestController
@RequestMapping("/tms/trip")
@Validated
public class TmsTripController {

    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsTransitExecutionService transitExecutionService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsProfitService profitService;

    @Resource
    private SecurityFrameworkService securityFrameworkService;
    @Resource
    private OperateLogApi operateLogApi;

    @PostMapping("/create")
    @Operation(summary = "新增派车单")
    @PreAuthorize("@ss.hasPermission('tms:trip:create') and (@ss.hasPermission('tms:trip:update-cost')"
            + " or (#createReqVO.payableAmount == null and #createReqVO.priceAgreementId == null))")
    public CommonResult<Long> createTrip(@Valid @RequestBody TmsTripCreateReqVO createReqVO) {
        return success(tripService.createTrip(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新派车单的配载")
    @PreAuthorize("@ss.hasPermission('tms:trip:update')")
    public CommonResult<Boolean> updateTrip(@Valid @RequestBody TmsTripUpdateReqVO updateReqVO) {
        tripService.updateTrip(updateReqVO);
        return success(true);
    }

    @PutMapping("/reassign")
    @Operation(summary = "改派派车单")
    @PreAuthorize("@ss.hasPermission('tms:trip:reassign')")
    public CommonResult<Boolean> reassignTrip(@Valid @RequestBody TmsTripReassignReqVO reqVO) {
        tripService.reassignTrip(reqVO);
        return success(true);
    }

    @PutMapping("/update-loaded")
    @Operation(summary = "修正派车单的实装量")
    @PreAuthorize("@ss.hasPermission('tms:trip:update-loaded')")
    public CommonResult<Boolean> updateTripLoaded(@Valid @RequestBody TmsTripUpdateLoadedReqVO reqVO) {
        tripService.updateTripLoaded(reqVO);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "作废派车单")
    @PreAuthorize("@ss.hasPermission('tms:trip:cancel')")
    public CommonResult<Boolean> cancelTrip(@Valid @RequestBody TmsTripCancelReqVO reqVO) {
        tripService.cancelTrip(reqVO);
        return success(true);
    }

    @PutMapping("/depart")
    @Operation(summary = "派车单发车")
    @PreAuthorize("@ss.hasPermission('tms:trip:depart')")
    public CommonResult<Boolean> departTrip(@Valid @RequestBody TmsTripDepartReqVO reqVO) {
        transitExecutionService.departTrip(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/stop/arrive")
    @Operation(summary = "经停站到达")
    @PreAuthorize("@ss.hasPermission('tms:trip:operate-stop')")
    public CommonResult<Boolean> arriveTripStop(@Valid @RequestBody TmsTripStopArriveReqVO reqVO) {
        transitExecutionService.arriveTripStop(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/stop/finish")
    @Operation(summary = "经停站装卸完成")
    @PreAuthorize("@ss.hasPermission('tms:trip:operate-stop')")
    public CommonResult<Boolean> finishTripStop(@Valid @RequestBody TmsTripStopFinishReqVO reqVO) {
        transitExecutionService.finishTripStop(reqVO, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询派车单", description = "包含经停站、配载订单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:trip:query')")
    public CommonResult<TmsTripRespVO> getTrip(@RequestParam("id") Long id) {
        TmsTripDO trip = tripService.getTrip(id);
        return success(buildTripDetail(trip));
    }

    @GetMapping("/page")
    @Operation(summary = "查询派车单分页")
    @PreAuthorize("@ss.hasPermission('tms:trip:query')")
    public CommonResult<PageResult<TmsTripRespVO>> getTripPage(@Valid TmsTripPageReqVO pageReqVO) {
        PageResult<TmsTripDO> pageResult = tripService.getTripPage(pageReqVO);
        return success(new PageResult<>(buildTripDetailList(pageResult.getList(), false), pageResult.getTotal()));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出派车单 Excel")
    @PreAuthorize("@ss.hasPermission('tms:trip:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportTripExcel(@Valid TmsTripPageReqVO pageReqVO, HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsTripDO> list = tripService.getTripPage(pageReqVO).getList();
        ExcelUtils.write(response, "派车单.xls", "数据", TmsTripRespVO.class, buildTripDetailList(list, false));
    }

    @GetMapping("/get-transit")
    @Operation(summary = "查询在途和异常登记所需的车次与配载信息")
    @Parameter(name = "id", description = "派车单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('tms:track-event:query', 'tms:track-event:create', 'tms:track-event:sign',"
            + " 'tms:exception:create')")
    public CommonResult<TmsTripRespVO> getTransitTrip(@RequestParam("id") Long id) {
        TmsTripDO trip = tripService.getTrip(id);
        return success(buildTransitTripDetail(trip));
    }

    @GetMapping("/exception-simple-list")
    @Operation(summary = "查询异常上报可选派车单精简列表")
    @Parameter(name = "no", description = "派车单号")
    @PreAuthorize("@ss.hasPermission('tms:exception:create')")
    public CommonResult<List<TmsTripRespVO>> getExceptionTripSimpleList(
            @RequestParam(value = "no", required = false) String no) {
        TmsTripPageReqVO reqVO = new TmsTripPageReqVO().setNo(no);
        reqVO.setPageSize(20);
        List<TmsTripDO> trips = tripService.getTripPage(reqVO).getList();
        return success(convertList(trips,
                trip -> new TmsTripRespVO().setId(trip.getId()).setNo(trip.getNo())
                        .setVehicleNo(trip.getVehicleNo()).setDriverName(trip.getDriverName())));
    }

    @GetMapping("/operate-log-page")
    @Operation(summary = "获得派车单操作日志分页")
    @PreAuthorize("@ss.hasPermission('tms:trip:query')")
    public CommonResult<PageResult<TmsTripOperateLogRespVO>> getTripOperateLogPage(
            @Valid TmsTripOperateLogPageReqVO pageReqVO) {
        OperateLogPageReqDTO reqDTO = new OperateLogPageReqDTO()
                .setType(TMS_TRIP_TYPE).setBizId(pageReqVO.getTripId());
        reqDTO.setPageNo(pageReqVO.getPageNo()).setPageSize(pageReqVO.getPageSize());
        PageResult<OperateLogRespDTO> pageResult = operateLogApi.getOperateLogPage(reqDTO);
        return success(BeanUtils.toBean(pageResult, TmsTripOperateLogRespVO.class));
    }

    // ========== VO 拼装 ==========

    private TmsTripRespVO buildTripDetail(TmsTripDO trip) {
        if (trip == null) {
            return null;
        }
        return buildTripDetailList(Collections.singletonList(trip), true).get(0);
    }

    private TmsTripRespVO buildTransitTripDetail(TmsTripDO trip) {
        if (trip == null) {
            return null;
        }
        // 只返回在途操作需要的字段，排除成本、联系方式和站点凭证
        TmsTripRespVO data = buildTripDetail(trip);
        // TODO DONE @AI：看看为什么 beanutils 为什么不用噢。什么出发点噢？是因为 agents md 没声明么？；规范已有声明（BE-VO-007），这里是有意手动组装白名单：在途权限不含成本、司机手机号和站点凭证，整对象拷贝会带出这些字段，后续新增敏感字段也会默认泄露
        return new TmsTripRespVO().setId(data.getId()).setNo(data.getNo()).setStatus(data.getStatus())
                .setDriverName(data.getDriverName()).setVehicleNo(data.getVehicleNo())
                .setDepartTime(data.getDepartTime()).setFinishTime(data.getFinishTime())
                .setRouteSummary(data.getRouteSummary()).setOrderCount(data.getOrderCount())
                .setStopCount(data.getStopCount()).setFinishedStopCount(data.getFinishedStopCount())
                .setOrders(convertList(data.getOrders(), item -> new TmsTripRespVO.Order()
                        .setOrderId(item.getOrderId()).setOrderNo(item.getOrderNo())
                        .setCustomerName(item.getCustomerName()).setMeasureType(item.getMeasureType())
                        .setLoadedMeasure(item.getLoadedMeasure()).setLoadedWeight(item.getLoadedWeight())
                        .setReceiptStatus(item.getReceiptStatus())));
    }

    private List<TmsTripRespVO> buildTripDetailList(List<TmsTripDO> list, boolean includeItems) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量查询经停站、配载、承运商、均摊成本
        Set<Long> tripIds = convertSet(list, TmsTripDO::getId);
        Map<Long, List<TmsTripStopDO>> stopMap = tripService.getTripStopMapByTripIds(tripIds);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = tripService.getTripOrderMapByTripIds(tripIds);
        Map<Long, TmsCarrierDO> carrierMap = carrierService.getCarrierMap(
                convertSet(list, TmsTripDO::getCarrierId, trip -> trip.getCarrierId() != null));
        // TODO DONE @AI：代码里，不要写死 permission，一定要静态枚举，agents md 看看呢；已新增 PermissionConstants，TMS 内 4 处 hasPermission 都改为引用常量，AGENTS.md 方案 B 第 9 条已约束
        boolean costVisible = securityFrameworkService.hasPermission(PermissionConstants.TRIP_QUERY_COST);
        Map<Long, Map<Long, Long>> allocatedCostMap = costVisible
                ? profitService.getAllocatedCostMap(tripIds) : Collections.emptyMap();
        // 2. 拼接结果
        return BeanUtils.toBean(list, TmsTripRespVO.class, vo -> {
            List<TmsTripStopDO> stops = stopMap.getOrDefault(vo.getId(), Collections.emptyList());
            List<TmsTripOrderDO> tripOrders = tripOrderMap.getOrDefault(vo.getId(), Collections.emptyList());
            MapUtils.findAndThen(carrierMap, vo.getCarrierId(), carrier -> vo.setCarrierName(carrier.getName()));
            vo.setRouteSummary(TmsTripUtils.buildRouteSummary(stops)).setOrderCount(tripOrders.size())
                    .setTotalWeight(sumBigDecimal(tripOrders, TmsTripOrderDO::getLoadedWeight))
                    .setStopCount(stops.size())
                    .setFinishedStopCount((int) CollectionUtils.count(stops, TmsTripUtils::isStopFinished));
            MapUtils.findAndThen(allocatedCostMap, vo.getId(),
                    costMap -> vo.setSharedCost(CollectionUtils.sum(costMap.values(), cost -> cost)));
            if (includeItems) {
                vo.setStops(buildStopVOList(stops, tripOrders)).setOrders(buildOrderVOList(tripOrders,
                        allocatedCostMap.getOrDefault(vo.getId(), Collections.emptyMap())));
            }
        });
    }

    private List<TmsTripRespVO.Stop> buildStopVOList(List<TmsTripStopDO> stops, List<TmsTripOrderDO> tripOrders) {
        return BeanUtils.toBean(stops, TmsTripRespVO.Stop.class, vo -> vo
                .setAreaName(AreaUtils.format(vo.getAreaId(), "/"))
                .setOrderIds(convertList(TmsTripUtils.getStopTripOrders(vo.getId(), tripOrders),
                        TmsTripOrderDO::getOrderId)));
    }

    private List<TmsTripRespVO.Order> buildOrderVOList(List<TmsTripOrderDO> tripOrders,
                                                       Map<Long, Long> allocatedCostMap) {
        if (CollUtil.isEmpty(tripOrders)) {
            return Collections.emptyList();
        }
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(tripOrders, TmsTripOrderDO::getOrderId));
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByTripId(tripOrders.get(0).getTripId());
        Map<Long, TmsReceiptDO> receiptMap = convertMap(receipts, TmsReceiptDO::getOrderId);
        return BeanUtils.toBean(tripOrders, TmsTripRespVO.Order.class, vo -> {
            TmsOrderDO order = orderMap.get(vo.getOrderId());
            vo.setOrderNo(order.getNo()).setCustomerName(order.getCustomerName())
                    .setMeasureType(order.getMeasureType()).setAllocatedCost(allocatedCostMap.get(vo.getOrderId()))
                    .setRemainingMeasure(order.getPlannedMeasure().subtract(order.getDispatchedMeasure()));
            MapUtils.findAndThen(receiptMap, vo.getOrderId(), receipt -> vo.setReceiptStatus(receipt.getStatus()));
        });
    }

}
