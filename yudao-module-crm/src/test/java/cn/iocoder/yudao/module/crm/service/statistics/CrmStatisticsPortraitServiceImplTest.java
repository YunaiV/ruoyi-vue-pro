package cn.iocoder.yudao.module.crm.service.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.enums.AreaTypeEnum;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.portrait.CrmStatisticCustomerAreaRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.portrait.CrmStatisticCustomerIndustryRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.portrait.CrmStatisticsPortraitReqVO;
import cn.iocoder.yudao.module.crm.dal.mysql.statistics.CrmStatisticsPortraitMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsPortraitServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmStatisticsPortraitServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmStatisticsPortraitServiceImpl portraitService;

    @Mock
    private CrmStatisticsPortraitMapper portraitMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetCustomerSummaryByArea() {
        // 准备参数：选中某个员工
        CrmStatisticsPortraitReqVO reqVO = buildReqVO().setUserId(100L);
        // 准备参数：某个省份，以及它下面的一个城市
        Area province = CollUtil.findOne(AreaUtils.getByType(AreaTypeEnum.PROVINCE, area -> area),
                area -> CollUtil.isNotEmpty(area.getChildren()));
        Area city = province.getChildren().get(0);
        // mock 方法（一条客户地区是城市，一条客户地区不存在）
        CrmStatisticCustomerAreaRespVO cityItem = new CrmStatisticCustomerAreaRespVO();
        cityItem.setAreaId(city.getId()).setCustomerCount(3).setDealCount(1);
        CrmStatisticCustomerAreaRespVO unknownItem = new CrmStatisticCustomerAreaRespVO();
        unknownItem.setAreaId(-1).setCustomerCount(2).setDealCount(0);
        when(portraitMapper.selectSummaryListGroupByAreaId(reqVO)).thenReturn(Arrays.asList(cityItem, unknownItem));

        // 调用
        List<CrmStatisticCustomerAreaRespVO> list = portraitService.getCustomerSummaryByArea(reqVO);
        // 断言：城市归到所属省份
        assertEquals(Collections.singletonList(100L), reqVO.getUserIds());
        assertEquals(2, list.size());
        assertEquals(province.getId(), list.get(0).getAreaId());
        assertEquals(province.getName(), list.get(0).getAreaName());
        assertEquals(3, list.get(0).getCustomerCount());
        assertEquals(1, list.get(0).getDealCount());
        // 断言：找不到省份的，归到未知
        assertNull(list.get(1).getAreaId());
        assertEquals("未知", list.get(1).getAreaName());
        assertEquals(2, list.get(1).getCustomerCount());
    }

    @Test
    public void testGetCustomerSummaryByIndustry_dept() {
        // 准备参数：只选部门
        CrmStatisticsPortraitReqVO reqVO = buildReqVO();
        // mock 方法（部门 10 有子部门 11，两个部门下共两个员工）
        when(deptApi.getChildDeptList(10L)).thenReturn(Collections.singletonList(new DeptRespDTO().setId(11L)));
        when(adminUserApi.getUserListByDeptIds(Arrays.asList(11L, 10L))).thenReturn(Arrays.asList(
                new AdminUserRespDTO().setId(100L), new AdminUserRespDTO().setId(101L)));
        // mock 方法（统计数据）
        List<CrmStatisticCustomerIndustryRespVO> industryList = Collections.singletonList(new CrmStatisticCustomerIndustryRespVO());
        when(portraitMapper.selectCustomerIndustryListGroupByIndustryId(reqVO)).thenReturn(industryList);

        // 调用
        List<CrmStatisticCustomerIndustryRespVO> list = portraitService.getCustomerSummaryByIndustry(reqVO);
        // 断言：按部门及子部门下的员工统计
        assertSame(industryList, list);
        assertEquals(Arrays.asList(100L, 101L), reqVO.getUserIds());
    }

    @Test
    public void testGetCustomerSummaryByArea_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsPortraitReqVO reqVO = buildReqVO();

        // 调用
        List<CrmStatisticCustomerAreaRespVO> list = portraitService.getCustomerSummaryByArea(reqVO);
        // 断言：直接返回空，不查询
        assertTrue(list.isEmpty());
        verifyNoInteractions(portraitMapper);
    }

    private static CrmStatisticsPortraitReqVO buildReqVO() {
        return new CrmStatisticsPortraitReqVO().setDeptId(10L).setTimes(new LocalDateTime[]{
                LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 12, 31, 23, 59, 59)});
    }

}
