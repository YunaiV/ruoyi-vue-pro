package cn.iocoder.yudao.module.exam.service;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.exam.ExamPasswordRateLimitRedisDAO;
import cn.iocoder.yudao.module.exam.dal.redis.no.ExamNoRedisDAO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.framework.pdf.config.ExamPdfConfiguration;
import cn.iocoder.yudao.module.exam.framework.pdf.core.ExamCertificatePdfRenderer;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.answer.ExamPortalExamServiceImpl;
import cn.iocoder.yudao.module.exam.service.answer.ExamScoreEvaluator;
import cn.iocoder.yudao.module.exam.service.answer.ExamTakeService;
import cn.iocoder.yudao.module.exam.service.answer.ExamTakeServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamCorrectionServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamResultServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamStatisticsServiceImpl;
import cn.iocoder.yudao.module.exam.service.home.ExamHomeServiceImpl;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkRecordServiceImpl;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkServiceImpl;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamPracticeServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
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

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

// TODO @AI：base 去掉；
/**
 * 考试 Service 单元测试的基类：使用真实的 Service、H2 数据库与内嵌 Redis，只 mock 用户与 PDF
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class) // BaseDbAndRedisUnitTest 没有引入联表查询的配置；它依赖 DataSource，需要延迟导入
@Import({BaseExamServiceTest.TransactionTestConfiguration.class, ExamPdfConfiguration.class, ExamScoreEvaluator.class,
        ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamResultServiceImpl.class, ExamCorrectionServiceImpl.class, ExamStatisticsServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamTakeServiceImpl.class, ExamPortalExamServiceImpl.class,
        ExamMarkServiceImpl.class, ExamMarkRecordServiceImpl.class, ExamPracticeServiceImpl.class,
        ExamUserQuestionServiceImpl.class, ExamCertificateServiceImpl.class,
        ExamCertificateTemplateServiceImpl.class, ExamHomeServiceImpl.class,
        ExamPasswordRateLimitRedisDAO.class, ExamNoRedisDAO.class})
public abstract class BaseExamServiceTest extends BaseDbAndRedisUnitTest {

    /**
     * 开启事务：使 {@code @Transactional} 与 {@link TransactionTemplate} 在单元测试中真实生效
     */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class TransactionTestConfiguration {

        @Bean
        TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager) {
            return new TransactionTemplate(transactionManager);
        }

    }

    protected static final Long USER_ID_A = 101L;
    protected static final Long USER_ID_B = 102L;
    protected static final Long MARKER_USER_ID = 201L;
    protected static final Long ADMIN_USER_ID = 1L;
    protected static final String USER_IP = "127.0.0.1";

    @Resource
    protected ExamPaperService paperService;
    @Resource
    protected ExamExaminationService examService;
    @Resource
    protected ExamTakeService takeService;

    @Resource
    protected ExamBankMapper bankMapper;
    @Resource
    protected ExamQuestionMapper questionMapper;
    @Resource
    protected ExamCandidateMapper candidateMapper;
    @Resource
    protected ExamAnswerMapper answerMapper;
    @Resource
    protected ExamAnswerQuestionMapper answerQuestionMapper;

    @MockitoBean
    protected AdminUserApi adminUserApi;
    @MockitoBean
    protected DeptApi deptApi;
    @MockitoBean
    protected ExamCertificatePdfRenderer certificatePdfRenderer;
    @MockitoBean
    protected PasswordEncoder passwordEncoder;
    @MockitoBean
    protected SecurityFrameworkService securityFrameworkService;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    protected ExamQuestionDO single;
    protected ExamQuestionDO multiple;
    protected ExamQuestionDO blank;
    protected ExamQuestionDO essay;

    @BeforeEach
    public void setUpExam() {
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
        lenient().when(deptApi.getDeptMap(anyCollection())).thenReturn(Collections.emptyMap());
        lenient().when(deptApi.getChildDeptList(anyCollection())).thenReturn(Collections.emptyList());
        lenient().when(deptApi.getChildDeptList(anyLong())).thenReturn(Collections.emptyList());
        // 证书编号按租户自增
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

    @Resource
    protected StringRedisTemplate stringRedisTemplate;

    @AfterEach
    public void tearDownExam() {
        TenantContextHolder.clear();
        Set<String> keys = stringRedisTemplate.keys("exam:*");
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

    protected Long createBank(String name, boolean practiceEnabled) {
        ExamBankDO bank = new ExamBankDO().setCategoryId(0L).setName(name).setPracticeEnabled(practiceEnabled)
                .setPracticeDeptIds(new ArrayList<>()).setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMapper.insert(bank);
        return bank.getId();
    }

    protected ExamQuestionDO createQuestion(Long bankId, ExamQuestionTypeEnum type, ExamQuestionDO.StandardAnswer answer,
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

    protected Long createPaper(boolean withEssay) {
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("试卷").setSuggestMinutes(60));
        List<ExamPaperComposeSaveReqVO.Question> questions = new ArrayList<>();
        questions.add(buildPaperQuestion(single, "2"));
        questions.add(buildPaperQuestion(multiple, "4"));
        questions.add(buildPaperQuestion(blank, "4"));
        if (withEssay) {
            questions.add(buildPaperQuestion(essay, "10"));
        }
        Integer version = paperService.updatePaperCompose(new ExamPaperComposeSaveReqVO().setId(paperId).setVersion(0)
                .setSections(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section().setKey("s1")
                        .setTitle("大题").setMode(ExamPaperModeEnum.FIXED.getMode())))
                .setRules(new ArrayList<>()).setQuestions(questions));
        paperService.publishPaper(paperId, version);
        return paperId;
    }

    protected ExamPaperComposeSaveReqVO.Question buildPaperQuestion(ExamQuestionDO question, String score) {
        return new ExamPaperComposeSaveReqVO.Question().setSectionKey("s1").setQuestionId(question.getId())
                .setScore(new BigDecimal(score));
    }

    /**
     * 新增并发布考试；考生为 A、B，默认进行中、出分即显、答案出分后可见
     */
    protected Long createExam(boolean withEssay, Consumer<ExamExaminationSaveReqVO> consumer) {
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(createPaper(withEssay), withEssay);
        consumer.accept(reqVO);
        Long examinationId = examService.createExam(reqVO);
        examService.publishExam(examinationId, 0);
        return examinationId;
    }

    protected ExamExaminationSaveReqVO buildExamSaveReqVO(Long paperId, boolean withEssay) {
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

    protected Long startAnswer(Long examinationId, Long userId) {
        return takeService.startAnswer(userId, new ExamPortalAnswerStartReqVO().setExaminationId(examinationId), USER_IP);
    }

    protected String enterAnswer(Long answerId, Long userId) {
        ExamTakeEnterReqVO reqVO = new ExamTakeEnterReqVO();
        reqVO.setAnswerId(answerId);
        return takeService.enterAnswer(userId, reqVO, USER_IP).getSessionToken();
    }

    protected ExamTakeAnswerItemReqVO buildAnswer(Long answerId, ExamQuestionDO question, long revision,
                                               String... userAnswer) {
        return new ExamTakeAnswerItemReqVO().setId(getAnswerQuestion(answerId, question).getId()).setRevision(revision)
                .setUserAnswer(Arrays.asList(userAnswer)).setFlagged(false);
    }

    protected ExamAnswerQuestionDO getAnswerQuestion(Long answerId, ExamQuestionDO question) {
        return convertMap(answerQuestionMapper.selectListByAnswerId(answerId),
                ExamAnswerQuestionDO::getQuestionId).get(question.getId());
    }

    protected ExamTakeSaveReqVO buildSaveReqVO(Long answerId, String sessionToken, ExamTakeAnswerItemReqVO... items) {
        ExamTakeSaveReqVO reqVO = new ExamTakeSaveReqVO();
        reqVO.setItems(Arrays.asList(items));
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    /**
     * 开考、作答并交卷：单选、多选答对，填空只答对第 1 空，客观题得 8 分
     */
    protected Long submitAnswer(Long examinationId, Long userId, boolean withEssay) {
        Long answerId = startAnswer(examinationId, userId);
        String sessionToken = enterAnswer(answerId, userId);
        List<ExamTakeAnswerItemReqVO> items = new ArrayList<>();
        items.add(buildAnswer(answerId, single, 1, "A"));
        items.add(buildAnswer(answerId, multiple, 1, "B", "A"));
        items.add(buildAnswer(answerId, blank, 1, "甲", "错误"));
        if (withEssay) {
            items.add(buildAnswer(answerId, essay, 1, "我的作答"));
        }
        takeService.submitAnswer(userId, buildSaveReqVO(answerId, sessionToken,
                items.toArray(new ExamTakeAnswerItemReqVO[0])));
        return answerId;
    }

}
