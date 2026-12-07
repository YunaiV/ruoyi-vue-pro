package cn.iocoder.yudao.module.fms.service.report;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.fms.controller.admin.ledger.vo.subjectbalance.FmsLedgerSubjectBalanceRespVO;
import cn.iocoder.yudao.module.fms.controller.admin.report.vo.FmsReportItemRespVO;
import cn.iocoder.yudao.module.fms.controller.admin.report.vo.FmsReportListReqVO;
import cn.iocoder.yudao.module.fms.controller.admin.report.vo.balance.FmsBalanceSheetRowRespVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsAccountSetDO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsSubjectDO;
import cn.iocoder.yudao.module.fms.dal.dataobject.report.FmsReportTemplateDO;
import cn.iocoder.yudao.module.fms.dal.mysql.report.FmsReportTemplateMapper;
import cn.iocoder.yudao.module.fms.enums.report.FmsReportTypeEnum;
import cn.iocoder.yudao.module.fms.service.closing.FmsClosingPeriodService;
import cn.iocoder.yudao.module.fms.service.closing.FmsClosingSchemeService;
import cn.iocoder.yudao.module.fms.service.closing.FmsClosingVoucherService;
import cn.iocoder.yudao.module.fms.service.config.FmsAccountSetService;
import cn.iocoder.yudao.module.fms.service.config.FmsFinanceParameterService;
import cn.iocoder.yudao.module.fms.service.config.FmsInitialBalanceService;
import cn.iocoder.yudao.module.fms.service.config.FmsSubjectService;
import cn.iocoder.yudao.module.fms.service.ledger.FmsLedgerService;
import cn.iocoder.yudao.module.fms.service.voucher.FmsVoucherService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * FMS 报表模板的单元测试类：覆盖模板初始化，以及按模板公式计算资产负债表、利润表和现金流量表
 *
 * @author 芋道源码
 */
@Import({FmsBalanceSheetServiceImpl.class, FmsIncomeStatementServiceImpl.class,
        FmsCashFlowStatementServiceImpl.class, FmsReportCommonServiceImpl.class})
public class FmsReportTemplateServiceTest extends BaseDbUnitTest {

    @Resource
    private FmsReportTemplateMapper reportTemplateMapper;
    @Resource
    private FmsBalanceSheetServiceImpl balanceSheetService;
    @Resource
    private FmsIncomeStatementServiceImpl incomeStatementService;
    @Resource
    private FmsCashFlowStatementServiceImpl cashFlowStatementService;

    @MockitoBean
    private FmsAccountSetService accountSetService;
    @MockitoBean
    private FmsSubjectService subjectService;
    @MockitoBean
    private FmsLedgerService ledgerService;
    @MockitoBean
    private FmsFinanceParameterService financeParameterService;
    @MockitoBean
    private FmsInitialBalanceService initialBalanceService;
    @MockitoBean
    private FmsClosingPeriodService closingPeriodService;
    @MockitoBean
    private FmsClosingSchemeService closingSchemeService;
    @MockitoBean
    private FmsClosingVoucherService closingVoucherService;
    @MockitoBean
    private FmsVoucherService voucherService;

    private final List<FmsSubjectDO> subjects = new ArrayList<>();
    private final List<FmsLedgerSubjectBalanceRespVO> balances = new ArrayList<>();

    @BeforeEach
    public void before() {
        // mock 数据（报表模板）
        initializeTemplates();
        // mock 方法（账套、科目和账簿余额）
        FmsAccountSetDO accountSet = new FmsAccountSetDO().setId(1L).setInitialized(true)
                .setStartTime(LocalDateTime.of(2026, 1, 1, 0, 0));
        when(accountSetService.validateAccountSetReadPermission(1L, 10L)).thenReturn(accountSet);
        when(subjectService.getSubjectList(1L, null, 10L)).thenReturn(subjects);
        when(ledgerService.getSubjectBalanceList(any(), eq(10L))).thenReturn(balances);
    }

    @Test
    public void testInitializeTemplates_repeatExecution() {
        // mock 数据：模拟用户修改已有报表公式
        FmsReportTemplateDO template = CollUtil.findOne(
                reportTemplateMapper.selectListByType(FmsReportTypeEnum.INCOME_STATEMENT.getType()),
                item -> Integer.valueOf(21).equals(item.getRowNo()));
        reportTemplateMapper.updateById(new FmsReportTemplateDO().setId(template.getId()).setFormula("[\"L1\"]"));

        // 调用
        initializeTemplates();
        // 断言
        assertEquals(58, reportTemplateMapper.selectListByType(FmsReportTypeEnum.BALANCE_SHEET.getType()).size());
        assertEquals(31, reportTemplateMapper.selectListByType(FmsReportTypeEnum.INCOME_STATEMENT.getType()).size());
        assertEquals(25, reportTemplateMapper.selectListByType(FmsReportTypeEnum.CASH_FLOW_STATEMENT.getType()).size());
        assertEquals(21, reportTemplateMapper.selectListByType(FmsReportTypeEnum.CASH_FLOW_ADJUSTMENT.getType()).size());
        assertEquals(135, reportTemplateMapper.selectCount());
        assertEquals("[\"L1\"]", reportTemplateMapper.selectById(template.getId()).getFormula());
    }

    @Test
    public void testInitializeTemplates_preserveExistingFormulas() {
        // mock 数据：模拟旧版报表公式
        List<FmsReportTemplateDO> templates = new ArrayList<>();
        for (FmsReportTemplateDO template : reportTemplateMapper.selectList()) {
            String oldFormula;
            if (FmsReportTypeEnum.BALANCE_SHEET.getType().equals(template.getType()) && (template.getRowNo() == 9
                    || template.getRowNo() == 24 || template.getRowNo() == 25)) {
                oldFormula = template.getFormula().replace("\"operator\":\"-\"", "\"operator\":\"+\"");
            } else if (FmsReportTypeEnum.INCOME_STATEMENT.getType().equals(template.getType())
                    && template.getRowNo() == 21) {
                oldFormula = "[\"L1-L2-L3-L11-L14-L18\"]";
            } else if (FmsReportTypeEnum.CASH_FLOW_STATEMENT.getType().equals(template.getType())
                    && template.getRowNo() == 19) {
                oldFormula = "[\"L14+L15-L17-L18\"]";
            } else {
                continue;
            }
            templates.add(template);
            reportTemplateMapper.updateById(new FmsReportTemplateDO().setId(template.getId()).setFormula(oldFormula));
        }

        // 调用
        initializeTemplates();
        // 断言
        assertEquals(5, templates.size());
        for (FmsReportTemplateDO template : templates) {
            assertEquals(template.getFormula(), reportTemplateMapper.selectById(template.getId()).getFormula());
        }
        assertEquals(135, reportTemplateMapper.selectCount());
    }

