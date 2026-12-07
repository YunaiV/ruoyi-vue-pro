package cn.iocoder.yudao.module.fms.service.config;

import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.fms.controller.admin.config.vo.financeindicator.FmsFinanceIndicatorSaveReqVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsFinanceIndicatorDO;
import cn.iocoder.yudao.module.fms.dal.mysql.config.FmsFinanceIndicatorMapper;
import cn.iocoder.yudao.module.fms.enums.config.FmsFinanceIndicatorTypeEnum;
import cn.iocoder.yudao.module.fms.service.report.FmsReportCommonService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.fms.enums.ErrorCodeConstants.ACCOUNT_SET_ACCESS_DENIED;
import static cn.iocoder.yudao.module.fms.enums.ErrorCodeConstants.HOME_METRIC_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link FmsFinanceIndicatorServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(FmsFinanceIndicatorServiceImpl.class)
public class FmsFinanceIndicatorServiceImplTest extends BaseDbUnitTest {

    /**
     * 行次公式 L1+L2 规范化后的存储格式
     */
    private static final String LINE_FORMULA = "[\"L1+L2\"]";

    @Resource
    private FmsFinanceIndicatorServiceImpl financeIndicatorService;
    @Resource
    private FmsFinanceIndicatorMapper financeIndicatorMapper;

    @MockitoBean
    private FmsAccountSetService accountSetService;
    @MockitoBean
    private FmsSubjectService subjectService;
    @MockitoBean
    private FmsReportCommonService reportCommonService;

    @Test
    public void testCreateFinanceIndicator_success() {
        // 准备参数
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "cash").setFormula(" L1 + L2 ");
        // mock 方法（按行次公式处理）
        when(reportCommonService.isLineFormula(LINE_FORMULA)).thenReturn(true);

