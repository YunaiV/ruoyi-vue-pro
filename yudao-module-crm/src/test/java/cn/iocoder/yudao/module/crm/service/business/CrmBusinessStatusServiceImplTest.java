package cn.iocoder.yudao.module.crm.service.business;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.business.vo.status.CrmBusinessStatusSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessStatusDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessStatusTypeDO;
import cn.iocoder.yudao.module.crm.dal.mysql.business.CrmBusinessStatusMapper;
import cn.iocoder.yudao.module.crm.dal.mysql.business.CrmBusinessStatusTypeMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link CrmBusinessStatusServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmBusinessStatusServiceImplTest extends BaseMockitoUnitTest {

    private static final Long TYPE_ID = 50L;

    @InjectMocks
    private CrmBusinessStatusServiceImpl businessStatusService;

    @Mock
    private CrmBusinessStatusTypeMapper businessStatusTypeMapper;
    @Mock
    private CrmBusinessStatusMapper businessStatusMapper;
    @Mock
    private CrmBusinessService businessService;

    @Test
    public void testCreateBusinessStatus_success() {
        // 准备参数：两个状态，没有传排序
        CrmBusinessStatusSaveReqVO reqVO = new CrmBusinessStatusSaveReqVO().setName("销售流程")
                .setStatuses(Arrays.asList(buildStatus(null, "初步沟通", "10"), buildStatus(null, "方案报价", "50")));

        // 调用
        businessStatusService.createBusinessStatus(reqVO);
        // 断言：新增状态组
        verify(businessStatusTypeMapper).insert(argThat((CrmBusinessStatusTypeDO statusType) ->
                Objects.equals(statusType.getName(), "销售流程")));
        // 断言：新增状态，排序按请求里的顺序从 0 开始
        verify(businessStatusMapper).insertBatch(argThat((Collection<CrmBusinessStatusDO> statuses) ->
                Objects.equals(convertList(statuses, CrmBusinessStatusDO::getName), Arrays.asList("初步沟通", "方案报价"))
                        && Objects.equals(convertList(statuses, CrmBusinessStatusDO::getSort), Arrays.asList(0, 1))));
    }

    @Test
    public void testCreateBusinessStatus_decimalPercent() {
        // 准备参数：赢单率带小数，其中 12.500000 是数据库读回后原样回填的值
        CrmBusinessStatusSaveReqVO reqVO = new CrmBusinessStatusSaveReqVO().setName("销售流程")
                .setStatuses(Arrays.asList(buildStatus(null, "初步沟通", "0"), buildStatus(null, "需求确认", "12.50"),
                        buildStatus(null, "方案报价", "99.99"), buildStatus(null, "合同签订", "100.00"),
                        buildStatus(null, "回填", "12.500000")));

        // 调用
        businessStatusService.createBusinessStatus(reqVO);
        // 断言：赢单率按数值保存，不截断小数
        List<String> expected = Arrays.asList("0", "12.5", "99.99", "100", "12.5");
        verify(businessStatusMapper).insertBatch(argThat((Collection<CrmBusinessStatusDO> statuses) -> {
            List<BigDecimal> percents = convertList(statuses, CrmBusinessStatusDO::getPercent);
            return percents.size() == expected.size() && IntStream.range(0, expected.size())
                    .allMatch(i -> ObjUtil.equals(percents.get(i), new BigDecimal(expected.get(i))));
        }));
    }

    @Test
    public void testValidateStatusPercent() {
        try (ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = validatorFactory.getValidator();
            // 合法：边界 0、100，两位小数，以及数据库读回带末尾 0 的值原样回填
            for (String percent : new String[]{"0", "100", "100.00", "12.50", "99.99", "12.500000", "100.000000"}) {
                assertTrue(validator.validate(buildStatus(null, "初步沟通", percent)).isEmpty(), percent);
            }
            // 不合法：越界，或超过两位有效小数
            for (String percent : new String[]{"-0.01", "100.01", "12.345", "12.345000"}) {
                assertFalse(validator.validate(buildStatus(null, "初步沟通", percent)).isEmpty(), percent);
            }
            // 不合法：为空
            assertFalse(validator.validate(new CrmBusinessStatusSaveReqVO.Status().setName("初步沟通")).isEmpty());
        }
        // 两位以内的小数位保持原样，超过两位时才去掉末尾的 0
        assertEquals(new BigDecimal("12.50"), buildStatus(null, "初步沟通", "12.50").getPercent());
        assertEquals(new BigDecimal("12.5"), buildStatus(null, "初步沟通", "12.500000").getPercent());
        assertEquals(new BigDecimal("100"), buildStatus(null, "初步沟通", "100.000000").getPercent());
    }

    @Test
    public void testCreateBusinessStatus_nameExists() {
        // 准备参数
        CrmBusinessStatusSaveReqVO reqVO = new CrmBusinessStatusSaveReqVO().setName("销售流程")
                .setStatuses(Collections.singletonList(buildStatus(null, "初步沟通", "10")));
        // mock 方法（已存在同名的状态组）
        when(businessStatusTypeMapper.selectByName("销售流程")).thenReturn(new CrmBusinessStatusTypeDO().setId(TYPE_ID));

        // 调用，并断言异常
        assertServiceException(() -> businessStatusService.createBusinessStatus(reqVO), BUSINESS_STATUS_TYPE_NAME_EXISTS);
        // 断言：未新增
        verify(businessStatusTypeMapper, never()).insert(any(CrmBusinessStatusTypeDO.class));
        verify(businessStatusMapper, never()).insertBatch(anyCollection());
    }

    @Test
    public void testUpdateBusinessStatus_statusList() {
        // 准备参数：保留状态 1，新增一个状态，去掉状态 2
        CrmBusinessStatusSaveReqVO reqVO = new CrmBusinessStatusSaveReqVO().setId(TYPE_ID).setName("销售流程")
                .setStatuses(Arrays.asList(buildStatus(1L, "初步沟通", "20.5"), buildStatus(null, "合同签订", "80.25")));
        // mock 方法（状态组记录，名称没有变化；已有状态 1、2）
        when(businessStatusTypeMapper.selectById(TYPE_ID)).thenReturn(new CrmBusinessStatusTypeDO().setId(TYPE_ID));
        when(businessStatusTypeMapper.selectByName("销售流程")).thenReturn(new CrmBusinessStatusTypeDO().setId(TYPE_ID));
        when(businessStatusMapper.selectListByTypeId(TYPE_ID)).thenReturn(Arrays.asList(
                new CrmBusinessStatusDO().setId(1L).setTypeId(TYPE_ID), new CrmBusinessStatusDO().setId(2L).setTypeId(TYPE_ID)));

        // 调用
        businessStatusService.updateBusinessStatus(reqVO);
        // 断言：按编号对比，新增没有编号的、更新编号相同的、删除不在请求里的
        verify(businessStatusMapper).insertBatch(argThat((Collection<CrmBusinessStatusDO> statuses) ->
                statuses.size() == 1 && statuses.stream().allMatch(status ->
                        Objects.equals(status.getName(), "合同签订") && Objects.equals(status.getTypeId(), TYPE_ID)
                                && Objects.equals(status.getSort(), 1) && ObjUtil.equals(status.getPercent(), new BigDecimal("80.25")))));
        verify(businessStatusMapper).updateBatch(argThat((Collection<CrmBusinessStatusDO> statuses) ->
                statuses.size() == 1 && statuses.stream().allMatch(status ->
                        Objects.equals(status.getId(), 1L) && Objects.equals(status.getSort(), 0)
                                && ObjUtil.equals(status.getPercent(), new BigDecimal("20.5")))));
        verify(businessStatusMapper).deleteByIds(Collections.singleton(2L));
    }

    @Test
    public void testUpdateBusinessStatus_used() {
        // 准备参数
        CrmBusinessStatusSaveReqVO reqVO = new CrmBusinessStatusSaveReqVO().setId(TYPE_ID).setName("销售流程")
                .setStatuses(Collections.singletonList(buildStatus(1L, "初步沟通", "20")));
        // mock 方法（状态组记录；已被商机使用）
        when(businessStatusTypeMapper.selectById(TYPE_ID)).thenReturn(new CrmBusinessStatusTypeDO().setId(TYPE_ID));
        when(businessService.getBusinessCountByStatusTypeId(TYPE_ID)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> businessStatusService.updateBusinessStatus(reqVO), BUSINESS_STATUS_UPDATE_FAIL_USED);
        // 断言：未更新
        verify(businessStatusTypeMapper, never()).updateById(any(CrmBusinessStatusTypeDO.class));
    }

    @Test
    public void testDeleteBusinessStatusType_success() {
        // mock 方法（状态组记录；没有被商机使用）
        when(businessStatusTypeMapper.selectById(TYPE_ID)).thenReturn(new CrmBusinessStatusTypeDO().setId(TYPE_ID));

        // 调用
        businessStatusService.deleteBusinessStatusType(TYPE_ID);
        // 断言：删除状态组和它下面的状态
        verify(businessStatusTypeMapper).deleteById(TYPE_ID);
        verify(businessStatusMapper).deleteListByTypeId(TYPE_ID);
    }

    @Test
    public void testDeleteBusinessStatusType_used() {
        // mock 方法（状态组记录；已被商机使用）
        when(businessStatusTypeMapper.selectById(TYPE_ID)).thenReturn(new CrmBusinessStatusTypeDO().setId(TYPE_ID));
        when(businessService.getBusinessCountByStatusTypeId(TYPE_ID)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> businessStatusService.deleteBusinessStatusType(TYPE_ID), BUSINESS_STATUS_DELETE_FAIL_USED);
        // 断言：未删除
        verify(businessStatusTypeMapper, never()).deleteById(TYPE_ID);
        verify(businessStatusMapper, never()).deleteListByTypeId(TYPE_ID);
    }

    @Test
    public void testValidateBusinessStatus_notExists() {
        // 调用，并断言异常：状态不属于该状态组
        assertServiceException(() -> businessStatusService.validateBusinessStatus(TYPE_ID, 1L), BUSINESS_STATUS_NOT_EXISTS);
    }

    @Test
    public void testGetBusinessStatusListByTypeId() {
        // mock 方法（乱序的状态）
        when(businessStatusMapper.selectListByTypeId(TYPE_ID)).thenReturn(new ArrayList<>(Arrays.asList(
                new CrmBusinessStatusDO().setId(1L).setSort(2), new CrmBusinessStatusDO().setId(2L).setSort(0),
                new CrmBusinessStatusDO().setId(3L).setSort(1))));

        // 调用
        List<CrmBusinessStatusDO> list = businessStatusService.getBusinessStatusListByTypeId(TYPE_ID);
        // 断言：按排序升序
        assertEquals(Arrays.asList(2L, 3L, 1L), convertList(list, CrmBusinessStatusDO::getId));
    }

    private static CrmBusinessStatusSaveReqVO.Status buildStatus(Long id, String name, String percent) {
        return new CrmBusinessStatusSaveReqVO.Status().setId(id).setName(name).setPercent(new BigDecimal(percent));
    }

}