    @Test
    public void testInitializeTemplates_preserveLegacySubjectIds() {
        // mock 数据：模拟使用历史科目编号的公式
        FmsReportTemplateDO template = CollUtil.findOne(
                reportTemplateMapper.selectListByType(FmsReportTypeEnum.BALANCE_SHEET.getType()),
                item -> Integer.valueOf(25).equals(item.getRowNo()));
        String oldFormula = "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1371,"
                + "\"subjectName\":\"无形资产\",\"subjectNumber\":\"1701\"},"
                + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1372,"
                + "\"subjectName\":\"累计摊销\",\"subjectNumber\":\"1702\"}]";
        reportTemplateMapper.updateById(new FmsReportTemplateDO().setId(template.getId()).setFormula(oldFormula));

        // 调用
        initializeTemplates();
        // 断言
        assertEquals(template.getFormula(), reportTemplateMapper.selectById(template.getId()).getFormula());
    }

    @Test
    public void testGetBalanceSheet_capitalContribution() {
        // mock 数据：投入资本 100 元
        mockSubjectBalance("1001", 1, 0, 100, 100, 0);
        mockSubjectBalance("3001", 2, 0, -100, 0, 100);

        // 准备参数
        FmsReportListReqVO reqVO = buildQueryReqVO();

        // 调用
        List<FmsBalanceSheetRowRespVO> balanceSheet = balanceSheetService.getBalanceSheet(reqVO, 10L);
        List<FmsReportItemRespVO> cashFlow = cashFlowStatementService.getCashFlowStatement(reqVO, 10L);
        // 断言
        assertAssetAmount(balanceSheet, 30, 100);
        FmsBalanceSheetRowRespVO total = CollUtil.findOne(balanceSheet,
                row -> Integer.valueOf(53).equals(row.getLiabilityRowNo()));
        assertNotNull(total);
        assertAmount(100, total.getLiabilityClosingAmount());
        assertItemAmount(cashFlow, 15, 100);
        assertItemAmount(cashFlow, 22, 100);
    }

    @Test
    public void testGetBalanceSheet_inventoryAndContraAccounts() {
        // mock 数据：存货、固定资产、无形资产及其备抵科目
        mockSubjectBalance("1403", 1, 0, 30, 30, 0);
        mockSubjectBalance("1407", 2, 0, -5, 0, 5);
        mockSubjectBalance("1621", 1, 0, 100, 100, 0);
        mockSubjectBalance("1622", 2, 0, -20, 0, 20);
        mockSubjectBalance("1701", 1, 0, 100, 100, 0);
        mockSubjectBalance("1702", 2, 0, -10, 0, 10);

        // 准备参数
        FmsReportListReqVO reqVO = buildQueryReqVO();

        // 调用
        List<FmsBalanceSheetRowRespVO> result = balanceSheetService.getBalanceSheet(reqVO, 10L);
        // 断言
        assertAssetAmount(result, 9, 25);
        assertAssetAmount(result, 24, 80);
        assertAssetAmount(result, 25, 90);
        assertAssetAmount(result, 30, 195);
    }

    @Test
    public void testGetCashFlowStatement_creditSale() {
        // mock 数据：赊销 100 元并结转利润，尚未收款
        mockSubjectBalance("1001", 1, 0, 0, 0, 0);
        mockSubjectBalance("1122", 1, 0, 100, 100, 0);
        mockSubjectBalance("5001", 2, 0, 0, 0, 100);
        mockSubjectBalance("3103", 2, 0, -100, 0, 100);

        // 准备参数
        FmsReportListReqVO reqVO = buildQueryReqVO();

        // 调用
        List<FmsReportItemRespVO> incomeItems = incomeStatementService.getIncomeStatement(reqVO, 10L);
        List<FmsReportItemRespVO> result = cashFlowStatementService.getCashFlowStatement(reqVO, 10L);
        // 断言
        assertItemAmount(incomeItems, 1, 100);
        assertItemAmount(result, 1, 0);
        assertItemAmount(result, 6, 0);
        assertItemAmount(result, 20, 0);
        assertItemAmount(result, 22, 0);
    }

    @Test
    public void testGetCashFlowStatement_purchaseInventory() {
        // mock 数据：期初现金 100 元，支付 40 元购入原材料
        mockSubjectBalance("1001", 1, 100, 60, 0, 40);
        mockSubjectBalance("1403", 1, 0, 40, 40, 0);
        mockSubjectBalance("3001", 2, -100, -100, 0, 0);

        // 准备参数
        FmsReportListReqVO reqVO = buildQueryReqVO();

        // 调用
        List<FmsReportItemRespVO> result = cashFlowStatementService.getCashFlowStatement(reqVO, 10L);
        // 断言
        assertItemAmount(result, 3, 40);
        assertItemAmount(result, 6, 0);
        assertItemAmount(result, 20, -40);
        assertItemAmount(result, 22, 60);
    }

    @Test
    public void testGetCashFlowStatement_payWagesAndIncomeTax() {
        // mock 数据：计提并支付工资 30 元、所得税 10 元，期末应付款为零
        mockSubjectBalance("1001", 1, 100, 60, 0, 40);
        mockSubjectBalance("3001", 2, -100, -100, 0, 0);
        mockSubjectBalance("3103", 2, 0, 40, 40, 0);
        mockSubjectBalance("5602", 1, 0, 0, 30, 0);
        mockSubjectBalance("5801", 1, 0, 0, 10, 0);
        mockSubjectBalance("2211", 2, 0, 0, 30, 30);
        mockSubjectBalance("2221", 2, 0, 0, 10, 10);

        // 准备参数
        FmsReportListReqVO reqVO = buildQueryReqVO();

        // 调用
        List<FmsReportItemRespVO> result = cashFlowStatementService.getCashFlowStatement(reqVO, 10L);
        // 断言
        assertItemAmount(result, 4, 30);
        assertItemAmount(result, 5, 10);
        assertItemAmount(result, 6, 0);
        assertItemAmount(result, 20, -40);
        assertItemAmount(result, 22, 60);
    }

    @Test
    public void testGetCashFlowStatement_repayLoan() {
        // mock 数据：期初现金 100 元，偿还借款 30 元
        mockSubjectBalance("1001", 1, 100, 70, 0, 30);
        mockSubjectBalance("2001", 2, -100, -70, 30, 0);

        // 准备参数
        FmsReportListReqVO reqVO = buildQueryReqVO();

        // 调用
        List<FmsReportItemRespVO> result = cashFlowStatementService.getCashFlowStatement(reqVO, 10L);
        // 断言
        assertItemAmount(result, 16, 30);
        assertItemAmount(result, 19, -30);
        assertItemAmount(result, 6, 0);
        assertItemAmount(result, 22, 70);
    }

