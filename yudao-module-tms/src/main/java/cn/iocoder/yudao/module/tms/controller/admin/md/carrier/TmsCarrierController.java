package cn.iocoder.yudao.module.tms.controller.admin.md.carrier;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.DesensitizedUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierUpdateStatusReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.service.md.capacity.TmsCapacityCheckService;
import cn.iocoder.yudao.module.tms.service.md.capacity.bo.TmsCapacityStateBO;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import java.util.Set;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - TMS 承运商")
@RestController
@RequestMapping("/tms/carrier")
@Validated
public class TmsCarrierController {

    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    private TmsDriverService driverService;
    @Resource
    private TmsCapacityCheckService capacityCheckService;

    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @PostMapping("/create")
    @Operation(summary = "新增承运商")
    @PreAuthorize("@ss.hasPermission('tms:carrier:create')")
    public CommonResult<Long> createCarrier(@Valid @RequestBody TmsCarrierSaveReqVO createReqVO) {
        return success(carrierService.createCarrier(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新承运商")
    @PreAuthorize("@ss.hasPermission('tms:carrier:update')")
    public CommonResult<Boolean> updateCarrier(@Valid @RequestBody TmsCarrierSaveReqVO updateReqVO) {
        carrierService.updateCarrier(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新承运商状态")
    @PreAuthorize("@ss.hasPermission('tms:carrier:update')")
    public CommonResult<Boolean> updateCarrierStatus(@Valid @RequestBody TmsCarrierUpdateStatusReqVO reqVO) {
        carrierService.updateCarrierStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除承运商")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:carrier:delete')")
    public CommonResult<Boolean> deleteCarrier(@RequestParam("id") Long id) {
        carrierService.deleteCarrier(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询承运商", description = "收款账号脱敏；拥有更新权限时返回完整账号，用于编辑")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:carrier:query')")
    public CommonResult<TmsCarrierRespVO> getCarrier(@RequestParam("id") Long id) {
        TmsCarrierDO carrier = carrierService.getCarrier(id);
        if (carrier == null) {
            return success(null);
        }
        TmsCarrierRespVO vo = buildCarrierVOList(Collections.singletonList(carrier)).get(0);
        if (securityFrameworkService.hasPermission("tms:carrier:update")) {
            vo.setBankAccount(carrier.getBankAccount());
        }
        return success(vo);
    }

    @GetMapping("/page")
    @Operation(summary = "查询承运商分页")
    @PreAuthorize("@ss.hasPermission('tms:carrier:query')")
    public CommonResult<PageResult<TmsCarrierRespVO>> getCarrierPage(@Valid TmsCarrierPageReqVO pageReqVO) {
        PageResult<TmsCarrierDO> pageResult = carrierService.getCarrierPage(pageReqVO);
        return success(new PageResult<>(buildCarrierVOList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询承运商精简列表", description = "包含启用和停用的承运商，主要用于前端的下拉选项")
    @Parameter(name = "status", description = "状态", example = "0")
    public CommonResult<List<TmsCarrierRespVO>> getSimpleCarrierList(
            @RequestParam(value = "status", required = false) Integer status) {
        List<TmsCarrierDO> list = carrierService.getSimpleCarrierList(status);
        Map<Long, TmsCapacityStateBO> stateMap = capacityCheckService.getCarrierStateMap(list, LocalDate.now());
        return success(convertList(list, carrier -> new TmsCarrierRespVO().setId(carrier.getId()).setStatus(carrier.getStatus())
                .setCode(carrier.getCode()).setName(carrier.getName())
                .setSettlementMethod(carrier.getSettlementMethod())
                .setCertState(stateMap.get(carrier.getId()).getCertState())
                .setCertRemainDays(stateMap.get(carrier.getId()).getCertRemainDays())));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出承运商 Excel", description = "收款账号脱敏")
    @PreAuthorize("@ss.hasPermission('tms:carrier:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportCarrierExcel(@Valid TmsCarrierPageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsCarrierDO> list = carrierService.getCarrierPage(pageReqVO).getList();
        ExcelUtils.write(response, "承运商.xls", "数据", TmsCarrierRespVO.class, buildCarrierVOList(list));
    }

    // ==================== VO 拼装 ====================

    private List<TmsCarrierRespVO> buildCarrierVOList(List<TmsCarrierDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Set<Long> carrierIds = convertSet(list, TmsCarrierDO::getId);
        Map<Long, List<TmsVehicleDO>> vehicleMap = convertMultiMap(
                vehicleService.getVehicleListByCarrierIds(carrierIds), TmsVehicleDO::getCarrierId);
        Map<Long, List<TmsDriverDO>> driverMap = convertMultiMap(
                driverService.getDriverListByCarrierIds(carrierIds), TmsDriverDO::getCarrierId);
        Map<Long, TmsCapacityStateBO> stateMap = capacityCheckService.getCarrierStateMap(list, LocalDate.now());
        return BeanUtils.toBean(list, TmsCarrierRespVO.class, vo -> vo
                .setBankAccount(DesensitizedUtil.bankCard(vo.getBankAccount()))
                .setVehicleCount((long) CollUtil.size(vehicleMap.get(vo.getId())))
                .setDriverCount((long) CollUtil.size(driverMap.get(vo.getId())))
                .setCertState(stateMap.get(vo.getId()).getCertState())
                .setCertRemainDays(stateMap.get(vo.getId()).getCertRemainDays()));
    }

}
