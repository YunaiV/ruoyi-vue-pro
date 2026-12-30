package cn.iocoder.yudao.module.tms.controller.admin.order.agreement;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementUpdateStatusReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementItemDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - TMS 价格协议")
@RestController
@RequestMapping("/tms/price-agreement")
@Validated
public class TmsPriceAgreementController {

    @Resource
    private TmsPriceAgreementService priceAgreementService;
    @Resource
    private TmsCustomerService customerService;
    @Resource
    private TmsCarrierService carrierService;

    @PostMapping("/create")
    @Operation(summary = "新增价格协议")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:create') and "
            + "(#createReqVO.enable != true or @ss.hasPermission('tms:price-agreement:update-status'))")
    public CommonResult<Long> createPriceAgreement(@Valid @RequestBody TmsPriceAgreementSaveReqVO createReqVO) {
        return success(priceAgreementService.createPriceAgreement(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新价格协议", description = "只支持已停用、未被使用的协议")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:update') and "
            + "(#updateReqVO.enable != true or @ss.hasPermission('tms:price-agreement:update-status'))")
    public CommonResult<Boolean> updatePriceAgreement(@Valid @RequestBody TmsPriceAgreementSaveReqVO updateReqVO) {
        priceAgreementService.updatePriceAgreement(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新价格协议状态")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:update-status')")
    public CommonResult<Boolean> updatePriceAgreementStatus(
            @Valid @RequestBody TmsPriceAgreementUpdateStatusReqVO reqVO) {
        priceAgreementService.updatePriceAgreementStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除价格协议", description = "只支持已停用、未被使用的协议")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:delete')")
    public CommonResult<Boolean> deletePriceAgreement(@RequestParam("id") Long id) {
        priceAgreementService.deletePriceAgreement(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询价格协议", description = "包含协议明细")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:query')")
    public CommonResult<TmsPriceAgreementRespVO> getPriceAgreement(@RequestParam("id") Long id) {
        TmsPriceAgreementDO agreement = priceAgreementService.getPriceAgreement(id);
        return success(buildPriceAgreementDetail(agreement));
    }

    @GetMapping("/page")
    @Operation(summary = "查询价格协议分页")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:query')")
    public CommonResult<PageResult<TmsPriceAgreementRespVO>> getPriceAgreementPage(
            @Valid TmsPriceAgreementPageReqVO pageReqVO) {
        PageResult<TmsPriceAgreementDO> pageResult = priceAgreementService.getPriceAgreementPage(pageReqVO);
        return success(new PageResult<>(buildPriceAgreementDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/calculate")
    @Operation(summary = "试算价格")
    @PreAuthorize("@ss.hasAnyPermissions('tms:price-agreement:calculate', 'tms:price-agreement:query', "
            + "'tms:order:create', 'tms:order:update', 'tms:order:query')")
    public CommonResult<TmsPriceCalculateRespVO> calculatePrice(@Valid @RequestBody TmsPriceCalculateReqVO reqVO) {
        return success(priceAgreementService.calculatePrice(reqVO));
    }

    @GetMapping("/calculate-by-trip")
    @Operation(summary = "按派车单试算应付", description = "只支持外协车次")
    @Parameter(name = "tripId", description = "派车单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:calculate')")
    public CommonResult<TmsPriceCalculateRespVO> calculatePriceByTrip(@RequestParam("tripId") Long tripId) {
        return success(priceAgreementService.calculatePriceByTripId(tripId));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出价格协议 Excel")
    @PreAuthorize("@ss.hasPermission('tms:price-agreement:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPriceAgreementExcel(@Valid TmsPriceAgreementPageReqVO pageReqVO,
                                          HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsPriceAgreementDO> list = priceAgreementService.getPriceAgreementPage(pageReqVO).getList();
        ExcelUtils.write(response, "价格协议.xls", "数据", TmsPriceAgreementRespVO.class,
                buildPriceAgreementDetailList(list));
    }

    // ========== VO 拼装 ==========

    private TmsPriceAgreementRespVO buildPriceAgreementDetail(TmsPriceAgreementDO agreement) {
        if (agreement == null) {
            return null;
        }
        // 1. 拼接协议
        TmsPriceAgreementRespVO vo = buildPriceAgreementDetailList(Collections.singletonList(agreement)).get(0);
        // 2. 拼接协议明细
        List<TmsPriceAgreementItemDO> items = priceAgreementService.getPriceAgreementItemList(agreement.getId());
        return vo.setItems(BeanUtils.toBean(items, TmsPriceAgreementRespVO.Item.class, item -> item
                .setStartAreaName(AreaUtils.format(item.getStartAreaId(), "/"))
                .setEndAreaName(AreaUtils.format(item.getEndAreaId(), "/"))));
    }

    private List<TmsPriceAgreementRespVO> buildPriceAgreementDetailList(List<TmsPriceAgreementDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Integer receivable = TmsFeeDirectionEnum.RECEIVABLE.getDirection();
        Map<Long, TmsCustomerDO> customerMap = customerService.getCustomerMap(convertSet(list,
                TmsPriceAgreementDO::getPartnerId, item -> receivable.equals(item.getDirection())));
        Map<Long, TmsCarrierDO> carrierMap = carrierService.getCarrierMap(convertSet(list,
                TmsPriceAgreementDO::getPartnerId, item -> !receivable.equals(item.getDirection())));
        return BeanUtils.toBean(list, TmsPriceAgreementRespVO.class, vo -> {
            if (receivable.equals(vo.getDirection())) {
                MapUtils.findAndThen(customerMap, vo.getPartnerId(),
                        customer -> vo.setPartnerName(customer.getName()));
            } else {
                MapUtils.findAndThen(carrierMap, vo.getPartnerId(), carrier -> vo.setPartnerName(carrier.getName()));
            }
        });
    }

}
