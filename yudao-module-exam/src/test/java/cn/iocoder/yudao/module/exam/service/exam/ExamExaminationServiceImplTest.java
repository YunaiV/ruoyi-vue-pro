package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamPrePublishCheckRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPrePublishCheckItemEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPrePublishCheckLevelEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.job.ExamAnswerAutoSubmitJob;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.sql.DataSource;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;

/**
 * {@link ExamExaminationServiceImpl} 的单元测试；包含考试统计
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration({TransactionAutoConfiguration.class, // 开启事务，使 @Transactional 与 TransactionTemplate 生效
        MybatisPlusJoinAutoConfiguration.class}) // 支持联表查询；需要在 MyBatis Plus 之后加载，所以不放在 @Import 中
@Import({ExamExaminationServiceImplTest.TenantTestConfiguration.class, ExamCategoryServiceImpl.class,
        ExamBankServiceImpl.class, ExamQuestionServiceImpl.class, ExamPaperServiceImpl.class,
        ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class, ExamAnswerServiceImpl.class,
        ExamUserQuestionServiceImpl.class, ExamStatisticsServiceImpl.class,
        ExamAnswerAutoSubmitJob.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamExaminationServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;
    private static final Long MARKER_USER_ID = 201L;
    private static final Long ADMIN_USER_ID = 1L;
    private static final String USER_IP = "127.0.0.1";
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamExaminationServiceImpl examService;
    @Resource
    private ExamAnswerService answerService;

    @Resource
    private ExamBankMapper bankMapper;
    @Resource
    private ExamQuestionMapper questionMapper;
    @Resource
    private ExamCandidateMapper candidateMapper;
    @Resource
    private ExamAnswerMapper answerMapper;
    @Resource
    private ExamAnswerQuestionMapper answerQuestionMapper;

    @MockitoBean
    private ExamBankDocumentService bankDocumentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private ConfigApi configApi;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private ExamCertificateService certificateService;
    @MockitoBean
    private ExamCertificateTemplateService certificateTemplateService;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO blank;
    private ExamQuestionDO essay;

    @Resource
    private ExamStatisticsService statisticsService;
    @Resource
    private ExamUserQuestionService userQuestionService;
    @Resource
    private ExamAnswerAutoSubmitJob autoSubmitJob;

    @Resource
    private ExamExaminationMapper examMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private TenantLineInnerInterceptor tenantLineInnerInterceptor; // 单元测试开启了懒加载，注入后租户拦截器才会生效

    @BeforeEach
    public void setUp() {
        // mock 方法：部门；default 方法调用真实实现，基于 getChildDeptList 计算
        lenient().when(deptApi.getSelfAndChildDeptIdList(anyCollection())).thenCallRealMethod();

        // mock 方法：用户
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        for (Long userId : Arrays.asList(ADMIN_USER_ID, USER_ID_A, USER_ID_B, MARKER_USER_ID)) {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(userId);
            user.setNickname("用户" + userId);
            user.setDeptId(10L);
            user.setStatus(CommonStatusEnum.ENABLE.getStatus());
            userMap.put(userId, user);
        }
        lenient().when(adminUserApi.getUserList(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> userIds = invocation.getArgument(0);
            return filterList(userMap.values(), user -> userIds.contains(user.getId()));
        });
        lenient().when(adminUserApi.getUser(anyLong())).thenAnswer(
                invocation -> userMap.get(invocation.<Long>getArgument(0)));
        lenient().when(adminUserApi.getUserMap(anyCollection())).thenReturn(userMap);
        lenient().when(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(new ArrayList<>(userMap.values()));
        lenient().when(adminUserApi.getUserListByDeptIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> deptIds = invocation.getArgument(0);
            return filterList(userMap.values(), user -> deptIds.contains(user.getDeptId()));
        });
        lenient().when(adminUserApi.getUserListByNickname(anyString())).thenAnswer(invocation -> {
            String nickname = invocation.getArgument(0);
            return filterList(userMap.values(), user -> user.getNickname().contains(nickname));
        });
        // 租户：考试按租户隔离
        TenantContextHolder.setTenantId(1L);

        // mock 数据：试题
        Long bankId = createBank("题库", true);
        single = createQuestion(bankId, ExamQuestionTypeEnum.SINGLE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")), new ExamQuestionDO.ScoreRule());
        multiple = createQuestion(bankId, ExamQuestionTypeEnum.MULTIPLE,
                new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList("A", "B")),
                new ExamQuestionDO.ScoreRule().setPartialScoreMode(ExamPartialScoreModeEnum.HALF.getMode()));
        blank = createQuestion(bankId, ExamQuestionTypeEnum.BLANK, new ExamQuestionDO.StandardAnswer().setBlanks(
                Arrays.asList(Collections.singletonList("甲"), Collections.singletonList("乙"))), new ExamQuestionDO.ScoreRule());
        essay = createQuestion(bankId, ExamQuestionTypeEnum.ESSAY,
                new ExamQuestionDO.StandardAnswer().setText("参考答案"), new ExamQuestionDO.ScoreRule());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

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
    }

    @Test
    public void testCreateExam_reqVOInvalid() {
        // 准备参数：开放时长为 130 分钟
        Long paperId = 1L;

        // 调用，并断言：时间、参考范围只依赖请求自身字段，由 ExamExaminationSaveReqVO 的 @AssertTrue 校验
        assertEquals(Collections.emptySet(), validateReqVO(buildExamSaveReqVO(paperId, false)));
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(paperId, false);
        assertEquals(Collections.singleton("截止时间必须晚于开考时间"),
                validateReqVO(reqVO.setEndTime(reqVO.getStartTime())));
        assertEquals(Collections.singleton("作答限时不能大于考试的开放时长"),
                validateReqVO(buildExamSaveReqVO(paperId, false).setDurationMinutes(131)));
        assertEquals(Collections.singleton("最短交卷时间不能大于作答限时"),
                validateReqVO(buildExamSaveReqVO(paperId, false).setDurationMinutes(30).setMinSubmitMinutes(31)));
        assertEquals(Collections.emptySet(),
                validateReqVO(buildExamSaveReqVO(paperId, false).setDurationMinutes(0).setMinSubmitMinutes(130)));
        assertEquals(Collections.singleton("最短交卷时间不能大于作答限时"),
                validateReqVO(buildExamSaveReqVO(paperId, false).setDurationMinutes(0).setMinSubmitMinutes(131)));
        assertEquals(Collections.singleton("允许迟到时间不能大于考试的开放时长"),
                validateReqVO(buildExamSaveReqVO(paperId, false).setLateLimitMinutes(131)));
        assertEquals(Collections.singleton("参考范围为指定部门或指定人员时，部门或人员不能为空"),
                validateReqVO(buildExamSaveReqVO(paperId, false).setScopeUserIds(Collections.emptyList())));
        assertEquals(Collections.singleton("参考范围为指定部门或指定人员时，部门或人员不能为空"),
                validateReqVO(buildExamSaveReqVO(paperId, false).setScopeType(ExamScopeTypeEnum.DEPT.getType())));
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
            examService.updateExam(buildExamSaveReqVO(paperId, false).setId(examinationId)
                    .setMarkerUserIds(markerUserIds));
            // 断言
            assertEquals("", selectMarkerUserIds(examinationId));
            assertEquals(Collections.emptySet(), examService.getExamMarkerUserIds(examinationId));
            assertEquals(Collections.emptySet(), examService.getExaminationIdsByMarkerUserId(MARKER_USER_ID));
        }
    }

    @Test
    public void testUpdateExam_published() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        Long answerId = startAnswer(examinationId, USER_ID_A);
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(exam.getPaperId(), false).setId(examinationId)
                .setStartTime(exam.getStartTime()).setEndTime(exam.getEndTime());

        // 调用，并断言异常：已锁定的字段、提前截止时间
        assertServiceException(() -> examService.updateExam(reqVO.setPassScore(BigDecimal.ONE)),
                EXAM_FIELD_LOCKED, "及格分数");
        reqVO.setPassScore(exam.getPassScore());
        assertServiceException(() -> examService.updateExam(reqVO.setEndTime(exam.getEndTime().minusMinutes(1))),
                EXAM_FIELD_LOCKED, "截止时间，只能延后");
        reqVO.setEndTime(exam.getEndTime().plusHours(1));

        // 调用，并断言：延后截止时间；有作答限时，因此答卷的截止时间不变
        LocalDateTime deadlineTime = answerMapper.selectById(answerId).getDeadlineTime();
        examService.updateExam(reqVO.setName("新的名称"));
        assertEquals("新的名称", examMapper.selectById(examinationId).getName());
        assertEquals(deadlineTime, answerMapper.selectById(answerId).getDeadlineTime());
    }

    @Test
    public void testUpdateExam_publishedRankVisible() {
        // 准备参数：没有传递是否公布排名，默认不公布
        Long examinationId = createExam(false, exam -> {});
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        assertFalse(exam.getRankVisible());
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(exam.getPaperId(), false).setId(examinationId)
                .setStartTime(exam.getStartTime()).setEndTime(exam.getEndTime());

        // 调用，并断言：已发布的考试，可以随时开启、关闭
        examService.updateExam(reqVO.setRankVisible(true));
        assertTrue(examMapper.selectById(examinationId).getRankVisible());
        examService.updateExam(reqVO.setRankVisible(false));
        assertFalse(examMapper.selectById(examinationId).getRankVisible());
    }

    @Test
    public void testUpdateExam_publishedAntiCheatConfig() {
        // 准备参数：旧考试的配置里，没有切屏上限、水印、禁止复制
        Long examinationId = createExam(false, exam -> exam.getAntiCheatConfig().setMaxSwitchCount(null));
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        assertNull(exam.getAntiCheatConfig().getMaxSwitchCount());
        assertNull(exam.getAntiCheatConfig().getWatermarkEnabled());
        assertNull(exam.getAntiCheatConfig().getForbidCopy());
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(exam.getPaperId(), false).setId(examinationId)
                .setStartTime(exam.getStartTime()).setEndTime(exam.getEndTime());

        // 调用，并断言：表单提交默认值，不算修改
        reqVO.getAntiCheatConfig().setMaxSwitchCount(0).setWatermarkEnabled(false).setForbidCopy(false);
        examService.updateExam(reqVO.setName("新的名称"));
        assertEquals("新的名称", examMapper.selectById(examinationId).getName());

        // 调用，并断言：反过来，默认值改为空，也不算修改
        reqVO.getAntiCheatConfig().setMaxSwitchCount(null).setWatermarkEnabled(null).setForbidCopy(null);
        examService.updateExam(reqVO);

        // 调用，并断言异常：真正修改配置
        List<ExamExaminationDO.AntiCheatConfig> configs = Arrays.asList(
                buildExamSaveReqVO(exam.getPaperId(), false).getAntiCheatConfig().setWatermarkEnabled(true),
                buildExamSaveReqVO(exam.getPaperId(), false).getAntiCheatConfig().setForbidCopy(true),
                buildExamSaveReqVO(exam.getPaperId(), false).getAntiCheatConfig().setMaxSwitchCount(3),
                buildExamSaveReqVO(exam.getPaperId(), false).getAntiCheatConfig().setShuffleQuestion(true),
                buildExamSaveReqVO(exam.getPaperId(), false).getAntiCheatConfig().setShuffleOption(true),
                buildExamSaveReqVO(exam.getPaperId(), false).getAntiCheatConfig().setSingleSession(false));
        for (ExamExaminationDO.AntiCheatConfig config : configs) {
            assertServiceException(() -> examService.updateExam(reqVO.setAntiCheatConfig(config)),
                    EXAM_FIELD_LOCKED, "防作弊配置");
        }
    }

    @Test
    public void testWithdrawExam() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言：没有考生开考时，可以撤回；重新发布后恢复名单
        examService.withdrawExam(examinationId);
        assertEquals(ExamExaminationStatusEnum.DRAFT.getStatus(), examMapper.selectById(examinationId).getStatus());
        examService.publishExam(examinationId);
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
        endExam(examinationId);
        assertServiceException(() -> examService.archiveExam(examinationId), EXAM_ARCHIVE_MARKING, 1L);
        assertServiceException(() -> examService.publishExamScore(examinationId), EXAM_SCORE_PUBLISH_MARKING, 1L);
    }

    @Test
    public void testArchiveExam_scoreAfterExam() {
        // 准备参数：考后公布成绩；考试已结束，定时任务没有执行
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        submitAnswer(examinationId, USER_ID_A, false);
        endExam(examinationId);

        // 调用，并断言异常：归档不兜底公布成绩
        assertServiceException(() -> examService.archiveExam(examinationId), EXAM_ARCHIVE_SCORE_NOT_PUBLISHED);

        // 调用，并断言：定时任务公布成绩后，可以归档；重复处理时不再公布
        assertTrue(examService.handleExamEnded(examMapper.selectById(examinationId)));
        assertFalse(examService.handleExamEnded(examMapper.selectById(examinationId)));
        examService.archiveExam(examinationId);
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        assertNotNull(exam.getScorePublishTime());
        assertEquals(ExamExaminationStatusEnum.ARCHIVED.getStatus(), exam.getStatus());
    }

    @Test
    public void testCopyExam() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setRankVisible(true));

        // 调用
        Long newExaminationId = examService.copyExam(examinationId);
        // 断言
        ExamExaminationDO newExam = examMapper.selectById(newExaminationId);
        assertEquals("考试 - 副本", newExam.getName());
        assertEquals(ExamExaminationStatusEnum.DRAFT.getStatus(), newExam.getStatus());
        assertNull(newExam.getPublishTime());
        assertTrue(newExam.getRankVisible());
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
        ExamExaminationDO otherExam = examMapper.selectById(examinationId);
        otherExam.setId(null);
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

    @Test
    public void testHandleExamEnded_scoreVisibleAfterExam() {
        // 准备参数：考试结束后公布成绩
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        submitAnswer(examinationId, USER_ID_A, false);
        assertFalse(userQuestionService.isAnswerVisible(getUserQuestion()));
        endExam(examinationId);

        // 调用
        autoSubmitJob.execute(null);
        // 断言：公布成绩，且不再扫描
        assertNotNull(examMapper.selectById(examinationId).getScorePublishTime());
        assertTrue(userQuestionService.isAnswerVisible(getUserQuestion()));
        assertTrue(getScoreUnpublishedExaminationIds(0L, 10).isEmpty());
    }

    @Test
    public void testGetScoreUnpublishedEndedExamList() {
        // 准备参数：即时出分、手动公布成绩、没有结束的考试，都不需要处理
        createEndedExam(exam -> {});
        createEndedExam(exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        createExam(false, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        // 准备参数：两场需要公布成绩的考试
        Consumer<ExamExaminationSaveReqVO> consumer = exam -> exam.setScoreVisibleType(
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType());
        Long examinationIdA = createEndedExam(consumer);
        Long examinationIdB = createEndedExam(consumer);

        // 调用，并断言：按编号分批查询
        assertEquals(Collections.singletonList(examinationIdA), getScoreUnpublishedExaminationIds(0L, 1));
        assertEquals(Collections.singletonList(examinationIdB), getScoreUnpublishedExaminationIds(examinationIdA, 1));
        assertTrue(getScoreUnpublishedExaminationIds(examinationIdB, 1).isEmpty());
    }

    private Long createEndedExam(Consumer<ExamExaminationSaveReqVO> consumer) {
        Long examinationId = createExam(false, consumer);
        endExam(examinationId);
        return examinationId;
    }

    private void endExam(Long examinationId) {
        ExamExaminationDO updateObj = new ExamExaminationDO().setId(examinationId)
                .setEndTime(LocalDateTime.now().minusMinutes(1));
        examMapper.updateById(updateObj);
    }

    private List<Long> getScoreUnpublishedExaminationIds(Long lastId, int limit) {
        return convertList(examService.getScoreUnpublishedEndedExamList(lastId, limit), ExamExaminationDO::getId);
    }

    /**
     * 填空题只答对第 1 空，因此会进入错题本
     */
    private ExamUserQuestionDO getUserQuestion() {
        return userQuestionService.getUserQuestion(blank.getId(), USER_ID_A);
    }

    @Test
    public void testPauseAndResumeExam() {
        // 准备参数：A 答题中，B 已交卷
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = startAnswer(examinationId, USER_ID_A);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);
        LocalDateTime deadlineTimeA = answerMapper.selectById(answerIdA).getDeadlineTime();
        LocalDateTime deadlineTimeB = answerMapper.selectById(answerIdB).getDeadlineTime();

        // 调用，并断言异常：未暂停时不能恢复
        assertServiceException(() -> examService.resumeExam(examinationId), EXAM_NOT_PAUSED);

        // 调用，并断言：暂停
        examService.pauseExam(examinationId);
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        assertTrue(exam.getPaused());
        assertNotNull(exam.getPauseTime());
        assertEquals(Collections.singleton(examinationId), examService.getPausedExaminationIds());

        // 调用，并断言异常：暂停中不能重复暂停、撤回、归档
        assertServiceException(() -> examService.pauseExam(examinationId), EXAM_EXAMINATION_PAUSED);
        assertServiceException(() -> examService.withdrawExam(examinationId), EXAM_EXAMINATION_PAUSED);
        assertServiceException(() -> examService.archiveExam(examinationId), EXAM_EXAMINATION_PAUSED);

        // 调用：暂停 10 分钟后恢复
        updatePauseTime(examinationId, LocalDateTime.now().withNano(0).minusMinutes(10));
        examService.resumeExam(examinationId);
        // 断言：只顺延答题中的答卷；测试执行需要时间，允许少量误差
        exam = examMapper.selectById(examinationId);
        assertFalse(exam.getPaused());
        assertNull(exam.getPauseTime());
        Duration duration = Duration.between(deadlineTimeA, answerMapper.selectById(answerIdA).getDeadlineTime());
        assertTrue(duration.compareTo(Duration.ofMinutes(10)) >= 0
                && duration.compareTo(Duration.ofMinutes(11)) < 0, duration.toString());
        assertEquals(deadlineTimeB, answerMapper.selectById(answerIdB).getDeadlineTime());
        assertTrue(examService.getPausedExaminationIds().isEmpty());
    }

    @Test
    public void testPauseExam_invalid() {
        // 调用，并断言异常：不存在
        assertServiceException(() -> examService.pauseExam(0L), EXAM_NOT_EXISTS);

        // 调用，并断言异常：草稿
        Long draftId = examService.createExam(buildExamSaveReqVO(createPaper(false), false));
        assertServiceException(() -> examService.pauseExam(draftId), EXAM_NOT_PUBLISHED);

        // 调用，并断言异常：已结束
        Long endedId = createEndedExam(exam -> {});
        assertServiceException(() -> examService.pauseExam(endedId), EXAM_TIME_INVALID, "考试已结束，无法暂停");
    }

    @Test
    public void testAutoSubmitJob_paused() {
        // 准备参数：两场考试的答卷都已超时，其中一场已暂停；暂停的考试，考后公布成绩
        Long pausedId = createExam(false, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.AFTER_EXAM.getType()));
        Long pausedAnswerId = startAnswer(pausedId, USER_ID_A);
        Long normalAnswerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        examService.pauseExam(pausedId);
        updatePauseTime(pausedId, LocalDateTime.now().withNano(0).minusMinutes(20));
        LocalDateTime deadlineTime = LocalDateTime.now().withNano(0).minusMinutes(5);
        for (Long answerId : Arrays.asList(pausedAnswerId, normalAnswerId)) {
            ExamAnswerDO updateObj = new ExamAnswerDO().setId(answerId).setDeadlineTime(deadlineTime);
            answerMapper.updateById(updateObj);
        }
        endExam(pausedId);

        // 调用
        autoSubmitJob.execute(null);
        // 断言：暂停的考试，跳过收卷与公布成绩；其它考试正常收卷
        assertEquals(ExamAnswerStatusEnum.ANSWERING.getStatus(), answerMapper.selectById(pausedAnswerId).getStatus());
        assertNull(examMapper.selectById(pausedId).getScorePublishTime());
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answerMapper.selectById(normalAnswerId).getStatus());

        // 调用，并断言：恢复后顺延 20 分钟，仍可继续作答
        examService.resumeExam(pausedId);
        autoSubmitJob.execute(null);
        ExamAnswerDO answer = answerMapper.selectById(pausedAnswerId);
        assertEquals(ExamAnswerStatusEnum.ANSWERING.getStatus(), answer.getStatus());
        assertTrue(answer.getDeadlineTime().isAfter(LocalDateTime.now().plusMinutes(14)));
    }

    private void updatePauseTime(Long examinationId, LocalDateTime pauseTime) {
        ExamExaminationDO updateObj = new ExamExaminationDO().setId(examinationId).setPauseTime(pauseTime);
        examMapper.updateById(updateObj);
    }

    @Test
    public void testUpdateExam_markTimeWindow() {
        // 准备参数：配置了阅卷时间窗
        LocalDateTime now = LocalDateTime.now().withNano(0);
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(createPaper(true), true)
                .setMarkStartTime(now).setMarkEndTime(now.plusDays(1));
        Long examinationId = examService.createExam(reqVO);
        examService.publishExam(examinationId);
        assertEquals(now, examMapper.selectById(examinationId).getMarkStartTime());

        // 调用，并断言：发布后可以修改、清空阅卷时间窗
        examService.updateExam(reqVO.setId(examinationId).setMarkStartTime(null).setMarkEndTime(now.plusDays(2)));
        ExamExaminationDO exam = examMapper.selectById(examinationId);
        assertNull(exam.getMarkStartTime());
        assertEquals(now.plusDays(2), exam.getMarkEndTime());

        // 调用，并断言：复制时不保留阅卷时间窗与暂停状态
        examService.pauseExam(examinationId);
        ExamExaminationDO newExam = examMapper.selectById(examService.copyExam(examinationId));
        assertNull(newExam.getMarkEndTime());
        assertFalse(newExam.getPaused());
        assertNull(newExam.getPauseTime());

        // 调用，并断言：阅卷截止时间必须晚于开始时间；只填一个时不校验
        assertTrue(validateReqVO(reqVO.setMarkStartTime(null)).isEmpty());
        assertEquals(Collections.singleton("阅卷截止时间必须晚于阅卷开始时间"),
                validateReqVO(reqVO.setMarkStartTime(now).setMarkEndTime(now)));
    }

    @Test
    public void testGetPrePublishCheck_pass() {
        // 准备参数：未开始的草稿，包含简答题与证书模板
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Long examinationId = examService.createExam(buildExamSaveReqVO(createPaper(true), true)
                .setStartTime(now.plusHours(1)).setEndTime(now.plusHours(3)).setCertificateTemplateId(1L));

        // 调用
        ExamPrePublishCheckRespVO respVO = examService.getPrePublishCheck(examinationId);
        // 断言：固定返回全部检查项，均通过；只读，不改变状态
        assertTrue(respVO.getPassable());
        assertEquals(convertList(Arrays.asList(ExamPrePublishCheckItemEnum.values()), ExamPrePublishCheckItemEnum::getType),
                convertList(respVO.getItems(), ExamPrePublishCheckRespVO.Item::getCode));
        for (ExamPrePublishCheckRespVO.Item item : respVO.getItems()) {
            assertEquals(ExamPrePublishCheckLevelEnum.PASS.getLevel(), item.getLevel(), item.getMessage());
        }
        assertEquals(ExamExaminationStatusEnum.DRAFT.getStatus(), examMapper.selectById(examinationId).getStatus());

        // 调用，并断言：发布后按考生名单检查
        examService.publishExam(examinationId);
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.CANDIDATE, ExamPrePublishCheckLevelEnum.PASS, "共 2 名考生");
    }

    @Test
    public void testGetPrePublishCheck_warn() {
        // 准备参数：开考时间已过
        Long examinationId = examService.createExam(buildExamSaveReqVO(createPaper(true), true));

        // 调用，并断言：提醒不阻断发布
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.TIME, ExamPrePublishCheckLevelEnum.WARN,
                "开考时间已过，发布后考生可以立即开考");
        assertTrue(examService.getPrePublishCheck(examinationId).getPassable());

        // 调用，并断言：阅卷截止时间早于考试截止时间
        ExamExaminationDO updateObj = new ExamExaminationDO().setId(examinationId)
                .setMarkEndTime(LocalDateTime.now().plusMinutes(30));
        examMapper.updateById(updateObj);
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.TIME, ExamPrePublishCheckLevelEnum.WARN,
                "阅卷截止时间不晚于考试截止时间，最后交卷的答卷可能无法批阅");
    }

    @Test
    public void testGetPrePublishCheck_error() {
        // 准备参数
        Long examinationId = examService.createExam(buildExamSaveReqVO(createPaper(true), true)
                .setCertificateTemplateId(1L));
        // mock 方法：证书模板在保存后被停用
        doThrow(exception(CERTIFICATE_TEMPLATE_NOT_EXISTS)).when(certificateTemplateService)
                .validateCertificateTemplateEnable(1L);
        // mock 数据：及格分数、阅卷人、参考人员、截止时间都不正确
        ExamExaminationDO updateObj = new ExamExaminationDO().setId(examinationId).setPassScore(new BigDecimal("21"))
                .setMarkerUserIds(Collections.emptyList()).setScopeUserIds(Collections.singletonList(999L))
                .setEndTime(LocalDateTime.now().minusMinutes(1));
        examMapper.updateById(updateObj);

        // 调用，并断言
        assertFalse(examService.getPrePublishCheck(examinationId).getPassable());
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.SCORE, ExamPrePublishCheckLevelEnum.ERROR,
                "及格分数 21 必须在 0 到满分 20 之间");
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.TIME, ExamPrePublishCheckLevelEnum.ERROR,
                "截止时间已过，请修改后再发布");
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.CANDIDATE, ExamPrePublishCheckLevelEnum.ERROR,
                "参考范围内没有有效考生");
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.MARKER, ExamPrePublishCheckLevelEnum.ERROR,
                EXAM_MARKER_REQUIRED.getMsg());
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.CERTIFICATE_TEMPLATE, ExamPrePublishCheckLevelEnum.ERROR,
                CERTIFICATE_TEMPLATE_NOT_EXISTS.getMsg());

        // 调用，并断言：试卷不存在时，依赖试卷的检查项也不通过
        updateObj = new ExamExaminationDO().setId(examinationId).setPaperId(0L);
        examMapper.updateById(updateObj);
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.PAPER, ExamPrePublishCheckLevelEnum.ERROR,
                "试卷不存在，请重新选择试卷");
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.PAPER_STOCK, ExamPrePublishCheckLevelEnum.ERROR,
                "试卷不存在，无法检查抽题余量");

        // 调用，并断言异常：考试不存在
        assertServiceException(() -> examService.getPrePublishCheck(0L), EXAM_NOT_EXISTS);
    }

    @Test
    public void testGetPrePublishCheck_paperStock() {
        // 准备参数：从题库随机抽 1 道单选题
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("随机卷").setSuggestMinutes(60));
        paperService.updatePaperCompose(new ExamPaperComposeSaveReqVO().setId(paperId)
                .setSections(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section().setKey("r1")
                        .setTitle("随机大题").setMode(ExamPaperModeEnum.RANDOM.getMode())))
                .setRules(Collections.singletonList(new ExamPaperComposeSaveReqVO.Rule().setSectionKey("r1")
                        .setBankId(single.getBankId()).setQuestionType(ExamQuestionTypeEnum.SINGLE.getType())
                        .setQuestionCount(1).setScore(new BigDecimal("10"))))
                .setQuestions(new ArrayList<>()));
        paperService.publishPaper(paperId);
        Long examinationId = examService.createExam(buildExamSaveReqVO(paperId, false));

        // 调用，并断言：题量充足
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.PAPER_STOCK, ExamPrePublishCheckLevelEnum.PASS,
                "1 条抽题规则的题量均充足");

        // 调用，并断言：试题停用后，题量不足
        questionMapper.updateById(new ExamQuestionDO().setId(single.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertCheckItem(examinationId, ExamPrePublishCheckItemEnum.PAPER_STOCK, ExamPrePublishCheckLevelEnum.ERROR,
                "第 1 条抽题规则题量不足，仅 0 道可用");
    }

    private void assertCheckItem(Long examinationId, ExamPrePublishCheckItemEnum itemEnum,
                                 ExamPrePublishCheckLevelEnum levelEnum, String message) {
        List<ExamPrePublishCheckRespVO.Item> items = examService.getPrePublishCheck(examinationId).getItems();
        ExamPrePublishCheckRespVO.Item item = convertMap(items, ExamPrePublishCheckRespVO.Item::getCode)
                .get(itemEnum.getType());
        assertEquals(itemEnum.getName(), item.getName());
        assertEquals(levelEnum.getLevel(), item.getLevel());
        assertEquals(message, item.getMessage());
    }

    private Long createBank(String name, boolean practiceEnabled) {
        ExamBankDO bank = new ExamBankDO().setCategoryId(0L).setName(name).setPracticeEnabled(practiceEnabled)
                .setPracticeDeptIds(new ArrayList<>()).setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMapper.insert(bank);
        return bank.getId();
    }

    private ExamQuestionDO createQuestion(Long bankId, ExamQuestionTypeEnum type, ExamQuestionDO.StandardAnswer answer,
                                          ExamQuestionDO.ScoreRule rule) {
        boolean choice = type == ExamQuestionTypeEnum.SINGLE || type == ExamQuestionTypeEnum.MULTIPLE;
        ExamQuestionDO question = new ExamQuestionDO().setBankId(bankId).setKnowledgeId(0L).setType(type.getType())
                .setDifficulty(2).setStem(type.getName() + "____和____").setStandardAnswer(answer).setScoreRule(rule)
                .setOptions(choice ? Arrays.asList(new ExamQuestionDO.Option("A", "选项一"),
                        new ExamQuestionDO.Option("B", "选项二"), new ExamQuestionDO.Option("C", "选项三")) : null)
                .setAnalysis("机密解析").setAllowAttachment(false)
                .setDefaultScore(new BigDecimal("2")).setStatus(CommonStatusEnum.ENABLE.getStatus());
        questionMapper.insert(question);
        return question;
    }

    /**
     * 新增并发布试卷：单选、多选、填空依次为 2、4、4 分，简答 10 分可选
     */
    private Long createPaper(boolean withEssay) {
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("试卷").setSuggestMinutes(60));
        List<ExamPaperComposeSaveReqVO.Question> questions = new ArrayList<>();
        questions.add(buildPaperQuestion(single, "2"));
        questions.add(buildPaperQuestion(multiple, "4"));
        questions.add(buildPaperQuestion(blank, "4"));
        if (withEssay) {
            questions.add(buildPaperQuestion(essay, "10"));
        }
        paperService.updatePaperCompose(new ExamPaperComposeSaveReqVO().setId(paperId)
                .setSections(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section().setKey("s1")
                        .setTitle("大题").setMode(ExamPaperModeEnum.FIXED.getMode())))
                .setRules(new ArrayList<>()).setQuestions(questions));
        paperService.publishPaper(paperId);
        return paperId;
    }

    private ExamPaperComposeSaveReqVO.Question buildPaperQuestion(ExamQuestionDO question, String score) {
        return new ExamPaperComposeSaveReqVO.Question().setSectionKey("s1").setQuestionId(question.getId())
                .setScore(new BigDecimal(score));
    }

    /**
     * 新增并发布考试；考生为 A、B，默认进行中、出分即显、答案出分后可见
     */
    private Long createExam(boolean withEssay, Consumer<ExamExaminationSaveReqVO> consumer) {
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(createPaper(withEssay), withEssay);
        consumer.accept(reqVO);
        Long examinationId = examService.createExam(reqVO);
        examService.publishExam(examinationId);
        return examinationId;
    }

    private Set<String> validateReqVO(ExamExaminationSaveReqVO reqVO) {
        return convertSet(VALIDATOR.validate(reqVO), ConstraintViolation::getMessage);
    }

    private ExamExaminationSaveReqVO buildExamSaveReqVO(Long paperId, boolean withEssay) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        return new ExamExaminationSaveReqVO().setName("考试").setCategoryId(0L).setPaperId(paperId)
                .setStartTime(now.minusMinutes(10)).setEndTime(now.plusHours(2)).setDurationMinutes(60)
                .setLateLimitMinutes(0).setMinSubmitMinutes(0).setPassScore(new BigDecimal(withEssay ? "12" : "6"))
                .setMaxAttempts(1).setScoreStrategy(ExamScoreStrategyEnum.HIGHEST.getStrategy())
                .setScopeType(ExamScopeTypeEnum.USER.getType())
                .setScopeUserIds(Arrays.asList(USER_ID_A, USER_ID_B))
                .setPasswordRequired(false).setMarkerUserIds(Collections.singletonList(MARKER_USER_ID))
                .setAnonymousMark(false).setAntiCheatConfig(new ExamExaminationDO.AntiCheatConfig().setShuffleQuestion(false)
                        .setShuffleOption(false).setMaxSwitchCount(0).setSingleSession(true))
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.IMMEDIATE.getType())
                .setStandardAnswerVisibleType(ExamStandardAnswerVisibleTypeEnum.AFTER_SCORE.getType());
    }

    private Long startAnswer(Long examinationId, Long userId) {
        return answerService.startAnswer(new ExamPortalAnswerStartReqVO().setExaminationId(examinationId), USER_IP, userId);
    }

    private String enterAnswer(Long answerId, Long userId) {
        ExamPortalAnswerEnterReqVO reqVO = new ExamPortalAnswerEnterReqVO();
        reqVO.setAnswerId(answerId);
        return answerService.enterAnswer(reqVO, userId).getSessionToken();
    }

    private ExamPortalAnswerItemReqVO buildAnswer(Long answerId, ExamQuestionDO question, String... userAnswer) {
        return new ExamPortalAnswerItemReqVO().setId(getAnswerQuestion(answerId, question).getId())
                .setUserAnswer(Arrays.asList(userAnswer)).setFlagged(false);
    }

    private ExamAnswerQuestionDO getAnswerQuestion(Long answerId, ExamQuestionDO question) {
        return convertMap(answerQuestionMapper.selectListByAnswerId(answerId),
                ExamAnswerQuestionDO::getQuestionId).get(question.getId());
    }

    private ExamPortalAnswerSaveReqVO buildSaveReqVO(Long answerId, String sessionToken, ExamPortalAnswerItemReqVO... items) {
        ExamPortalAnswerSaveReqVO reqVO = new ExamPortalAnswerSaveReqVO();
        reqVO.setItems(Arrays.asList(items));
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    private ExamPortalAnswerBaseReqVO buildBaseReqVO(Long answerId, String sessionToken) {
        ExamPortalAnswerBaseReqVO reqVO = new ExamPortalAnswerBaseReqVO();
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    /**
     * 开考、作答并交卷：单选、多选答对，填空只答对第 1 空，客观题得 8 分
     */
    private Long submitAnswer(Long examinationId, Long userId, boolean withEssay) {
        Long answerId = startAnswer(examinationId, userId);
        String sessionToken = enterAnswer(answerId, userId);
        List<ExamPortalAnswerItemReqVO> items = new ArrayList<>();
        items.add(buildAnswer(answerId, single, "A"));
        items.add(buildAnswer(answerId, multiple, "B", "A"));
        items.add(buildAnswer(answerId, blank, "甲", "错误"));
        if (withEssay) {
            items.add(buildAnswer(answerId, essay, "我的作答"));
        }
        answerService.saveAnswerList(buildSaveReqVO(answerId, sessionToken,
                items.toArray(new ExamPortalAnswerItemReqVO[0])), userId);
        answerService.submitAnswer(buildBaseReqVO(answerId, sessionToken), userId);
        return answerId;
    }

}