        // 调用
        Long id = financeIndicatorService.createFinanceIndicator(reqVO, 10L);
        // 断言
        FmsFinanceIndicatorDO dbIndicator = financeIndicatorMapper.selectById(id);
        assertPojoEquals(reqVO, dbIndicator, "id", "formula");
        assertEquals(LINE_FORMULA, dbIndicator.getFormula());
        verify(accountSetService).validateAccountSetWritePermission(1L, 10L);
    }

    @Test
    public void testCreateFinanceIndicator_noWritePermission() {
        // 准备参数
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "cash");
        // mock 方法（没有账套写权限）
        doThrow(exception(ACCOUNT_SET_ACCESS_DENIED)).when(accountSetService)
                .validateAccountSetWritePermission(1L, 10L);

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.createFinanceIndicator(reqVO, 10L),
                ACCOUNT_SET_ACCESS_DENIED);
        // 断言：没有写入指标
        assertEquals(0L, financeIndicatorMapper.selectCount());
    }

    @Test
    public void testCreateFinanceIndicator_codeDuplicate() {
        // mock 数据：同账套已有相同编码的指标
        financeIndicatorMapper.insert(buildIndicator(1L, "cash", 1, CommonStatusEnum.ENABLE.getStatus()));
        // 准备参数
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "cash");

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.createFinanceIndicator(reqVO, 10L),
                HOME_METRIC_INVALID);
        // 断言：没有新增指标
        assertEquals(1L, financeIndicatorMapper.selectCount());
    }

    @Test
    public void testCreateFinanceIndicator_sameCodeOtherAccountSet() {
        // mock 数据：其它账套已有相同编码的指标
        FmsFinanceIndicatorDO otherIndicator = buildIndicator(2L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(otherIndicator);
        // 准备参数
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "cash");
        // mock 方法（按行次公式处理）
        when(reportCommonService.isLineFormula(LINE_FORMULA)).thenReturn(true);

        // 调用
        Long id = financeIndicatorService.createFinanceIndicator(reqVO, 10L);
        // 断言：编码只在账套内唯一
        assertEquals(1L, financeIndicatorMapper.selectById(id).getAccountSetId());
        assertEquals(2L, financeIndicatorMapper.selectById(otherIndicator.getId()).getAccountSetId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"L1", "+L01-L2+L3", "-L0", " L1 + L2 "})
    public void testCreateFinanceIndicator_lineFormula(String formula) {
        // 准备参数
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "synthetic").setFormula(formula);
        // mock 方法（科目列表）
        when(subjectService.getSubjectList(1L, null, 10L)).thenReturn(Collections.emptyList());
        // mock 方法（按行次公式处理）
        when(reportCommonService.isLineFormula(anyString())).thenReturn(true);

        // 调用
        Long id = financeIndicatorService.createFinanceIndicator(reqVO, 10L);
        // 断言：去掉空格后包成 JSON 数组落库
        assertEquals(Collections.singletonList(formula.replace(" ", "")),
                JsonUtils.parseArray(financeIndicatorMapper.selectById(id).getFormula(), String.class));
        verify(subjectService).getSubjectList(1L, null, 10L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"L", "L1+", "L1++L2", "L1.L2", "l1", "L1\n", "+", "L١"})
    public void testCreateFinanceIndicator_invalidLineFormula(String formula) {
        // 准备参数
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "synthetic").setFormula(formula);

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.createFinanceIndicator(reqVO, 10L), HOME_METRIC_INVALID);
        // 断言：公式不合法时不查科目、不落库
        verifyNoInteractions(subjectService, reportCommonService);
        assertEquals(0L, financeIndicatorMapper.selectCount());
    }

    @Test
    public void testCreateFinanceIndicator_longLineFormula() {
        // 准备参数：模拟绕过 HTTP DTO 限长的内部调用，分段数量不应造成正则递归栈溢出
        String formula = StrUtil.repeat("L1+", 10_000) + "L2";
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "synthetic").setFormula(formula);
        // mock 方法（科目列表）
        when(subjectService.getSubjectList(1L, null, 10L)).thenReturn(Collections.emptyList());
        // mock 方法（按行次公式处理）
        when(reportCommonService.isLineFormula(anyString())).thenReturn(true);
        // mock 方法（局部 Mapper）：3 万字符的公式超过 formula 列的 varchar(2000)，落不进 H2；
        // 本用例只校验公式的处理，用局部 Mock 的 Mapper 接住写入，其余用例都用注入的真实 Mapper
        FmsFinanceIndicatorMapper localMapper = mock(FmsFinanceIndicatorMapper.class);
        FmsFinanceIndicatorServiceImpl localService = buildServiceWithMapper(localMapper);

        // 调用
        localService.createFinanceIndicator(reqVO, 10L);
        // 断言
        ArgumentCaptor<FmsFinanceIndicatorDO> indicatorCaptor = ArgumentCaptor.forClass(FmsFinanceIndicatorDO.class);
        verify(localMapper).insert(indicatorCaptor.capture());
        assertEquals(Collections.singletonList(formula),
                JsonUtils.parseArray(indicatorCaptor.getValue().getFormula(), String.class));
        verify(subjectService).getSubjectList(1L, null, 10L);
    }

    @Test
    public void testCreateFinanceIndicator_longInvalidLineFormula() {
        // 准备参数
        String formula = StrUtil.repeat("L1+", 10_000) + "L";
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "synthetic").setFormula(formula);

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.createFinanceIndicator(reqVO, 10L), HOME_METRIC_INVALID);
        // 断言：公式不合法时不查科目、不落库
        verifyNoInteractions(subjectService, reportCommonService);
        assertEquals(0L, financeIndicatorMapper.selectCount());
    }

    @Test
    public void testCreateFinanceIndicator_subjectJsonFormula() {
        // 准备参数
        String formula = "[\"synthetic-subject\"]";
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "synthetic").setFormula(formula);
        // mock 方法（科目列表）
        when(subjectService.getSubjectList(1L, null, 10L)).thenReturn(Collections.emptyList());
        // mock 方法（科目公式绑定）
        when(reportCommonService.bindSubjectFormula(eq(formula), anyMap())).thenReturn(formula);

        // 调用
        Long id = financeIndicatorService.createFinanceIndicator(reqVO, 10L);
        // 断言：科目公式按绑定结果原样落库
        assertEquals(formula, financeIndicatorMapper.selectById(id).getFormula());
        verify(reportCommonService).bindSubjectFormula(eq(formula), anyMap());
    }

    @Test
    public void testUpdateFinanceIndicator_success() {
        // mock 数据：待更新的指标，和同账套的另一个指标
        FmsFinanceIndicatorDO indicator = buildIndicator(1L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(indicator);
        FmsFinanceIndicatorDO otherIndicator = buildIndicator(1L, "profit", 2, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(otherIndicator);
        // 准备参数：编码不变，其余字段都改
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "cash").setId(indicator.getId())
                .setName("货币资金").setType(FmsFinanceIndicatorTypeEnum.INCOME_STATEMENT.getType())
                .setFormula("L3-L4").setSort(9).setStatus(CommonStatusEnum.DISABLE.getStatus());
        // mock 方法（按行次公式处理）
        when(reportCommonService.isLineFormula("[\"L3-L4\"]")).thenReturn(true);

        // 调用
        financeIndicatorService.updateFinanceIndicator(reqVO, 10L);
        // 断言：指标已更新
        FmsFinanceIndicatorDO dbIndicator = financeIndicatorMapper.selectById(indicator.getId());
        assertPojoEquals(reqVO, dbIndicator, "formula");
        assertEquals("[\"L3-L4\"]", dbIndicator.getFormula());
        verify(accountSetService).validateAccountSetWritePermission(1L, 10L);
        // 断言：另一个指标不变
        assertIndicatorEquals(otherIndicator, financeIndicatorMapper.selectById(otherIndicator.getId()));
    }

    @Test
    public void testUpdateFinanceIndicator_otherAccountSet() {
        // mock 数据：其它账套的指标
        FmsFinanceIndicatorDO otherIndicator = buildIndicator(2L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(otherIndicator);
        // 准备参数：用当前账套去更新它
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "cash").setId(otherIndicator.getId())
                .setName("货币资金");

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.updateFinanceIndicator(reqVO, 10L),
                HOME_METRIC_INVALID);
        // 断言：其它账套的指标不变
        assertIndicatorEquals(otherIndicator, financeIndicatorMapper.selectById(otherIndicator.getId()));
    }

    @Test
    public void testUpdateFinanceIndicator_codeDuplicate() {
        // mock 数据：同账套的两个指标
        FmsFinanceIndicatorDO indicator = buildIndicator(1L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(indicator);
        FmsFinanceIndicatorDO otherIndicator = buildIndicator(1L, "profit", 2, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(otherIndicator);
        // 准备参数：把编码改成另一个指标的编码
        FmsFinanceIndicatorSaveReqVO reqVO = buildSaveReqVO(1L, "profit").setId(indicator.getId());

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.updateFinanceIndicator(reqVO, 10L),
                HOME_METRIC_INVALID);
        // 断言：编码没有被改掉
        assertEquals("cash", financeIndicatorMapper.selectById(indicator.getId()).getCode());
    }

    @Test
    public void testDeleteFinanceIndicator_success() {
        // mock 数据：待删除的指标，和同账套的另一个指标
        FmsFinanceIndicatorDO indicator = buildIndicator(1L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(indicator);
        FmsFinanceIndicatorDO otherIndicator = buildIndicator(1L, "profit", 2, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(otherIndicator);

        // 调用
        financeIndicatorService.deleteFinanceIndicator(1L, indicator.getId(), 10L);
        // 断言：只删除目标指标
        assertNull(financeIndicatorMapper.selectById(indicator.getId()));
        assertNotNull(financeIndicatorMapper.selectById(otherIndicator.getId()));
        verify(accountSetService).validateAccountSetWritePermission(1L, 10L);
    }

    @Test
    public void testDeleteFinanceIndicator_otherAccountSet() {
        // mock 数据：其它账套的指标
        FmsFinanceIndicatorDO otherIndicator = buildIndicator(2L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(otherIndicator);

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.deleteFinanceIndicator(
                1L, otherIndicator.getId(), 10L), HOME_METRIC_INVALID);
        // 断言：其它账套的指标没有被删除
        assertNotNull(financeIndicatorMapper.selectById(otherIndicator.getId()));
    }

    @Test
    public void testGetFinanceIndicator_success() {
        // mock 数据
        FmsFinanceIndicatorDO indicator = buildIndicator(1L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(indicator);

        // 调用
        FmsFinanceIndicatorDO result = financeIndicatorService.getFinanceIndicator(1L, indicator.getId(), 10L);
        // 断言
        assertIndicatorEquals(indicator, result);
        verify(accountSetService).validateAccountSetReadPermission(1L, 10L);
    }

    @Test
    public void testGetFinanceIndicator_otherAccountSet() {
        // mock 数据：其它账套的指标
        FmsFinanceIndicatorDO otherIndicator = buildIndicator(2L, "cash", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(otherIndicator);

        // 调用，并断言异常
        assertServiceException(() -> financeIndicatorService.getFinanceIndicator(
                1L, otherIndicator.getId(), 10L), HOME_METRIC_INVALID);
    }

    @Test
    public void testGetFinanceIndicatorList() {
        // mock 数据：当前账套的启用、停用指标，插入顺序和展示顺序相反
        FmsFinanceIndicatorDO enabledIndicator = buildIndicator(1L, "cash", 2, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(enabledIndicator);
        FmsFinanceIndicatorDO disabledIndicator = buildIndicator(1L, "profit", 1, CommonStatusEnum.DISABLE.getStatus());
        financeIndicatorMapper.insert(disabledIndicator);
        // mock 数据：其它账套的指标，不应被查到
        financeIndicatorMapper.insert(buildIndicator(2L, "cash", 0, CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        List<FmsFinanceIndicatorDO> result = financeIndicatorService.getFinanceIndicatorList(1L, 10L);
        // 断言：只查当前账套，按展示顺序返回
        assertEquals(Arrays.asList(disabledIndicator.getId(), enabledIndicator.getId()),
                convertList(result, FmsFinanceIndicatorDO::getId));
        verify(accountSetService).validateAccountSetReadPermission(1L, 10L);
    }

    @Test
    public void testGetEnabledFinanceIndicatorList() {
        // mock 数据：当前账套的两个启用指标和一个停用指标，插入顺序和展示顺序相反
        FmsFinanceIndicatorDO secondIndicator = buildIndicator(1L, "cash", 2, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(secondIndicator);
        FmsFinanceIndicatorDO firstIndicator = buildIndicator(1L, "profit", 1, CommonStatusEnum.ENABLE.getStatus());
        financeIndicatorMapper.insert(firstIndicator);
        financeIndicatorMapper.insert(buildIndicator(1L, "tax", 0, CommonStatusEnum.DISABLE.getStatus()));
        // mock 数据：其它账套的启用指标，不应被查到
        financeIndicatorMapper.insert(buildIndicator(2L, "cash", 0, CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        List<FmsFinanceIndicatorDO> result = financeIndicatorService.getEnabledFinanceIndicatorList(1L, 10L);
        // 断言：只查当前账套已启用的指标，按展示顺序返回
        assertEquals(Arrays.asList(firstIndicator.getId(), secondIndicator.getId()),
                convertList(result, FmsFinanceIndicatorDO::getId));
        verify(accountSetService).validateAccountSetReadPermission(1L, 10L);
    }

    /**
     * 用局部 Mapper 构建被测 Service，其它依赖沿用本类的 Mock
     */
    private FmsFinanceIndicatorServiceImpl buildServiceWithMapper(FmsFinanceIndicatorMapper mapper) {
        FmsFinanceIndicatorServiceImpl service = new FmsFinanceIndicatorServiceImpl();
        ReflectUtil.setFieldValue(service, "financeIndicatorMapper", mapper);
        ReflectUtil.setFieldValue(service, "accountSetService", accountSetService);
        ReflectUtil.setFieldValue(service, "subjectService", subjectService);
        ReflectUtil.setFieldValue(service, "reportCommonService", reportCommonService);
        return service;
    }

    /**
     * 比较指标的业务字段，不比较 BaseDO 的审计字段
     */
    private static void assertIndicatorEquals(FmsFinanceIndicatorDO expected, FmsFinanceIndicatorDO actual) {
        assertPojoEquals(expected, actual, "createTime", "updateTime", "creator", "updater", "deleted");
    }

    private static FmsFinanceIndicatorSaveReqVO buildSaveReqVO(Long accountSetId, String code) {
        return new FmsFinanceIndicatorSaveReqVO().setAccountSetId(accountSetId).setName("现金").setCode(code)
                .setType(FmsFinanceIndicatorTypeEnum.BALANCE_SHEET.getType()).setFormula("L1+L2")
                .setSort(1).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private static FmsFinanceIndicatorDO buildIndicator(Long accountSetId, String code, Integer sort, Integer status) {
        return new FmsFinanceIndicatorDO().setAccountSetId(accountSetId).setName("现金").setCode(code)
                .setType(FmsFinanceIndicatorTypeEnum.BALANCE_SHEET.getType()).setFormula(LINE_FORMULA)
                .setSort(sort).setStatus(status);
    }

}
