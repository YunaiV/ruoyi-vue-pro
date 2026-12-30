package cn.iocoder.yudao.module.tms.controller.admin.finance.statement;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementAddAdjustReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementAddFeesReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidateFeeRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidatePartyReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidatePartyRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementIdReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementItemReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.finance.payment.TmsPaymentService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 对账单")
@RestController
@RequestMapping("/tms/statement")
@Validated
public class TmsStatementController {

    @Resource
    private TmsStatementService statementService;
    @Resource
    private TmsPaymentService paymentService;
    @Resource
    private TmsFeeService feeService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTripService tripService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询对账单分页")
    @PreAuthorize("@ss.hasPermission('tms:statement:query')")
    public CommonResult<PageResult<TmsStatementRespVO>> getStatementPage(@Valid TmsStatementPageReqVO pageReqVO) {
        PageResult<TmsStatementDO> pageResult = statementService.getStatementPage(pageReqVO);
        return success(new PageResult<>(buildStatementDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询对账单", description = "包含明细、关联收付款")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:statement:query')")
    public CommonResult<TmsStatementRespVO> getStatement(@RequestParam("id") Long id) {
        TmsStatementDO statement = statementService.getStatement(id);
        return success(buildStatementDetail(statement));
    }

    @GetMapping("/candidate-party-list")
    @Operation(summary = "查询待出账的往来方列表")
    @PreAuthorize("@ss.hasPermission('tms:statement:create')")
    public CommonResult<List<TmsStatementCandidatePartyRespVO>> getCandidatePartyList(
            @Valid TmsStatementCandidatePartyReqVO reqVO) {
        return success(statementService.getCandidatePartyList(reqVO));
    }

    @GetMapping("/candidate-fee-list")
    @Operation(summary = "查询待出账的费用列表")
    @PreAuthorize("@ss.hasPermission('tms:statement:create')")
    public CommonResult<List<TmsStatementCandidateFeeRespVO>> getCandidateFeeList(
            @Valid TmsStatementCandidateFeeReqVO reqVO) {
        return success(statementService.getCandidateFeeList(reqVO));
    }

    @PostMapping("/create")
    @Operation(summary = "新增对账单")
    @PreAuthorize("@ss.hasPermission('tms:statement:create')")
    public CommonResult<Long> createStatement(@Valid @RequestBody TmsStatementCreateReqVO createReqVO) {
        return success(statementService.createStatement(createReqVO));
    }

    @PutMapping("/add-fees")
    @Operation(summary = "新增对账单的费用")
    @PreAuthorize("@ss.hasPermission('tms:statement:update')")
    public CommonResult<Boolean> addStatementFees(@Valid @RequestBody TmsStatementAddFeesReqVO reqVO) {
        statementService.addStatementFees(reqVO);
        return success(true);
    }

    @PutMapping("/remove-fee")
    @Operation(summary = "移除对账单的费用")
    @PreAuthorize("@ss.hasPermission('tms:statement:update')")
    public CommonResult<Boolean> removeStatementFee(@Valid @RequestBody TmsStatementItemReqVO reqVO) {
        statementService.removeStatementFee(reqVO);
        return success(true);
    }

    @PostMapping("/add-adjust")
    @Operation(summary = "新增对账单的调差")
    @PreAuthorize("@ss.hasPermission('tms:statement:update')")
    public CommonResult<Long> addStatementAdjust(@Valid @RequestBody TmsStatementAddAdjustReqVO reqVO) {
        return success(statementService.addStatementAdjust(reqVO));
    }

    @DeleteMapping("/delete-adjust")
    @Operation(summary = "删除对账单的调差")
    @PreAuthorize("@ss.hasPermission('tms:statement:update')")
    public CommonResult<Boolean> deleteStatementAdjust(@Valid TmsStatementItemReqVO reqVO) {
        statementService.deleteStatementAdjust(reqVO);
        return success(true);
    }

    @PutMapping("/confirm")
    @Operation(summary = "确认对账单", description = "货主的应收对账单，确认后货主可见")
    @PreAuthorize("@ss.hasPermission('tms:statement:confirm')")
    public CommonResult<Boolean> confirmStatement(@Valid @RequestBody TmsStatementConfirmReqVO reqVO) {
        statementService.confirmStatement(reqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/unconfirm")
    @Operation(summary = "反确认对账单")
    @PreAuthorize("@ss.hasPermission('tms:statement:unconfirm')")
    public CommonResult<Boolean> unconfirmStatement(@Valid @RequestBody TmsStatementIdReqVO reqVO) {
        statementService.unconfirmStatement(reqVO.getId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除对账单", description = "只支持草稿")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:statement:delete')")
    public CommonResult<Boolean> deleteStatement(@RequestParam("id") Long id) {
        statementService.deleteStatement(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private TmsStatementRespVO buildStatementDetail(TmsStatementDO statement) {
        if (statement == null) {
            return null;
        }
        TmsStatementRespVO vo = buildStatementDetailList(Collections.singletonList(statement)).get(0);
        // 1. 拼接明细
        List<TmsStatementItemDO> items = statementService.getStatementItemList(
                Collections.singleton(statement.getId()));
        vo.setItems(buildItemVOList(items));
        // 2. 拼接关联收付款
        List<TmsPaymentItemDO> paymentItems = paymentService.getPaymentItemListByStatementId(statement.getId());
        Map<Long, TmsPaymentDO> paymentMap = paymentService.getPaymentMap(
                convertSet(paymentItems, TmsPaymentItemDO::getPaymentId));
        vo.setPayments(convertList(paymentItems, item -> BeanUtils.toBean(paymentMap.get(item.getPaymentId()),
                TmsStatementRespVO.Payment.class).setAmount(item.getAmount())));
        return vo;
    }

    private List<TmsStatementRespVO> buildStatementDetailList(List<TmsStatementDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(list, TmsStatementDO::getConfirmUserId, item -> item.getConfirmUserId() != null));
        return BeanUtils.toBean(list, TmsStatementRespVO.class, vo -> {
            vo.setAdjustAmount(vo.getNetAmount() - vo.getFeeAmount());
            MapUtils.findAndThen(userMap, vo.getConfirmUserId(), user -> vo.setConfirmUserName(user.getNickname()));
        });
    }

    private List<TmsStatementRespVO.Item> buildItemVOList(List<TmsStatementItemDO> items) {
        Map<Long, TmsFeeDO> feeMap = feeService.getFeeMap(
                convertSet(items, TmsStatementItemDO::getFeeId, item -> item.getFeeId() != null));
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(feeMap.values(), TmsFeeDO::getOrderId, fee -> fee.getOrderId() != null));
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(
                convertSet(feeMap.values(), TmsFeeDO::getTripId, fee -> fee.getTripId() != null));
        return BeanUtils.toBean(items, TmsStatementRespVO.Item.class, vo -> {
            TmsFeeDO fee = feeMap.get(vo.getFeeId());
            if (fee == null) {
                return;
            }
            vo.setFeeType(fee.getFeeType()).setOccurTime(fee.getOccurTime()).setRemark(fee.getRemark());
            MapUtils.findAndThen(orderMap, fee.getOrderId(), order -> vo.setOrderNo(order.getNo()));
            MapUtils.findAndThen(tripMap, fee.getTripId(), trip -> vo.setTripNo(trip.getNo()));
        });
    }

}
