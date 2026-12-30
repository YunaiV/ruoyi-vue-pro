package cn.iocoder.yudao.module.tms.controller.admin.portal.driver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.framework.idempotent.core.keyresolver.impl.UserIdempotentKeyResolver;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalPodSubmitReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopCompleteReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskPageRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.portal.driver.DriverPortalTaskService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 司机端出车任务")
@RestController
@RequestMapping("/tms/portal/driver/task")
@Validated
public class DriverPortalTaskController {

    @Resource
    private DriverPortalTaskService driverPortalTaskService;
    @Resource
    private TmsTripService tripService;

    @GetMapping("/page")
    @Operation(summary = "查询出车任务分页")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-task:query')")
    public CommonResult<PageResult<DriverPortalTaskPageRespVO>> getTaskPage(
            @Valid DriverPortalTaskPageReqVO pageReqVO) {
        PageResult<TmsTripDO> pageResult = driverPortalTaskService.getTaskPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildTaskDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询出车任务")
    @Parameter(name = "id", description = "任务编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-task:query')")
    public CommonResult<DriverPortalTaskRespVO> getTask(@RequestParam("id") Long id) {
        TmsTripDO trip = driverPortalTaskService.getTask(id, getLoginUserId());
        return success(buildTaskDetail(trip));
    }

    @PutMapping("/depart")
    @Operation(summary = "发车")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-task:operate')")
    @Idempotent(timeout = 5, keyResolver = UserIdempotentKeyResolver.class, message = "正在提交，请勿重复操作")
    public CommonResult<Boolean> departTask(@Valid @RequestBody DriverPortalTaskDepartReqVO reqVO) {
        driverPortalTaskService.departTask(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/stop-arrive")
    @Operation(summary = "到达站点")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-task:operate')")
    @Idempotent(timeout = 5, keyResolver = UserIdempotentKeyResolver.class, message = "正在提交，请勿重复操作")
    public CommonResult<Boolean> arriveStop(@Valid @RequestBody DriverPortalStopArriveReqVO reqVO) {
        driverPortalTaskService.arriveStop(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/stop-complete")
    @Operation(summary = "完成本站装卸")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-task:operate')")
    @Idempotent(timeout = 5, keyResolver = UserIdempotentKeyResolver.class, message = "正在提交，请勿重复操作")
    public CommonResult<Boolean> completeStop(@Valid @RequestBody DriverPortalStopCompleteReqVO reqVO) {
        driverPortalTaskService.completeStop(reqVO, getLoginUserId());
        return success(true);
    }

    @PostMapping("/pod-submit")
    @Operation(summary = "提交签收回单", description = "大宗订单需要同时提交磅单")
    @PreAuthorize("@ss.hasPermission('tms:portal-driver-task:upload')")
    @Idempotent(timeout = 5, keyResolver = UserIdempotentKeyResolver.class, message = "正在提交，请勿重复操作")
    public CommonResult<Boolean> submitPod(@Valid @RequestBody DriverPortalPodSubmitReqVO reqVO) {
        driverPortalTaskService.submitPod(reqVO, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private DriverPortalTaskRespVO buildTaskDetail(TmsTripDO trip) {
        if (trip == null) {
            return null;
        }
        // 1. 查询站点、站点货物
        List<TmsTripStopDO> stops = tripService.getTripStopListByTripIds(Collections.singleton(trip.getId()));
        Map<Long, List<DriverPortalStopRespVO>> taskStopMap = driverPortalTaskService.getTaskStopMap(
                Collections.singletonList(trip));
        // 2. 拼接结果
        DriverPortalTaskRespVO vo = new DriverPortalTaskRespVO().setDepartTime(trip.getDepartTime())
                .setStops(taskStopMap.get(trip.getId()));
        fillTask(vo, trip, stops);
        fillNextAction(vo, trip, stops);
        return vo;
    }

    private List<DriverPortalTaskPageRespVO> buildTaskDetailList(List<TmsTripDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, List<TmsTripStopDO>> stopMap = tripService.getTripStopMapByTripIds(
                convertSet(list, TmsTripDO::getId));
        return convertList(list, trip -> fillTask(new DriverPortalTaskPageRespVO(), trip,
                stopMap.getOrDefault(trip.getId(), Collections.emptyList())));
    }

    private DriverPortalTaskPageRespVO fillTask(DriverPortalTaskPageRespVO vo, TmsTripDO trip,
                                                List<TmsTripStopDO> stops) {
        vo.setTripId(trip.getId()).setTripNo(trip.getNo()).setVehiclePlate(trip.getVehicleNo())
                .setPlanDepartTime(trip.getPlanDepartTime()).setPortalStatus(trip.getStatus())
                .setStopCount(stops.size())
                .setFinishedStopCount(filterList(stops, TmsTripUtils::isStopFinished).size());
        if (CollUtil.isNotEmpty(stops)) {
            vo.setOriginCity(TmsTripUtils.getCityName(stops.get(0).getAreaId()))
                    .setDestinationCity(TmsTripUtils.getCityName(CollUtil.getLast(stops).getAreaId()));
        }
        return vo;
    }

    private void fillNextAction(DriverPortalTaskRespVO vo, TmsTripDO trip, List<TmsTripStopDO> stops) {
        // 情况一：待发车
        if (TmsTripStatusEnum.PENDING_DEPART.getStatus().equals(trip.getStatus())) {
            vo.setNextAction("DEPART");
            return;
        }
        // 情况二：没有未完成的站点
        TmsTripStopDO nextStop = ObjUtil.defaultIfNull(
                findFirst(stops, stop -> TmsTripStopStatusEnum.ARRIVED.getStatus().equals(stop.getStatus())),
                findFirst(stops, stop -> !TmsTripUtils.isStopFinished(stop)));
        if (nextStop == null) {
            vo.setNextAction("NONE");
            return;
        }
        // 情况三：到达或完成下一站
        vo.setNextStopId(nextStop.getId()).setNextAction(
                TmsTripStopStatusEnum.ARRIVED.getStatus().equals(nextStop.getStatus()) ? "COMPLETE" : "ARRIVE");
    }

}
