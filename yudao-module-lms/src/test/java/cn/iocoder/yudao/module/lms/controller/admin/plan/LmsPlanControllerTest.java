package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.home.vo.LmsHomeSummaryRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDate;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanController} 的单元测试
 *
 * @author 芋道源码
 */
public class LmsPlanControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private LmsPlanController planController;

    @Mock
    private LmsPlanService planService;
    @Mock
    private LmsCategoryService categoryService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetPlanPage_fillNames() {
        // 准备参数
        LmsPlanPageReqVO reqVO = new LmsPlanPageReqVO();
        // mock 方法
        mockNames();
        when(planService.getPlanPage(same(reqVO))).thenReturn(new PageResult<>(Collections.singletonList(buildPlan()), 1L));

        // 调用
        PageResult<LmsPlanRespVO> result = planController.getPlanPage(reqVO).getCheckedData();
        // 断言
        assertEquals(1L, result.getTotal());
        assertNames(result.getList().get(0));
    }

    @Test
    public void testGetPlan_fillNames() {
        // mock 方法
        mockNames();
        when(planService.getPlan(1L)).thenReturn(buildPlan());

        // 调用，并断言
        assertNames(planController.getPlan(1L).getCheckedData());
    }

    @Test
    public void testGetPlan_null() {
        assertNull(planController.getPlan(1L).getCheckedData());
    }

    @Test
    public void testHomeTrendDate_format() {
        // 准备参数
        LmsHomeSummaryRespVO.Trend trend = new LmsHomeSummaryRespVO.Trend();
        trend.setDate(LocalDate.of(2026, 12, 1));

        // 调用，并断言：前端趋势图直接使用 yyyy-MM-dd
        assertTrue(JsonUtils.toJsonString(trend).contains("\"date\":\"2026-12-01\""));
    }

    private void mockNames() {
        LmsCategoryDO category = new LmsCategoryDO();
        category.setId(10L);
        category.setName("安全培训");
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(20L);
        user.setNickname("负责人");
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(30L);
        dept.setName("研发部");
        when(categoryService.getCategoryMap(Collections.singleton(10L))).thenReturn(Collections.singletonMap(10L, category));
        when(adminUserApi.getUserMap(Collections.singleton(20L))).thenReturn(Collections.singletonMap(20L, user));
        when(deptApi.getDeptMap(Collections.singleton(30L))).thenReturn(Collections.singletonMap(30L, dept));
    }

    private static LmsPlanDO buildPlan() {
        LmsPlanDO plan = new LmsPlanDO();
        plan.setId(1L);
        plan.setCategoryId(10L);
        plan.setOwnerUserId(20L);
        plan.setDeptId(30L);
        return plan;
    }

    private static void assertNames(LmsPlanRespVO plan) {
        assertEquals("安全培训", plan.getCategoryName());
        assertEquals("负责人", plan.getOwnerUserNickname());
        assertEquals("研发部", plan.getDeptName());
    }

}