    @Test
    public void testGetIncomeStatement_investmentIncomeAndNonOperatingExpense() {
        // mock 数据：投资收益 20 元，营业外支出 5 元
        mockSubjectBalance("5111", 2, 0, -20, 0, 20);
        mockSubjectBalance("5711", 1, 0, 5, 5, 0);

        // 准备参数
        FmsReportListReqVO reqVO = buildQueryReqVO();

        // 调用
        List<FmsReportItemRespVO> result = incomeStatementService.getIncomeStatement(reqVO, 10L);
        // 断言
        assertItemAmount(result, 20, 20);
        assertItemAmount(result, 21, 20);
        assertItemAmount(result, 24, 5);
        assertItemAmount(result, 32, 15);
    }

    /**
     * 准备默认报表模板，重复初始化时仅修正匹配旧版默认值的公式。
     */
    private void initializeTemplates() {
        prepareTemplates(FmsReportTypeEnum.BALANCE_SHEET, buildBalanceSheetTemplates());
        prepareTemplates(FmsReportTypeEnum.INCOME_STATEMENT, buildIncomeStatementTemplates());
        prepareTemplates(FmsReportTypeEnum.CASH_FLOW_STATEMENT, buildCashFlowStatementTemplates());
        prepareTemplates(FmsReportTypeEnum.CASH_FLOW_ADJUSTMENT, buildCashFlowAdjustmentTemplates());
    }

    private void prepareTemplates(FmsReportTypeEnum type, List<FmsReportTemplateDO> templates) {
        Map<Long, FmsReportTemplateDO> existing = convertMap(
                reportTemplateMapper.selectListByType(type.getType()), FmsReportTemplateDO::getId);
        for (FmsReportTemplateDO template : templates) {
            FmsReportTemplateDO current = existing.get(template.getId());
            if (current == null) {
                reportTemplateMapper.insert(template.setType(type.getType()));
                continue;
            }
            String legacyFormula = getLegacyFormula(template);
            if (legacyFormula != null && legacyFormula.equals(current.getFormula())) {
                reportTemplateMapper.updateById(new FmsReportTemplateDO().setId(template.getId())
                        .setFormula(template.getFormula()));
            }
        }
    }

    private static String getLegacyFormula(FmsReportTemplateDO template) {
        switch (template.getId().intValue()) {
            case 19:
            case 45:
            case 47:
                return template.getFormula().replace("\"operator\":\"-\"", "\"operator\":\"+\"");
            case 78:
                return "[\"L1-L2-L3-L11-L14-L18\"]";
            case 111:
                return "[\"L14+L15-L17-L18\"]";
            default:
                return null;
        }
    }

    private static FmsReportTemplateDO buildTemplate(long id, String name, int rowNo, int sort, String formula) {
        return new FmsReportTemplateDO().setId(id).setName(name).setRowNo(rowNo).setSort(sort).setFormula(formula);
    }

