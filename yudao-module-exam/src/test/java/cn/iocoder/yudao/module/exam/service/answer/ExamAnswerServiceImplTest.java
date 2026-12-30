package cn.iocoder.yudao.module.exam.service.answer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStateRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.exam.util.ExamPortalUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@link ExamAnswerServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration(TransactionAutoConfiguration.class) // 开启事务，使 @Transactional 与 TransactionTemplate 生效
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class, ExamAnswerAudioRedisDAO.class})
public class ExamAnswerServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;
    private static final Long MARKER_USER_ID = 201L;
    private static final Long ADMIN_USER_ID = 1L;
    private static final String USER_IP = "127.0.0.1";

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamExaminationService examService;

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
    private ExamAnswerServiceImpl answerService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamExaminationMapper examMapper;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @AfterEach
    public void tearDown() {
        // 答卷编号在每次运行时从头自增，清理播放次数，避免影响下次运行
        Set<String> keys = stringRedisTemplate.keys("exam:answer_audio_play:*");
        stringRedisTemplate.delete(keys);
    }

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

    @Test
    public void testSubmitAnswer_idempotent() {
        // 准备参数
        Long answerId = submitAnswer(createExam(false, exam -> {}), USER_ID_A, false);

        // 调用，并断言：重复收卷时返回 false，且交卷方式不变
        assertFalse(answerService.submitAnswer(answerId, ExamSubmitTypeEnum.FORCE.getType()));
        assertEquals(ExamSubmitTypeEnum.MANUAL.getType(), answerMapper.selectById(answerId).getSubmitType());
    }

    @Test
    public void testSubmitAnswer_timeoutAfterExtend() {
        // 准备参数：定时任务查询后、收卷前，监考员完成了补时
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);

        // 调用，并断言：没有到截止时间，不能按超时收卷
        assertFalse(answerService.submitAnswer(answerId, ExamSubmitTypeEnum.TIMEOUT.getType()));
        assertEquals(ExamAnswerStatusEnum.ANSWERING.getStatus(), answerMapper.selectById(answerId).getStatus());
    }

    @Test
    public void testExtendAnswer_exceedEndTime() {
        // 准备参数：补时后超过考试的截止时间
        Long examinationId = createExam(false, exam -> exam.setEndTime(exam.getStartTime().plusMinutes(70)));
        Long answerId = startAnswer(examinationId, USER_ID_A);
        LocalDateTime deadlineTime = answerMapper.selectById(answerId).getDeadlineTime();

        // 调用
        answerService.extendAnswer(answerId, 30, "设备故障", ADMIN_USER_ID);
        // 断言
        assertEquals(deadlineTime.plusMinutes(30), answerMapper.selectById(answerId).getDeadlineTime());
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(30, candidate.getExtraMinutes());
        assertEquals(deadlineTime.plusMinutes(30), candidate.getCustomEndTime());
    }

    @Test
    public void testAdjustCandidateList_updateDeadline() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        LocalDateTime deadlineTime = answerMapper.selectById(answerId).getDeadlineTime();
        Long candidateId = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getId();

        // 调用
        candidateService.adjustCandidateList(new ExamCandidateAdjustReqVO().setExaminationId(examinationId)
                .setIds(Collections.singletonList(candidateId)).setExtraMinutes(15).setExtraAttempts(1)
                .setUpdateCustomEndTime(false).setReason("照顾"));
        // 断言：答题中的答卷，截止时间同步延长
        assertEquals(deadlineTime.plusMinutes(15), answerMapper.selectById(answerId).getDeadlineTime());
    }

    @Test
    public void testViolateAnswer() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(3));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);

        // 调用
        answerService.violateAnswer(answerId, "替考", ADMIN_USER_ID);
        // 断言：成绩锁定为 0 分、违纪，且不能再考
        assertEquals(ExamAnswerStatusEnum.INVALID.getStatus(), answerMapper.selectById(answerId).getStatus());
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(ExamPassStatusEnum.VIOLATION.getStatus(), candidate.getPassStatus());
        assertEquals(0, candidate.getFinalScore().signum());
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), ANSWER_VIOLATION);

        // 调用，并断言：解除后恢复答卷与成绩
        candidateService.cancelCandidateViolation(candidate.getId());
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answerMapper.selectById(answerId).getStatus());
        candidate = candidateMapper.selectById(candidate.getId());
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), candidate.getPassStatus());
        assertEquals(0, new BigDecimal("8").compareTo(candidate.getFinalScore()));
    }

    @Test
    public void testGetMonitorAnswerPage_nickname() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        startAnswer(examinationId, USER_ID_A);
        Long answerIdB = startAnswer(examinationId, USER_ID_B);
        ExamMonitorAnswerPageReqVO reqVO = new ExamMonitorAnswerPageReqVO().setExaminationId(examinationId);

        // 调用，并断言：没有筛选条件
        assertEquals(2L, answerService.getMonitorAnswerPage(reqVO).getTotal());

        // 调用，并断言：按昵称
        PageResult<ExamAnswerDO> pageResult = answerService.getMonitorAnswerPage(reqVO.setNickname("用户102"));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(answerIdB, pageResult.getList().get(0).getId());

        // 调用，并断言：没有匹配的用户时返回空，不会忽略筛选条件
        assertEquals(0L, answerService.getMonitorAnswerPage(reqVO.setNickname("不存在")).getTotal());
    }

    @Test
    public void testForceSubmitAnswer() {
        // 准备参数
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);

        // 调用
        answerService.forceSubmitAnswer(answerId, ADMIN_USER_ID);
        // 断言
        assertEquals(ExamSubmitTypeEnum.FORCE.getType(), answerMapper.selectById(answerId).getSubmitType());

        // 调用，并断言异常：已交卷的答卷，不能再次收卷
        assertServiceException(() -> answerService.forceSubmitAnswer(answerId, ADMIN_USER_ID),
                ANSWER_NOT_ANSWERING);
    }

    @Test
    public void testGetTimeoutAnswerIdList() {
        // 准备参数：宽限时间内、超过宽限时间各 1 份
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = startAnswer(examinationId, USER_ID_A);
        Long answerIdB = startAnswer(examinationId, USER_ID_B);
        LocalDateTime now = LocalDateTime.now();
        ExamAnswerDO updateObjA = new ExamAnswerDO().setId(answerIdA).setDeadlineTime(now.minusSeconds(5));
        answerMapper.updateById(updateObjA);
        ExamAnswerDO updateObjB = new ExamAnswerDO().setId(answerIdB).setDeadlineTime(now.minusSeconds(60));
        answerMapper.updateById(updateObjB);

        // 调用，并断言
        assertEquals(Collections.singletonList(answerIdB), answerService.getTimeoutAnswerIdList(10));
    }

    @Test
    public void testGetMonitorAnswerPage() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        enterAnswer(startAnswer(examinationId, USER_ID_A), USER_ID_A);
        startAnswer(examinationId, USER_ID_B);
        ExamMonitorAnswerPageReqVO reqVO = new ExamMonitorAnswerPageReqVO().setExaminationId(examinationId);

        // 调用，并断言：B 没有心跳，因此离线
        assertEquals(2L, answerService.getMonitorAnswerPage(reqVO).getTotal());
        assertEquals(USER_ID_A, answerService.getMonitorAnswerPage(reqVO.setOnline(true))
                .getList().get(0).getUserId());
        assertEquals(USER_ID_B, answerService.getMonitorAnswerPage(reqVO.setOnline(false))
                .getList().get(0).getUserId());
        assertEquals(1L, answerService.getMonitorAnswerPage(reqVO.setOnline(null)
                .setNickname("用户101")).getTotal());
    }

    @Test
    public void testValidateAnswerVisible_scoreNotVisible() {
        // 准备参数：手动公布成绩
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType())
                .setMaxAttempts(2));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        ExamAnswerDO answer = answerMapper.selectById(answerId);

        // 调用，并断言异常：未公布时，不返回成绩
        assertServiceException(() -> answerService.validateAnswerVisible(answerId, USER_ID_A),
                ANSWER_NOT_VISIBLE);
        // 断言：不能通过“可补考”推断是否及格
        assertEquals(ExamPortalExamStatusEnum.WAIT_SCORE.getStatus(), ExamAnswerUtils.getDisplayStatus(
                examService.getExam(examinationId), candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A),
                Collections.singletonList(answer)));

        // 调用，并断言：公布后可见
        examService.publishExamScore(examinationId);
        assertEquals(answerId, answerService.validateAnswerVisible(answerId, USER_ID_A).getId());
        assertTrue(examService.isAnswerVisible(examService.getExam(examinationId)));

        // 调用，并断言异常：不能重复公布
        assertServiceException(() -> examService.publishExamScore(examinationId), EXAM_SCORE_PUBLISHED);
    }

    @Test
    public void testValidateAnswerVisible_answerNotVisible() {
        // 准备参数：答案不可见
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.NEVER.getType()));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言：成绩可见，但答案不可见
        assertNotNull(answerService.validateAnswerVisible(answerId, USER_ID_A).getTotalScore());
        assertFalse(examService.isAnswerVisible(examService.getExam(examinationId)));

        // 调用，并断言异常：用户 B 不能查看用户 A 的答卷
        assertServiceException(() -> answerService.validateAnswerVisible(answerId, USER_ID_B), ANSWER_NOT_EXISTS);
    }

    @Test
    public void testStartAnswer_success() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});

        // 调用：重复开考时，返回同一份答卷
        Long answerId = startAnswer(examinationId, USER_ID_A);
        assertEquals(answerId, startAnswer(examinationId, USER_ID_A));
        // 断言
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(4, answer.getTotalCount());
        assertEquals(60, Duration.between(answer.getStartTime(), answer.getDeadlineTime()).toMinutes());
        assertEquals(1, candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getAttemptCount());
    }

    @Test
    public void testStartAnswer_concurrent() throws Exception {
        // 准备参数：允许考多次，避免由次数限制兜底
        Long examinationId = createExam(true, exam -> exam.setMaxAttempts(3));

        // 调用：同一考生同时开考
        List<Long> answerIds = executeConcurrently(() -> startAnswer(examinationId, USER_ID_A));
        // 断言：返回同一份答卷，且只计 1 次
        assertEquals(1, new HashSet<>(answerIds).size());
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(4L, answerQuestionMapper.selectCount());
        assertEquals(1, candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getAttemptCount());
    }

    @Test
    public void testSubmitAnswer_concurrent() throws Exception {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        answerService.saveAnswerList(buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A"),
                buildAnswer(answerId, blank, "错误", "错误")), USER_ID_A);

        // 调用：同一答卷同时交卷
        executeConcurrently(() -> answerService.submitAnswer(buildBaseReqVO(answerId, token), USER_ID_A));
        // 断言：只判分、同步错题 1 次
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answer.getStatus());
        assertEquals(0, new BigDecimal("2").compareTo(answer.getTotalScore()));
        assertEquals(1, userQuestionService.getUserQuestion(blank.getId(), USER_ID_A).getWrongCount());
        assertEquals(answerId, candidateMapper.selectByExaminationIdAndUserId(
                examinationId, USER_ID_A).getValidAnswerId());
    }

    /**
     * 使用多个线程同时执行；任意一个线程抛出异常时，测试失败
     */
    private <T> List<T> executeConcurrently(Callable<T> callable) throws Exception {
        int count = 5;
        ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            CountDownLatch latch = new CountDownLatch(count);
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> TenantUtils.execute(1L, () -> {
                    latch.countDown();
                    latch.await();
                    return callable.call();
                })));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testStartAnswer_notCandidate() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言异常：不在名单中
        assertServiceException(() -> startAnswer(examinationId, 999L), CANDIDATE_NOT_EXISTS);

        // 调用，并断言异常：已移出名单
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        ExamCandidateDO updateObj = new ExamCandidateDO().setId(candidate.getId())
                .setStatus(ExamCandidateStatusEnum.REMOVED.getStatus());
        candidateMapper.updateById(updateObj);
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), CANDIDATE_NOT_EXISTS);
    }

    @Test
    public void testStartAnswer_time() {
        // 准备参数
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Long notStartedExaminationId = createExam(false, exam -> exam.setStartTime(now.plusHours(1)));
        Long lateExaminationId = createExam(false, exam -> exam.setLateLimitMinutes(5));

        // 调用，并断言异常
        assertServiceException(() -> startAnswer(notStartedExaminationId, USER_ID_A), ANSWER_EXAM_NOT_STARTED);
        assertServiceException(() -> startAnswer(lateExaminationId, USER_ID_A), ANSWER_LATE);
    }

    @Test
    public void testStartAnswer_countExceed() {
        // 准备参数：及格分高于客观题得分，因此第 1 次不及格
        Long examinationId = createExam(false, exam -> exam.setPassScore(new BigDecimal("10")).setMaxAttempts(2));
        submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言：允许补考
        assertTrue(submitAnswer(examinationId, USER_ID_A, false) > 0);

        // 调用，并断言异常：次数用完
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), ATTEMPT_COUNT_EXCEED);
    }

    @Test
    public void testStartAnswer_passed() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(3));
        submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言异常
        assertServiceException(() -> startAnswer(examinationId, USER_ID_A), ANSWER_PASSED);
    }

    @Test
    public void testStartAnswer_password() {
        // mock 方法
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(passwordEncoder.matches(eq("1024"), eq("encoded"))).thenReturn(true);
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setPasswordRequired(true).setAccessPassword("1024"));
        ExamPortalAnswerStartReqVO reqVO = new ExamPortalAnswerStartReqVO().setExaminationId(examinationId).setPassword("1");

        // 调用，并断言异常：口令错误
        assertServiceException(() -> answerService.startAnswer(reqVO, USER_IP, USER_ID_A), ANSWER_PASSWORD_ERROR);

        // 调用，并断言：口令正确
        reqVO.setPassword("1024");
        assertTrue(answerService.startAnswer(reqVO, USER_IP, USER_ID_A) > 0);
    }

    @Test
    public void testEnterAnswer_noAnswerLeak() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        ExamPortalAnswerEnterReqVO reqVO = new ExamPortalAnswerEnterReqVO();
        reqVO.setAnswerId(answerId);

        // 调用
        ExamPortalAnswerEnterRespVO respVO = answerService.enterAnswer(reqVO, USER_ID_A);
        // 断言：不能包含答案、解析、判分规则
        assertEquals(ExamPortalAnswerResultEnum.OK.getResult(), respVO.getResult());
        assertEquals(4, respVO.getQuestions().size());
        assertEquals(2, respVO.getQuestions().get(2).getBlankCount());
        String json = JsonUtils.toJsonString(respVO);
        for (String text : Arrays.asList("机密解析", "参考答案", "standardAnswer", "analysis", "scoreRule", "keywords")) {
            assertFalse(json.contains(text), text);
        }
    }

    @Test
    public void testEnterAnswer_antiCheatConfig() {
        // 准备参数：开启水印、禁止复制；旧考试没有这两项配置
        Long enabledAnswerId = startAnswer(createExam(false, exam -> exam.getAntiCheatConfig()
                .setWatermarkEnabled(true).setForbidCopy(true)), USER_ID_A);
        Long defaultAnswerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        ExamPortalAnswerEnterReqVO reqVO = new ExamPortalAnswerEnterReqVO();

        // 调用，并断言：已开启
        reqVO.setAnswerId(enabledAnswerId);
        ExamPortalAnswerEnterRespVO enabledRespVO = answerService.enterAnswer(reqVO, USER_ID_A);
        assertTrue(enabledRespVO.getWatermarkEnabled());
        assertTrue(enabledRespVO.getForbidCopy());

        // 调用，并断言：没有配置时，默认关闭
        reqVO.setAnswerId(defaultAnswerId);
        ExamPortalAnswerEnterRespVO defaultRespVO = answerService.enterAnswer(reqVO, USER_ID_A);
        assertFalse(defaultRespVO.getWatermarkEnabled());
        assertFalse(defaultRespVO.getForbidCopy());
    }

    @Test
    public void testEnterAnswer_otherUser() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String sessionToken = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言异常：用户 B 不能访问用户 A 的答卷，即使拿到了令牌
        assertServiceException(() -> enterAnswer(answerId, USER_ID_B), ANSWER_NOT_EXISTS);
        assertServiceException(() -> answerService.saveAnswerList(buildSaveReqVO(answerId, sessionToken), USER_ID_B),
                ANSWER_NOT_EXISTS);
        assertServiceException(() -> answerService.heartbeat(buildBaseReqVO(answerId, sessionToken), USER_ID_B),
                ANSWER_NOT_EXISTS);
        assertServiceException(() -> answerService.submitAnswer(buildBaseReqVO(answerId, sessionToken), USER_ID_B),
                ANSWER_NOT_EXISTS);
    }

    @Test
    public void testEnterAnswer_kick() {
        // 准备参数：单设备作答
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String oldToken = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言：其它设备进入后，直接获得新令牌
        String newToken = enterAnswer(answerId, USER_ID_A);
        assertNotEquals(oldToken, newToken);

        // 调用，并断言：原设备被踢下线，且不能保存作答
        ExamPortalAnswerStateRespVO saveRespVO = answerService.saveAnswerList(buildSaveReqVO(
                answerId, oldToken, buildAnswer(answerId, single, "A")), USER_ID_A);
        assertEquals(ExamPortalAnswerResultEnum.KICKED.getResult(), saveRespVO.getResult());
        assertEquals(ExamPortalAnswerResultEnum.KICKED.getResult(),
                answerService.heartbeat(buildBaseReqVO(answerId, oldToken), USER_ID_A).getResult());
        assertTrue(getAnswerQuestion(answerId, single).getUserAnswer().isEmpty());
    }

    @Test
    public void testSaveAnswerList_lastWrite() {
        // 准备参数
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言：同一请求内重复提交时，以最后一次为准
        assertEquals(ExamPortalAnswerResultEnum.OK.getResult(), answerService.saveAnswerList(buildSaveReqVO(
                answerId, token, buildAnswer(answerId, single, "B"), buildAnswer(answerId, single, "C")), USER_ID_A).getResult());
        assertEquals(Collections.singletonList("C"), getAnswerQuestion(answerId, single).getUserAnswer());

        // 调用，并断言：后到达的作答覆盖之前的作答
        answerService.saveAnswerList(buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A")), USER_ID_A);
        assertEquals(Collections.singletonList("A"), getAnswerQuestion(answerId, single).getUserAnswer());
    }

    @Test
    public void testSaveAnswerList_invalid() {
        // 准备参数
        Long answerId = startAnswer(createExam(true, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        Long otherAnswerId = startAnswer(createExam(false, exam -> {}), USER_ID_B);

        // 调用，并断言异常：单选题提交多个选项
        assertServiceException(() -> answerService.saveAnswerList(buildSaveReqVO(answerId, token,
                buildAnswer(answerId, single, "A", "B")), USER_ID_A), ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：选项标识不正确
        assertServiceException(() -> answerService.saveAnswerList(buildSaveReqVO(answerId, token,
                buildAnswer(answerId, multiple, "<script>")), USER_ID_A), ANSWER_CONTENT_INVALID);

        // 调用，并断言异常：附件地址不正确
        assertServiceException(() -> answerService.saveAnswerList(buildSaveReqVO(answerId, token,
                buildAnswer(answerId, essay, "作答", "javascript:alert(1)")), USER_ID_A), ANSWER_ATTACHMENT_INVALID);

        // 调用，并断言异常：提交其他人答卷的试题
        assertServiceException(() -> answerService.saveAnswerList(buildSaveReqVO(answerId, token,
                buildAnswer(otherAnswerId, single, "A")), USER_ID_A), ANSWER_CONTENT_INVALID);
    }

    @Test
    public void testHeartbeat_notices() {
        // 准备参数：监考员先后发送警告、补时
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        answerService.warnAnswer(answerId, "请勿交头接耳", ADMIN_USER_ID);
        answerService.extendAnswer(answerId, 5, "设备故障", ADMIN_USER_ID);

        // 调用，并断言：每次心跳都返回最近的监考通知，由前端去重
        for (int i = 0; i < 2; i++) {
            ExamPortalAnswerStateRespVO respVO = answerService.heartbeat(buildBaseReqVO(answerId, token), USER_ID_A);
            assertEquals(ExamPortalAnswerResultEnum.OK.getResult(), respVO.getResult());
            assertEquals(2, respVO.getNotices().size());
            assertEquals(ExamEventTypeEnum.WARN.getType(), respVO.getNotices().get(0).getEventType());
            assertEquals("请勿交头接耳", respVO.getNotices().get(0).getMessage());
            assertEquals(ExamEventTypeEnum.EXTEND.getType(), respVO.getNotices().get(1).getEventType());
            assertEquals(5, respVO.getNotices().get(1).getMinutes());
        }
    }

    @Test
    public void testReportSwitch_exceed() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.getAntiCheatConfig().setMaxSwitchCount(2));
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        answerService.saveAnswerList(buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A")), USER_ID_A);

        // 调用，并断言：第 1 次
        ExamPortalAnswerStateRespVO respVO = answerService.reportSwitch(buildBaseReqVO(answerId, token), USER_IP, USER_ID_A);
        assertEquals(ExamPortalAnswerResultEnum.OK.getResult(), respVO.getResult());
        assertEquals(1, respVO.getSwitchCount());

        // 调用，并断言：达到上限，自动收卷，已保存的作答参与判分
        respVO = answerService.reportSwitch(buildBaseReqVO(answerId, token), USER_IP, USER_ID_A);
        assertEquals(ExamPortalAnswerResultEnum.SUBMITTED.getResult(), respVO.getResult());
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamSubmitTypeEnum.SWITCH.getType(), answer.getSubmitType());
        assertEquals(0, new BigDecimal("2").compareTo(answer.getTotalScore()));
    }

    @Test
    public void testHeartbeat_switchExceed() {
        // 准备参数：切屏次数已达到上限，但上报后没有收卷成功
        Long examinationId = createExam(false, exam -> exam.getAntiCheatConfig().setMaxSwitchCount(2));
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        answerMapper.updateById(new ExamAnswerDO().setId(answerId).setSwitchCount(2));

        // 调用，并断言：心跳时补查上限，自动收卷
        assertEquals(ExamPortalAnswerResultEnum.SUBMITTED.getResult(),
                answerService.heartbeat(buildBaseReqVO(answerId, token), USER_ID_A).getResult());
        assertEquals(ExamSubmitTypeEnum.SWITCH.getType(), answerMapper.selectById(answerId).getSubmitType());
    }

    @Test
    public void testPlayAudio_limit() {
        // mock 数据：单选题的听力限播 2 次；开考后，原题调整为不限播
        updateMediaConfig(single, "/listen.mp3", 2);
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        updateMediaConfig(single, "/new.mp3", null);
        ExamPortalAnswerEnterReqVO enterReqVO = new ExamPortalAnswerEnterReqVO();
        enterReqVO.setAnswerId(answerId);

        // 调用，并断言：进入考场时返回冻结的多媒体配置，还没有播放过
        ExamPortalAnswerEnterRespVO enterRespVO = answerService.enterAnswer(enterReqVO, USER_ID_A);
        ExamPortalAnswerEnterRespVO.Question question = enterRespVO.getQuestions().get(0);
        assertEquals("/listen.mp3", question.getMediaConfig().getAudioUrl());
        assertEquals(2, question.getMediaConfig().getAudioPlayLimit());
        assertEquals(0, question.getAudioPlayCount());

        // 调用，并断言：第 1、2 次播放成功，剩余次数递减
        ExamPortalAnswerPlayAudioReqVO reqVO = buildPlayAudioReqVO(answerId, enterRespVO.getSessionToken(), question.getId());
        for (int i = 1; i <= 2; i++) {
            ExamPortalAnswerPlayAudioRespVO respVO = answerService.playAudio(reqVO, USER_ID_A);
            assertEquals(i, respVO.getAudioPlayCount());
            assertEquals(2, respVO.getAudioPlayLimit());
            assertEquals(2 - i, respVO.getRemainingCount());
        }

        // 调用，并断言异常：达到上限
        assertServiceException(() -> answerService.playAudio(reqVO, USER_ID_A), ANSWER_AUDIO_PLAY_EXCEED);

        // 调用，并断言：重新进入考场后，播放次数不丢失，且不影响其它试题
        enterRespVO = answerService.enterAnswer(enterReqVO, USER_ID_A);
        assertEquals(2, enterRespVO.getQuestions().get(0).getAudioPlayCount());
        assertEquals(0, enterRespVO.getQuestions().get(1).getAudioPlayCount());
    }

    @Test
    public void testPlayAudio_unlimited() {
        // mock 数据：没有配置播放上限
        updateMediaConfig(single, "/listen.mp3", null);
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        ExamPortalAnswerPlayAudioReqVO reqVO = buildPlayAudioReqVO(answerId, enterAnswer(answerId, USER_ID_A),
                getAnswerQuestion(answerId, single).getId());

        // 调用，并断言：只记录次数
        for (int i = 1; i <= 3; i++) {
            ExamPortalAnswerPlayAudioRespVO respVO = answerService.playAudio(reqVO, USER_ID_A);
            assertEquals(i, respVO.getAudioPlayCount());
            assertNull(respVO.getAudioPlayLimit());
            assertNull(respVO.getRemainingCount());
        }
    }

    @Test
    public void testPlayAudio_invalid() {
        // mock 数据：用户 A、B 都已开考
        updateMediaConfig(single, "/listen.mp3", 1);
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        Long otherAnswerId = startAnswer(examinationId, USER_ID_B);
        String oldToken = enterAnswer(answerId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        Long questionId = getAnswerQuestion(answerId, single).getId();

        // 调用，并断言异常：其他人的答卷
        assertServiceException(() -> answerService.playAudio(buildPlayAudioReqVO(answerId, token, questionId), USER_ID_B),
                ANSWER_NOT_EXISTS);

        // 调用，并断言异常：原设备的令牌已失效
        assertServiceException(() -> answerService.playAudio(buildPlayAudioReqVO(answerId, oldToken, questionId), USER_ID_A),
                ANSWER_SESSION_INVALID);

        // 调用，并断言异常：试题没有听力音频
        assertServiceException(() -> answerService.playAudio(buildPlayAudioReqVO(answerId, token,
                getAnswerQuestion(answerId, multiple).getId()), USER_ID_A), ANSWER_AUDIO_NOT_EXISTS);

        // 调用，并断言异常：试题属于其他人的答卷
        assertServiceException(() -> answerService.playAudio(buildPlayAudioReqVO(answerId, token,
                getAnswerQuestion(otherAnswerId, single).getId()), USER_ID_A), ANSWER_AUDIO_NOT_EXISTS);

        // 调用，并断言：以上请求都没有扣减次数
        assertEquals(0, answerService.playAudio(buildPlayAudioReqVO(answerId, token, questionId), USER_ID_A)
                .getRemainingCount());
    }

    @Test
    public void testPlayAudio_notAnswering() {
        // mock 数据：用户 A 已交卷，用户 B 已超时
        updateMediaConfig(single, "/listen.mp3", 1);
        Long examinationId = createExam(false, exam -> {});
        Long submittedAnswerId = startAnswer(examinationId, USER_ID_A);
        String submittedToken = enterAnswer(submittedAnswerId, USER_ID_A);
        answerService.submitAnswer(buildBaseReqVO(submittedAnswerId, submittedToken), USER_ID_A);
        Long timeoutAnswerId = startAnswer(examinationId, USER_ID_B);
        String timeoutToken = enterAnswer(timeoutAnswerId, USER_ID_B);
        answerMapper.updateById(new ExamAnswerDO().setId(timeoutAnswerId)
                .setDeadlineTime(LocalDateTime.now().minusMinutes(1)));

        // 调用，并断言异常
        assertServiceException(() -> answerService.playAudio(buildPlayAudioReqVO(submittedAnswerId, submittedToken,
                getAnswerQuestion(submittedAnswerId, single).getId()), USER_ID_A), ANSWER_NOT_ANSWERING);
        assertServiceException(() -> answerService.playAudio(buildPlayAudioReqVO(timeoutAnswerId, timeoutToken,
                getAnswerQuestion(timeoutAnswerId, single).getId()), USER_ID_B), ANSWER_NOT_ANSWERING);
    }

    @Test
    public void testSubmitAnswer_success() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        // 断言
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answer.getStatus());
        assertEquals(ExamSubmitTypeEnum.MANUAL.getType(), answer.getSubmitType());
        assertEquals(0, new BigDecimal("8").compareTo(answer.getTotalScore()));
        assertTrue(answer.getPassed());
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), candidate.getPassStatus());
        assertEquals(answerId, candidate.getValidAnswerId());
    }

    @Test
    public void testSubmitAnswer_minSubmitMinutes() {
        // 准备参数
        Long answerId = startAnswer(createExam(false, exam -> exam.setMinSubmitMinutes(10)), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);

        // 调用，并断言异常
        assertServiceException(() -> answerService.submitAnswer(buildBaseReqVO(answerId, token), USER_ID_A),
                ANSWER_MIN_SUBMIT, 10);
    }

    @Test
    public void testSubmitAnswer_timeout() {
        // 准备参数：已超过截止时间与宽限时间
        Long answerId = startAnswer(createExam(false, exam -> {}), USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        LocalDateTime deadlineTime = LocalDateTime.now().withNano(0).minusMinutes(1);
        answerMapper.updateById(new ExamAnswerDO().setId(answerId).setDeadlineTime(deadlineTime));

        // 调用，并断言：超时后的作答不能保存，按截止时间收卷
        assertEquals(ExamPortalAnswerResultEnum.SUBMITTED.getResult(), answerService.saveAnswerList(buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A")),
                USER_ID_A).getResult());
        assertEquals(ExamPortalAnswerResultEnum.SUBMITTED.getResult(), answerService.submitAnswer(buildBaseReqVO(answerId, token),
                USER_ID_A).getResult());
        ExamAnswerDO answer = answerMapper.selectById(answerId);
        assertEquals(ExamSubmitTypeEnum.TIMEOUT.getType(), answer.getSubmitType());
        assertEquals(deadlineTime, answer.getSubmitTime());
        assertEquals(0, answer.getTotalScore().signum());
        assertTrue(getAnswerQuestion(answerId, single).getUserAnswer().isEmpty());
    }

    @Test
    public void testSubmitAnswer_scoreStrategyFirst() {
        // 准备参数：首次分；第 1 次未作答得 0 分，第 2 次 8 分
        Long examinationId = createExam(false, exam -> exam.setMaxAttempts(2).setScoreStrategy(ExamScoreStrategyEnum.FIRST.getStrategy()));
        Long firstAnswerId = startAnswer(examinationId, USER_ID_A);
        answerService.submitAnswer(buildBaseReqVO(firstAnswerId, enterAnswer(firstAnswerId, USER_ID_A)), USER_ID_A);

        // 调用
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(firstAnswerId, candidate.getValidAnswerId());
        assertEquals(ExamPassStatusEnum.FAILED.getStatus(), candidate.getPassStatus());
    }

    @Test
    public void testGetAttemptUserCountMap() {
        // 准备参数：考试 1 有 2 人参考，其中 A 考 2 次；考试 2 只有 A 参考；考试 3 没有人参考
        Long examinationId1 = createExam(false, exam -> exam.setPassScore(new BigDecimal("9")).setMaxAttempts(2));
        Long examinationId2 = createExam(false, exam -> {});
        Long examinationId3 = createExam(false, exam -> {});
        submitAnswer(examinationId1, USER_ID_A, false);
        submitAnswer(examinationId1, USER_ID_A, false);
        startAnswer(examinationId1, USER_ID_B);
        submitAnswer(examinationId2, USER_ID_A, false);

        // 调用，并断言：只统计指定的考试，同一考生只计 1 人
        assertEquals(Collections.singletonMap(examinationId1, 2L),
                answerService.getAttemptUserCountMapByExaminationIds(Arrays.asList(examinationId1, examinationId3)));
        assertTrue(answerService.getAttemptUserCountMapByExaminationIds(Collections.emptyList()).isEmpty());

        // 调用，并断言：统计全部考试
        Map<Long, Long> countMap = answerService.getAttemptUserCountMap();
        assertEquals(2, countMap.size());
        assertEquals(2L, countMap.get(examinationId1));
        assertEquals(1L, countMap.get(examinationId2));
    }

    @Test
    public void testHandleAnswerFinished_answerVisibleAfterExam() {
        // 准备参数：即时出分，答案考试结束后可见
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.AFTER_EXAM.getType()));

        // 调用，并断言：出分时同步错题，但考试结束前不可见答案
        submitAnswer(examinationId, USER_ID_A, false);
        assertEquals(1, getUserQuestion().getWrongCount());
        assertFalse(userQuestionService.isAnswerVisible(getUserQuestion()));
        assertFalse(getAnswerVisibleByMap(getUserQuestion()));

        // 调用，并断言：考试结束后答案可见，考试结束的处理也不会重复累加
        endExam(examinationId);
        examService.handleExamEnded(examService.getExam(examinationId));
        assertTrue(userQuestionService.isAnswerVisible(getUserQuestion()));
        assertTrue(getAnswerVisibleByMap(getUserQuestion()));
        assertEquals(1, getUserQuestion().getWrongCount());
    }

    @Test
    public void testGetAnswerVisibleMap_empty() {
        // 调用，并断言：空列表直接返回空 Map
        assertTrue(userQuestionService.getAnswerVisibleMap(Collections.emptyList()).isEmpty());
    }

    /**
     * 批量判断单条个人题本的答案是否可见，与 isAnswerVisible 的结果比对
     */
    private boolean getAnswerVisibleByMap(ExamUserQuestionDO userQuestion) {
        return userQuestionService.getAnswerVisibleMap(Collections.singletonList(userQuestion))
                .get(userQuestion.getId());
    }

    @Test
    public void testHandleAnswerFinished_answerNever() {
        // 准备参数：答案不可见
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.NEVER.getType()));

        // 调用
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言：不同步错题
        assertNull(getUserQuestion());
    }

    private void endExam(Long examinationId) {
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setEndTime(LocalDateTime.now().minusMinutes(1)));
    }

    /**
     * 填空题只答对第 1 空，因此会进入错题本
     */
    private ExamUserQuestionDO getUserQuestion() {
        return userQuestionService.getUserQuestion(blank.getId(), USER_ID_A);
    }

    @Test
    public void testPaused_startAnswer() {
        // 准备参数：A 已开考，B 没有开考
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        examService.pauseExam(examinationId);

        // 调用，并断言异常：暂停期间不能开考
        assertServiceException(() -> startAnswer(examinationId, USER_ID_B), EXAM_EXAMINATION_PAUSED);
        // 断言：没有生成新的答卷
        assertEquals(1, answerMapper.selectListByExaminationId(examinationId).size());

        // 调用，并断言：已有答题中的答卷，可以重新进入考场，但处于暂停状态
        assertEquals(answerId, startAnswer(examinationId, USER_ID_A));
        ExamPortalAnswerEnterReqVO enterReqVO = new ExamPortalAnswerEnterReqVO();
        enterReqVO.setAnswerId(answerId);
        assertTrue(answerService.enterAnswer(enterReqVO, USER_ID_A).getPaused());

        // 调用，并断言：恢复后可以开考
        examService.resumeExam(examinationId);
        assertNotNull(startAnswer(examinationId, USER_ID_B));
    }

    @Test
    public void testPaused_answering() {
        // 准备参数：切屏 1 次即收卷；暂停前保存过单选题
        Long examinationId = createExam(false, exam -> exam.getAntiCheatConfig().setMaxSwitchCount(1));
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        assertFalse(answerService.saveAnswerList(buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "A")),
                USER_ID_A).getPaused());
        examService.pauseExam(examinationId);

        // 调用，并断言：保存时返回暂停，且不修改已保存的作答
        ExamPortalAnswerStateRespVO respVO = answerService.saveAnswerList(
                buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "B")), USER_ID_A);
        assertEquals(ExamPortalAnswerResultEnum.OK.getResult(), respVO.getResult());
        assertTrue(respVO.getPaused());
        assertEquals(Collections.singletonList("A"), getAnswerQuestion(answerId, single).getUserAnswer());

        // 调用，并断言：心跳返回暂停；切屏不计次，也不会收卷
        assertTrue(answerService.heartbeat(buildBaseReqVO(answerId, token), USER_ID_A).getPaused());
        respVO = answerService.reportSwitch(buildBaseReqVO(answerId, token), USER_IP, USER_ID_A);
        assertEquals(ExamPortalAnswerResultEnum.OK.getResult(), respVO.getResult());
        assertEquals(0, respVO.getSwitchCount());

        // 调用，并断言异常：不能交卷
        assertServiceException(() -> answerService.submitAnswer(buildBaseReqVO(answerId, token), USER_ID_A),
                EXAM_EXAMINATION_PAUSED);
        // 断言：答卷仍在答题中
        assertEquals(ExamAnswerStatusEnum.ANSWERING.getStatus(), answerMapper.selectById(answerId).getStatus());

        // 调用，并断言：恢复后可以保存与交卷
        examService.resumeExam(examinationId);
        respVO = answerService.saveAnswerList(
                buildSaveReqVO(answerId, token, buildAnswer(answerId, single, "B")), USER_ID_A);
        assertFalse(respVO.getPaused());
        assertEquals(Collections.singletonList("B"), getAnswerQuestion(answerId, single).getUserAnswer());
        answerService.submitAnswer(buildBaseReqVO(answerId, token), USER_ID_A);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answerMapper.selectById(answerId).getStatus());
    }

    @Test
    public void testPaused_timeout() {
        // 准备参数：暂停期间，A 的答卷到达截止时间
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        String token = enterAnswer(answerId, USER_ID_A);
        examService.pauseExam(examinationId);
        ExamAnswerDO updateObj = new ExamAnswerDO().setId(answerId).setDeadlineTime(LocalDateTime.now().minusMinutes(5));
        answerMapper.updateById(updateObj);

        // 调用，并断言：不会被扫描，直接收卷、心跳也不会收卷
        assertTrue(answerService.getTimeoutAnswerIdList(10).isEmpty());
        assertFalse(answerService.submitAnswer(answerId, ExamSubmitTypeEnum.TIMEOUT.getType()));
        assertFalse(answerService.submitAnswer(answerId, ExamSubmitTypeEnum.SWITCH.getType()));
        assertEquals(ExamPortalAnswerResultEnum.OK.getResult(),
                answerService.heartbeat(buildBaseReqVO(answerId, token), USER_ID_A).getResult());
        assertEquals(ExamAnswerStatusEnum.ANSWERING.getStatus(), answerMapper.selectById(answerId).getStatus());

        // 调用，并断言：监考仍然可以强制收卷
        answerService.forceSubmitAnswer(answerId, ADMIN_USER_ID);
        assertEquals(ExamSubmitTypeEnum.FORCE.getType(), answerMapper.selectById(answerId).getSubmitType());
    }

    @Test
    public void testScorePublished_visible() {
        // 准备参数：手动公布成绩；A、B 都已完成，只公布 A
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, false);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);
        assertFalse(userQuestionService.isAnswerVisible(getUserQuestion()));

        // 调用
        assertTrue(answerService.updateAnswerScorePublished(answerIdA));
        // 断言：A 可以查看成绩与答案，错题本同步可见
        ExamAnswerDO answer = answerService.validateAnswerVisible(answerIdA, USER_ID_A);
        assertTrue(answer.getScorePublished());
        ExamExaminationDO exam = examService.getExam(examinationId);
        assertTrue(examService.isAnswerVisible(exam, answer));
        assertTrue(userQuestionService.isAnswerVisible(getUserQuestion()));
        assertTrue(getAnswerVisibleByMap(getUserQuestion()));
        // 断言：考试列表展示 A 的成绩，整场仍为未公布
        ExamPortalExamRespVO respVO = ExamPortalUtils.buildExam(new ExamPortalExamRespVO(), exam,
                candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A), Collections.singletonList(answer));
        assertEquals(ExamPortalExamStatusEnum.FINISHED.getStatus(), respVO.getDisplayStatus());
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), respVO.getPassStatus());
        assertEquals(0, new BigDecimal("8").compareTo(respVO.getFinalScore()));
        assertNull(exam.getScorePublishTime());

        // 调用，并断言异常：B 仍不可见
        assertServiceException(() -> answerService.validateAnswerVisible(answerIdB, USER_ID_B), ANSWER_NOT_VISIBLE);
        // 断言：考试列表仍为待出分，不展示 B 的成绩
        respVO = ExamPortalUtils.buildExam(new ExamPortalExamRespVO(), exam,
                candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_B),
                Collections.singletonList(answerMapper.selectById(answerIdB)));
        assertEquals(ExamPortalExamStatusEnum.WAIT_SCORE.getStatus(), respVO.getDisplayStatus());
        assertNull(respVO.getFinalScore());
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

    private ExamPortalAnswerPlayAudioReqVO buildPlayAudioReqVO(Long answerId, String sessionToken, Long questionId) {
        ExamPortalAnswerPlayAudioReqVO reqVO = new ExamPortalAnswerPlayAudioReqVO().setQuestionId(questionId);
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    private void updateMediaConfig(ExamQuestionDO question, String audioUrl, Integer audioPlayLimit) {
        questionMapper.updateById(new ExamQuestionDO().setId(question.getId()).setMediaConfig(
                new ExamQuestionDO.MediaConfig().setAudioUrl(audioUrl).setAudioPlayLimit(audioPlayLimit)));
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
