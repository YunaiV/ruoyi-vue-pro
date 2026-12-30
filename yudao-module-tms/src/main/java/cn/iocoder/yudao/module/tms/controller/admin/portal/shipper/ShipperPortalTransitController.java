package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalExceptionRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalPodRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalTimelineRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalTransitPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalTransitPageRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.service.portal.shipper.ShipperPortalOrderService;
import cn.iocoder.yudao.module.tms.service.portal.shipper.ShipperPortalTransitService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.PORTAL_FILE_NOT_EXISTS;

@Tag(name = "管理后台 - TMS 货主端轨迹与回单")
@RestController
@RequestMapping("/tms/portal/shipper/transit")
@Validated
public class ShipperPortalTransitController {

    @Resource
    private ShipperPortalOrderService shipperPortalOrderService;
    @Resource
    private ShipperPortalTransitService shipperPortalTransitService;
    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsExceptionService exceptionService;

    @GetMapping("/page")
    @Operation(summary = "查询轨迹与回单分页")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-transit:query')")
    public CommonResult<PageResult<ShipperPortalTransitPageRespVO>> getTransitPage(
            @Valid ShipperPortalTransitPageReqVO pageReqVO) {
        ShipperPortalOrderPageReqVO orderPageReqVO = BeanUtils.toBean(pageReqVO, ShipperPortalOrderPageReqVO.class);
        PageResult<TmsOrderDO> pageResult = shipperPortalOrderService.getOrderPage(orderPageReqVO, getLoginUserId());
        return success(new PageResult<>(buildTransitDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/timeline")
    @Operation(summary = "查询订单的轨迹时间轴")
    @Parameter(name = "orderId", description = "订单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-transit:query')")
    public CommonResult<List<ShipperPortalTimelineRespVO>> getTimeline(@RequestParam("orderId") Long orderId) {
        TmsOrderDO order = shipperPortalOrderService.getOrder(orderId, getLoginUserId());
        Map<Long, List<ShipperPortalTimelineRespVO>> timelineMap = shipperPortalTransitService.getTimelineMap(
                Collections.singletonList(order));
        return success(timelineMap.get(orderId));
    }

    @GetMapping("/pod-list")
    @Operation(summary = "查询订单的电子回单列表")
    @Parameter(name = "orderId", description = "订单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-transit:query')")
    public CommonResult<List<ShipperPortalPodRespVO>> getPodList(@RequestParam("orderId") Long orderId) {
        return success(shipperPortalTransitService.getPodList(orderId, getLoginUserId()));
    }

    @GetMapping("/exception-list")
    @Operation(summary = "查询订单的异常进度列表")
    @Parameter(name = "orderId", description = "订单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-transit:query')")
    public CommonResult<List<ShipperPortalExceptionRespVO>> getExceptionList(@RequestParam("orderId") Long orderId) {
        return success(shipperPortalTransitService.getExceptionList(orderId, getLoginUserId()));
    }

    @GetMapping("/pod-download")
    @Operation(summary = "下载电子回单")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-transit:download')")
    public void downloadPod(@RequestParam("orderId") Long orderId, @RequestParam("podId") String podId,
                            HttpServletResponse response) throws IOException {
        // 1. 读取附件，每次重新校验归属和核收状态
        byte[] content = shipperPortalTransitService.getPodContent(orderId, podId, getLoginUserId());
        List<ShipperPortalPodRespVO> pods = shipperPortalTransitService.getPodList(orderId, getLoginUserId());
        ShipperPortalPodRespVO pod = findFirst(pods, item -> podId.equals(item.getPodId()));
        if (pod == null) {
            throw exception(PORTAL_FILE_NOT_EXISTS);
        }
        // 2. 输出附件，只允许当前用户的浏览器短时间缓存
        response.setHeader(HttpHeaders.CACHE_CONTROL, "private, max-age=300");
        ServletUtils.writeAttachment(response, pod.getFileName(), content);
    }

    // ========== VO 拼装 ==========

    private List<ShipperPortalTransitPageRespVO> buildTransitDetailList(List<TmsOrderDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量查询时间轴、回单、异常
        Set<Long> orderIds = convertSet(list, TmsOrderDO::getId);
        Map<Long, List<ShipperPortalTimelineRespVO>> timelineMap = shipperPortalTransitService.getTimelineMap(list);
        Map<Long, List<TmsReceiptDO>> receiptMap = receiptService.getReceiptMapByOrderIds(orderIds);
        List<TmsExceptionDO> exceptions = exceptionService.getExceptionListByOrderIds(orderIds);
        Set<Long> exceptionOrderIds = convertSet(exceptions, TmsExceptionDO::getOrderId);
        // 2. 拼接结果
        return convertList(list, order -> {
            ShipperPortalTransitPageRespVO vo = new ShipperPortalTransitPageRespVO().setOrderId(order.getId())
                    .setOrderNo(order.getNo()).setCustomerOrderNo(order.getSourceNo())
                    .setStatus(order.getStatus())
                    .setOriginCity(TmsTripUtils.getCityName(order.getSenderAreaId()))
                    .setDestinationCity(TmsTripUtils.getCityName(order.getReceiverAreaId()))
                    .setPodStatus(getPodStatus(receiptMap.get(order.getId())))
                    .setHasException(exceptionOrderIds.contains(order.getId()));
            // 最新节点取全部批次中时间最晚的；代签收时到达和签收时间相同，取后一个
            timelineMap.get(order.getId()).stream().flatMap(batch -> batch.getNodes().stream())
                    .filter(ShipperPortalTimelineRespVO.Node::getFinished)
                    .reduce((prev, next) -> next.getNodeTime().isBefore(prev.getNodeTime()) ? prev : next)
                    .ifPresent(node -> vo.setLatestNodeName(node.getNodeName()).setLatestNodeTime(node.getNodeTime()));
            return vo;
        });
    }

    private String getPodStatus(List<TmsReceiptDO> receipts) {
        if (CollUtil.isEmpty(receipts)) {
            return "无";
        }
        return anyMatch(receipts, receipt -> TmsReceiptService.isPassed(receipt)
                && CollUtil.isNotEmpty(receipt.getFileUrls())) ? "可下载" : "审核中";
    }

}
