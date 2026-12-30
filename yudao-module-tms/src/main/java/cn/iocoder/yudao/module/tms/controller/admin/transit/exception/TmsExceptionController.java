package cn.iocoder.yudao.module.tms.controller.admin.transit.exception;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionAdjudicateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCloseReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionRevokeReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.enums.PermissionConstants;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.util.TmsFeeUtils;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 异常理赔")
@RestController
@RequestMapping("/tms/exception")
@Validated
public class TmsExceptionController {

    @Resource
    private TmsExceptionService exceptionService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsFeeService feeService;
    @Resource
    private TmsStatementService statementService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @PostMapping("/create")
    @Operation(summary = "新增异常")
    @PreAuthorize("@ss.hasPermission('tms:exception:create')")
    public CommonResult<Long> createException(@Valid @RequestBody TmsExceptionCreateReqVO createReqVO) {
        return success(exceptionService.createException(createReqVO, TmsExceptionReportSourceEnum.DISPATCHER));
    }

    @PutMapping("/adjudicate")
    @Operation(summary = "异常定责")
    @PreAuthorize("@ss.hasPermission('tms:exception:adjudicate')")
    public CommonResult<Boolean> adjudicateException(@Valid @RequestBody TmsExceptionAdjudicateReqVO reqVO) {
        exceptionService.adjudicateException(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/close")
    @Operation(summary = "关闭异常")
    @PreAuthorize("@ss.hasPermission('tms:exception:close')")
    public CommonResult<Boolean> closeException(@Valid @RequestBody TmsExceptionCloseReqVO reqVO) {
        exceptionService.closeException(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/revoke")
    @Operation(summary = "撤销异常定责", description = "只支持关联费用未入账")
    @PreAuthorize("@ss.hasPermission('tms:exception:revoke')")
    public CommonResult<Boolean> revokeException(@Valid @RequestBody TmsExceptionRevokeReqVO reqVO) {
        exceptionService.revokeException(reqVO);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询异常", description = "关联费用需要额外权限")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:exception:query')")
    public CommonResult<TmsExceptionRespVO> getException(@RequestParam("id") Long id) {
        TmsExceptionDO tmsException = exceptionService.getException(id);
        return success(buildExceptionDetail(tmsException));
    }

    @GetMapping("/page")
    @Operation(summary = "查询异常分页")
    @PreAuthorize("@ss.hasPermission('tms:exception:query')")
    public CommonResult<PageResult<TmsExceptionRespVO>> getExceptionPage(@Valid TmsExceptionPageReqVO pageReqVO) {
        PageResult<TmsExceptionDO> pageResult = exceptionService.getExceptionPage(pageReqVO);
        return success(new PageResult<>(buildExceptionDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    // ========== VO 拼装 ==========

    private TmsExceptionRespVO buildExceptionDetail(TmsExceptionDO tmsException) {
        if (tmsException == null) {
            return null;
        }
        TmsExceptionRespVO vo = buildExceptionDetailList(Collections.singletonList(tmsException)).get(0);
        // 拼接车次的全部订单，用于定责时选择归属
        if (tmsException.getTripId() != null) {
            List<TmsTripOrderDO> tripOrders = tripService.getTripOrderListByTripIds(
                    Collections.singleton(tmsException.getTripId()));
            List<TmsOrderDO> orders = orderService.getOrderList(
                    convertSet(tripOrders, TmsTripOrderDO::getOrderId));
            vo.setOrders(BeanUtils.toBean(orders, TmsExceptionRespVO.OrderItem.class));
        }
        return vo;
    }

    private List<TmsExceptionRespVO> buildExceptionDetailList(List<TmsExceptionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1.1 批量查询订单、派车单
        Set<Long> ids = convertSet(list, TmsExceptionDO::getId);
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(list, TmsExceptionDO::getOrderId, item -> item.getOrderId() != null));
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(
                convertSet(list, TmsExceptionDO::getTripId, item -> item.getTripId() != null));
        // 1.2 批量查询费用、责任方、用户
        Map<Long, List<TmsFeeDO>> feeMap = feeService.getFeeMapByExceptionIds(ids);
        Map<String, String> partyNameMap = feeService.getPartyNameMap(convertSet(list,
                item -> TmsFeeUtils.buildPartyKey(item.getLiableType() / 10, item.getLiableId()),
                item -> item.getLiableId() != null));
        Set<Long> userIds = convertSet(list, TmsExceptionDO::getAuditUserId, item -> item.getAuditUserId() != null);
        userIds.addAll(convertSet(list, item -> NumberUtils.parseLong(item.getCreator()),
                item -> StrUtil.isNotEmpty(item.getCreator())));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        boolean feeVisible = securityFrameworkService.hasPermission(PermissionConstants.FEE_QUERY);
        // 2. 拼接结果
        return convertList(list, item -> {
            TmsExceptionRespVO vo = BeanUtils.toBean(item, TmsExceptionRespVO.class);
            MapUtils.findAndThen(orderMap, item.getOrderId(), order -> vo.setOrderNo(order.getNo()));
            MapUtils.findAndThen(tripMap, item.getTripId(), trip -> vo.setTripNo(trip.getNo()));
            if (item.getLiableId() != null) {
                vo.setLiableName(partyNameMap.get(
                        TmsFeeUtils.buildPartyKey(item.getLiableType() / 10, item.getLiableId())));
            }
            MapUtils.findAndThen(userMap, item.getAuditUserId(), user -> vo.setAuditUserName(user.getNickname()));
            MapUtils.findAndThen(userMap, NumberUtils.parseLong(item.getCreator()),
                    user -> vo.setReporterName(user.getNickname()));
            fillExceptionFees(vo, feeMap.getOrDefault(item.getId(), Collections.emptyList()), feeVisible);
            return vo;
        });
    }

    private void fillExceptionFees(TmsExceptionRespVO vo, List<TmsFeeDO> fees, boolean feeVisible) {
        vo.setBilled(anyMatch(fees, fee -> fee.getStatementId() != null));
        if (!feeVisible) {
            return;
        }
        Integer receivable = TmsFeeDirectionEnum.RECEIVABLE.getDirection();
        List<TmsFeeDO> receivableFees = filterList(fees, fee -> receivable.equals(fee.getDirection()));
        List<TmsFeeDO> payableFees = filterList(fees, fee -> !receivable.equals(fee.getDirection()));
        vo.setReceivableAmount(CollUtil.isEmpty(receivableFees) ? null
                        : (Long) CollectionUtils.sum(receivableFees, TmsFeeDO::getAmount))
                .setPayableAmount(CollUtil.isEmpty(payableFees) ? null
                        : (Long) CollectionUtils.sum(payableFees, TmsFeeDO::getAmount));
        Map<Long, TmsStatementDO> statementMap = statementService.getStatementMap(
                convertSet(fees, TmsFeeDO::getStatementId, fee -> fee.getStatementId() != null));
        vo.setFees(BeanUtils.toBean(fees, TmsExceptionRespVO.Fee.class, fee -> MapUtils.findAndThen(statementMap,
                fee.getStatementId(), statement -> fee.setStatementNo(statement.getNo()))));
    }

}
