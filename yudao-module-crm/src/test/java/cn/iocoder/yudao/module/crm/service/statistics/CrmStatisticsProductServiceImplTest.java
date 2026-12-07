package cn.iocoder.yudao.module.crm.service.statistics;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.product.CrmStatisticsProductCategoryRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.product.CrmStatisticsProductReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.product.CrmStatisticsProductSalesRespVO;
import cn.iocoder.yudao.module.crm.dal.mysql.statistics.CrmStatisticsProductMapper;
import cn.iocoder.yudao.module.crm.service.product.CrmProductCategoryService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsProductServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmStatisticsProductServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmStatisticsProductServiceImpl productService;

    @Mock
    private CrmStatisticsProductMapper productMapper;
    @Mock
    private CrmProductCategoryService productCategoryService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetProductCategorySummary_noCategory() {
        // 准备参数：选中某个员工，不限分类
        CrmStatisticsProductReqVO reqVO = buildReqVO().setUserId(100L);
        // mock 方法（统计数据）
        List<CrmStatisticsProductCategoryRespVO> summaryList = Collections.singletonList(new CrmStatisticsProductCategoryRespVO());
        when(productMapper.selectProductCategorySummary(reqVO)).thenReturn(summaryList);

        // 调用
        List<CrmStatisticsProductCategoryRespVO> list = productService.getProductCategorySummary(reqVO);
        // 断言：不限分类时，不查询分类
        assertSame(summaryList, list);
        assertNull(reqVO.getCategoryIds());
        verifyNoInteractions(productCategoryService);
    }

    @Test
    public void testGetProductSalesList_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsProductReqVO reqVO = buildReqVO();

        // 调用
        List<CrmStatisticsProductSalesRespVO> list = productService.getProductSalesList(reqVO);
        // 断言：直接返回空，不查询
        assertTrue(list.isEmpty());
        verifyNoInteractions(productMapper, productCategoryService);
    }

    private static CrmStatisticsProductReqVO buildReqVO() {
        return new CrmStatisticsProductReqVO().setDeptId(10L).setTimes(new LocalDateTime[]{
                LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 12, 31, 23, 59, 59)});
    }

}
