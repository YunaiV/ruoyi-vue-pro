package cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchDriverListReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchDriverRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchOrderRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchStopRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchVehicleListReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchVehicleRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCapacityStateRespBO;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

@Tag(name = "管理后台 - TMS 配载工作台")
@RestController
@RequestMapping("/tms/dispatch-workbench")
@Validated
public class TmsDispatchWorkbenchController {

    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    private TmsDriverService driverService;
    @Resource
    private TmsCertService certService;

    @GetMapping("/order-page")
    @Operation(summary = "查询待派订单分页")
    @PreAuthorize("@ss.hasPermission('tms:dispatch-workbench:query')")
    public CommonResult<PageResult<TmsDispatchOrderRespVO>> getDispatchOrderPage(
            @Valid TmsDispatchOrderPageReqVO pageReqVO) {
        PageResult<TmsOrderDO> pageResult = orderService.getDispatchOrderPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, TmsDispatchOrderRespVO.class, this::fillDispatchOrder));
    }

    @GetMapping("/vehicle-list")
    @Operation(summary = "查询可派车辆列表", description = "证照按计划发车日期检查")
    @PreAuthorize("@ss.hasPermission('tms:dispatch-workbench:query')")
    public CommonResult<List<TmsDispatchVehicleRespVO>> getDispatchVehicleList(
            @Valid TmsDispatchVehicleListReqVO reqVO) {
        List<TmsVehicleDO> vehicles = vehicleService.getSimpleVehicleList(CommonStatusEnum.ENABLE.getStatus(),
                reqVO.getType(), null, null);
        List<TmsVehicleDO> list = filterList(vehicles,
                vehicle -> ObjUtil.equal(vehicle.getCarrierId(), reqVO.getCarrierId())
                        || (TmsVehicleCategoryEnum.TRAILER.getCategory().equals(vehicle.getVehicleCategory())
                        && vehicle.getCarrierId() == null)); // 外协主车，允许搭配自有挂车
        Map<Long, TmsCapacityStateRespBO> stateMap = certService.getVehicleStateMap(list,
                getCheckDate(reqVO.getPlanDepartTime()));
        return success(BeanUtils.toBean(list, TmsDispatchVehicleRespVO.class, vo -> vo
                .setDispatchable(CollUtil.isEmpty(stateMap.get(vo.getId()).getBlocks()))
                .setReasons(CollUtil.unionAll(stateMap.get(vo.getId()).getBlocks(),
                        stateMap.get(vo.getId()).getWarns()))));
    }

    @GetMapping("/driver-list")
    @Operation(summary = "查询可派司机列表", description = "证照按计划发车日期检查")
    @PreAuthorize("@ss.hasPermission('tms:dispatch-workbench:query')")
    public CommonResult<List<TmsDispatchDriverRespVO>> getDispatchDriverList(@Valid TmsDispatchDriverListReqVO reqVO) {
        List<TmsDriverDO> drivers = driverService.getSimpleDriverList(CommonStatusEnum.ENABLE.getStatus(), null,
                reqVO.getCarrierId());
        List<TmsDriverDO> list = filterList(drivers,
                driver -> ObjUtil.equal(driver.getCarrierId(), reqVO.getCarrierId()));
        Map<Long, TmsCapacityStateRespBO> stateMap = certService.getDriverStateMap(list,
                getCheckDate(reqVO.getPlanDepartTime()));
        return success(BeanUtils.toBean(list, TmsDispatchDriverRespVO.class, vo -> vo
                .setDispatchable(CollUtil.isEmpty(stateMap.get(vo.getId()).getBlocks()))
                .setReasons(CollUtil.unionAll(stateMap.get(vo.getId()).getBlocks(),
                        stateMap.get(vo.getId()).getWarns()))));
    }

    @PostMapping("/generate-stops")
    @Operation(summary = "查询按订单生成的经停站")
    @PreAuthorize("@ss.hasPermission('tms:dispatch-workbench:query')")
    public CommonResult<List<TmsDispatchStopRespVO>> generateStops(
            @RequestBody @NotEmpty(message = "订单编号数组不能为空") List<Long> orderIds) {
        List<TmsTripCreateReqVO.Stop> tripStops = tripService.generateTripStops(orderIds);
        List<TmsDispatchStopRespVO> stops = BeanUtils.toBean(tripStops, TmsDispatchStopRespVO.class,
                stop -> stop.setAreaName(AreaUtils.format(stop.getAreaId(), "/")));
        for (int i = 0; i < stops.size(); i++) {
            stops.get(i).setSort(i + 1);
        }
        return success(stops);
    }

    @PostMapping("/check")
    @Operation(summary = "校验派车信息", description = "与新增派车单使用相同的校验")
    @PreAuthorize("@ss.hasPermission('tms:dispatch-workbench:query')")
    public CommonResult<TmsDispatchCheckRespVO> checkTrip(@Valid @RequestBody TmsTripCreateReqVO reqVO) {
        return success(tripService.checkTrip(reqVO));
    }

    @PostMapping("/calculate-price")
    @Operation(summary = "按派车方案试算干线应付")
    @PreAuthorize("@ss.hasPermission('tms:dispatch-workbench:query') and @ss.hasPermission('tms:trip:update-cost')"
            + " and @ss.hasPermission('tms:price-agreement:calculate')")
    public CommonResult<TmsPriceCalculateRespVO> calculateTripPrice(@Valid @RequestBody TmsTripCreateReqVO reqVO) {
        return success(tripService.calculateTripPrice(reqVO));
    }

    // ========== VO 拼装 ==========

    private void fillDispatchOrder(TmsDispatchOrderRespVO vo) {
        vo.setSenderAreaName(AreaUtils.format(vo.getSenderAreaId(), "/"))
                .setReceiverAreaName(AreaUtils.format(vo.getReceiverAreaId(), "/"))
                .setRemainingMeasure(vo.getPlannedMeasure().subtract(vo.getDispatchedMeasure()));
    }

    private LocalDate getCheckDate(LocalDateTime planDepartTime) {
        return planDepartTime != null ? planDepartTime.toLocalDate() : LocalDate.now();
    }

}
