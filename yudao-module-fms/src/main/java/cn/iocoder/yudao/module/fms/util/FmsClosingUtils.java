package cn.iocoder.yudao.module.fms.util;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.fms.controller.admin.ledger.vo.subjectbalance.FmsLedgerSubjectBalanceRespVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.closing.FmsClosingSchemeDO;
import cn.iocoder.yudao.module.fms.enums.closing.FmsClosingTimeTypeEnum;
import cn.iocoder.yudao.module.fms.enums.report.FmsFormulaRuleEnum;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;

/**
 * FMS 结账计算工具类
 *
 * 结账方案取数与结账凭证生成共用的纯计算；科目余额的查询、权限和异常仍由调用方的 Service 负责
 *
 * @author 芋道源码
 */
@UtilityClass
public final class FmsClosingUtils {

    /**
     * 计算常规结账方案的来源科目结转金额
     *
     * 按取数时间类型选择期初、期末、本期或本年累计口径，再按取数规则返回余额或发生额
     *
     * @param closing 结账方案
     * @param balanceMap 科目编号到余额的 Map
     * @return 结转金额；来源科目没有余额时返回 0
     */
    public static BigDecimal calculateClosingSchemeBalance(FmsClosingSchemeDO closing,
            Map<Long, FmsLedgerSubjectBalanceRespVO> balanceMap) {
        FmsLedgerSubjectBalanceRespVO balance = balanceMap.get(closing.getSubjectId());
        if (balance == null) {
            return BigDecimal.ZERO;
        }
        // 期初、年初或期末余额口径
        boolean openingBalance = ObjectUtils.equalsAny(closing.getTimeType(),
                FmsClosingTimeTypeEnum.PERIOD_BEGIN.getType(), FmsClosingTimeTypeEnum.YEAR_BEGIN.getType());
        BigDecimal debitBalance = openingBalance
                ? NumberUtils.zeroIfNull(balance.getOpeningDebitAmount())
                : NumberUtils.zeroIfNull(balance.getEndingDebitAmount());
        BigDecimal creditBalance = openingBalance
                ? NumberUtils.zeroIfNull(balance.getOpeningCreditAmount())
                : NumberUtils.zeroIfNull(balance.getEndingCreditAmount());
        if (ObjUtil.equal(closing.getFormulaRule(), FmsFormulaRuleEnum.BALANCE.getRule())) {
            return debitBalance.subtract(creditBalance).abs();
        }
        if (ObjUtil.equal(closing.getFormulaRule(), FmsFormulaRuleEnum.DEBIT_BALANCE.getRule())
                || ObjUtil.equal(closing.getFormulaRule(), FmsFormulaRuleEnum.SUBJECT_DEBIT_BALANCE.getRule())) {
            return debitBalance;
        }
        if (ObjUtil.equal(closing.getFormulaRule(), FmsFormulaRuleEnum.CREDIT_BALANCE.getRule())
                || ObjUtil.equal(closing.getFormulaRule(), FmsFormulaRuleEnum.SUBJECT_CREDIT_BALANCE.getRule())) {
            return creditBalance;
        }
        // 本期或本年累计发生额口径
        BigDecimal debitAmount = ObjUtil.equal(closing.getTimeType(), FmsClosingTimeTypeEnum.YEAR_BEGIN.getType())
                ? NumberUtils.zeroIfNull(balance.getYearDebitAmount())
                : NumberUtils.zeroIfNull(balance.getPeriodDebitAmount());
        BigDecimal creditAmount = ObjUtil.equal(closing.getTimeType(), FmsClosingTimeTypeEnum.YEAR_BEGIN.getType())
                ? NumberUtils.zeroIfNull(balance.getYearCreditAmount())
                : NumberUtils.zeroIfNull(balance.getPeriodCreditAmount());
        if (ObjUtil.equal(closing.getFormulaRule(), FmsFormulaRuleEnum.DEBIT_AMOUNT.getRule())) {
            return debitAmount;
        }
        if (ObjUtil.equal(closing.getFormulaRule(), FmsFormulaRuleEnum.CREDIT_AMOUNT.getRule())) {
            return creditAmount;
        }
        return debitAmount.subtract(creditAmount).abs();
    }

    /**
     * 汇总科目规则中指定借贷方向的金额比例
     *
     * @param subjectRules 科目规则
     * @param direction 借贷方向
     * @return 金额比例合计；没有该方向的规则时返回 0，比例为空的规则按 0 计
     */
    public static BigDecimal getDirectionRatio(List<FmsClosingSchemeDO.SubjectRule> subjectRules, Integer direction) {
        return sumBigDecimal(filterList(subjectRules, item -> ObjUtil.equal(item.getDirection(), direction)),
                FmsClosingSchemeDO.SubjectRule::getAmountRatio);
    }

    /**
     * 把树形科目余额按先序遍历扁平化成「科目编号 → 余额」
     *
     * 结果保持遍历顺序；辅助核算组合节点与所属科目的科目编号相同，重复时保留先遍历到的科目合计
     *
     * @param balances 树形科目余额
     * @return 科目编号到余额的 Map
     */
    public static Map<Long, FmsLedgerSubjectBalanceRespVO> flattenBalances(List<FmsLedgerSubjectBalanceRespVO> balances) {
        Map<Long, FmsLedgerSubjectBalanceRespVO> result = new LinkedHashMap<>();
        flattenBalances(balances, result);
        return result;
    }

    /**
     * 递归把科目余额及其子节点按先序写入 result
     *
     * @param balances 当前层级的科目余额
     * @param result 科目编号到余额的 Map
     */
    private static void flattenBalances(List<FmsLedgerSubjectBalanceRespVO> balances,
            Map<Long, FmsLedgerSubjectBalanceRespVO> result) {
        for (FmsLedgerSubjectBalanceRespVO balance : balances) {
            result.putIfAbsent(balance.getSubjectId(), balance);
            flattenBalances(balance.getChildren(), result);
        }
    }

}
