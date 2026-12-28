package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeTrendRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.exam.service.home.ExamHomeService;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link ExamExaminationServiceImpl} 的单元测试；包含考试统计与首页
 *
 * @author 芋道源码
 */
@Import(ExamExaminationServiceImplTest.TenantTestConfiguration.class)
public class ExamExaminationServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamStatisticsService statisticsService;
    @Resource
    private ExamHomeService homeService;

    @Resource
    private ExamExaminationMapper examMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private TenantLineInnerInterceptor tenantLineInnerInterceptor; // 单元测试开启了懒加载，注入后租户拦截器才会生效

    @Test
    public void testCreateExam_scopeUserIds() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言：JSON 中的编号反序列化后仍为 Long，不会变成 Integer
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        for (Long userId : exam.getScopeUserIds()) {
            assertNotNull(userId);
        }
        assertEquals(Arrays.asList(USER_ID_A, USER_ID_B), exam.getScopeUserIds());
        assertEquals(Collections.emptyList(), exam.getScopeDeptIds());
        assertEquals(2, candidateMapper.selectListByExaminationIdAndStatus(
                examinationId, ExamCandidateStatusEnum.NORMAL.getStatus()).size());
    }

    @Test
    public void testCreateExam_invalid() {
        // 准备参数
        Long paperId = createPaper(true);

        // 调用，并断言异常
        assertServiceException(() -> examService.createExam(buildExamSaveReqVO(paperId, true)
                .setPassScore(new BigDecimal("21"))), EXAM_PASS_SCORE_INVALID, "20");
        assertServiceException(() -> examService.createExam(buildExamSaveReqVO(paperId, true)
                .setMarkerUserIds(Collections.emptyList())), EXAM_MARKER_REQUIRED);
        assertServiceException(() -> examService.createExam(buildExamSaveReqVO(paperId, true)
                .setPasswordRequired(true)), EXAM_PASSWORD_REQUIRED);
        assertServiceException(() -> examService.createExam(buildExamSaveReqVO(paperId, true)
                .setDurationMinutes(1000)), EXAM_TIME_INVALID, "作答限时不能大于考试的开放时长");
    }

    @Test
    public void testCreateExam_markerUserIdsDistinct() {
        // 准备参数
        Long paperId = createPaper(true);
        // mock 方法：用户
        List<AdminUserRespDTO> users = convertList(Arrays.asList(2L, 5L), userId -> {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(userId);
            user.setStatus(CommonStatusEnum.ENABLE.getStatus());
            return user;
        });
        when(adminUserApi.getUserList(anyCollection())).thenReturn(users);

        // 调用
        Long examinationId = examService.createExam(buildExamSaveReqVO(paperId, true)
                .setMarkerUserIds(Arrays.asList(2L, 5L, 2L)));
        // 断言：去重，并保持顺序
        assertEquals("2,5", selectMarkerUserIds(examinationId));
        assertEquals(Arrays.asList(2L, 5L), examMapper.selectById(examinationId).getMarkerUserIds());
    }

    @Test
    public void testUpdateExam_markerUserIdsCleared() {
        // 准备参数
        Long paperId = createPaper(false);

        // 空列表、null 都需要清空；否则，被移除的阅卷人仍有阅卷权限
        for (List<Long> markerUserIds : Arrays.asList(Collections.<Long>emptyList(), null)) {
            // 准备参数
            Long examinationId = examService.createExam(buildExamSaveReqVO(paperId, false));
            assertEquals(MARKER_USER_ID.toString(), selectMarkerUserIds(examinationId));
            assertEquals(Collections.singleton(examinationId), examService.getExaminationIdsByMarkerUserId(MARKER_USER_ID));

            // 调用
            examService.updateExam(buildExamSaveReqVO(paperId, false).setId(examinationId).setVersion(0)
                    .setMarkerUserIds(markerUserIds));
            // 断言
            assertEquals("", selectMarkerUserIds(examinationId));
            assertEquals(Collections.emptySet(), examService.getExamMarkerUserIds(examinationId));
            assertEquals(Collections.emptySet(), examService.getExaminationIdsByMarkerUserId(MARKER_USER_ID));
        }
    }

    @Test
    public void testUpdateExam_markerUserIdsVersionConflict() {
        // 准备参数
        Long paperId = createPaper(false);
        Long examinationId = examService.createExam(buildExamSaveReqVO(paperId, false));

        // 调用，并断言异常：旧版本
        assertServiceException(() -> examService.updateExam(buildExamSaveReqVO(paperId, false).setId(examinationId)
                .setVersion(1).setMarkerUserIds(Collections.emptyList())), EXAM_VERSION_CONFLICT);
        // 断言：阅卷人不变
        assertEquals(Collections.singleton(MARKER_USER_ID), examService.getExamMarkerUserIds(examinationId));
    }

    @Test
    public void testUpdateExam_published() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        Long answerId = startAnswer(examinationId, USER_ID_A);
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(exam.getPaperId(), false).setId(examinationId)
                .setVersion(exam.getVersion()).setStartTime(exam.getStartTime()).setEndTime(exam.getEndTime());

        // 调用，并断言异常：已锁定的字段、提前截止时间、旧版本
        assertServiceException(() -> examService.updateExam(reqVO.setPassScore(BigDecimal.ONE)),
                EXAM_FIELD_LOCKED, "及格分数");
        reqVO.setPassScore(exam.getPassScore());
        assertServiceException(() -> examService.updateExam(reqVO.setEndTime(exam.getEndTime().minusMinutes(1))),
                EXAM_FIELD_LOCKED, "截止时间，只能延后");
        reqVO.setEndTime(exam.getEndTime().plusHours(1));
        assertServiceException(() -> examService.updateExam(reqVO.setVersion(0)), EXAM_VERSION_CONFLICT);

        // 调用，并断言：延后截止时间；有作答限时，因此答卷的截止时间不变
        LocalDateTime deadlineTime = answerMapper.selectById(answerId).getDeadlineTime();
        examService.updateExam(reqVO.setVersion(exam.getVersion()).setName("新的名称"));
        assertEquals("新的名称", examMapper.selectById(examinationId).getName());
        assertEquals(deadlineTime, answerMapper.selectById(answerId).getDeadlineTime());
    }

    @Test
    public void testWithdrawExam() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言：没有考生开考时，可以撤回；重新发布后恢复名单
        examService.withdrawExam(examinationId);
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        assertEquals(ExamExaminationStatusEnum.DRAFT.getStatus(), exam.getStatus());
        examService.publishExam(examinationId, exam.getVersion());
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(ExamCandidateStatusEnum.NORMAL.getStatus(), candidate.getStatus());

        // 调用，并断言异常：已有考生开考
        startAnswer(examinationId, USER_ID_A);
        assertServiceException(() -> examService.withdrawExam(examinationId), EXAM_HAS_ANSWER);
        // 断言：状态已回滚
        assertEquals(ExamExaminationStatusEnum.PUBLISHED.getStatus(), examMapper.selectById(examinationId).getStatus());
    }

    @Test
    public void testArchiveExam() {
        // 准备参数：手动公布成绩，且考试已结束
        Long examinationId = createExam(true, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        submitAnswer(examinationId, USER_ID_A, true);

        // 调用，并断言异常：未结束
        assertServiceException(() -> examService.archiveExam(examinationId), EXAM_TIME_INVALID, "考试未结束，无法归档");

        // 调用，并断言异常：有待阅卷的答卷
        examMapper.updateById(new ExamExaminationDO().setId(examinationId).setEndTime(LocalDateTime.now().minusMinutes(1)));
        assertServiceException(() -> examService.archiveExam(examinationId), EXAM_ARCHIVE_MARKING, 1L);
        assertServiceException(() -> examService.publishExamScore(examinationId), EXAM_SCORE_PUBLISH_MARKING, 1L);
    }

    @Test
    public void testArchiveExam_scoreAfterExam() {
        // 准备参数：考后公布成绩；考试已结束，定时任务没有执行
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        submitAnswer(examinationId, USER_ID_A, false);
        examMapper.updateById(new ExamExaminationDO().setId(examinationId).setEndTime(LocalDateTime.now().minusMinutes(1)));

        // 调用
        examService.archiveExam(examinationId);
        // 断言：归档时兜底公布成绩
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        assertNotNull(exam.getScorePublishTime());
        assertEquals(ExamExaminationStatusEnum.ARCHIVED.getStatus(), exam.getStatus());
    }

    @Test
    public void testCopyExam() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用
        Long newExaminationId = examService.copyExam(examinationId);
        // 断言
        ExamExaminationDO newExam = examMapper.selectById(newExaminationId);
        assertEquals("考试 - 副本", newExam.getName());
        assertEquals(ExamExaminationStatusEnum.DRAFT.getStatus(), newExam.getStatus());
        assertNull(newExam.getPublishTime());
        assertEquals(Collections.singleton(MARKER_USER_ID), examService.getExamMarkerUserIds(newExaminationId));
    }

    @Test
    public void testCopyExam_markerUserIdsNull() {
        // 准备参数：没有写入过阅卷人的考试，数据库中为 NULL
        Long examinationId = createExam(false, exam -> {});
        jdbcTemplate.update("UPDATE exam_examination SET marker_user_ids = NULL WHERE id = ?", examinationId);
        assertEquals(Collections.emptySet(), examService.getExamMarkerUserIds(examinationId));

        // 调用
        Long newExaminationId = examService.copyExam(examinationId);
        // 断言
        assertEquals("", selectMarkerUserIds(newExaminationId));
    }

    @Test
    public void testGetExaminationIdsByMarkerUserId() {
        // 准备参数：编号之间互相包含
        Long paperId = createPaper(false);
        Long examinationIdA = examService.createExam(buildExamSaveReqVO(paperId, false));
        examMapper.updateById(new ExamExaminationDO().setId(examinationIdA).setMarkerUserIds(Arrays.asList(12L, 25L, 100L)));
        Long examinationIdB = examService.createExam(buildExamSaveReqVO(paperId, false));
        examMapper.updateById(new ExamExaminationDO().setId(examinationIdB).setMarkerUserIds(Arrays.asList(20L, 102L)));

        // 调用，并断言：首个、中间、末尾的编号都能匹配
        for (Long userId : Arrays.asList(12L, 25L, 100L)) {
            assertEquals(Collections.singleton(examinationIdA), examService.getExaminationIdsByMarkerUserId(userId));
        }
        for (Long userId : Arrays.asList(20L, 102L)) {
            assertEquals(Collections.singleton(examinationIdB), examService.getExaminationIdsByMarkerUserId(userId));
        }

        // 调用，并断言：只包含部分数字时，不匹配
        for (Long userId : Arrays.asList(1L, 2L, 5L, 0L, 10L)) {
            assertEquals(Collections.emptySet(), examService.getExaminationIdsByMarkerUserId(userId));
        }

        // 调用，并断言：考试删除后，不再返回
        examService.deleteExam(examinationIdA);
        assertEquals(Collections.emptySet(), examService.getExaminationIdsByMarkerUserId(12L));
    }

    @Test
    public void testGetExaminationIdsByMarkerUserId_tenantIsolation() {
        // 准备参数：两个租户的考试，阅卷人编号相同
        Long examinationId = createExam(false, exam -> {});
        ExamExaminationDO otherExam = examMapper.selectById(examinationId).setId(null);
        otherExam.setTenantId(2L);
        TenantContextHolder.setTenantId(2L);
        examMapper.insert(otherExam);

        // 调用，并断言：只返回当前租户的考试
        assertEquals(Collections.singleton(otherExam.getId()), examService.getExaminationIdsByMarkerUserId(MARKER_USER_ID));
        assertEquals(Collections.emptySet(), examService.getExamMarkerUserIds(examinationId));
        TenantContextHolder.setTenantId(1L);
        assertEquals(Collections.singleton(examinationId), examService.getExaminationIdsByMarkerUserId(MARKER_USER_ID));
        assertEquals(Collections.emptySet(), examService.getExamMarkerUserIds(otherExam.getId()));
    }

    @Test
    public void testGetExamStatistics() {
        // 准备参数：A 参考，B 缺考
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);

        // 调用
        ExamStatisticsRespVO respVO = statisticsService.getExamStatistics(examinationId);
        // 断言
        assertEquals(2, respVO.getOverview().getCandidateCount());
        assertEquals(1, respVO.getOverview().getAttendCount());
        assertEquals(1, respVO.getOverview().getPassCount());
        assertEquals(3, respVO.getQuestions().size());

        // 调用，并断言：选项分布使用原始的选项标识
        assertEquals(1, statisticsService.getQuestionOptionStat(examinationId, multiple.getId()).getOptionCounts().get("B"));
    }

    @Test
    public void testGetHomeSummary() {
        // 准备参数
        submitAnswer(createExam(true, exam -> {}), USER_ID_A, true);
        // mock 方法：没有任何权限
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(false);

        // 调用，并断言：没有权限的指标返回空
        ExamHomeSummaryRespVO emptyRespVO = homeService.getHomeSummary(MARKER_USER_ID);
        assertNull(emptyRespVO.getOngoingExamCount());
        assertNull(emptyRespVO.getMarkingCount());
        assertNull(homeService.getHomeTrend());

        // 调用，并断言：阅卷人只统计自己负责的考试
        when(securityFrameworkService.hasPermission(eq("exam:mark:query"))).thenReturn(true);
        assertEquals(1L, homeService.getHomeSummary(MARKER_USER_ID).getMarkingCount());
        assertEquals(0L, homeService.getHomeSummary(USER_ID_B).getMarkingCount());
        assertEquals(1, homeService.getHomeTodo(MARKER_USER_ID).getMarkingExams().size());

        // 调用，并断言：趋势；当天有交卷，没有出分，因此及格率为空
        when(securityFrameworkService.hasPermission(eq("exam:examination:query"))).thenReturn(true);
        List<ExamHomeTrendRespVO> trends = homeService.getHomeTrend();
        assertEquals(30, trends.size());
        assertEquals(1L, trends.get(29).getSubmitCount());
        assertNull(trends.get(29).getPassRate());
    }

    /**
     * 查询数据库中的原始值，不经过类型转换
     */
    private String selectMarkerUserIds(Long examinationId) {
        return jdbcTemplate.queryForObject("SELECT marker_user_ids FROM exam_examination WHERE id = ?",
                String.class, examinationId);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantTestConfiguration {

        @Bean
        public JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean
        public TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }

    }

}
