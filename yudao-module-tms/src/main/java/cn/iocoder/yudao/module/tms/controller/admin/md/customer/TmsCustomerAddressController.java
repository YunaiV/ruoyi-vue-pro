package cn.iocoder.yudao.module.tms.controller.admin.md.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerAddressListReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerAddressRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerAddressSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerAddressDO;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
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

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - TMS 货主常用地址")
@RestController
@RequestMapping("/tms/customer-address")
@Validated
public class TmsCustomerAddressController {

    @Resource
    private TmsCustomerAddressService customerAddressService;

    @PostMapping("/create")
    @Operation(summary = "新增货主常用地址")
    @PreAuthorize("@ss.hasPermission('tms:customer:update')")
    public CommonResult<Long> createCustomerAddress(@Valid @RequestBody TmsCustomerAddressSaveReqVO createReqVO) {
        return success(customerAddressService.createCustomerAddress(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新货主常用地址")
    @PreAuthorize("@ss.hasPermission('tms:customer:update')")
    public CommonResult<Boolean> updateCustomerAddress(@Valid @RequestBody TmsCustomerAddressSaveReqVO updateReqVO) {
        customerAddressService.updateCustomerAddress(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除货主常用地址")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:customer:update')")
    public CommonResult<Boolean> deleteCustomerAddress(@RequestParam("id") Long id) {
        customerAddressService.deleteCustomerAddress(id);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "查询货主常用地址列表", description = "默认地址在前")
    @PreAuthorize("@ss.hasPermission('tms:customer:query')")
    public CommonResult<List<TmsCustomerAddressRespVO>> getCustomerAddressList(
            @Valid TmsCustomerAddressListReqVO listReqVO) {
        List<TmsCustomerAddressDO> list = customerAddressService.getCustomerAddressList(listReqVO.getCustomerId(),
                listReqVO.getAddressType());
        return success(BeanUtils.toBean(list, TmsCustomerAddressRespVO.class,
                vo -> vo.setAreaName(AreaUtils.format(vo.getAreaId(), "/"))));
    }

}