    /**
     * 构造资产负债表模板。
     */
    private static List<FmsReportTemplateDO> buildBalanceSheetTemplates() {
        return Arrays.asList(
                buildTemplate(1L, "流动资产：", 0, 0, "[]")
                        .setEditable(false).setLevel(1).setRowId(0),
                buildTemplate(2L, "流动负债：", 0, 32, "[]")
                        .setEditable(false).setLevel(1).setRowId(0),
                buildTemplate(3L, "货币资金", 1, 1,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1331,\"subjectName\":\"库存现金\",\"subjectNumber\":\"1001\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1332,\"subjectName\":\"银行存款\",\"subjectNumber\":\"1002\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1333,\"subjectName\":\"其他货币资金\",\"subjectNumber\":\"1012\"}]")
                        .setEditable(true).setLevel(2).setRowId(1),
                buildTemplate(4L, "短期借款", 31, 33,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1375,\"subjectName\":\"短期借款\",\"subjectNumber\":\"2001\"}]")
                        .setEditable(true).setLevel(2).setRowId(1),
                buildTemplate(5L, "短期投资", 2, 2,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1334,\"subjectName\":\"短期投资\",\"subjectNumber\":\"1101\"}]")
                        .setEditable(true).setLevel(2).setRowId(2),
                buildTemplate(6L, "应付票据", 32, 34,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1376,\"subjectName\":\"应付票据\",\"subjectNumber\":\"2201\"}]")
                        .setEditable(true).setLevel(2).setRowId(2),
                buildTemplate(7L, "应收票据", 3, 3,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1339,\"subjectName\":\"应收票据\",\"subjectNumber\":\"1121\"}]")
                        .setEditable(true).setLevel(2).setRowId(3),
                buildTemplate(8L, "应付账款", 33, 35,
                        "[{\"operator\":\"+\",\"rules\":4,\"subjectId\":1341,\"subjectName\":\"预付账款\",\"subjectNumber\":\"1123\"},"
                            + "{\"operator\":\"+\",\"rules\":4,\"subjectId\":1377,\"subjectName\":\"应付账款\",\"subjectNumber\":\"2202\"}]")
                        .setEditable(true).setLevel(2).setRowId(3),
                buildTemplate(9L, "应收账款", 4, 4,
                        "[{\"operator\":\"+\",\"rules\":3,\"subjectId\":1340,\"subjectName\":\"应收账款\",\"subjectNumber\":\"1122\"},"
                            + "{\"operator\":\"+\",\"rules\":3,\"subjectId\":1378,\"subjectName\":\"预收账款\",\"subjectNumber\":\"2203\"}]")
                        .setEditable(true).setLevel(2).setRowId(4),
                buildTemplate(10L, "预收账款", 34, 36,
                        "[{\"operator\":\"+\",\"rules\":4,\"subjectId\":1340,\"subjectName\":\"应收账款\",\"subjectNumber\":\"1122\"},"
                            + "{\"operator\":\"+\",\"rules\":4,\"subjectId\":1378,\"subjectName\":\"预收账款\",\"subjectNumber\":\"2203\"}]")
                        .setEditable(true).setLevel(2).setRowId(4),
                buildTemplate(11L, "预付账款", 5, 5,
                        "[{\"operator\":\"+\",\"rules\":3,\"subjectId\":1341,\"subjectName\":\"预付账款\",\"subjectNumber\":\"1123\"},"
                            + "{\"operator\":\"+\",\"rules\":3,\"subjectId\":1377,\"subjectName\":\"应付账款\",\"subjectNumber\":\"2202\"}]")
                        .setEditable(true).setLevel(2).setRowId(5),
                buildTemplate(12L, "应付职工薪酬", 35, 37,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1379,\"subjectName\":\"应付职工薪酬\",\"subjectNumber\":\"2211\"}]")
                        .setEditable(true).setLevel(2).setRowId(5),
                buildTemplate(13L, "应收股利", 6, 6,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1342,\"subjectName\":\"应收股利\",\"subjectNumber\":\"1131\"}]")
                        .setEditable(true).setLevel(2).setRowId(6),
                buildTemplate(14L, "应交税费", 36, 38,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1393,\"subjectName\":\" 应交税费\",\"subjectNumber\":\"2221\"}]")
                        .setEditable(true).setLevel(2).setRowId(6),
                buildTemplate(15L, "应收利息", 7, 7,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1343,\"subjectName\":\"应收利息\",\"subjectNumber\":\"1132\"}]")
                        .setEditable(true).setLevel(2).setRowId(7),
                buildTemplate(16L, "应付利息", 37, 39,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1412,\"subjectName\":\"应付利息\",\"subjectNumber\":\"2231\"}]")
                        .setEditable(true).setLevel(2).setRowId(7),
                buildTemplate(17L, "其他应收款", 8, 8,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1344,\"subjectName\":\"其他应收款\",\"subjectNumber\":\"1221\"}]")
                        .setEditable(true).setLevel(2).setRowId(8),
                buildTemplate(18L, "应付利润", 38, 40,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1413,\"subjectName\":\"应付利润\",\"subjectNumber\":\"2232\"}]")
                        .setEditable(true).setLevel(2).setRowId(8),
                buildTemplate(19L, "存货", 9, 9,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1345,\"subjectName\":\"材料采购\",\"subjectNumber\":\"1401\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1346,\"subjectName\":\"在途物资\",\"subjectNumber\":\"1402\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1347,\"subjectName\":\"原材料\",\"subjectNumber\":\"1403\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1348,\"subjectName\":\"材料成本差异\",\"subjectNumber\":\"1404\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1349,\"subjectName\":\"库存商品\",\"subjectNumber\":\"1405\"},"
                            + "{\"operator\":\"-\",\"rules\":0,\"subjectId\":1350,\"subjectName\":\"商品进销差价\",\"subjectNumber\":\"1407\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1351,\"subjectName\":\"委托加工物资\",\"subjectNumber\":\"1408\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1352,\"subjectName\":\"周转材料\",\"subjectNumber\":\"1411\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1353,\"subjectName\":\"消耗性生物资产\",\"subjectNumber\":\"1421\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1437,\"subjectName\":\"生产成本\",\"subjectNumber\":\"4001\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1440,\"subjectName\":\"制造费用\",\"subjectNumber\":\"4101\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1442,\"subjectName\":\"工程施工\",\"subjectNumber\":\"4401\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1443,\"subjectName\":\"机械作业\",\"subjectNumber\":\"4403\"}]")
                        .setEditable(true).setLevel(2).setRowId(9),
                buildTemplate(20L, "其他应付款", 39, 41,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1414,\"subjectName\":\"其他应付款\",\"subjectNumber\":\"2241\"}]")
                        .setEditable(true).setLevel(2).setRowId(9),
                buildTemplate(21L, "其中：原材料", 10, 10,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1347,\"subjectName\":\"原材料\",\"subjectNumber\":\"1403\"}]")
                        .setEditable(true).setLevel(2).setRowId(10),
                buildTemplate(22L, "其他流动负债", 40, 42,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1396,\"subjectName\":\"待转销项税额\",\"subjectNumber\":\"222106\"}]")
                        .setEditable(true).setLevel(2).setRowId(10),
                buildTemplate(23L, "在产品", 11, 11,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1437,\"subjectName\":\"生产成本\",\"subjectNumber\":\"4001\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1440,\"subjectName\":\"制造费用\",\"subjectNumber\":\"4101\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1442,\"subjectName\":\"工程施工\",\"subjectNumber\":\"4401\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1443,\"subjectName\":\"机械作业\",\"subjectNumber\":\"4403\"}]")
                        .setEditable(true).setLevel(2).setRowId(11),
                buildTemplate(24L, "流动负债合计", 41, 43, "[\"L31+L32+L33+L34+L35+L36+L37+L38+L39+L40\"]")
                        .setEditable(false).setLevel(1).setRowId(11),
                buildTemplate(25L, "库存商品", 12, 12,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1349,\"subjectName\":\"库存商品\",\"subjectNumber\":\"1405\"}]")
                        .setEditable(true).setLevel(2).setRowId(12),
                buildTemplate(26L, "非流动负债：", 0, 44, "[]")
                        .setEditable(false).setLevel(1).setRowId(12),
                buildTemplate(27L, "周转材料", 13, 13,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1352,\"subjectName\":\"周转材料\",\"subjectNumber\":\"1411\"}]")
                        .setEditable(true).setLevel(2).setRowId(13),
                buildTemplate(28L, "长期借款", 42, 45,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1416,\"subjectName\":\"长期借款\",\"subjectNumber\":\"2501\"}]")
                        .setEditable(true).setLevel(2).setRowId(13),
                buildTemplate(29L, "其他流动资产", 14, 14,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1394,\"subjectName\":\"待抵扣进项税额\",\"subjectNumber\":\"222104\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1395,\"subjectName\":\"待认证进项税额\",\"subjectNumber\":\"222105\"},"
                            + "{\"operator\":\"+\",\"rules\":1,\"subjectId\":1392,\"subjectName\":\"未交增值税\",\"subjectNumber\":\"222102\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1397,\"subjectName\":\"增值税留抵税额\",\"subjectNumber\":\"222107\"}]")
                        .setEditable(true).setLevel(2).setRowId(14),
                buildTemplate(30L, "长期应付款", 43, 46,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1417,\"subjectName\":\"长期应付款\",\"subjectNumber\":\"2701\"}]")
                        .setEditable(true).setLevel(2).setRowId(14),
                buildTemplate(31L, "流动资产合计", 15, 15, "[\"L1+L2+L3+L4+L5+L6+L7+L8+L9+L14\"]")
                        .setEditable(false).setLevel(1).setRowId(15),
                buildTemplate(32L, "递延收益", 44, 47,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1415,\"subjectName\":\"递延收益\",\"subjectNumber\":\"2401\"}]")
                        .setEditable(true).setLevel(2).setRowId(15),
                buildTemplate(33L, "非流动资产：", 0, 16, "[]")
                        .setEditable(false).setLevel(1).setRowId(16),
                buildTemplate(34L, "其他非流动负债", 45, 48, "[]")
                        .setEditable(false).setLevel(2).setRowId(16),
                buildTemplate(35L, "长期债券投资", 16, 17,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1354,\"subjectName\":\"长期债券投资\",\"subjectNumber\":\"1501\"}]")
                        .setEditable(true).setLevel(2).setRowId(17),
                buildTemplate(36L, "非流动负债合计", 46, 49, "[\"L42+L43+L44+L45\"]")
                        .setEditable(false).setLevel(1).setRowId(17),
                buildTemplate(37L, "长期股权投资", 17, 18,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1357,\"subjectName\":\"长期股权投资\",\"subjectNumber\":\"1511\"}]")
                        .setEditable(true).setLevel(2).setRowId(18),
                buildTemplate(38L, "负债合计", 47, 50, "[\"L41+L46\"]")
                        .setEditable(false).setLevel(1).setRowId(18),
                buildTemplate(39L, "固定资产原价", 18, 19,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1360,\"subjectName\":\"固定资产\",\"subjectNumber\":\"1601\"}]")
                        .setEditable(true).setLevel(2).setRowId(19),
                buildTemplate(40L, "减：累计折旧", 19, 20,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1361,\"subjectName\":\"累计折旧\",\"subjectNumber\":\"1602\"}]")
                        .setEditable(true).setLevel(2).setRowId(20),
                buildTemplate(41L, "固定资产账面价值", 20, 21, "[\"L18-L19\"]")
                        .setEditable(false).setLevel(2).setRowId(21),
                buildTemplate(42L, "在建工程", 21, 22,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1362,\"subjectName\":\"在建工程\",\"subjectNumber\":\"1604\"}]")
                        .setEditable(true).setLevel(2).setRowId(22),
                buildTemplate(43L, "工程物资", 22, 23,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1367,\"subjectName\":\"工程物资\",\"subjectNumber\":\"1605\"}]")
                        .setEditable(true).setLevel(2).setRowId(23),
                buildTemplate(44L, "固定资产清理", 23, 24,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1368,\"subjectName\":\"固定资产清理\",\"subjectNumber\":\"1606\"}]")
                        .setEditable(true).setLevel(2).setRowId(24),
                buildTemplate(45L, "生产性生物资产", 24, 25,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1369,\"subjectName\":\"生产性生物资产\",\"subjectNumber\":\"1621\"},"
                            + "{\"operator\":\"-\",\"rules\":0,\"subjectId\":1370,\"subjectName\":\"生产性生物资产累计折旧\",\"subjectNumber\":\"1622\"}]")
                        .setEditable(true).setLevel(2).setRowId(25),
                buildTemplate(46L, "所有者权益（或股东权益）：", 0, 51, "[]")
                        .setEditable(false).setLevel(1).setRowId(25),
                buildTemplate(47L, "无形资产", 25, 26,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1371,\"subjectName\":\"无形资产\",\"subjectNumber\":\"1701\"},"
                            + "{\"operator\":\"-\",\"rules\":0,\"subjectId\":1372,\"subjectName\":\"累计摊销\",\"subjectNumber\":\"1702\"}]")
                        .setEditable(true).setLevel(2).setRowId(26),
                buildTemplate(48L, "实收资本（或股本）", 48, 52,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1418,\"subjectName\":\"实收资本\",\"subjectNumber\":\"3001\"}]")
                        .setEditable(true).setLevel(2).setRowId(26),
                buildTemplate(49L, "开发支出", 26, 27,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1441,\"subjectName\":\"研发支出\",\"subjectNumber\":\"4301\"}]")
                        .setEditable(true).setLevel(2).setRowId(27),
                buildTemplate(50L, "资本公积", 49, 53,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1419,\"subjectName\":\"资本公积\",\"subjectNumber\":\"3002\"}]")
                        .setEditable(true).setLevel(2).setRowId(27),
                buildTemplate(51L, "长期待摊费用", 27, 28,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1373,\"subjectName\":\"长期待摊费用\",\"subjectNumber\":\"1801\"}]")
                        .setEditable(true).setLevel(2).setRowId(28),
                buildTemplate(52L, "盈余公积", 50, 54,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1424,\"subjectName\":\"盈余公积\",\"subjectNumber\":\"3101\"}]")
                        .setEditable(true).setLevel(2).setRowId(28),
                buildTemplate(53L, "其他非流动资产", 28, 29,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1374,\"subjectName\":\"待处理财产损溢\",\"subjectNumber\":\"1901\"}]")
                        .setEditable(true).setLevel(2).setRowId(29),
                buildTemplate(54L, "未分配利润", 51, 55,
                        "[{\"operator\":\"+\",\"rules\":0,\"subjectId\":1428,\"subjectName\":\"本年利润\",\"subjectNumber\":\"3103\"},"
                            + "{\"operator\":\"+\",\"rules\":0,\"subjectId\":1429,\"subjectName\":\"利润分配\",\"subjectNumber\":\"3104\"}]")
                        .setEditable(true).setLevel(2).setRowId(29),
                buildTemplate(55L, "非流动资产合计", 29, 30, "[\"L16+L17+L20+L21+L22+L23+L24+L25+L26+L27+L28\"]")
                        .setEditable(false).setLevel(1).setRowId(30),
                buildTemplate(56L, "所有者权益（或股东权益）合计", 52, 56, "[\"L48+L49+L50+L51\"]")
                        .setEditable(false).setLevel(1).setRowId(30),
                buildTemplate(57L, "资产总计", 30, 31, "[\"L15+L29\"]")
                        .setEditable(false).setLevel(1).setRowId(31),
                buildTemplate(58L, "负债和所有者权益（或股东权益）总计", 53, 57, "[\"L47+L52\"]")
                        .setEditable(false).setLevel(1).setRowId(31));
    }

