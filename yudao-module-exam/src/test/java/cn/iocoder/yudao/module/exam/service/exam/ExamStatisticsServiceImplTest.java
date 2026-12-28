package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link ExamStatisticsServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamStatisticsServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamStatisticsService statisticsService;

    @Test
    public void testGetMonitorSummary_retake() {
        // 准备参数：可以考 2 次；A 交卷 1 次且未及格（得 8 分），B 没有开考
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(2).setPassScore(new BigDecimal("9")));
        submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言
        assertSummary(statisticsService.getMonitorSummary(examinationId), 0L, 1L);

        // 调用，并断言：A 再次开考后，只计入答题中，不会重复计入已交卷
        startAnswer(examinationId, USER_ID_A);
        assertSummary(statisticsService.getMonitorSummary(examinationId), 1L, 0L);
    }

    private static void assertSummary(ExamMonitorSummaryRespVO summary, Long answeringCount, Long submittedCount) {
        assertEquals(2L, summary.getCandidateCount());
        assertEquals(1L, summary.getNotStartedCount());
        assertEquals(answeringCount, summary.getAnsweringCount());
        assertEquals(submittedCount, summary.getSubmittedCount());
    }

    @Test
    public void testGetExamStatistics_dept() {
        // 准备参数：指定 4 名考生，A 及格
        Long examinationId = createExam(false, exam -> exam.setScopeUserIds(
                Arrays.asList(ADMIN_USER_ID, USER_ID_A, USER_ID_B, MARKER_USER_ID)));
        submitAnswer(examinationId, USER_ID_A, false);
        // mock 方法：A、B 在部门 10；管理员没有部门，阅卷人已删除
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(Map.of(ADMIN_USER_ID, buildUser(ADMIN_USER_ID, null),
                USER_ID_A, buildUser(USER_ID_A, 10L), USER_ID_B, buildUser(USER_ID_B, 10L)));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(10L);
        dept.setName("研发部");
        when(deptApi.getDeptMap(Collections.singleton(10L))).thenReturn(Collections.singletonMap(10L, dept));

        // 调用
        Map<Long, ExamStatisticsRespVO.Dept> deptMap = convertMap(
                statisticsService.getExamStatistics(examinationId).getDepts(), ExamStatisticsRespVO.Dept::getDeptId);
        // 断言：没有部门、已删除的用户，都归到未分配部门
        assertEquals(2, deptMap.size());
        assertEquals("研发部", deptMap.get(10L).getDeptName());
        assertEquals(2, deptMap.get(10L).getCandidateCount());
        assertEquals(1, deptMap.get(10L).getPassCount());
        assertNull(deptMap.get(0L).getDeptName());
        assertEquals(2, deptMap.get(0L).getCandidateCount());
    }

    private static AdminUserRespDTO buildUser(Long id, Long deptId) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setDeptId(deptId);
        return user;
    }

}
