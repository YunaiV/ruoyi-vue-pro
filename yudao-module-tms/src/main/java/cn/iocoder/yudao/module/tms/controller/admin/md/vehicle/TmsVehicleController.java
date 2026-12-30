package cn.iocoder.yudao.module.tms.controller.admin.md.vehicle;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehiclePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleUpdateStatusReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCapacityStateRespBO;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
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

import java.io.IOException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - TMS 车辆")
@RestController
@RequestMapping("/tms/vehicle")
@Validated
public class TmsVehicleController {

    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsCertService certService;

    @PostMapping("/create")
    @Operation(summary = "新增车辆")
    @PreAuthorize("@ss.hasPermission('tms:vehicle:create')")
    public CommonResult<Long> createVehicle(@Valid @RequestBody TmsVehicleSaveReqVO createReqVO) {
        return success(vehicleService.createVehicle(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新车辆")
    @PreAuthorize("@ss.hasPermission('tms:vehicle:update')")
    public CommonResult<Boolean> updateVehicle(@Valid @RequestBody TmsVehicleSaveReqVO updateReqVO) {
        vehicleService.updateVehicle(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新车辆状态")
    @PreAuthorize("@ss.hasPermission('tms:vehicle:update')")
    public CommonResult<Boolean> updateVehicleStatus(@Valid @RequestBody TmsVehicleUpdateStatusReqVO reqVO) {
        vehicleService.updateVehicleStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除车辆")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:vehicle:delete')")
    public CommonResult<Boolean> deleteVehicle(@RequestParam("id") Long id) {
        vehicleService.deleteVehicle(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询车辆")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:vehicle:query')")
    public CommonResult<TmsVehicleRespVO> getVehicle(@RequestParam("id") Long id) {
        TmsVehicleDO vehicle = vehicleService.getVehicle(id);
        return success(buildVehicleDetail(vehicle));
    }

    @GetMapping("/page")
    @Operation(summary = "查询车辆分页")
    @PreAuthorize("@ss.hasPermission('tms:vehicle:query')")
    public CommonResult<PageResult<TmsVehicleRespVO>> getVehiclePage(@Valid TmsVehiclePageReqVO pageReqVO) {
        PageResult<TmsVehicleDO> pageResult = vehicleService.getVehiclePage(pageReqVO);
        return success(new PageResult<>(buildVehicleDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询车辆精简列表", description = "包含启用和停用的车辆，主要用于前端的下拉选项")
    @Parameters({
            @Parameter(name = "status", description = "状态", example = "0"),
            @Parameter(name = "vehicleCategory", description = "类别", example = "1"),
            @Parameter(name = "ownershipType", description = "归属", example = "1"),
            @Parameter(name = "carrierId", description = "承运商编号", example = "1024")
    })
    public CommonResult<List<TmsVehicleRespVO>> getSimpleVehicleList(
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "vehicleCategory", required = false) Integer vehicleCategory,
            @RequestParam(value = "ownershipType", required = false) Integer ownershipType,
            @RequestParam(value = "carrierId", required = false) Long carrierId) {
        List<TmsVehicleDO> list = vehicleService.getSimpleVehicleList(status, vehicleCategory, ownershipType, carrierId);
        return success(convertList(list, vehicle -> new TmsVehicleRespVO().setId(vehicle.getId())
                .setStatus(vehicle.getStatus())
                .setPlateNo(vehicle.getPlateNo()).setVehicleCategory(vehicle.getVehicleCategory())
                .setOwnershipType(vehicle.getOwnershipType()).setCarrierId(vehicle.getCarrierId())
                .setVehicleType(vehicle.getVehicleType()).setLoadWeight(vehicle.getLoadWeight())
                .setLoadVolume(vehicle.getLoadVolume()).setDefaultTrailerId(vehicle.getDefaultTrailerId())));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出车辆 Excel")
    @PreAuthorize("@ss.hasPermission('tms:vehicle:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportVehicleExcel(@Valid TmsVehiclePageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsVehicleDO> list = vehicleService.getVehiclePage(pageReqVO).getList();
        ExcelUtils.write(response, "车辆.xls", "数据", TmsVehicleRespVO.class, buildVehicleDetailList(list));
    }

    // ========== VO 拼装 ==========

    private TmsVehicleRespVO buildVehicleDetail(TmsVehicleDO vehicle) {
        if (vehicle == null) {
            return null;
        }
        return buildVehicleDetailList(Collections.singletonList(vehicle)).get(0);
    }

    private List<TmsVehicleRespVO> buildVehicleDetailList(List<TmsVehicleDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, TmsCarrierDO> carrierMap = carrierService.getCarrierMap(
                convertSet(list, TmsVehicleDO::getCarrierId, vehicle -> vehicle.getCarrierId() != null));
        Map<Long, TmsVehicleDO> trailerMap = vehicleService.getVehicleMap(
                convertSet(list, TmsVehicleDO::getDefaultTrailerId, vehicle -> vehicle.getDefaultTrailerId() != null));
        Map<Long, TmsCapacityStateRespBO> stateMap = certService.getVehicleStateMap(list, LocalDate.now());
        return BeanUtils.toBean(list, TmsVehicleRespVO.class, vo -> {
            MapUtils.findAndThen(carrierMap, vo.getCarrierId(), carrier -> vo.setCarrierName(carrier.getName()));
            MapUtils.findAndThen(trailerMap, vo.getDefaultTrailerId(),
                    trailer -> vo.setDefaultTrailerPlateNo(trailer.getPlateNo()));
            TmsCapacityStateRespBO state = stateMap.get(vo.getId());
            vo.setCertState(state.getCertState()).setCertRemainDays(state.getCertRemainDays())
                    .setDispatchable(CollUtil.isEmpty(state.getBlocks()))
                    .setReasons(CollUtil.unionAll(state.getBlocks(), state.getWarns())); // 禁派原因在前
        });
    }

}
