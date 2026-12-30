package cn.iocoder.yudao.module.tms.controller.admin.md.driver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverUpdateStatusReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsDriverAccountStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCapacityStateRespBO;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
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

@Tag(name = "管理后台 - TMS 司机")
@RestController
@RequestMapping("/tms/driver")
@Validated
public class TmsDriverController {

    @Resource
    private TmsDriverService driverService;
    @Resource
    private TmsCarrierService carrierService;
    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    private TmsCertService certService;

    @Resource
    private AdminUserApi adminUserApi;

    @PostMapping("/create")
    @Operation(summary = "新增司机")
    @PreAuthorize("@ss.hasPermission('tms:driver:create')")
    public CommonResult<Long> createDriver(@Valid @RequestBody TmsDriverSaveReqVO createReqVO) {
        return success(driverService.createDriver(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新司机")
    @PreAuthorize("@ss.hasPermission('tms:driver:update')")
    public CommonResult<Boolean> updateDriver(@Valid @RequestBody TmsDriverSaveReqVO updateReqVO) {
        driverService.updateDriver(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新司机状态")
    @PreAuthorize("@ss.hasPermission('tms:driver:update')")
    public CommonResult<Boolean> updateDriverStatus(@Valid @RequestBody TmsDriverUpdateStatusReqVO reqVO) {
        driverService.updateDriverStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除司机")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:driver:delete')")
    public CommonResult<Boolean> deleteDriver(@RequestParam("id") Long id) {
        driverService.deleteDriver(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询司机")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:driver:query')")
    public CommonResult<TmsDriverRespVO> getDriver(@RequestParam("id") Long id) {
        TmsDriverDO driver = driverService.getDriver(id);
        return success(buildDriverDetail(driver));
    }

    @GetMapping("/page")
    @Operation(summary = "查询司机分页", description = "身份证号脱敏")
    @PreAuthorize("@ss.hasPermission('tms:driver:query')")
    public CommonResult<PageResult<TmsDriverRespVO>> getDriverPage(@Valid TmsDriverPageReqVO pageReqVO) {
        PageResult<TmsDriverDO> pageResult = driverService.getDriverPage(pageReqVO);
        List<TmsDriverRespVO> list = buildDriverDetailList(pageResult.getList());
        list.forEach(vo -> vo.setIdCardNo(DesensitizedUtil.idCardNum(vo.getIdCardNo(), 4, 4)));
        return success(new PageResult<>(list, pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询司机精简列表", description = "包含启用和停用的司机；证照过期、未开通账号的都保留")
    @Parameters({
            @Parameter(name = "status", description = "状态", example = "0"),
            @Parameter(name = "ownershipType", description = "归属", example = "1"),
            @Parameter(name = "carrierId", description = "承运商编号", example = "1024")
    })
    public CommonResult<List<TmsDriverRespVO>> getSimpleDriverList(
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "ownershipType", required = false) Integer ownershipType,
            @RequestParam(value = "carrierId", required = false) Long carrierId) {
        List<TmsDriverDO> list = driverService.getSimpleDriverList(status, ownershipType, carrierId);
        return success(convertList(list, driver -> new TmsDriverRespVO().setId(driver.getId()).setStatus(driver.getStatus())
                .setName(driver.getName()).setMobile(DesensitizedUtil.mobilePhone(driver.getMobile()))
                .setOwnershipType(driver.getOwnershipType())
                .setCarrierId(driver.getCarrierId()).setLicenseType(driver.getLicenseType())
                .setDefaultVehicleId(driver.getDefaultVehicleId())));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出司机 Excel", description = "手机号、身份证号脱敏")
    @PreAuthorize("@ss.hasPermission('tms:driver:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportDriverExcel(@Valid TmsDriverPageReqVO pageReqVO,
                                  HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsDriverDO> drivers = driverService.getDriverPage(pageReqVO).getList();
        List<TmsDriverRespVO> list = buildDriverDetailList(drivers);
        list.forEach(vo -> vo.setMobile(DesensitizedUtil.mobilePhone(vo.getMobile()))
                .setIdCardNo(DesensitizedUtil.idCardNum(vo.getIdCardNo(), 4, 4)));
        ExcelUtils.write(response, "司机.xls", "数据", TmsDriverRespVO.class, list);
    }

    // ========== VO 拼装 ==========

    private TmsDriverRespVO buildDriverDetail(TmsDriverDO driver) {
        if (driver == null) {
            return null;
        }
        return buildDriverDetailList(Collections.singletonList(driver)).get(0);
    }

    private List<TmsDriverRespVO> buildDriverDetailList(List<TmsDriverDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, TmsCarrierDO> carrierMap = carrierService.getCarrierMap(
                convertSet(list, TmsDriverDO::getCarrierId, driver -> driver.getCarrierId() != null));
        Map<Long, TmsVehicleDO> vehicleMap = vehicleService.getVehicleMap(
                convertSet(list, TmsDriverDO::getDefaultVehicleId, driver -> driver.getDefaultVehicleId() != null));
        Map<Long, TmsCapacityStateRespBO> stateMap = certService.getDriverStateMap(list, LocalDate.now());
        Map<Long, TmsPartyUserDO> partyUserMap = partyUserService.getPartyUserMapByPartyIds(
                TmsPartyTypeEnum.DRIVER.getType(), convertSet(list, TmsDriverDO::getId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(partyUserMap.values(), TmsPartyUserDO::getUserId));
        return BeanUtils.toBean(list, TmsDriverRespVO.class, vo -> {
            // 1. 拼接承运商、默认车辆
            MapUtils.findAndThen(carrierMap, vo.getCarrierId(), carrier -> vo.setCarrierName(carrier.getName()));
            MapUtils.findAndThen(vehicleMap, vo.getDefaultVehicleId(),
                    vehicle -> vo.setDefaultVehiclePlateNo(vehicle.getPlateNo()));
            // 2. 拼接可派状态
            TmsCapacityStateRespBO state = stateMap.get(vo.getId());
            vo.setCertState(state.getCertState()).setCertRemainDays(state.getCertRemainDays())
                    .setDispatchable(CollUtil.isEmpty(state.getBlocks()))
                    .setReasons(CollUtil.unionAll(state.getBlocks(), state.getWarns())); // 禁派原因在前
            // 3. 拼接账号信息，未开通账号不影响派车
            TmsPartyUserDO partyUser = partyUserMap.get(vo.getId());
            if (partyUser == null) {
                vo.setAccountState(TmsDriverAccountStateEnum.UNBOUND.getState());
                return;
            }
            vo.setPartyUserId(partyUser.getId())
                    .setAccountState(CommonStatusEnum.isEnable(partyUser.getStatus())
                    ? TmsDriverAccountStateEnum.ENABLED.getState() : TmsDriverAccountStateEnum.DISABLED.getState());
            MapUtils.findAndThen(userMap, partyUser.getUserId(), user -> vo.setAccountUserName(user.getNickname())
                    .setMobileMismatch(StrUtil.isNotEmpty(user.getMobile())
                            && ObjUtil.notEqual(user.getMobile(), vo.getMobile())));
        });
    }

}
