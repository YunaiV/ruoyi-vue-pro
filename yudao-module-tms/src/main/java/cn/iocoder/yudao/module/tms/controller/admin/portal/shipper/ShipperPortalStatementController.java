package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementDisputeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementExcelVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementItemPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementItemRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementPageRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementItemDO;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import cn.iocoder.yudao.module.tms.service.portal.shipper.ShipperPortalStatementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 货主端运费对账")
@RestController
@RequestMapping("/tms/portal/shipper/statement")
@Validated
public class ShipperPortalStatementController {

    @Resource
    private ShipperPortalStatementService shipperPortalStatementService;
    @Resource
    private TmsStatementService statementService;
    @Resource
    private TmsFeeService feeService;

    @GetMapping("/page")
    @Operation(summary = "查询运费对账单分页")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-statement:query')")
    public CommonResult<PageResult<ShipperPortalStatementPageRespVO>> getStatementPage(
            @Valid ShipperPortalStatementPageReqVO pageReqVO) {
        PageResult<TmsStatementDO> pageResult = shipperPortalStatementService.getStatementPage(pageReqVO,
                getLoginUserId());
        return success(new PageResult<>(buildStatementDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询运费对账单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-statement:query')")
    public CommonResult<ShipperPortalStatementRespVO> getStatement(@RequestParam("id") Long id) {
        TmsStatementDO statement = shipperPortalStatementService.getStatement(id, getLoginUserId());
        return success(buildStatementDetail(statement));
    }

    @GetMapping("/item-page")
    @Operation(summary = "查询运费对账单明细分页")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-statement:query')")
    public CommonResult<PageResult<ShipperPortalStatementItemRespVO>> getStatementItemPage(
            @Valid ShipperPortalStatementItemPageReqVO pageReqVO) {
        return success(shipperPortalStatementService.getStatementItemPage(pageReqVO, getLoginUserId()));
    }

    @PutMapping("/confirm")
    @Operation(summary = "确认运费对账单")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-statement:confirm')")
    public CommonResult<Boolean> confirmStatement(@Valid @RequestBody ShipperPortalStatementConfirmReqVO reqVO) {
        shipperPortalStatementService.confirmStatement(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/dispute")
    @Operation(summary = "对运费对账单提出异议")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-statement:dispute')")
    public CommonResult<Boolean> disputeStatement(@Valid @RequestBody ShipperPortalStatementDisputeReqVO reqVO) {
        shipperPortalStatementService.disputeStatement(reqVO, getLoginUserId());
        return success(true);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出运费对账单明细 Excel")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-statement:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportStatementExcel(@Valid ShipperPortalStatementItemPageReqVO pageReqVO,
                                     HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ShipperPortalStatementItemRespVO> list = shipperPortalStatementService.getStatementItemPage(
                pageReqVO, getLoginUserId()).getList();
        ExcelUtils.write(response, "运费对账明细.xls", "数据", ShipperPortalStatementExcelVO.class,
                BeanUtils.toBean(list, ShipperPortalStatementExcelVO.class));
    }

    // ========== VO 拼装 ==========

    private ShipperPortalStatementRespVO buildStatementDetail(TmsStatementDO statement) {
        if (statement == null) {
            return null;
        }
        Map<Long, Integer> orderCountMap = getOrderCountMap(Collections.singletonList(statement));
        ShipperPortalStatementRespVO vo = new ShipperPortalStatementRespVO()
                .setAdjustTotal(statement.getNetAmount() - statement.getFeeAmount())
                .setDisputeReason(statement.getDisputeReason()).setDisputeTime(statement.getDisputeTime());
        fillStatement(vo, statement, orderCountMap.get(statement.getId()));
        return vo;
    }

    private List<ShipperPortalStatementPageRespVO> buildStatementDetailList(List<TmsStatementDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, Integer> orderCountMap = getOrderCountMap(list);
        return convertList(list, statement -> fillStatement(new ShipperPortalStatementPageRespVO(), statement,
                orderCountMap.get(statement.getId())));
    }

    private ShipperPortalStatementPageRespVO fillStatement(ShipperPortalStatementPageRespVO vo,
                                                           TmsStatementDO statement, Integer orderCount) {
        vo.setId(statement.getId()).setStatementNo(statement.getNo()).setCustomerName(statement.getPartyName())
                .setPeriodStart(statement.getPeriodStart()).setPeriodEnd(statement.getPeriodEnd())
                .setOrderCount(orderCount).setFreightTotal(statement.getNetAmount())
                .setPaidTotal(statement.getPaidAmount()).setPortalStatus(statement.getCustomerConfirmStatus())
                .setConfirmTime(statement.getCustomerConfirmTime());
        return vo;
    }

    private Map<Long, Integer> getOrderCountMap(List<TmsStatementDO> statements) {
        List<TmsStatementItemDO> items = statementService.getStatementItemList(
                convertSet(statements, TmsStatementDO::getId));
        List<TmsFeeDO> fees = feeService.getFeeList(
                convertSet(items, TmsStatementItemDO::getFeeId, item -> item.getFeeId() != null));
        Map<Long, List<TmsFeeDO>> feeMap = convertMultiMap(fees, TmsFeeDO::getStatementId);
        return convertMap(statements, TmsStatementDO::getId, statement -> convertSet(
                feeMap.getOrDefault(statement.getId(), Collections.emptyList()), TmsFeeDO::getOrderId).size());
    }

}
