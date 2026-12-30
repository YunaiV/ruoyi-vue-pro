package cn.iocoder.yudao.module.tms.controller.admin.finance.payment;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCandidateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCandidateRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentVoidReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.service.finance.payment.TmsPaymentService;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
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

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 收付款")
@RestController
@RequestMapping("/tms/payment")
@Validated
public class TmsPaymentController {

    @Resource
    private TmsPaymentService paymentService;
    @Resource
    private TmsStatementService statementService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询收付款单分页", description = "包含核销明细")
    @PreAuthorize("@ss.hasPermission('tms:payment:query')")
    public CommonResult<PageResult<TmsPaymentRespVO>> getPaymentPage(@Valid TmsPaymentPageReqVO pageReqVO) {
        PageResult<TmsPaymentDO> pageResult = paymentService.getPaymentPage(pageReqVO);
        return success(new PageResult<>(buildPaymentDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询收付款单", description = "包含核销明细")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:payment:query')")
    public CommonResult<TmsPaymentRespVO> getPayment(@RequestParam("id") Long id) {
        TmsPaymentDO payment = paymentService.getPayment(id);
        return success(buildPaymentDetail(payment));
    }

    @GetMapping("/candidate-statement-list")
    @Operation(summary = "查询待核销的对账单列表")
    @PreAuthorize("@ss.hasPermission('tms:payment:create')")
    public CommonResult<List<TmsPaymentCandidateRespVO>> getCandidateStatementList(
            @Valid TmsPaymentCandidateReqVO reqVO) {
        List<TmsStatementDO> list = statementService.getUnsettledStatementList(reqVO.getDirection(),
                reqVO.getPartyType(), reqVO.getPartyId());
        return success(BeanUtils.toBean(list, TmsPaymentCandidateRespVO.class,
                vo -> vo.setUnpaidAmount(vo.getNetAmount() - vo.getPaidAmount())));
    }

    @PostMapping("/create")
    @Operation(summary = "新增收付款单", description = "同时核销对账单")
    @PreAuthorize("@ss.hasPermission('tms:payment:create')")
    @Idempotent(message = "正在提交收付款，请勿重复操作")
    public CommonResult<Long> createPayment(@Valid @RequestBody TmsPaymentCreateReqVO createReqVO) {
        return success(paymentService.createPayment(createReqVO));
    }

    @PutMapping("/void")
    @Operation(summary = "作废收付款单")
    @PreAuthorize("@ss.hasPermission('tms:payment:void')")
    public CommonResult<Boolean> voidPayment(@Valid @RequestBody TmsPaymentVoidReqVO reqVO) {
        paymentService.voidPayment(reqVO, getLoginUserId());
        return success(true);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出收付款单 Excel")
    @PreAuthorize("@ss.hasPermission('tms:payment:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPaymentExcel(@Valid TmsPaymentPageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TmsPaymentDO> list = paymentService.getPaymentPage(pageReqVO).getList();
        ExcelUtils.write(response, "收付款单.xls", "数据", TmsPaymentRespVO.class, buildPaymentVOList(list));
    }

    // ========== VO 拼装 ==========

    private TmsPaymentRespVO buildPaymentDetail(TmsPaymentDO payment) {
        if (payment == null) {
            return null;
        }
        return buildPaymentDetailList(Collections.singletonList(payment)).get(0);
    }

    private List<TmsPaymentRespVO> buildPaymentDetailList(List<TmsPaymentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询核销明细、对账单
        Map<Long, List<TmsPaymentItemDO>> itemMap = paymentService.getPaymentItemMapByPaymentIds(
                convertSet(list, TmsPaymentDO::getId));
        Map<Long, TmsStatementDO> statementMap = statementService.getStatementMap(
                convertSetByFlatMap(itemMap.values(), items -> items.stream().map(TmsPaymentItemDO::getStatementId)));
        // 2. 拼接核销明细
        List<TmsPaymentRespVO> voList = buildPaymentVOList(list);
        voList.forEach(vo -> vo.setItems(convertList(itemMap.get(vo.getId()), item -> {
            // 收付款单作废后，对账单可能已被删除
            TmsStatementDO statement = statementMap.get(item.getStatementId());
            TmsPaymentRespVO.Item itemVO = statement != null
                    ? BeanUtils.toBean(statement, TmsPaymentRespVO.Item.class).setStatementNo(statement.getNo())
                    : new TmsPaymentRespVO.Item();
            return itemVO.setId(item.getId()).setStatementId(item.getStatementId()).setAmount(item.getAmount());
        })));
        return voList;
    }

    private List<TmsPaymentRespVO> buildPaymentVOList(List<TmsPaymentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Set<Long> userIds = convertSet(list, TmsPaymentDO::getVoidUserId, item -> item.getVoidUserId() != null);
        userIds.addAll(convertSet(list, item -> NumberUtils.parseLong(item.getCreator()),
                item -> StrUtil.isNotEmpty(item.getCreator())));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        return convertList(list, payment -> {
            TmsPaymentRespVO vo = BeanUtils.toBean(payment, TmsPaymentRespVO.class);
            MapUtils.findAndThen(userMap, payment.getVoidUserId(), user -> vo.setVoidUserName(user.getNickname()));
            MapUtils.findAndThen(userMap, NumberUtils.parseLong(payment.getCreator()),
                    user -> vo.setCreatorName(user.getNickname()));
            return vo;
        });
    }

}
