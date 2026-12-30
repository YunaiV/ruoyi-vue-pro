package cn.iocoder.yudao.module.tms.controller.admin.transit.receipt;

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
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptCancelConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptRejectReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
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
import java.util.Set;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 回单")
@RestController
@RequestMapping("/tms/receipt")
@Validated
public class TmsReceiptController {

    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询回单分页")
    @PreAuthorize("@ss.hasPermission('tms:receipt:query')")
    public CommonResult<PageResult<TmsReceiptRespVO>> getReceiptPage(@Valid TmsReceiptPageReqVO pageReqVO) {
        PageResult<TmsReceiptDO> pageResult = receiptService.getReceiptPage(pageReqVO);
        return success(new PageResult<>(buildReceiptDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询回单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:receipt:query')")
    public CommonResult<TmsReceiptRespVO> getReceipt(@RequestParam("id") Long id) {
        TmsReceiptDO receipt = receiptService.getReceipt(id);
        return success(buildReceiptDetail(receipt));
    }

    @PutMapping("/upload")
    @Operation(summary = "上传回单")
    @PreAuthorize("@ss.hasPermission('tms:receipt:upload')")
    public CommonResult<Boolean> uploadReceipt(@Valid @RequestBody TmsReceiptUploadReqVO reqVO) {
        receiptService.uploadReceipt(reqVO);
        return success(true);
    }

    @PutMapping("/confirm")
    @Operation(summary = "核收回单")
    @PreAuthorize("@ss.hasPermission('tms:receipt:audit')")
    public CommonResult<Boolean> confirmReceipt(@Valid @RequestBody TmsReceiptConfirmReqVO reqVO) {
        receiptService.confirmReceipt(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/reject")
    @Operation(summary = "驳回回单")
    @PreAuthorize("@ss.hasPermission('tms:receipt:audit')")
    public CommonResult<Boolean> rejectReceipt(@Valid @RequestBody TmsReceiptRejectReqVO reqVO) {
        receiptService.rejectReceipt(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/cancel-confirm")
    @Operation(summary = "反核收回单")
    @PreAuthorize("@ss.hasPermission('tms:receipt:cancel-confirm')")
    public CommonResult<Boolean> cancelConfirmReceipt(@Valid @RequestBody TmsReceiptCancelConfirmReqVO reqVO) {
        receiptService.cancelConfirmReceipt(reqVO);
        return success(true);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出回单 Excel")
    @PreAuthorize("@ss.hasPermission('tms:receipt:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReceiptExcel(@Valid TmsReceiptPageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsReceiptDO> list = receiptService.getReceiptPage(pageReqVO).getList();
        ExcelUtils.write(response, "回单.xls", "数据", TmsReceiptRespVO.class, buildReceiptDetailList(list));
    }

    // ========== VO 拼装 ==========

    private TmsReceiptRespVO buildReceiptDetail(TmsReceiptDO receipt) {
        if (receipt == null) {
            return null;
        }
        return buildReceiptDetailList(Collections.singletonList(receipt)).get(0);
    }

    private List<TmsReceiptRespVO> buildReceiptDetailList(List<TmsReceiptDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量查询订单、派车单、配载、审核人、入账状态
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(convertSet(list, TmsReceiptDO::getOrderId));
        Set<Long> tripIds = convertSet(list, TmsReceiptDO::getTripId);
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(tripIds);
        List<TmsTripOrderDO> tripOrders = tripService.getTripOrderListByTripIds(tripIds);
        Map<String, TmsTripOrderDO> tripOrderMap = convertMap(tripOrders,
                item -> item.getOrderId() + "_" + item.getTripId());
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(list, TmsReceiptDO::getAuditUserId, receipt -> receipt.getAuditUserId() != null));
        Set<Long> billedIds = receiptService.getBilledReceiptIds(list);
        // 2. 拼接结果
        return convertList(list, receipt -> {
            TmsReceiptRespVO vo = BeanUtils.toBean(receipt, TmsReceiptRespVO.class)
                    .setBilled(billedIds.contains(receipt.getId()));
            if (receipt.getLoadWeight() != null && receipt.getReceiveWeight() != null) {
                vo.setDiffWeight(receipt.getReceiveWeight().subtract(receipt.getLoadWeight()));
            }
            MapUtils.findAndThen(orderMap, receipt.getOrderId(), order -> vo.setOrderNo(order.getNo())
                    .setTransportMode(order.getTransportMode()).setCustomerId(order.getCustomerId())
                    .setCustomerName(order.getCustomerName()));
            MapUtils.findAndThen(tripMap, receipt.getTripId(), trip -> vo.setTripNo(trip.getNo())
                    .setVehicleNo(trip.getVehicleNo()).setDriverName(trip.getDriverName()));
            MapUtils.findAndThen(tripOrderMap, receipt.getOrderId() + "_" + receipt.getTripId(),
                    item -> vo.setLoadedMeasure(item.getLoadedMeasure())
                            .setUnloadedMeasure(item.getUnloadedMeasure()));
            MapUtils.findAndThen(userMap, receipt.getAuditUserId(), user -> vo.setAuditUserName(user.getNickname()));
            return vo;
        });
    }

}
