package cn.iocoder.yudao.module.tms.controller.admin.finance.fee;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeSummaryRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitSummaryRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitService;
import cn.iocoder.yudao.module.tms.service.finance.fee.bo.TmsProfitStatRespBO;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Tag(name = "管理后台 - TMS 费用毛利")
@RestController
@RequestMapping("/tms/fee")
@Validated
public class TmsFeeController {

    @Resource
    private TmsFeeService feeService;
    @Resource
    private TmsProfitService profitService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsStatementService statementService;

    @PostMapping("/create")
    @Operation(summary = "新增费用")
    @PreAuthorize("@ss.hasPermission('tms:fee:create')")
    public CommonResult<Long> createFee(@Valid @RequestBody TmsFeeCreateReqVO createReqVO) {
        return success(feeService.createFee(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新费用", description = "只支持未入账的人工费用、派车应付")
    @PreAuthorize("@ss.hasPermission('tms:fee:update')")
    public CommonResult<Boolean> updateFee(@Valid @RequestBody TmsFeeUpdateReqVO updateReqVO) {
        feeService.updateFee(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除费用", description = "只支持未入账的人工费用、派车应付")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:fee:delete')")
    public CommonResult<Boolean> deleteFee(@RequestParam("id") Long id) {
        feeService.deleteFee(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询费用")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:fee:query')")
    public CommonResult<TmsFeeRespVO> getFee(@RequestParam("id") Long id) {
        TmsFeeDO fee = feeService.getFee(id);
        return success(buildFeeDetail(fee));
    }

    @GetMapping("/page")
    @Operation(summary = "查询费用分页")
    @PreAuthorize("@ss.hasPermission('tms:fee:query')")
    public CommonResult<PageResult<TmsFeeRespVO>> getFeePage(@Valid TmsFeePageReqVO pageReqVO) {
        PageResult<TmsFeeDO> pageResult = feeService.getFeePage(pageReqVO);
        return success(new PageResult<>(buildFeeDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get-summary")
    @Operation(summary = "查询费用汇总")
    @PreAuthorize("@ss.hasPermission('tms:fee:query')")
    public CommonResult<TmsFeeSummaryRespVO> getFeeSummary(@Valid TmsFeePageReqVO reqVO) {
        return success(feeService.getFeeSummary(reqVO));
    }

    @GetMapping("/profit-page")
    @Operation(summary = "查询毛利分页")
    @PreAuthorize("@ss.hasPermission('tms:fee:profit')")
    public CommonResult<PageResult<TmsProfitRespVO>> getProfitPage(@Valid TmsProfitPageReqVO pageReqVO) {
        return success(profitService.getProfitPage(pageReqVO));
    }

    @GetMapping("/profit-summary")
    @Operation(summary = "查询毛利汇总")
    @PreAuthorize("@ss.hasPermission('tms:fee:profit')")
    public CommonResult<TmsProfitSummaryRespVO> getProfitSummary(
            @RequestParam(value = "createTime", required = false)
            @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND) LocalDateTime[] createTime) {
        TmsProfitStatRespBO stat = profitService.getProfitStat(ArrayUtil.get(createTime, 0), ArrayUtil.get(createTime, 1));
        long payableAmount = stat.getDirectCost() + stat.getAllocatedCost();
        return success(BeanUtils.toBean(stat, TmsProfitSummaryRespVO.class).setPayableAmount(payableAmount)
                .setProfit(stat.getReceivableAmount() - payableAmount));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出费用 Excel")
    @PreAuthorize("@ss.hasPermission('tms:fee:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportFeeExcel(@Valid TmsFeePageReqVO pageReqVO, HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsFeeDO> list = feeService.getFeePage(pageReqVO).getList();
        ExcelUtils.write(response, "费用流水.xls", "数据", TmsFeeRespVO.class, buildFeeDetailList(list));
    }

    // ========== VO 拼装 ==========

    private TmsFeeRespVO buildFeeDetail(TmsFeeDO fee) {
        if (fee == null) {
            return null;
        }
        return buildFeeDetailList(Collections.singletonList(fee)).get(0);
    }

    private List<TmsFeeRespVO> buildFeeDetailList(List<TmsFeeDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(list, TmsFeeDO::getOrderId, fee -> fee.getOrderId() != null));
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(
                convertSet(list, TmsFeeDO::getTripId, fee -> fee.getTripId() != null));
        Map<Long, TmsStatementDO> statementMap = statementService.getStatementMap(
                convertSet(list, TmsFeeDO::getStatementId, fee -> fee.getStatementId() != null));
        return BeanUtils.toBean(list, TmsFeeRespVO.class, vo -> {
            MapUtils.findAndThen(orderMap, vo.getOrderId(), order -> vo.setOrderNo(order.getNo()));
            MapUtils.findAndThen(tripMap, vo.getTripId(), trip -> vo.setTripNo(trip.getNo()));
            MapUtils.findAndThen(statementMap, vo.getStatementId(),
                    statement -> vo.setStatementNo(statement.getNo()));
        });
    }

}
