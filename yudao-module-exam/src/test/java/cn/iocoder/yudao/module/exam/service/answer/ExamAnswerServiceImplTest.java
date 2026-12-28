package cn.iocoder.yudao.module.exam.service.answer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveReqVO;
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
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamResultServiceImpl;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkRecordService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

/**
 * {@link ExamAnswerServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration(TransactionAutoConfiguration.class) // 开启事务，使 @Transactional 与 TransactionTemplate 生效
@Import({ExamScoreEvaluator.class, ExamCategoryServiceImpl.class, ExamBankServiceImpl.class,
        ExamQuestionServiceImpl.class, ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class,
        ExamCandidateServiceImpl.class, ExamResultServiceImpl.class, ExamAnswerServiceImpl.class,
        ExamTakeServiceImpl.class, ExamPortalExamServiceImpl.class, ExamUserQuestionServiceImpl.class})
public class ExamAnswerServiceImplTest extends BaseDbUnitTest {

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
    private ExamTakeService takeService;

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
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private ExamCertificateService certificateService;
    @MockitoBean
    private ExamCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private ExamMarkRecordService markRecordService;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO blank;
    private ExamQuestionDO essay;

    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamPortalExamService portalExamService;

    @BeforeEach
    public void setUp() {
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
        answerMapper.updateById(new ExamAnswerDO().setId(answerIdA).setDeadlineTime(now.minusSeconds(5)));
        answerMapper.updateById(new ExamAnswerDO().setId(answerIdB).setDeadlineTime(now.minusSeconds(60)));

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
    public void testGetAnswerDetail_scoreNotVisible() {
        // 准备参数：手动公布成绩
        Long examinationId = createExam(false, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType())
                .setMaxAttempts(2));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        ExamAnswerDO answer = answerMapper.selectById(answerId);

        // 调用，并断言异常：未公布时，不返回成绩
        assertServiceException(() -> portalExamService.getAnswerDetail(answerId, USER_ID_A),
                ANSWER_NOT_VISIBLE);
        // 断言：不能通过“可补考”推断是否及格
        assertEquals(ExamPortalExamStatusEnum.WAIT_SCORE.getStatus(), portalExamService.getDisplayStatus(
                examService.getExam(examinationId), candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A),
                Collections.singletonList(answer)));

        // 调用，并断言：公布后可见
        examService.publishExamScore(examinationId);
        assertTrue(portalExamService.getAnswerDetail(answerId, USER_ID_A).getAnswerVisible());

        // 调用，并断言异常：不能重复公布
        assertServiceException(() -> examService.publishExamScore(examinationId), EXAM_SCORE_PUBLISHED);
    }

    @Test
    public void testGetAnswerDetail_answerNotVisible() {
        // 准备参数：答案不可见
        Long answerId = submitAnswer(createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.NEVER.getType())), USER_ID_A, false);

        // 调用
        ExamPortalAnswerDetailRespVO respVO = portalExamService.getAnswerDetail(answerId, USER_ID_A);
        // 断言：返回总分，不返回逐题的对错与答案
        assertNotNull(respVO.getTotalScore());
        assertFalse(respVO.getAnswerVisible());
        respVO.getQuestions().forEach(question -> {
            assertNull(question.getStandardAnswer());
            assertNull(question.getAnalysis());
            assertNull(question.getResult());
            assertNull(question.getFinalScore());
        });

        // 调用，并断言异常：用户 B 不能查看用户 A 的答卷
        assertServiceException(() -> portalExamService.getAnswerDetail(answerId, USER_ID_B), ANSWER_NOT_EXISTS);
    }

    // ========== 构造数据 ==========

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
        return takeService.startAnswer(userId, new ExamPortalAnswerStartReqVO().setExaminationId(examinationId), USER_IP);
    }

    private String enterAnswer(Long answerId, Long userId) {
        ExamTakeEnterReqVO reqVO = new ExamTakeEnterReqVO();
        reqVO.setAnswerId(answerId);
        return takeService.enterAnswer(userId, reqVO).getSessionToken();
    }

    private ExamTakeAnswerItemReqVO buildAnswer(Long answerId, ExamQuestionDO question, String... userAnswer) {
        return new ExamTakeAnswerItemReqVO().setId(getAnswerQuestion(answerId, question).getId())
                .setUserAnswer(Arrays.asList(userAnswer)).setFlagged(false);
    }

    private ExamAnswerQuestionDO getAnswerQuestion(Long answerId, ExamQuestionDO question) {
        return convertMap(answerQuestionMapper.selectListByAnswerId(answerId),
                ExamAnswerQuestionDO::getQuestionId).get(question.getId());
    }

    private ExamTakeSaveReqVO buildSaveReqVO(Long answerId, String sessionToken, ExamTakeAnswerItemReqVO... items) {
        ExamTakeSaveReqVO reqVO = new ExamTakeSaveReqVO();
        reqVO.setItems(Arrays.asList(items));
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    private ExamTakeBaseReqVO buildBaseReqVO(Long answerId, String sessionToken) {
        ExamTakeBaseReqVO reqVO = new ExamTakeBaseReqVO();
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
        List<ExamTakeAnswerItemReqVO> items = new ArrayList<>();
        items.add(buildAnswer(answerId, single, "A"));
        items.add(buildAnswer(answerId, multiple, "B", "A"));
        items.add(buildAnswer(answerId, blank, "甲", "错误"));
        if (withEssay) {
            items.add(buildAnswer(answerId, essay, "我的作答"));
        }
        takeService.saveAnswerList(userId, buildSaveReqVO(answerId, sessionToken,
                items.toArray(new ExamTakeAnswerItemReqVO[0])));
        takeService.submitAnswer(userId, buildBaseReqVO(answerId, sessionToken));
        return answerId;
    }

}
