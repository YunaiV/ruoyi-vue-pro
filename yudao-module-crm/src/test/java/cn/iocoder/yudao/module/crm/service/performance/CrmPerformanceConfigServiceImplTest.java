package cn.iocoder.yudao.module.crm.service.performance;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.performance.vo.config.CrmPerformanceConfigSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.performance.CrmPerformanceConfigDO;
import cn.iocoder.yudao.module.crm.dal.mysql.performance.CrmPerformanceConfigMapper;
import cn.iocoder.yudao.module.crm.enums.performance.CrmPerformanceConfigBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.performance.CrmPerformanceConfigObjectTypeEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmPerformanceConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmPerformanceConfigServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer USER_TYPE = CrmPerformanceConfigObjectTypeEnum.USER.getObjectType();
    private static final Integer DEPT_TYPE = CrmPerformanceConfigObjectTypeEnum.DEPT.getObjectType();
    private static final Integer BIZ_TYPE = CrmPerformanceConfigBizTypeEnum.CRM_CONTRACT.getBizType();

    @InjectMocks
    private CrmPerformanceConfigServiceImpl performanceConfigService;

    @Mock
    private CrmPerformanceConfigMapper performanceConfigMapper;
    @Mock
    private DeptApi deptApi;
    @Mock
    private AdminUserApi adminUserApi;

    @Test
    public void testCreatePerformanceConfig_fillTargetPrice() {
        // 准备参数：只填写 1、2 月的目标
        CrmPerformanceConfigSaveReqVO reqVO = buildReqVO(USER_TYPE, 100L)
                .setJanuaryTargetPrice(new BigDecimal("100")).setFebruaryTargetPrice(new BigDecimal("200"));

        // 调用
        performanceConfigService.createPerformanceConfig(reqVO);
        // 断言：校验的是员工，不是部门
        verify(adminUserApi).validateUserList(Collections.singleton(100L));
        verifyNoInteractions(deptApi);
        // 断言：没填的月份补 0，年度目标是各月之和
        verify(performanceConfigMapper).insert(argThat((CrmPerformanceConfigDO config) ->
                config.getMarchTargetPrice().compareTo(BigDecimal.ZERO) == 0
                        && config.getDecemberTargetPrice().compareTo(BigDecimal.ZERO) == 0
                        && config.getYearTargetPrice().compareTo(new BigDecimal("300")) == 0));
    }

    @Test
    public void testCreatePerformanceConfig_dept() {
        // 准备参数：部门的业绩目标
        CrmPerformanceConfigSaveReqVO reqVO = buildReqVO(DEPT_TYPE, 10L);

        // 调用
        performanceConfigService.createPerformanceConfig(reqVO);
        // 断言：校验的是部门
        verify(deptApi).validateDeptList(Collections.singleton(10L));
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testCreatePerformanceConfig_objectTypeInvalid() {
        // 准备参数：不支持的目标对象类型
        CrmPerformanceConfigSaveReqVO reqVO = buildReqVO(1, 100L);

        // 调用，并断言异常
        assertServiceException(() -> performanceConfigService.createPerformanceConfig(reqVO), PERFORMANCE_CONFIG_TYPE_INVALID);
        // 断言：未新增
        verify(performanceConfigMapper, never()).insert(any(CrmPerformanceConfigDO.class));
    }

    @Test
    public void testCreatePerformanceConfig_exists() {
        // 准备参数
        CrmPerformanceConfigSaveReqVO reqVO = buildReqVO(USER_TYPE, 100L);
        // mock 方法（同一对象、年份、目标类型已有配置）
        when(performanceConfigMapper.selectByObjectIdAndObjectTypeAndYearAndBizType(100L, USER_TYPE, 2024, BIZ_TYPE))
                .thenReturn(new CrmPerformanceConfigDO().setId(9L));

        // 调用，并断言异常
        assertServiceException(() -> performanceConfigService.createPerformanceConfig(reqVO), PERFORMANCE_CONFIG_EXISTS);
        // 断言：未新增
        verify(performanceConfigMapper, never()).insert(any(CrmPerformanceConfigDO.class));
    }

    @Test
    public void testUpdatePerformanceConfig_self() {
        // 准备参数
        CrmPerformanceConfigSaveReqVO reqVO = buildReqVO(USER_TYPE, 100L).setId(9L)
                .setJanuaryTargetPrice(new BigDecimal("100"));
        // mock 方法（配置存在；同一对象、年份、目标类型查到的就是它自己）
        when(performanceConfigMapper.selectById(9L)).thenReturn(new CrmPerformanceConfigDO().setId(9L));
        when(performanceConfigMapper.selectByObjectIdAndObjectTypeAndYearAndBizType(100L, USER_TYPE, 2024, BIZ_TYPE))
                .thenReturn(new CrmPerformanceConfigDO().setId(9L));

        // 调用
        performanceConfigService.updatePerformanceConfig(reqVO);
        // 断言：自己不算重复
        verify(performanceConfigMapper).updateById(argThat((CrmPerformanceConfigDO config) ->
                Objects.equals(config.getId(), 9L) && config.getYearTargetPrice().compareTo(new BigDecimal("100")) == 0));
    }

    @Test
    public void testDeletePerformanceConfig_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> performanceConfigService.deletePerformanceConfig(9L), PERFORMANCE_CONFIG_NOT_EXISTS);
        // 断言：未删除
        verify(performanceConfigMapper, never()).deleteById(9L);
    }

    @Test
    public void testGetPerformanceConfigList_emptyObjectIds() {
        // 调用
        List<CrmPerformanceConfigDO> list = performanceConfigService.getPerformanceConfigList(
                Collections.emptyList(), DEPT_TYPE, 2024, BIZ_TYPE);
        // 断言：不查询
        assertTrue(list.isEmpty());
        verifyNoInteractions(performanceConfigMapper);
    }

    private static CrmPerformanceConfigSaveReqVO buildReqVO(Integer objectType, Long objectId) {
        return new CrmPerformanceConfigSaveReqVO().setObjectType(objectType).setObjectId(objectId)
                .setYear(2024).setBizType(BIZ_TYPE);
    }

}
