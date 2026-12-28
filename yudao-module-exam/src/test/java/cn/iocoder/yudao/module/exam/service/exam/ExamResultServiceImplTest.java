package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.job.ExamAnswerAutoSubmitJob;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.answer.ExamPortalExamServiceImpl;
import cn.iocoder.yudao.module.exam.service.answer.ExamScoreEvaluator;
import cn.iocoder.yudao.module.exam.service.answer.ExamTakeService;
import cn.iocoder.yudao.module.exam.service.answer.ExamTakeServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkRecordService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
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

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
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
 * {@link ExamResultServiceImpl} 的单元测试；包含定时任务对已结束考试的处理
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration(TransactionAutoConfiguration.class) // 开启事务，使 @Transactional 与 TransactionTemplate 生效
@Import({ExamScoreEvaluator.class, ExamCategoryServiceImpl.class, ExamBankServiceImpl.class,
        ExamQuestionServiceImpl.class, ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class,
        ExamCandidateServiceImpl.class, ExamResultServiceImpl.class, ExamAnswerServiceImpl.class,
        ExamTakeServiceImpl.class, ExamPortalExamServiceImpl.class, ExamUserQuestionServiceImpl.class,
        ExamAnswerAutoSubmitJob.class})
public class ExamResultServiceImplTest extends BaseDbUnitTest {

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
    private ExamAnswerAutoSubmitJob autoSubmitJob;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamExaminationMapper examMapper;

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
    public void testHandleAnswerFinished_answerVisibleAfterExam() {
        // 准备参数：即时出分，答案考试结束后可见
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(
                ExamStandardAnswerVisibleTypeEnum.AFTER_EXAM.getType()));

        // 调用，并断言：出分时同步错题，但考试结束前不可见答案
        submitAnswer(examinationId, USER_ID_A, false);
        assertEquals(1, getUserQuestion().getWrongCount());
        assertFalse(userQuestionService.isAnswerVisible(getUserQuestion()));

        // 调用，并断言：考试结束后答案可见，定时任务也不会重复累加
        endExam(examinationId);
        autoSubmitJob.execute(null);
        assertTrue(userQuestionService.isAnswerVisible(getUserQuestion()));
        assertEquals(1, getUserQuestion().getWrongCount());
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
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setEndTime(LocalDateTime.now().minusMinutes(1)));
    }

    private List<Long> getScoreUnpublishedExaminationIds(Long lastId, int limit) {
        return convertList(examService.getScoreUnpublishedEndedExamList(lastId, limit), ExamExaminationDO::getId);
    }

    /**
     * 填空题只答对第 1 空，因此会进入错题本
     */
    private ExamUserQuestionDO getUserQuestion() {
        return userQuestionService.getUserQuestion(USER_ID_A, blank.getId());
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
