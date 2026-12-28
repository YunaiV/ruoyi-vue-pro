package cn.iocoder.yudao.module.exam.service.home;

import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeTodoRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeTrendRespVO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * {@link ExamHomeServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamHomeServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamHomeService homeService;
    @Resource
    private ExamAnswerService answerService;

    @Test
    public void testGetHomeSummary_questionPermissionFallback() {
        // mock 方法
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(false);
        when(securityFrameworkService.hasAnyPermissions("exam:bank:query", "exam:question:query")).thenReturn(true);

        // 调用
        ExamHomeSummaryRespVO summary = homeService.getHomeSummary(ADMIN_USER_ID);
        // 断言
        assertNull(summary.getOngoingExamCount());
        assertEquals(1, summary.getBankCount());
        assertEquals(4L, summary.getQuestionCount());
    }

    @Test
    public void testGetHomeTrend_withFinishedAndInvalid() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        Long invalidAnswerId = startAnswer(examinationId, USER_ID_B);
        answerService.violateAnswer(invalidAnswerId, "作弊", ADMIN_USER_ID);
        // mock 方法
        when(securityFrameworkService.hasPermission("exam:examination:query")).thenReturn(true);

        // 调用
        List<ExamHomeTrendRespVO> trend = homeService.getHomeTrend();
        // 断言
        assertEquals(30, trend.size());
        ExamHomeTrendRespVO today = trend.stream()
                .filter(item -> LocalDate.now().toString().equals(item.getDate()))
                .findFirst().orElse(null);
        assertNotNull(today);
        assertEquals(1L, today.getSubmitCount());
        assertEquals(1L, today.getFinishedCount());
        assertEquals(0, new BigDecimal("100.00").compareTo(today.getPassRate()));
    }

    @Test
    public void testGetHomeTodo_excludeInvalidAnswerFromSubmittedCount() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        Long invalidAnswerId = startAnswer(examinationId, USER_ID_B);
        answerService.violateAnswer(invalidAnswerId, "违纪", ADMIN_USER_ID);
        assertEquals(ExamAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(invalidAnswerId).getStatus());
        // mock 方法
        when(securityFrameworkService.hasPermission("exam:examination:query")).thenReturn(true);

        // 调用
        ExamHomeTodoRespVO todo = homeService.getHomeTodo(ADMIN_USER_ID);
        // 断言
        assertEquals(1, todo.getOngoingExams().size());
        assertEquals(1L, todo.getOngoingExams().get(0).getSubmittedCount());
        assertEquals(0L, todo.getOngoingExams().get(0).getAnsweringCount());
    }

}
