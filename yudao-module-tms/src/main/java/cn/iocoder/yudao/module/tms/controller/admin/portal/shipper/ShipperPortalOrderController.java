package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalAddressRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderPageRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerAddressDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.portal.shipper.ShipperPortalOrderService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 货主端托运订单")
@RestController
@RequestMapping("/tms/portal/shipper/order")
@Validated
public class ShipperPortalOrderController {

    @Resource
    private ShipperPortalOrderService shipperPortalOrderService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsReceiptService receiptService;

    @GetMapping("/address-simple-list")
    @Operation(summary = "查询常用地址列表")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-order:create')")
    public CommonResult<List<ShipperPortalAddressRespVO>> getAddressSimpleList() {
        List<TmsCustomerAddressDO> addresses = shipperPortalOrderService.getAddressList(getLoginUserId());
        return success(BeanUtils.toBean(addresses, ShipperPortalAddressRespVO.class,
                address -> address.setAreaName(AreaUtils.format(address.getAreaId(), "/"))));
    }

    @GetMapping("/page")
    @Operation(summary = "查询托运订单分页")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-order:query')")
    public CommonResult<PageResult<ShipperPortalOrderPageRespVO>> getOrderPage(
            @Valid ShipperPortalOrderPageReqVO pageReqVO) {
        PageResult<TmsOrderDO> pageResult = shipperPortalOrderService.getOrderPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildOrderDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询托运订单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-order:query')")
    public CommonResult<ShipperPortalOrderRespVO> getOrder(@RequestParam("id") Long id) {
        TmsOrderDO order = shipperPortalOrderService.getOrder(id, getLoginUserId());
        return success(buildOrderDetail(order));
    }

    @PostMapping("/create")
    @Operation(summary = "新增托运订单")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-order:create')")
    public CommonResult<Long> createOrder(@Valid @RequestBody ShipperPortalOrderSaveReqVO createReqVO) {
        return success(shipperPortalOrderService.createOrder(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "更新托运订单", description = "只支持待受理")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-order:update')")
    public CommonResult<Boolean> updateOrder(@Valid @RequestBody ShipperPortalOrderSaveReqVO updateReqVO) {
        shipperPortalOrderService.updateOrder(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "取消托运订单", description = "只支持待受理")
    @PreAuthorize("@ss.hasPermission('tms:portal-shipper-order:cancel')")
    public CommonResult<Boolean> cancelOrder(@Valid @RequestBody ShipperPortalOrderCancelReqVO reqVO) {
        shipperPortalOrderService.cancelOrder(reqVO, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private ShipperPortalOrderRespVO buildOrderDetail(TmsOrderDO order) {
        if (order == null) {
            return null;
        }
        // 1. 查询货物明细、批次、回单
        Set<Long> orderIds = Collections.singleton(order.getId());
        List<TmsOrderItemDO> items = orderService.getOrderItemList(orderIds);
        List<TmsTripOrderDO> tripOrders = tripService.getActiveTripOrderListByOrderIds(orderIds);
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(orderIds);
        // 2. 拼接结果；只复制白名单字段
        ShipperPortalOrderRespVO vo = BeanUtils.toBean(order, ShipperPortalOrderRespVO.class);
        fillOrder(vo, order, items);
        vo.setSenderAreaName(AreaUtils.format(order.getSenderAreaId(), "/"))
                .setReceiverAreaName(AreaUtils.format(order.getReceiverAreaId(), "/"));
        vo.setGoods(BeanUtils.toBean(items, ShipperPortalOrderRespVO.Goods.class))
                .setDeclaredValue(items.stream().allMatch(item -> item.getAmount() == null) ? null
                        : CollectionUtils.sum(filterList(items, item -> item.getAmount() != null),
                        TmsOrderItemDO::getAmount))
                .setLoadedCount(tripOrders.size()).setSignedCount(receipts.size());
        return vo;
    }

    private List<ShipperPortalOrderPageRespVO> buildOrderDetailList(List<TmsOrderDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, List<TmsOrderItemDO>> itemMap = orderService.getOrderItemMapByOrderIds(
                convertSet(list, TmsOrderDO::getId));
        return convertList(list, order -> fillOrder(new ShipperPortalOrderPageRespVO(), order,
                itemMap.get(order.getId())));
    }

    private ShipperPortalOrderPageRespVO fillOrder(ShipperPortalOrderPageRespVO vo, TmsOrderDO order,
                                                   List<TmsOrderItemDO> items) {
        vo.setId(order.getId()).setOrderNo(order.getNo()).setCustomerOrderNo(order.getSourceNo())
                .setCustomerName(order.getCustomerName()).setStatus(order.getStatus())
                .setOriginCity(TmsTripUtils.getCityName(order.getSenderAreaId()))
                .setDestinationCity(TmsTripUtils.getCityName(order.getReceiverAreaId()))
                .setConsigneeName(order.getReceiverName()).setTotalCount(order.getPlannedCount())
                .setTotalWeight(order.getPlannedWeight()).setTotalVolume(order.getPlannedVolume())
                .setCreateTime(order.getCreateTime());
        if (CollUtil.isNotEmpty(items)) {
            vo.setGoodsName(items.get(0).getGoodsName() + (items.size() > 1 ? "等" : ""));
        }
        return vo;
    }

}
