package cn.iocoder.yudao.module.crm.controller.admin.statistics;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.rank.CrmStatisticsRankRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.rank.CrmStatisticsRankReqVO;
import cn.iocoder.yudao.module.crm.service.statistics.CrmStatisticsRankService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - CRM 排行榜统计")
@RestController
@RequestMapping("/crm/statistics-rank")
@Validated
public class CrmStatisticsRankController {

    @Resource
    private CrmStatisticsRankService rankService;

    @GetMapping("/get-contract-price-rank")
    @Operation(summary = "查询合同金额排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getContractPriceRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getContractPriceRank(rankReqVO));
    }

    @GetMapping("/get-receivable-price-rank")
    @Operation(summary = "查询回款金额排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getReceivablePriceRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getReceivablePriceRank(rankReqVO));
    }

    @GetMapping("/get-contract-count-rank")
    @Operation(summary = "查询签约合同数量排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getContractCountRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getContractCountRank(rankReqVO));
    }

    @GetMapping("/get-product-sales-rank")
    @Operation(summary = "查询产品销量排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getProductSalesRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getProductSalesRank(rankReqVO));
    }

    @GetMapping("/get-customer-count-rank")
    @Operation(summary = "查询新增客户数排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getCustomerCountRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getCustomerCountRank(rankReqVO));
    }

    @GetMapping("/get-contacts-count-rank")
    @Operation(summary = "查询新增联系人数排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getContactCountRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getContactCountRank(rankReqVO));
    }

    @GetMapping("/get-follow-count-rank")
    @Operation(summary = "查询跟进次数排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getFollowCountRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getFollowCountRank(rankReqVO));
    }

    @GetMapping("/get-follow-customer-count-rank")
    @Operation(summary = "查询跟进客户数排行榜")
    @PreAuthorize("@ss.hasPermission('crm:statistics-rank:query')")
    public CommonResult<List<CrmStatisticsRankRespVO>> getFollowCustomerCountRank(@Valid CrmStatisticsRankReqVO rankReqVO) {
        return success(rankService.getFollowCustomerCountRank(rankReqVO));
    }

}
