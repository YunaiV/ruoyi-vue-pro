package cn.iocoder.yudao.module.exam.controller.admin.home;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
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
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * {@link ExamHomeController} 的单元测试；首页数据由 Controller 直接拼装
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration(TransactionAutoConfiguration.class) // 开启事务，使 @Transactional 与 TransactionTemplate 生效
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class, ExamHomeController.class})
public class ExamHomeControllerTest extends BaseDbUnitTest {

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
    private SecurityFrameworkService securityFrameworkService;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO blank;
    private ExamQuestionDO essay;

    @Resource
    private ExamHomeController homeController;
    @Resource
    private ExamAnswerService answerService;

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
    public void testGetHome_markingOnly() {
        // 准备参数：简答题待阅卷
        submitAnswer(createExam(true, exam -> {}), USER_ID_A, true);
        // mock 方法：没有任何权限
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(false);

        // 调用，并断言：只返回待阅卷；阅卷人只统计自己负责的考试
        ExamHomeRespVO respVO = getHome(MARKER_USER_ID);
        assertFalse(respVO.getMarkingQueryAll());
        assertEquals(1L, respVO.getMarkingCount());
        assertEquals(1, respVO.getMarkingExams().size());
        assertNull(respVO.getOngoingExamCount());
        assertNull(respVO.getTrends());
        assertEquals(0L, getHome(USER_ID_B).getMarkingCount());

        // 调用，并断言：有查询全部的权限时，统计全部考试
        when(securityFrameworkService.hasPermission("exam:mark:query-all")).thenReturn(true);
        respVO = getHome(USER_ID_B);
        assertTrue(respVO.getMarkingQueryAll());
        assertEquals(1L, respVO.getMarkingCount());
    }

    @Test
    public void testGetHome_all() {
        // 准备参数：A 交卷并出分，B 违纪作废
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        Long invalidAnswerId = startAnswer(examinationId, USER_ID_B);
        answerService.violateAnswer(invalidAnswerId, "作弊", ADMIN_USER_ID);
        // mock 方法
        when(securityFrameworkService.hasPermission("exam:examination:query")).thenReturn(true);

        // 调用
        ExamHomeRespVO respVO = getHome(ADMIN_USER_ID);
        // 断言：进行中的考试，已交卷份数不包含作废的答卷
        assertEquals(1, respVO.getOngoingExamCount());
        assertEquals(0L, respVO.getAnsweringCount());
        assertEquals(1, respVO.getOngoingExams().size());
        assertEquals(1L, respVO.getOngoingExams().get(0).getSubmittedCount());
        // 断言：题库与试题
        assertEquals(1, respVO.getBankCount());
        assertEquals(4L, respVO.getQuestionCount());
        // 断言：趋势
        assertEquals(30, respVO.getTrends().size());
        ExamHomeRespVO.Trend today = respVO.getTrends().stream()
                .filter(item -> LocalDate.now().toString().equals(item.getDate()))
                .findFirst().orElse(null);
        assertNotNull(today);
        assertEquals(1L, today.getSubmitCount());
        assertEquals(1L, today.getFinishedCount());
        assertEquals(0, new BigDecimal("100.00").compareTo(today.getPassRate()));
    }

    /**
     * 以指定用户登录，调用首页接口
     */
    private ExamHomeRespVO getHome(Long userId) {
        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(userId);
            return homeController.getHome().getData();
        }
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
        return answerService.startAnswer(userId, new ExamPortalAnswerStartReqVO().setExaminationId(examinationId), USER_IP);
    }

    private String enterAnswer(Long answerId, Long userId) {
        ExamPortalAnswerEnterReqVO reqVO = new ExamPortalAnswerEnterReqVO();
        reqVO.setAnswerId(answerId);
        return answerService.enterAnswer(userId, reqVO).getSessionToken();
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
        answerService.saveAnswerList(userId, buildSaveReqVO(answerId, sessionToken,
                items.toArray(new ExamPortalAnswerItemReqVO[0])));
        answerService.submitAnswer(userId, buildBaseReqVO(answerId, sessionToken));
        return answerId;
    }

}
