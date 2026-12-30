package cn.iocoder.yudao.module.fms.util;

import cn.iocoder.yudao.module.fms.controller.admin.ledger.vo.subjectbalance.FmsLedgerSubjectBalanceRespVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.closing.FmsClosingSchemeDO;
import cn.iocoder.yudao.module.fms.enums.closing.FmsClosingTimeTypeEnum;
import cn.iocoder.yudao.module.fms.enums.common.FmsDebitCreditDirectionEnum;
import cn.iocoder.yudao.module.fms.enums.report.FmsFormulaRuleEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FmsClosingUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class FmsClosingUtilsTest {

    private static final Long SUBJECT_ID = 1001L;

    @Test
    public void testCalculateClosingSchemeBalance_noBalance() {
        // 来源科目没有余额时按 0 结转
        FmsClosingSchemeDO closing = buildClosing(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.BALANCE);
        assertSame(BigDecimal.ZERO, FmsClosingUtils.calculateClosingSchemeBalance(closing, Collections.emptyMap()));
    }

    @Test
    public void testCalculateClosingSchemeBalance_balanceRules() {
        // 期末、期初、年初分别取期末或期初余额；空值按 0
        Map<Long, FmsLedgerSubjectBalanceRespVO> balanceMap = Collections.singletonMap(SUBJECT_ID,
                new FmsLedgerSubjectBalanceRespVO().setSubjectId(SUBJECT_ID)
                        .setOpeningDebitAmount(new BigDecimal("30")).setOpeningCreditAmount(null)
                        .setEndingDebitAmount(new BigDecimal("40")).setEndingCreditAmount(new BigDecimal("100")));
        // 余额：借贷差额的绝对值
        assertDecimal("60", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.BALANCE, balanceMap));
        assertDecimal("30", calculate(FmsClosingTimeTypeEnum.PERIOD_BEGIN, FmsFormulaRuleEnum.BALANCE, balanceMap));
        assertDecimal("30", calculate(FmsClosingTimeTypeEnum.YEAR_BEGIN, FmsFormulaRuleEnum.BALANCE, balanceMap));
        // 借方余额、科目借方余额取借方；贷方余额、科目贷方余额取贷方
        assertDecimal("40", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.DEBIT_BALANCE, balanceMap));
        assertDecimal("40", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.SUBJECT_DEBIT_BALANCE, balanceMap));
        assertDecimal("100", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.CREDIT_BALANCE, balanceMap));
        assertDecimal("100", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.SUBJECT_CREDIT_BALANCE, balanceMap));
        assertDecimal("0", calculate(FmsClosingTimeTypeEnum.PERIOD_BEGIN, FmsFormulaRuleEnum.CREDIT_BALANCE, balanceMap));
    }

    @Test
    public void testCalculateClosingSchemeBalance_amountRules() {
        // 年初口径取本年累计发生额，其它口径取本期发生额；空值按 0
        Map<Long, FmsLedgerSubjectBalanceRespVO> balanceMap = Collections.singletonMap(SUBJECT_ID,
                new FmsLedgerSubjectBalanceRespVO().setSubjectId(SUBJECT_ID)
                        .setPeriodDebitAmount(new BigDecimal("12.50")).setPeriodCreditAmount(null)
                        .setYearDebitAmount(new BigDecimal("100")).setYearCreditAmount(new BigDecimal("300")));
        assertDecimal("12.50", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.DEBIT_AMOUNT, balanceMap));
        assertDecimal("0", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.CREDIT_AMOUNT, balanceMap));
        assertDecimal("100", calculate(FmsClosingTimeTypeEnum.YEAR_BEGIN, FmsFormulaRuleEnum.DEBIT_AMOUNT, balanceMap));
        assertDecimal("300", calculate(FmsClosingTimeTypeEnum.YEAR_BEGIN, FmsFormulaRuleEnum.CREDIT_AMOUNT, balanceMap));
        // 损益发生额等其它规则：借贷发生额差额的绝对值
        assertDecimal("12.50", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.PROFIT_LOSS_AMOUNT, balanceMap));
        assertDecimal("200", calculate(FmsClosingTimeTypeEnum.YEAR_BEGIN, FmsFormulaRuleEnum.PROFIT_LOSS_AMOUNT, balanceMap));
    }

    @Test
    public void testGetDirectionRatio() {
        Integer debit = FmsDebitCreditDirectionEnum.DEBIT.getType();
        Integer credit = FmsDebitCreditDirectionEnum.CREDIT.getType();
        List<FmsClosingSchemeDO.SubjectRule> rules = Arrays.asList(
                FmsClosingSchemeDO.SubjectRule.builder().direction(debit).amountRatio(new BigDecimal("40")).build(),
                FmsClosingSchemeDO.SubjectRule.builder().direction(debit).amountRatio(null).build(),
                FmsClosingSchemeDO.SubjectRule.builder().direction(debit).amountRatio(new BigDecimal("60.5")).build(),
                FmsClosingSchemeDO.SubjectRule.builder().direction(credit).amountRatio(new BigDecimal("100")).build());
        // 只汇总指定方向，比例为空按 0
        assertDecimal("100.5", FmsClosingUtils.getDirectionRatio(rules, debit));
        assertDecimal("100", FmsClosingUtils.getDirectionRatio(rules, credit));
        // 没有该方向的规则时为 0
        assertDecimal("0", FmsClosingUtils.getDirectionRatio(rules, 99));
        assertDecimal("0", FmsClosingUtils.getDirectionRatio(Collections.emptyList(), debit));
    }

    @Test
    public void testFlattenBalances() {
        // 树：1 -> (11 -> 111, 12)，2；另有一个重复的 11 挂在 2 下面
        FmsLedgerSubjectBalanceRespVO node111 = node(111L);
        FmsLedgerSubjectBalanceRespVO node11 = node(11L, node111);
        FmsLedgerSubjectBalanceRespVO node12 = node(12L);
        FmsLedgerSubjectBalanceRespVO node1 = node(1L, node11, node12);
        FmsLedgerSubjectBalanceRespVO duplicate11 = node(11L);
        FmsLedgerSubjectBalanceRespVO node2 = node(2L, duplicate11);

        Map<Long, FmsLedgerSubjectBalanceRespVO> result = FmsClosingUtils.flattenBalances(Arrays.asList(node1, node2));
        // 先序遍历的顺序；重复的科目编号保留首次出现的位置和余额
        assertInstanceOf(LinkedHashMap.class, result);
        assertEquals(Arrays.asList(1L, 11L, 111L, 12L, 2L), new ArrayList<>(result.keySet()));
        assertSame(node11, result.get(11L));
        assertSame(node111, result.get(111L));
        // 空列表得到空 Map
        assertTrue(FmsClosingUtils.flattenBalances(Collections.emptyList()).isEmpty());
    }

    @Test
    public void testFlattenBalances_auxiliaryCombinations() {
        // 科目合计借 300、贷 100；两个辅助核算组合分别为借 200，借 100、贷 100，科目编号与科目相同
        FmsLedgerSubjectBalanceRespVO combination1 = node(SUBJECT_ID)
                .setNodeType(FmsLedgerSubjectBalanceRespVO.NODE_TYPE_AUXILIARY_COMBINATION).setAssistCombinationId(1L)
                .setPeriodDebitAmount(new BigDecimal("200")).setPeriodCreditAmount(BigDecimal.ZERO);
        FmsLedgerSubjectBalanceRespVO combination2 = node(SUBJECT_ID)
                .setNodeType(FmsLedgerSubjectBalanceRespVO.NODE_TYPE_AUXILIARY_COMBINATION).setAssistCombinationId(2L)
                .setPeriodDebitAmount(new BigDecimal("100")).setPeriodCreditAmount(new BigDecimal("100"));
        FmsLedgerSubjectBalanceRespVO subject = node(SUBJECT_ID, combination1, combination2)
                .setNodeType(FmsLedgerSubjectBalanceRespVO.NODE_TYPE_SUBJECT)
                .setPeriodDebitAmount(new BigDecimal("300")).setPeriodCreditAmount(new BigDecimal("100"));

        Map<Long, FmsLedgerSubjectBalanceRespVO> result = FmsClosingUtils.flattenBalances(Collections.singletonList(subject));
        // 只保留科目合计，不被任何一个辅助核算组合覆盖
        assertEquals(1, result.size());
        assertSame(subject, result.get(SUBJECT_ID));
        // 按科目合计取数：300 - 100，而不是最后一个组合的 0
        assertDecimal("200", calculate(FmsClosingTimeTypeEnum.PERIOD_END, FmsFormulaRuleEnum.PROFIT_LOSS_AMOUNT, result));
    }

    private static BigDecimal calculate(FmsClosingTimeTypeEnum timeType, FmsFormulaRuleEnum formulaRule,
                                        Map<Long, FmsLedgerSubjectBalanceRespVO> balanceMap) {
        return FmsClosingUtils.calculateClosingSchemeBalance(buildClosing(timeType, formulaRule), balanceMap);
    }

    private static FmsClosingSchemeDO buildClosing(FmsClosingTimeTypeEnum timeType, FmsFormulaRuleEnum formulaRule) {
        return FmsClosingSchemeDO.builder().subjectId(SUBJECT_ID)
                .timeType(timeType.getType()).formulaRule(formulaRule.getRule()).build();
    }

    private static FmsLedgerSubjectBalanceRespVO node(Long subjectId, FmsLedgerSubjectBalanceRespVO... children) {
        return new FmsLedgerSubjectBalanceRespVO().setSubjectId(subjectId)
                .setChildren(new ArrayList<>(Arrays.asList(children)));
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

}
