package cn.iocoder.yudao.module.crm.service.statistics;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.rank.CrmStatisticsRankReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.rank.CrmStatisticsRankRespVO;
import cn.iocoder.yudao.module.crm.dal.mysql.statistics.CrmStatisticsRankMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmStatisticsRankServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmStatisticsRankServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmStatisticsRankServiceImpl rankService;

    @Mock
    private CrmStatisticsRankMapper rankMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    public void testGetContractPriceRank() {
        // 准备参数
        CrmStatisticsRankReqVO reqVO = buildReqVO();
        // mock 方法（部门下的两个员工）
        AdminUserRespDTO user100 = new AdminUserRespDTO().setId(100L).setNickname("芋道").setDeptId(10L);
        AdminUserRespDTO user101 = new AdminUserRespDTO().setId(101L).setNickname("源码").setDeptId(10L);
        when(adminUserApi.getUserListByDeptIds(Collections.singletonList(10L))).thenReturn(Arrays.asList(user100, user101));
        // mock 方法（排行数据：员工 100 金额 5，员工 101 金额 9）
        when(rankMapper.selectContractPriceRank(reqVO)).thenReturn(new ArrayList<>(Arrays.asList(
                buildRank(100L, "5"), buildRank(101L, "9"))));
        // mock 方法（员工、部门信息）
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        userMap.put(100L, user100);
        userMap.put(101L, user101);
        when(adminUserApi.getUserMap(new HashSet<>(Arrays.asList(100L, 101L)))).thenReturn(userMap);
        when(deptApi.getDeptMap(Collections.singleton(10L)))
                .thenReturn(Collections.singletonMap(10L, new DeptRespDTO().setId(10L).setName("销售部")));

        // 调用
        List<CrmStatisticsRankRespVO> list = rankService.getContractPriceRank(reqVO);
        // 断言：按数量倒序，并拼接昵称、部门
        assertEquals(Arrays.asList(100L, 101L), reqVO.getUserIds());
        assertEquals(2, list.size());
        assertEquals(101L, list.get(0).getOwnerUserId());
        assertEquals("源码", list.get(0).getNickname());
        assertEquals("销售部", list.get(0).getDeptName());
        assertEquals(100L, list.get(1).getOwnerUserId());
        assertEquals("芋道", list.get(1).getNickname());
    }

    @Test
    public void testGetContractCountRank_noUser() {
        // 准备参数：部门下没有员工
        CrmStatisticsRankReqVO reqVO = buildReqVO();

        // 调用
        List<CrmStatisticsRankRespVO> list = rankService.getContractCountRank(reqVO);
        // 断言：直接返回空，不查询
        assertTrue(list.isEmpty());
        verifyNoInteractions(rankMapper);
    }

    private static CrmStatisticsRankReqVO buildReqVO() {
        return new CrmStatisticsRankReqVO().setDeptId(10L).setTimes(new LocalDateTime[]{
                LocalDateTime.of(2024, 1, 1, 0, 0, 0), LocalDateTime.of(2024, 12, 31, 23, 59, 59)});
    }

    private static CrmStatisticsRankRespVO buildRank(Long ownerUserId, String count) {
        return new CrmStatisticsRankRespVO().setOwnerUserId(ownerUserId).setCount(new BigDecimal(count));
    }

}
