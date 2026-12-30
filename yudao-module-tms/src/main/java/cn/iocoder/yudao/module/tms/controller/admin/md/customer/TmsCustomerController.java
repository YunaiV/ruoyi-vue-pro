package cn.iocoder.yudao.module.tms.controller.admin.md.customer;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerUpdateStatusReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - TMS 货主")
@RestController
@RequestMapping("/tms/customer")
@Validated
public class TmsCustomerController {

    @Resource
    private TmsCustomerService customerService;
    @Resource
    private TmsPartyUserService partyUserService;

    @Resource
    private AdminUserApi adminUserApi;

    @PostMapping("/create")
    @Operation(summary = "新增货主")
    @PreAuthorize("@ss.hasPermission('tms:customer:create')")
    public CommonResult<Long> createCustomer(@Valid @RequestBody TmsCustomerSaveReqVO createReqVO) {
        return success(customerService.createCustomer(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新货主")
    @PreAuthorize("@ss.hasPermission('tms:customer:update')")
    public CommonResult<Boolean> updateCustomer(@Valid @RequestBody TmsCustomerSaveReqVO updateReqVO) {
        customerService.updateCustomer(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新货主状态")
    @PreAuthorize("@ss.hasPermission('tms:customer:update')")
    public CommonResult<Boolean> updateCustomerStatus(@Valid @RequestBody TmsCustomerUpdateStatusReqVO reqVO) {
        customerService.updateCustomerStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除货主")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:customer:delete')")
    public CommonResult<Boolean> deleteCustomer(@RequestParam("id") Long id) {
        customerService.deleteCustomer(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询货主")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:customer:query')")
    public CommonResult<TmsCustomerRespVO> getCustomer(@RequestParam("id") Long id) {
        TmsCustomerDO customer = customerService.getCustomer(id);
        return success(buildCustomerDetail(customer));
    }

    @GetMapping("/page")
    @Operation(summary = "查询货主分页")
    @PreAuthorize("@ss.hasPermission('tms:customer:query')")
    public CommonResult<PageResult<TmsCustomerRespVO>> getCustomerPage(@Valid TmsCustomerPageReqVO pageReqVO) {
        PageResult<TmsCustomerDO> pageResult = customerService.getCustomerPage(pageReqVO);
        return success(new PageResult<>(buildCustomerDetailList(pageResult.getList(), true), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询货主精简列表", description = "包含启用和停用的货主，主要用于前端的下拉选项")
    @Parameter(name = "status", description = "状态", example = "0")
    public CommonResult<List<TmsCustomerRespVO>> getSimpleCustomerList(
            @RequestParam(value = "status", required = false) Integer status) {
        List<TmsCustomerDO> list = customerService.getSimpleCustomerList(status);
        return success(convertList(list, customer -> new TmsCustomerRespVO().setId(customer.getId()).setStatus(customer.getStatus())
                .setCode(customer.getCode()).setName(customer.getName()).setShortName(customer.getShortName())
                .setSettlementMethod(customer.getSettlementMethod())));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出货主 Excel")
    @PreAuthorize("@ss.hasPermission('tms:customer:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportCustomerExcel(@Valid TmsCustomerPageReqVO pageReqVO,
                                    HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsCustomerDO> list = customerService.getCustomerPage(pageReqVO).getList();
        ExcelUtils.write(response, "货主.xls", "数据", TmsCustomerRespVO.class, buildCustomerDetailList(list, false));
    }

    // ========== VO 拼装 ==========

    private TmsCustomerRespVO buildCustomerDetail(TmsCustomerDO customer) {
        if (customer == null) {
            return null;
        }
        return buildCustomerDetailList(Collections.singletonList(customer), false).get(0);
    }

    private List<TmsCustomerRespVO> buildCustomerDetailList(List<TmsCustomerDO> list, boolean withPartyUserCount) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, List<TmsPartyUserDO>> partyUserMap = withPartyUserCount
                ? convertMultiMap(partyUserService.getPartyUserList(
                        TmsPartyTypeEnum.CUSTOMER.getType(), convertSet(list, TmsCustomerDO::getId)),
                        TmsPartyUserDO::getPartyId)
                : Collections.emptyMap();
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list,
                TmsCustomerDO::getPrincipalUserId, customer -> customer.getPrincipalUserId() != null));
        return BeanUtils.toBean(list, TmsCustomerRespVO.class, vo -> {
            if (withPartyUserCount) {
                vo.setPartyUserCount((long) CollUtil.size(partyUserMap.get(vo.getId())));
            }
            MapUtils.findAndThen(userMap, vo.getPrincipalUserId(),
                    user -> vo.setPrincipalUserName(user.getNickname()));
        });
    }

}