    /**
     * 构造利润表模板。
     */
    private static List<FmsReportTemplateDO> buildIncomeStatementTemplates() {
        return Arrays.asList(
                buildTemplate(59L, "一、营业收入", 1, 0,
                        "[{\"operator\":\"+\",\"rules\":6,\"subjectId\":1444,\"subjectName\":\"主营业务收入\",\"subjectNumber\":\"5001\"},"
                            + "{\"operator\":\"+\",\"rules\":6,\"subjectId\":1445,\"subjectName\":\"其他业务收入\",\"subjectNumber\":\"5051\"}]")
                        .setEditable(true).setLevel(1),
                buildTemplate(60L, "减：营业成本", 2, 1,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1453,\"subjectName\":\"主营业务成本\",\"subjectNumber\":\"5401\"},"
                            + "{\"operator\":\"+\",\"rules\":5,\"subjectId\":1454,\"subjectName\":\"其他业务成本\",\"subjectNumber\":\"5402\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(61L, "税金及附加", 3, 2,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1455,\"subjectName\":\"税金及附加\",\"subjectNumber\":\"5403\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(62L, "其中：消费税", 4, 3,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1456,\"subjectName\":\"消费税\",\"subjectNumber\":\"540301\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(63L, "城市维护建设税", 6, 4,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1457,\"subjectName\":\"城市维护建设税\",\"subjectNumber\":\"540303\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(64L, "资源税", 7, 5,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1458,\"subjectName\":\"资源税\",\"subjectNumber\":\"540304\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(65L, "土地增值税", 8, 6,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1459,\"subjectName\":\"土地增值税\",\"subjectNumber\":\"540305\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(66L, "城镇土地使用税、房产税、车船税、印花税", 9, 7,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1460,\"subjectName\":\"城镇土地使用税\",\"subjectNumber\":\"540306\"},"
                            + "{\"operator\":\"+\",\"rules\":5,\"subjectId\":1462,\"subjectName\":\"车船税\",\"subjectNumber\":\"540308\"},"
                            + "{\"operator\":\"+\",\"rules\":5,\"subjectId\":1461,\"subjectName\":\"房产税\",\"subjectNumber\":\"540307\"},"
                            + "{\"operator\":\"+\",\"rules\":5,\"subjectId\":1463,\"subjectName\":\"印花税\",\"subjectNumber\":\"540309\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(67L, "教育费附加、矿产资源补偿费、排污费", 10, 8,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1466,\"subjectName\":\"排污费\",\"subjectNumber\":\"540312\"},"
                            + "{\"operator\":\"+\",\"rules\":5,\"subjectId\":1465,\"subjectName\":\"矿产资源补偿费\",\"subjectNumber\":\"540311\"},"
                            + "{\"operator\":\"+\",\"rules\":5,\"subjectId\":1464,\"subjectName\":\"教育费附加\",\"subjectNumber\":\"540310\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(68L, "销售费用", 11, 9,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1468,\"subjectName\":\"销售费用\",\"subjectNumber\":\"5601\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(69L, "其中：商品维修费", 12, 10,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1483,\"subjectName\":\"商品维修费\",\"subjectNumber\":\"560115\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(70L, "广告费和业务宣传费", 13, 11,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1484,\"subjectName\":\"广告和业务宣传费\",\"subjectNumber\":\"560116\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(71L, "管理费用", 14, 12,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1486,\"subjectName\":\"管理费用\",\"subjectNumber\":\"5602\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(72L, "其中：开办费", 15, 13,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1499,\"subjectName\":\"开办费\",\"subjectNumber\":\"560213\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(73L, "业务招待费", 16, 14,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1491,\"subjectName\":\"交际应酬费\",\"subjectNumber\":\"560205\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(74L, "研究费用", 17, 15,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1501,\"subjectName\":\"研究费用\",\"subjectNumber\":\"560215\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(75L, "财务费用", 18, 16,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1503,\"subjectName\":\"财务费用\",\"subjectNumber\":\"5603\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(76L, "其中：利息费用（收入以“-”号填列）", 19, 17,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1505,\"subjectName\":\"利息\",\"subjectNumber\":\"560302\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(77L, "加：投资收益（损失以“-”号填列）", 20, 18,
                        "[{\"operator\":\"+\",\"rules\":6,\"subjectId\":1446,\"subjectName\":\"投资收益\",\"subjectNumber\":\"5111\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(78L, "二、营业利润（亏损以“-”号填列）", 21, 19, "[\"L1-L2-L3-L11-L14-L18+L20\"]")
                        .setEditable(false).setLevel(1),
                buildTemplate(79L, "加：营业外收入", 22, 20,
                        "[{\"operator\":\"+\",\"rules\":6,\"subjectId\":1447,\"subjectName\":\"营业外收入\",\"subjectNumber\":\"5301\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(80L, "其中：政府补助", 23, 21,
                        "[{\"operator\":\"+\",\"rules\":6,\"subjectId\":1449,\"subjectName\":\"政府补助\",\"subjectNumber\":\"530102\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(81L, "减：营业外支出", 24, 22,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1508,\"subjectName\":\"营业外支出\",\"subjectNumber\":\"5711\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(82L, "其中：坏账损失", 25, 23,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1511,\"subjectName\":\"坏账损失\",\"subjectNumber\":\"571103\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(83L, "无法收回的长期债券投资损失", 26, 24,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1512,\"subjectName\":\"无法收回的长期债券投资损失\",\"subjectNumber\":\"571104\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(84L, "无法收回的长期股权投资损失", 27, 25,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1513,\"subjectName\":\"无法收回的长期股权投资损失\",\"subjectNumber\":\"571105\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(85L, "自然灾害等不可抗力因素造成的损失", 28, 26,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1514,\"subjectName\":\"自然灾害等不可抗力造成的损失\",\"subjectNumber\":\"571106\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(86L, "税收滞纳金", 29, 27,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1515,\"subjectName\":\"税收滞纳金\",\"subjectNumber\":\"571107\"}]")
                        .setEditable(true).setLevel(3),
                buildTemplate(87L, "三、利润总额（亏损总额以“-”号填列）", 30, 28, "[\"L21+L22-L24\"]")
                        .setEditable(false).setLevel(1),
                buildTemplate(88L, "减：所得税费用", 31, 29,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1519,\"subjectName\":\"所得税费用\",\"subjectNumber\":\"5801\"}]")
                        .setEditable(true).setLevel(2),
                buildTemplate(89L, "四、净利润（净亏损以“-”号填列）", 32, 30, "[\"L30-L31\"]")
                        .setEditable(false).setLevel(1));
    }

    /**
     * 构造现金流量表模板。
     */
    private static List<FmsReportTemplateDO> buildCashFlowStatementTemplates() {
        return Arrays.asList(
                buildTemplate(90L, "一、经营活动产生的现金流量：", 0, 0, "[]")
                        .setEditable(false).setLevel(1).setRowId(0).setCategory(1),
                buildTemplate(91L, "销售产成品、商品、提供劳务收到的现金", 1, 1,
                        "[\"IN1-((BA[3,2]-BA[3,1])+(BA[4,2]-BA[4,1])-(BA[34,2]-BA[34,1]))+EX5+EX11\"]")
                        .setEditable(false).setLevel(2).setRowId(1).setCategory(1),
                buildTemplate(92L, "收到其他与经营活动有关的现金", 2, 2,
                        "[\"((IN22-(BA[8,2]-BA[8,1])) < 0 ? 0 : (IN22-(BA[8,2]-BA[8,1])))\"]")
                        .setEditable(false).setLevel(2).setRowId(2).setCategory(1),
                buildTemplate(93L, "购买原材料、商品、接受劳务支付的现金", 3, 3,
                        "[\"IN2+(BA[9,2]-BA[9,1])-(BA[32,2]-BA[32,1])-(BA[33,2]-BA[33,1])+(BA[5,2]-BA[5,1])+EX6\"]")
                        .setEditable(false).setLevel(2).setRowId(3).setCategory(1),
                buildTemplate(94L, "支付的职工薪酬", 4, 4, "[\"EX4\"]")
                        .setEditable(false).setLevel(2).setRowId(4).setCategory(1),
                buildTemplate(95L, "支付的税费", 5, 5, "[\"EX12-(BA[36,2]-BA[36,1])\"]")
                        .setEditable(false).setLevel(2).setRowId(5).setCategory(1),
                buildTemplate(96L, "支付其他与经营活动有关的现金", 6, 6,
                        "[\"(((IN24+IN14+IN11+IN18+IN3+IN19)-(EX15+EX16+EX4+EX18+EX14+EX17+EX13+EX10+EX9+EX8-EX19)+(BA[14,2]-BA[14,1])-(BA[39,2]-BA[39,1]-(BA[35,2]-BA[35,1])-(BA[40,2]-BA[40,1]))) < 0 ? 0 : ((IN24+IN14+IN11+IN18+IN3+IN19)-(EX15+EX16+EX4+EX18+EX14+EX17+EX13+EX10+EX9+EX8-EX19)+(BA[14,2]-BA[14,1])-(BA[39,2]-BA[39,1]-(BA[35,2]-BA[35,1])-(BA[40,2]-BA[40,1]))))\"]")
                        .setEditable(false).setLevel(2).setRowId(6).setCategory(1),
                buildTemplate(97L, "经营活动产生的现金流量净额", 7, 7, "[\"L1+L2-L3-L4-L5-L6\"]")
                        .setEditable(false).setLevel(2).setRowId(7).setCategory(1),
                buildTemplate(98L, "二、投资活动产生的现金流量：", 0, 8, "[]")
                        .setEditable(false).setLevel(1).setRowId(8).setCategory(1),
                buildTemplate(99L, "收回短期投资、长期债券投资和长期股权投资收到的现金", 8, 9,
                        "[\"((BA[2,2]-BA[2,1])+(BA[16,2]-BA[16,1])+(BA[17,2]-BA[17,1]))*(-1) < 0 ? 0 : ((BA[2,2]-BA[2,1])+(BA[16,2]-BA[16,1])+(BA[17,2]-BA[17,1]))*(-1)\"]")
                        .setEditable(false).setLevel(2).setRowId(9).setCategory(1),
                buildTemplate(100L, "取得投资收益收到的现金", 9, 10, "[\"IN20-((BA[7,2]-BA[7,1])+(BA[6,2]-BA[6,1]))\"]")
                        .setEditable(false).setLevel(2).setRowId(10).setCategory(1),
                buildTemplate(101L, "处置固定资产、无形资产和其他非流动资产收回的现金净额", 10, 11, "[]")
                        .setEditable(false).setLevel(2).setRowId(11).setCategory(1),
                buildTemplate(102L, "短期投资、长期债券投资和长期股权投资支付的现金", 11, 12,
                        "[\"(((BA[2,2]-BA[2,1])+(BA[16,2]-BA[16,1])+(BA[17,2]-BA[17,1]))*(-1)) < 0 ? (((BA[2,2]-BA[2,1])+(BA[16,2]-BA[16,1])+(BA[17,2]-BA[17,1]))*(-1))*(-1) : 0\"]")
                        .setEditable(false).setLevel(2).setRowId(12).setCategory(1),
                buildTemplate(103L, "购建固定资产、无形资产和其他非流动资产支付的现金", 12, 13,
                        "[\"((BA[21,2]-BA[21,1])+(BA[20,2]-BA[20,1])+(BA[25,2]-BA[25,1])+(BA[28,2]-BA[28,1])+(BA[23,2]-BA[23,1])+(BA[22,2]-BA[22,1])+(BA[26,2]-BA[26,1])+(BA[27,2]-BA[27,1])+(BA[24,2]-BA[24,1]))+(EX15+EX16+EX18)+(EX13+EX17)\"]")
                        .setEditable(false).setLevel(2).setRowId(13).setCategory(1),
                buildTemplate(104L, "投资活动产生的现金流量净额", 13, 14, "[\"L8+L9+L10-L11-L12\"]")
                        .setEditable(false).setLevel(2).setRowId(14).setCategory(1),
                buildTemplate(105L, "三、筹资活动产生的现金流量：", 0, 15, "[]")
                        .setEditable(false).setLevel(1).setRowId(15).setCategory(1),
                buildTemplate(106L, "取得借款收到的现金", 14, 16,
                        "[\"((BA[31,2]-BA[31,1])+(BA[42,2]-BA[42,1])+(BA[43,2]-BA[43,1])+(BA[44,2]-BA[44,1])+(BA[45,2]-BA[45,1])) < 0 ? 0 : ((BA[31,2]-BA[31,1])+(BA[42,2]-BA[42,1])+(BA[43,2]-BA[43,1])+(BA[44,2]-BA[44,1])+(BA[45,2]-BA[45,1]))\"]")
                        .setEditable(false).setLevel(2).setRowId(16).setCategory(1),
                buildTemplate(107L, "吸收投资者投资收到的现金", 15, 17,
                        "[\"(BA[48,2]-BA[48,1])+(BA[49,2]-BA[49,1])+(BA[50,2]-BA[50,1])\"]")
                        .setEditable(false).setLevel(2).setRowId(17).setCategory(1),
                buildTemplate(108L, "偿还借款本金支付的现金", 16, 18,
                        "[\"((BA[31,2]-BA[31,1])+(BA[42,2]-BA[42,1])+(BA[43,2]-BA[43,1])+(BA[44,2]-BA[44,1])+(BA[45,2]-BA[45,1])) < 0 ? ((BA[31,2]-BA[31,1])+(BA[42,2]-BA[42,1])+(BA[43,2]-BA[43,1])+(BA[44,2]-BA[44,1])+(BA[45,2]-BA[45,1]))*(-1) : 0\"]")
                        .setEditable(false).setLevel(2).setRowId(18).setCategory(1),
                buildTemplate(109L, "偿还借款利息支付的现金", 17, 19, "[\"IN19-(BA[37,2]-BA[37,1])\"]")
                        .setEditable(false).setLevel(2).setRowId(19).setCategory(1),
                buildTemplate(110L, "分配利润支付的现金", 18, 20, "[\"IN32-((BA[38,2]-BA[38,1])+(BA[51,2]-BA[51,1]))\"]")
                        .setEditable(false).setLevel(2).setRowId(20).setCategory(1),
                buildTemplate(111L, "筹资活动产生的现金流量净额", 19, 21, "[\"L14+L15-L16-L17-L18\"]")
                        .setEditable(false).setLevel(2).setRowId(21).setCategory(1),
                buildTemplate(112L, "四、现金净增加额", 20, 22, "[\"L7+L13+L19\"]")
                        .setEditable(false).setLevel(1).setRowId(22).setCategory(1),
                buildTemplate(113L, "加：期初现金余额", 21, 23, "[\"BA[1,1]\"]")
                        .setEditable(false).setLevel(2).setRowId(23).setCategory(1),
                buildTemplate(114L, "五、期末现金余额", 22, 24, "[\"L20+L21\"]")
                        .setEditable(false).setLevel(1).setRowId(24).setCategory(1));
    }

    /**
     * 构造现金流量表补充资料模板。
     */
    private static List<FmsReportTemplateDO> buildCashFlowAdjustmentTemplates() {
        return Arrays.asList(
                buildTemplate(115L, "支付给职工的工资", 1, 0,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1379,\"subjectName\":\"应付职工薪酬\",\"subjectNumber\":\"2211\"}]")
                        .setEditable(true).setLevel(1).setCategory(1),
                buildTemplate(116L, "支付给职工的四金", 2, 1, "[]")
                        .setEditable(true).setLevel(1).setCategory(1),
                buildTemplate(117L, "支付给职工的其他福利费", 3, 2, "[]")
                        .setEditable(true).setLevel(1).setCategory(1),
                buildTemplate(118L, "支付给职工以及为职工支付的现金", 4, 3, "[\"L1+L2+L3\"]")
                        .setEditable(false).setLevel(2).setCategory(1).setRemark("行 1、2、3 之和，参与现金流量表行 4 计算"),
                buildTemplate(119L, "销项税额（小规模纳税人填本年累计应交增值税）", 5, 4,
                        "[{\"operator\":\"+\",\"rules\":6,\"subjectId\":1388,\"subjectName\":\"销项税额\",\"subjectNumber\":\"22210107\"}]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 1 计算"),
                buildTemplate(120L, "进项税额（小规模纳税人不填此项）", 6, 5,
                        "[{\"operator\":\"+\",\"rules\":5,\"subjectId\":1382,\"subjectName\":\"进项税额\",\"subjectNumber\":\"22210101\"}]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 3 计算"),
                buildTemplate(121L, "应交增值税", 7, 6, "[\"L5-L6\"]")
                        .setEditable(false).setLevel(2).setCategory(1).setRemark("行 5、6 之差"),
                buildTemplate(122L, "主营业务税金及附加", 8, 7,
                        "[{\"operator\":\"+\",\"rules\":7,\"subjectId\":1455,\"subjectName\":\"税金及附加\",\"subjectNumber\":\"5403\"}]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6 计算"),
                buildTemplate(123L, "所得税", 9, 8,
                        "[{\"operator\":\"+\",\"rules\":7,\"subjectId\":1519,\"subjectName\":\"所得税费用\",\"subjectNumber\":\"5801\"}]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6 计算"),
                buildTemplate(124L, "管理费用中列支的税金", 10, 9, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6 计算"),
                buildTemplate(125L, "在其他业务支出中列支的税金", 11, 10, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 1 计算"),
                buildTemplate(126L, "应缴纳各项税金合计", 12, 11, "[\"L7+L8+L9+L10+L11\"]")
                        .setEditable(false).setLevel(2).setCategory(1).setRemark("行 7、8、9、10、11 之和，参与现金流量表行 5 计算"),
                buildTemplate(127L, "计提固定资产折旧", 13, 12,
                        "[{\"operator\":\"+\",\"rules\":6,\"subjectId\":1370,\"subjectName\":\"生产性生物资产累计折旧\",\"subjectNumber\":\"1622\"},"
                            + "{\"operator\":\"+\",\"rules\":6,\"subjectId\":1361,\"subjectName\":\"累计折旧\",\"subjectNumber\":\"1602\"}]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6、12 计算"),
                buildTemplate(128L, "利息支出", 14, 13,
                        "[{\"operator\":\"+\",\"rules\":7,\"subjectId\":1505,\"subjectName\":\"利息\",\"subjectNumber\":\"560302\"}]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6 计算"),
                buildTemplate(129L, "无形资产摊销", 15, 14, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6、12 计算"),
                buildTemplate(130L, "长期待摊费用摊销", 16, 15, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6、12 计算"),
                buildTemplate(131L, "计提的各项减值准备（仅反映本年与上年计提的差额）", 17, 16, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 12 计算"),
                buildTemplate(132L, "处置固定资产、无形资产和其他长期资产的损失（减：收益）", 18, 17, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6、12 计算"),
                buildTemplate(133L, "汇兑收益（减：汇兑损失）", 19, 18, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 6 计算"),
                buildTemplate(134L, "不涉及现金收支的投资活动", 20, 19, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 8 计算"),
                buildTemplate(135L, "不涉及现金收支的筹资活动", 21, 20, "[]")
                        .setEditable(true).setLevel(1).setCategory(1).setRemark("参与现金流量表行 15 计算"));
    }

    /**
     * 模拟科目余额和发生额：余额借方为正、贷方为负，发生额已扣除损益结转数据
     */
    private void mockSubjectBalance(String code, int direction, int opening, int closing, int debit, int credit) {
        Long id = Long.valueOf(code);
        subjects.add(new FmsSubjectDO().setId(id).setAccountSetId(1L).setCode(code).setName(code)
                .setLevel(1).setBalanceDirection(direction));
        balances.add(new FmsLedgerSubjectBalanceRespVO().setSubjectId(id).setSubjectCode(code)
                .setOpeningDebitAmount(BigDecimal.valueOf(Math.max(opening, 0)))
                .setOpeningCreditAmount(BigDecimal.valueOf(Math.max(-opening, 0)))
                .setEndingDebitAmount(BigDecimal.valueOf(Math.max(closing, 0)))
                .setEndingCreditAmount(BigDecimal.valueOf(Math.max(-closing, 0)))
                .setPeriodDebitAmount(BigDecimal.valueOf(debit)).setPeriodCreditAmount(BigDecimal.valueOf(credit))
                .setYearDebitAmount(BigDecimal.valueOf(debit)).setYearCreditAmount(BigDecimal.valueOf(credit))
                .setChildren(Collections.emptyList()));
    }

    /**
     * 构造 2026 年 8 月的报表查询参数
     */
    private FmsReportListReqVO buildQueryReqVO() {
        FmsReportListReqVO reqVO = new FmsReportListReqVO();
        reqVO.setAccountSetId(1L);
        reqVO.setStartMonth("2026-08");
        reqVO.setEndMonth("2026-08");
        return reqVO;
    }

    /**
     * 断言报表指定行的本期和本年金额
     */
    private void assertItemAmount(List<FmsReportItemRespVO> rows, int rowNo, int expected) {
        FmsReportItemRespVO item = CollUtil.findOne(rows, row -> Integer.valueOf(rowNo).equals(row.getRowNo()));
        assertNotNull(item);
        assertAmount(expected, item.getCurrentAmount());
        assertAmount(expected, item.getYearAmount());
    }

    /**
     * 断言资产负债表指定行的资产期末余额
     */
    private void assertAssetAmount(List<FmsBalanceSheetRowRespVO> rows, int rowNo, int expected) {
        FmsBalanceSheetRowRespVO item = CollUtil.findOne(rows,
                row -> Integer.valueOf(rowNo).equals(row.getAssetRowNo()));
        assertNotNull(item);
        assertAmount(expected, item.getAssetClosingAmount());
    }

    /**
     * 按数值比较金额，忽略 BigDecimal 的小数位数差异
     */
    private void assertAmount(int expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, BigDecimal.valueOf(expected).compareTo(actual), "实际金额：" + actual);
    }

}
