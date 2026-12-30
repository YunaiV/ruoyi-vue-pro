package cn.iocoder.yudao.module.exam.service.mark;

import cn.hutool.core.date.LocalDateTimeUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkClaimReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkReturnReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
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
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamQuestionMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkActionTypeEnum;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkClaimScopeEnum;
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
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;

/**
 * {@link ExamMarkServiceImpl} 的单元测试；包含勘误与人工定分之间的关系
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration({TransactionAutoConfiguration.class, // 开启事务，使 @Transactional 与 TransactionTemplate 生效
        MybatisPlusJoinAutoConfiguration.class}) // 支持联表查询；需要在 MyBatis Plus 之后加载，所以不放在 @Import 中
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class, ExamMarkServiceImpl.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamMarkServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;
    private static final Long MARKER_USER_ID = 201L;
    private static final Long ADMIN_USER_ID = 1L;
    private static final String USER_IP = "127.0.0.1";
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamExaminationService examService;
    @MockitoSpyBean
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
    private ExamExaminationMapper examMapper;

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
    private ExamMarkServiceImpl markService;
    @Resource
    private ExamUserQuestionService userQuestionService;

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
    public void testGetMarkExamList() {
        // 准备参数：两场考试的阅卷人不同
        Long examinationId = createExam(true, exam -> {});
        createExam(true, exam -> exam.setMarkerUserIds(Collections.singletonList(ADMIN_USER_ID)));

        // 调用，并断言：没有“查看全部”权限时，只返回本人负责的考试
        List<ExamExaminationDO> list = markService.getMarkExamList(false, MARKER_USER_ID);
        assertEquals(1, list.size());
        assertEquals(examinationId, list.get(0).getId());
        assertTrue(markService.getMarkExamList(false, USER_ID_B).isEmpty());
        assertEquals(2, markService.getMarkExamList(true, USER_ID_B).size());
    }

    @Test
    public void testGetMarkAnswer_permission() {
        // 准备参数：考试有两名阅卷人
        Long answerId = submitAnswer(createExam(true, exam -> exam.setMarkerUserIds(
                Arrays.asList(MARKER_USER_ID, ADMIN_USER_ID))), USER_ID_A, true);
        assertEquals(ExamAnswerStatusEnum.MARKING.getStatus(), answerService.validateAnswerExists(answerId).getStatus());
        assertNull(answerService.validateAnswerExists(answerId).getPassed());

        // 调用，并断言异常：不是阅卷人
        assertServiceException(() -> markService.getMarkAnswer(answerId, USER_ID_B, false), MARK_NO_PERMISSION);

        // 调用，并断言：待阅卷时，不需要领取，每名阅卷人都可以查看
        assertEquals(answerId, markService.getMarkAnswer(answerId, MARKER_USER_ID, false).getId());
        assertEquals(answerId, markService.getMarkAnswer(answerId, ADMIN_USER_ID, false).getId());

        // 调用，并断言：完成后，只有实际的阅卷人、有“查看全部”权限的人可以查看
        scoreEssay(answerId, "5", MARKER_USER_ID);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(),
                markService.getMarkAnswer(answerId, MARKER_USER_ID, false).getStatus());
        assertEquals(answerId, markService.getMarkAnswer(answerId, ADMIN_USER_ID, true).getId());

        // 调用，并断言异常：完成后，其他阅卷人不能查看
        assertServiceException(() -> markService.getMarkAnswer(answerId, ADMIN_USER_ID, false),
                MARK_NO_PERMISSION);
    }

    @Test
    public void testScoreQuestion_multipleMarkers() {
        // 准备参数：两名阅卷人同时打开同一份答卷
        Long answerId = submitAnswer(createExam(true, exam -> exam.setMarkerUserIds(
                Arrays.asList(MARKER_USER_ID, ADMIN_USER_ID))), USER_ID_A, true);

        // 调用，并断言：先后打分时，以后提交的为准
        scoreEssay(answerId, "6", MARKER_USER_ID);
        scoreEssay(answerId, "1", ADMIN_USER_ID);
        ExamAnswerQuestionDO newQuestion = getAnswerQuestion(answerId, essay);
        assertEquals(0, BigDecimal.ONE.compareTo(newQuestion.getFinalScore()));
        assertEquals(ADMIN_USER_ID, newQuestion.getMarkerUserId());

        // 调用，并断言：由另一名阅卷人完成；答卷记录完成人，首次阅卷不记录流水
        markService.finishAnswer(answerId, ADMIN_USER_ID, false);
        assertEquals(ADMIN_USER_ID, answerService.validateAnswerExists(answerId).getMarkerUserId());
        assertTrue(markService.getMarkRecordListByAnswerId(answerId).isEmpty());

        // 调用，并断言异常：不能重复完成
        assertServiceException(() -> markService.finishAnswer(answerId, MARKER_USER_ID, false), MARK_NOT_PENDING);
    }

    private void scoreEssay(Long answerId, String score, Long userId) {
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, essay);
        markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId).setId(question.getId())
                .setScore(new BigDecimal(score)), userId, false);
    }

    @Test
    public void testGetMarkAnswerPage() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        ExamMarkPageReqVO reqVO = new ExamMarkPageReqVO().setExaminationId(examinationId);

        // 调用
        PageResult<ExamAnswerDO> pageResult = markService.getMarkAnswerPage(reqVO, MARKER_USER_ID, false);
        // 断言：阅卷人可以看到负责考试的答卷
        assertEquals(1L, pageResult.getTotal());
        assertEquals(answerId, pageResult.getList().get(0).getId());

        // 调用，并断言：不是阅卷人时，看不到答卷；有“查看全部”权限时，可以看到
        assertTrue(markService.getMarkAnswerPage(reqVO, USER_ID_B, false).getList().isEmpty());
        assertEquals(1L, markService.getMarkAnswerPage(reqVO, USER_ID_B, true).getTotal());
    }

    @Test
    public void testScoreAndFinish() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, essay);
        assertEquals("等待人工阅卷", question.getScoreRemark());
        ExamMarkScoreReqVO reqVO = new ExamMarkScoreReqVO().setAnswerId(answerId).setId(question.getId())
                .setScore(new BigDecimal("7.5")).setRemark("要点不全");

        // 调用，并断言异常：未打分时不能完成
        assertServiceException(() -> markService.finishAnswer(answerId, MARKER_USER_ID, false),
                MARK_QUESTION_PENDING, 1);

        // 调用，并断言异常：不是阅卷人、超过满分、打分客观题
        assertServiceException(() -> markService.scoreQuestion(reqVO, USER_ID_B, false), MARK_NO_PERMISSION);
        assertServiceException(() -> markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId)
                .setId(question.getId()).setScore(new BigDecimal("10.5")), MARKER_USER_ID, false),
                MARK_SCORE_INVALID, "10");
        assertServiceException(() -> markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId)
                .setId(getAnswerQuestion(answerId, single).getId()).setScore(BigDecimal.ONE),
                MARKER_USER_ID, false), MARK_NOT_PENDING);

        // 调用，并断言：打分后，判分说明不再是等待人工阅卷
        markService.scoreQuestion(reqVO, MARKER_USER_ID, false);
        assertEquals("人工评分", getAnswerQuestion(answerId, essay).getScoreRemark());

        // 调用，并断言：完成阅卷
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answer.getStatus());
        assertEquals(MARKER_USER_ID, answer.getMarkerUserId());
        assertNotNull(answer.getMarkTime());
        assertEquals(0, new BigDecimal("15.5").compareTo(answer.getTotalScore()));
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(),
                candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getPassStatus());
        assertTrue(markService.getMarkRecordListByAnswerId(answerId).isEmpty());
    }

    @Test
    public void testAdjustScore() {
        // 准备参数：客观题 8 分，及格线 6 分
        Long examinationId = createExam(false, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, multiple);
        ExamMarkAdjustReqVO reqVO = new ExamMarkAdjustReqVO().setAnswerId(answerId).setId(question.getId())
                .setScore(BigDecimal.ONE).setReason("复核");

        // 调用
        ExamMarkAdjustRespVO respVO = markService.adjustScore(reqVO, ADMIN_USER_ID);
        // 断言
        assertEquals(0, new BigDecimal("8").compareTo(respVO.getOldTotalScore()));
        assertEquals(0, new BigDecimal("5").compareTo(respVO.getNewTotalScore()));
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), respVO.getOldPassStatus());
        assertEquals(ExamPassStatusEnum.FAILED.getStatus(), respVO.getNewPassStatus());
        ExamMarkRecordDO record = markService.getMarkRecordListByAnswerId(answerId).get(0);
        assertEquals(ExamMarkActionTypeEnum.ADJUST.getType(), record.getActionType());
        assertEquals(0, new BigDecimal("4").compareTo(record.getOldScore()));
        // 断言：判分说明更新为人工评分
        assertEquals("全部选对", question.getScoreRemark());
        assertEquals("人工评分", getAnswerQuestion(answerId, multiple).getScoreRemark());

        // 调用，并断言异常：分数没有变化
        assertServiceException(() -> markService.adjustScore(reqVO, ADMIN_USER_ID),
                MARK_SCORE_NOT_CHANGED);
    }

    @Test
    public void testCreateCorrection() {
        // 准备参数：A 的多选题已人工定分，B 没有
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, false);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);
        ExamAnswerQuestionDO questionA = getAnswerQuestion(answerIdA, multiple);
        markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerIdA).setId(questionA.getId())
                .setScore(new BigDecimal("3")).setReason("复核"), ADMIN_USER_ID);
        ExamCorrectionSaveReqVO reqVO = new ExamCorrectionSaveReqVO().setExaminationId(examinationId)
                .setQuestionId(multiple.getId()).setFullScore(false).setReason("答案有误")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList("A", "B", "C")));

        // 调用，并断言：人工定分优先，A 不变；B 由满分变为漏选得一半分
        ExamCorrectionResultRespVO respVO = markService.createCorrection(reqVO, ADMIN_USER_ID);
        assertEquals(1, respVO.getTotalCount());
        assertEquals(1, respVO.getDownCount());
        assertEquals(0, new BigDecimal("7").compareTo(answerService.validateAnswerExists(answerIdA).getTotalScore()));
        assertEquals(0, new BigDecimal("6").compareTo(answerService.validateAnswerExists(answerIdB).getTotalScore()));
        assertEquals(ExamMarkActionTypeEnum.CORRECT.getType(),
                markService.getMarkRecordListByAnswerId(answerIdB).get(0).getActionType());

        // 调用，并断言：同一试题再次勘误，覆盖之前的勘误
        markService.createCorrection(reqVO, ADMIN_USER_ID);
        assertEquals(1, examService.getExam(examinationId).getCorrections().size());
        // 断言：题库中的试题不受影响
        assertEquals(2, questionMapper.selectById(multiple.getId()).getStandardAnswer().getValues().size());
    }

    @Test
    public void testCreateCorrection_beforeSubmit() {
        // 准备参数：答题中勘误，全员满分
        Long examinationId = createExam(false, exam -> {});
        Long answerId = startAnswer(examinationId, USER_ID_A);
        ExamCorrectionResultRespVO respVO = markService.createCorrection(new ExamCorrectionSaveReqVO()
                .setExaminationId(examinationId).setQuestionId(blank.getId()).setFullScore(true).setReason("题目有误"), ADMIN_USER_ID);
        assertEquals(0, respVO.getTotalCount());

        // 调用：之后交卷，未作答的试题也得满分
        answerService.submitAnswer(buildSaveReqVO(answerId, enterAnswer(answerId, USER_ID_A)), USER_ID_A);
        // 断言
        assertEquals(0, new BigDecimal("4").compareTo(answerService.validateAnswerExists(answerId).getTotalScore()));
    }

    @Test
    public void testCreateCorrection_essayNotSupported() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        ExamCorrectionSaveReqVO reqVO = new ExamCorrectionSaveReqVO().setExaminationId(examinationId)
                .setQuestionId(essay.getId()).setFullScore(true).setReason("原因");

        // 调用，并断言异常：简答题不支持勘误
        assertServiceException(() -> markService.createCorrection(reqVO, ADMIN_USER_ID),
                EXAM_QUESTION_NOT_EXISTS);
    }

    @Test
    public void testCreateCorrection_standardAnswerRequired() {
        // 准备参数：不是全员满分，且没有填写答案
        ExamCorrectionSaveReqVO reqVO = new ExamCorrectionSaveReqVO().setExaminationId(1L)
                .setQuestionId(single.getId()).setFullScore(false).setReason("原因");

        // 调用，并断言：答案是否必填只依赖请求自身字段，由 ExamCorrectionSaveReqVO 的 @AssertTrue 校验
        assertEquals(Collections.singleton("请填写修正后的答案"),
                convertSet(VALIDATOR.validate(reqVO), ConstraintViolation::getMessage));
        assertTrue(VALIDATOR.validate(reqVO.setFullScore(true)).isEmpty());
    }

    @Test
    public void testCreateCorrection_standardAnswerNotInOptions() {
        // 准备参数
        Long examinationId = createExam(true, exam -> {});
        ExamCorrectionSaveReqVO reqVO = new ExamCorrectionSaveReqVO().setExaminationId(examinationId)
                .setQuestionId(single.getId()).setFullScore(false).setReason("原因")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("D")));

        // 调用，并断言异常：答案不在选项中
        assertServiceException(() -> markService.createCorrection(reqVO, ADMIN_USER_ID),
                QUESTION_INVALID, "标准答案 D 不在选项中");
    }

    @Test
    public void testCreateCorrection_rollbackNotCounted() {
        // 准备参数：A、B 的填空题都只答对 1 空，全员满分时都应加分
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, false);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);
        // mock 方法：A 重新判分后，刷新总分失败
        doThrow(new IllegalStateException("模拟失败")).when(answerService).refreshAnswerScore(any(), eq(answerIdA));

        // 调用
        ExamCorrectionResultRespVO respVO = markService.createCorrection(new ExamCorrectionSaveReqVO()
                .setExaminationId(examinationId).setQuestionId(blank.getId()).setFullScore(true)
                .setReason("题目有误"), ADMIN_USER_ID);
        // 断言：失败的答卷回滚，且只计入失败，不影响后续答卷
        assertEquals(1, respVO.getFailCount());
        assertEquals(1, respVO.getTotalCount());
        assertEquals(1, respVO.getUpCount());
        assertTrue(markService.getMarkRecordListByAnswerId(answerIdA).isEmpty());
        assertEquals(0, new BigDecimal("8").compareTo(answerService.validateAnswerExists(answerIdA).getTotalScore()));
        assertEquals(0, new BigDecimal("10").compareTo(answerService.validateAnswerExists(answerIdB).getTotalScore()));
    }

    @Test
    public void testCreateCorrection_answerNotExists() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);
        // mock 方法：A 的答卷查询不到
        ExamAnswerDO answerB = answerService.validateAnswerExists(answerIdB);
        doReturn(Collections.singletonMap(answerIdB, answerB)).when(answerService).getAnswerMap(anyCollection());

        // 调用
        ExamCorrectionResultRespVO respVO = markService.createCorrection(new ExamCorrectionSaveReqVO()
                .setExaminationId(examinationId).setQuestionId(blank.getId()).setFullScore(true)
                .setReason("题目有误"), ADMIN_USER_ID);
        // 断言：跳过不存在的答卷，继续处理后续答卷
        assertEquals(1, respVO.getTotalCount());
        assertEquals(1, respVO.getUpCount());
        assertEquals(0, respVO.getFailCount());
    }

    @Test
    public void testCreateCorrection_fullScore() {
        // 准备参数：A、B 的填空题都只答对 1 空，得 2 分
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, false);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);

        // 调用：全员满分
        ExamCorrectionResultRespVO respVO = markService.createCorrection(new ExamCorrectionSaveReqVO()
                .setExaminationId(examinationId).setQuestionId(blank.getId()).setFullScore(true)
                .setReason("题目有误"), ADMIN_USER_ID);
        // 断言：两份答卷都加分，通过答卷 Service 写回答卷试题与总分
        assertEquals(2, respVO.getTotalCount());
        assertEquals(2, respVO.getUpCount());
        assertEquals(0, respVO.getFailCount());
        for (Long answerId : Arrays.asList(answerIdA, answerIdB)) {
            assertEquals(0, new BigDecimal("10").compareTo(answerService.validateAnswerExists(answerId).getTotalScore()));
            assertEquals(0, new BigDecimal("4").compareTo(getAnswerQuestion(answerId, blank).getFinalScore()));
            ExamMarkRecordDO record = markService.getMarkRecordListByAnswerId(answerId).get(0);
            assertEquals(ExamMarkActionTypeEnum.CORRECT.getType(), record.getActionType());
            assertEquals(0, new BigDecimal("2").compareTo(record.getOldScore()));
            assertEquals(0, new BigDecimal("4").compareTo(record.getNewScore()));
            assertEquals("题目有误", record.getReason());
        }

        // 调用，并断言：重复勘误不会重复计分
        respVO = markService.createCorrection(new ExamCorrectionSaveReqVO().setExaminationId(examinationId)
                .setQuestionId(blank.getId()).setFullScore(true).setReason("题目有误"), ADMIN_USER_ID);
        assertEquals(0, respVO.getUpCount() + respVO.getDownCount());
        assertEquals(1, markService.getMarkRecordListByAnswerId(answerIdA).size());
    }

    @Test
    public void testGetMarkRecordListByAnswerId() {
        // 准备参数：A 改分两次，B 改分一次
        Long examinationId = createExam(false, exam -> {});
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, false);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, false);
        Long questionIdA = getAnswerQuestion(answerIdA, multiple).getId();
        markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerIdA).setId(questionIdA)
                .setScore(BigDecimal.ONE).setReason("第一次"), ADMIN_USER_ID);
        markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerIdA).setId(questionIdA)
                .setScore(new BigDecimal("3")).setReason("第二次"), ADMIN_USER_ID);
        markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerIdB)
                .setId(getAnswerQuestion(answerIdB, multiple).getId()).setScore(BigDecimal.ONE).setReason("复核"),
                ADMIN_USER_ID);

        // 调用
        List<ExamMarkRecordDO> records = markService.getMarkRecordListByAnswerId(answerIdA);
        // 断言：只返回本答卷的流水，按时间倒序
        assertEquals(2, records.size());
        assertEquals("第二次", records.get(0).getReason());
        assertEquals(0, BigDecimal.ONE.compareTo(records.get(0).getOldScore()));
        assertEquals(0, new BigDecimal("3").compareTo(records.get(0).getNewScore()));
        assertEquals("第一次", records.get(1).getReason());
        assertEquals(ADMIN_USER_ID, records.get(1).getOperatorUserId());
        assertTrue(markService.getMarkRecordListByAnswerId(0L).isEmpty());
    }

    @Test
    public void testClaimAnswer() {
        // 准备参数：两名阅卷人；A 先交卷，B 后交卷
        Long examinationId = createExam(true, exam -> exam.setMarkerUserIds(
                Arrays.asList(MARKER_USER_ID, ADMIN_USER_ID)));
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, true);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, true);
        answerMapper.updateById(new ExamAnswerDO().setId(answerIdA).setSubmitTime(LocalDateTime.now().minusMinutes(1)));
        ExamMarkClaimReqVO reqVO = new ExamMarkClaimReqVO().setExaminationId(examinationId);

        // 调用，并断言异常：不是阅卷人
        assertServiceException(() -> markService.claimAnswer(reqVO, USER_ID_B, false), MARK_NO_PERMISSION);

        // 调用，并断言：不指定答卷时，按交卷时间领取
        assertEquals(answerIdA, markService.claimAnswer(reqVO, MARKER_USER_ID, false));
        assertEquals(MARKER_USER_ID, answerService.validateAnswerExists(answerIdA).getMarkerUserId());

        // 调用，并断言：指定答卷；本人重复领取时直接返回
        reqVO.setAnswerId(answerIdA);
        assertEquals(answerIdA, markService.claimAnswer(reqVO, MARKER_USER_ID, false));

        // 调用，并断言异常：答卷已被他人领取
        assertServiceException(() -> markService.claimAnswer(reqVO, ADMIN_USER_ID, false), EXAM_MARK_CLAIMED_BY_OTHER);

        // 调用，并断言：可以领取另一份答卷
        assertEquals(answerIdB, markService.claimAnswer(reqVO.setAnswerId(answerIdB), ADMIN_USER_ID, false));

        // 调用，并断言异常：卷池已空；答卷不属于该考试
        assertServiceException(() -> markService.claimAnswer(reqVO.setAnswerId(null), MARKER_USER_ID, false),
                EXAM_MARK_POOL_EMPTY);
        Long otherExaminationId = createExam(true, exam -> {});
        assertServiceException(() -> markService.claimAnswer(new ExamMarkClaimReqVO()
                .setExaminationId(otherExaminationId).setAnswerId(answerIdA), MARKER_USER_ID, false), ANSWER_NOT_EXISTS);
    }

    @Test
    public void testClaimAnswer_concurrent() throws Exception {
        // 准备参数：2 份待阅答卷，5 名管理员同时领取
        Long examinationId = createExam(true, exam -> {});
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, true);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, true);
        List<Long> userIds = Arrays.asList(301L, 302L, 303L, 304L, 305L);
        Map<Long, Long> claimMap = new ConcurrentHashMap<>();
        List<Integer> errorCodes = Collections.synchronizedList(new ArrayList<>());

        // 调用
        ExecutorService executor = Executors.newFixedThreadPool(userIds.size());
        try {
            CountDownLatch latch = new CountDownLatch(userIds.size());
            List<Future<?>> futures = new ArrayList<>();
            for (Long userId : userIds) {
                futures.add(executor.submit(() -> {
                    latch.countDown();
                    latch.await();
                    try {
                        claimMap.put(userId, markService.claimAnswer(
                                new ExamMarkClaimReqVO().setExaminationId(examinationId), userId, true));
                    } catch (ServiceException ex) {
                        errorCodes.add(ex.getCode());
                    }
                    return null;
                }));
            }
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
        // 断言：每份答卷只有一人领取成功，且归属于该用户；其他人提示卷池已空
        assertEquals(2, claimMap.size());
        assertEquals(new HashSet<>(Arrays.asList(answerIdA, answerIdB)), new HashSet<>(claimMap.values()));
        claimMap.forEach((userId, answerId) ->
                assertEquals(userId, answerService.validateAnswerExists(answerId).getMarkerUserId()));
        assertEquals(Collections.nCopies(3, EXAM_MARK_POOL_EMPTY.getCode()), errorCodes);
    }

    @Test
    public void testReleaseAnswer() {
        // 准备参数：答卷未领取
        Long examinationId = createExam(true, exam -> exam.setMarkerUserIds(
                Arrays.asList(MARKER_USER_ID, ADMIN_USER_ID)));
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        ExamMarkClaimReqVO reqVO = new ExamMarkClaimReqVO().setExaminationId(examinationId);

        // 调用，并断言异常：未领取的答卷不能退回
        assertServiceException(() -> markService.releaseAnswer(answerId, MARKER_USER_ID, false), EXAM_MARK_NOT_CLAIMED);

        // 准备参数：由阅卷人领取
        markService.claimAnswer(reqVO, MARKER_USER_ID, false);

        // 调用，并断言异常：不是领取人
        assertServiceException(() -> markService.releaseAnswer(answerId, ADMIN_USER_ID, false),
                EXAM_MARK_CLAIMED_BY_OTHER);

        // 调用，并断言：本人退回后，其他阅卷人可以领取
        markService.releaseAnswer(answerId, MARKER_USER_ID, false);
        assertNull(answerService.validateAnswerExists(answerId).getMarkerUserId());
        assertEquals(answerId, markService.claimAnswer(reqVO, ADMIN_USER_ID, false));

        // 调用，并断言：拥有“查看全部”权限的用户，可以退回他人领取的答卷
        markService.releaseAnswer(answerId, USER_ID_B, true);
        assertNull(answerService.validateAnswerExists(answerId).getMarkerUserId());

        // 调用，并断言异常：完成阅卷后不能退回
        scoreEssay(answerId, "5", MARKER_USER_ID);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        assertServiceException(() -> markService.releaseAnswer(answerId, MARKER_USER_ID, false), MARK_NOT_PENDING);
    }

    @Test
    public void testScoreQuestion_claimedByOther() {
        // 准备参数：由阅卷人领取
        Long examinationId = createExam(true, exam -> exam.setMarkerUserIds(
                Arrays.asList(MARKER_USER_ID, ADMIN_USER_ID)));
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        markService.claimAnswer(new ExamMarkClaimReqVO().setExaminationId(examinationId), MARKER_USER_ID, false);
        ExamExaminationDO exam = examService.getExam(examinationId);
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);

        // 调用，并断言异常：其他阅卷人不能打分、完成
        assertServiceException(() -> scoreEssay(answerId, "5", ADMIN_USER_ID), EXAM_MARK_CLAIMED_BY_OTHER);
        assertServiceException(() -> markService.finishAnswer(answerId, ADMIN_USER_ID, false), EXAM_MARK_CLAIMED_BY_OTHER);

        // 调用，并断言：其他阅卷人不可以批改
        assertFalse(markService.isAnswerEditable(exam, answer, ADMIN_USER_ID, false));

        // 调用，并断言：领取人、拥有“查看全部”权限的用户可以批改
        assertTrue(markService.isAnswerEditable(exam, answer, MARKER_USER_ID, false));
        assertTrue(markService.isAnswerEditable(exam, answer, ADMIN_USER_ID, true));
        scoreEssay(answerId, "5", MARKER_USER_ID);
        markService.finishAnswer(answerId, ADMIN_USER_ID, true);
        assertEquals(ADMIN_USER_ID, answerService.validateAnswerExists(answerId).getMarkerUserId());
    }

    @Test
    public void testGetMarkAnswerPage_claimScope() {
        // 准备参数：A 的答卷由阅卷人领取，B 的答卷未领取
        Long examinationId = createExam(true, exam -> {});
        Long answerIdA = submitAnswer(examinationId, USER_ID_A, true);
        Long answerIdB = submitAnswer(examinationId, USER_ID_B, true);
        markService.claimAnswer(new ExamMarkClaimReqVO().setExaminationId(examinationId).setAnswerId(answerIdA),
                MARKER_USER_ID, false);
        ExamMarkPageReqVO reqVO = new ExamMarkPageReqVO().setExaminationId(examinationId);

        // 调用，并断言：全部
        assertEquals(2L, markService.getMarkAnswerPage(reqVO, MARKER_USER_ID, false).getTotal());

        // 调用，并断言：我领取的；管理员没有领取
        PageResult<ExamAnswerDO> pageResult = markService.getMarkAnswerPage(
                reqVO.setClaimScope(ExamMarkClaimScopeEnum.MINE.getScope()), MARKER_USER_ID, false);
        assertEquals(1L, pageResult.getTotal());
        assertEquals(answerIdA, pageResult.getList().get(0).getId());
        assertEquals(0L, markService.getMarkAnswerPage(reqVO, ADMIN_USER_ID, true).getTotal());

        // 调用，并断言：未领取
        pageResult = markService.getMarkAnswerPage(
                reqVO.setClaimScope(ExamMarkClaimScopeEnum.UNCLAIMED.getScope()), MARKER_USER_ID, false);
        assertEquals(1L, pageResult.getTotal());
        assertEquals(answerIdB, pageResult.getList().get(0).getId());
    }

    @Test
    public void testMarkTimeWindow() {
        // 准备参数：阅卷未开始
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Long examinationId = createExam(true, exam -> exam.setMarkStartTime(now.plusHours(1)));
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        ExamMarkClaimReqVO reqVO = new ExamMarkClaimReqVO().setExaminationId(examinationId);
        String startTime = LocalDateTimeUtil.formatNormal(now.plusHours(1));

        // 调用，并断言异常：领取、打分、完成都被拦截
        assertServiceException(() -> markService.claimAnswer(reqVO, MARKER_USER_ID, false),
                EXAM_MARK_NOT_IN_TIME_WINDOW, startTime, "不限");
        assertServiceException(() -> scoreEssay(answerId, "5", MARKER_USER_ID),
                EXAM_MARK_NOT_IN_TIME_WINDOW, startTime, "不限");
        assertServiceException(() -> markService.finishAnswer(answerId, MARKER_USER_ID, false),
                EXAM_MARK_NOT_IN_TIME_WINDOW, startTime, "不限");

        // 调用，并断言：拥有“查看全部”权限的用户放行
        assertEquals(answerId, markService.claimAnswer(reqVO, ADMIN_USER_ID, true));
        markService.releaseAnswer(answerId, ADMIN_USER_ID, true);

        // 调用，并断言异常：阅卷已截止
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setMarkStartTime(now.minusHours(2)).setMarkEndTime(now.minusHours(1)));
        assertServiceException(() -> scoreEssay(answerId, "5", MARKER_USER_ID), EXAM_MARK_NOT_IN_TIME_WINDOW,
                LocalDateTimeUtil.formatNormal(now.minusHours(2)), LocalDateTimeUtil.formatNormal(now.minusHours(1)));

        // 调用，并断言：在阅卷时间内
        examMapper.updateById(new ExamExaminationDO().setId(examinationId).setMarkEndTime(now.plusHours(1)));
        scoreEssay(answerId, "5", MARKER_USER_ID);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        assertEquals(ExamAnswerStatusEnum.FINISHED.getStatus(), answerService.validateAnswerExists(answerId).getStatus());
    }

    @Test
    public void testReturnRemark() {
        // 准备参数：手动公布成绩；答卷待阅卷
        Long examinationId = createExam(true, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);
        ExamMarkReturnReqVO reqVO = new ExamMarkReturnReqVO().setAnswerId(answerId).setReason("漏看附件");

        // 调用，并断言异常：未完成阅卷
        assertServiceException(() -> markService.returnRemark(reqVO, ADMIN_USER_ID), EXAM_MARK_RETURN_NOT_FINISHED);

        // 准备参数：阅卷得 7 分后完成，客观题改过分，且已单份公布
        markService.scoreQuestion(new ExamMarkScoreReqVO().setAnswerId(answerId)
                .setId(getAnswerQuestion(answerId, essay).getId()).setScore(new BigDecimal("7")).setRemark("要点不全"),
                MARKER_USER_ID, false);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerId)
                .setId(getAnswerQuestion(answerId, blank).getId()).setScore(new BigDecimal("4")).setReason("复核"), ADMIN_USER_ID);
        markService.publishAnswerScore(answerId);
        assertNotNull(userQuestionService.getUserQuestion(essay.getId(), USER_ID_A));

        // 调用
        markService.returnRemark(reqVO, ADMIN_USER_ID);
        // 断言：答卷恢复为待阅卷，保留原阅卷人，取消单份公布
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        assertEquals(ExamAnswerStatusEnum.MARKING.getStatus(), answer.getStatus());
        assertEquals(ExamAnswerMarkStatusEnum.PENDING.getStatus(), answer.getMarkStatus());
        assertEquals(MARKER_USER_ID, answer.getMarkerUserId());
        assertNull(answer.getMarkTime());
        assertNull(answer.getPassed());
        assertFalse(answer.getScorePublished());
        // 断言：简答题恢复为待阅，保留原得分与评语；改过分的客观题不受影响
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, essay);
        assertEquals(ExamQuestionMarkStatusEnum.PENDING.getStatus(), question.getMarkStatus());
        assertEquals(0, new BigDecimal("7").compareTo(question.getFinalScore()));
        assertEquals("要点不全", question.getMarkRemark());
        assertEquals(ExamQuestionMarkStatusEnum.MANUAL.getStatus(), getAnswerQuestion(answerId, blank).getMarkStatus());
        // 断言：记录流水，移出错题，并重新计算考生的成绩
        ExamMarkRecordDO record = markService.getMarkRecordListByAnswerId(answerId).get(0);
        assertEquals(ExamMarkActionTypeEnum.RETURN_REMARK.getType(), record.getActionType());
        assertEquals(ExamMarkRecordDO.QUESTION_ID_ALL, record.getAnswerQuestionId());
        assertEquals("漏看附件", record.getReason());
        assertEquals(ADMIN_USER_ID, record.getOperatorUserId());
        assertEquals(0, new BigDecimal("17").compareTo(record.getOldScore()));
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(ExamPassStatusEnum.PENDING.getStatus(), candidate.getPassStatus());
        assertNull(candidate.getFinalScore());
        assertFalse(Boolean.TRUE.equals(userQuestionService.getUserQuestion(essay.getId(), USER_ID_A).getWrong()));

        // 调用，并断言异常：没有重新打分，不能完成阅卷
        assertServiceException(() -> markService.finishAnswer(answerId, MARKER_USER_ID, false), MARK_QUESTION_PENDING, 1);

        // 调用：重新打分后完成阅卷
        scoreEssay(answerId, "10", MARKER_USER_ID);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        // 断言：考生的成绩同步更新
        candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(0, new BigDecimal("20").compareTo(candidate.getFinalScore()));

        // 调用，并断言：同时退回卷池
        markService.returnRemark(reqVO.setReleaseMarker(true), ADMIN_USER_ID);
        assertNull(answerService.validateAnswerExists(answerId).getMarkerUserId());
        assertEquals(answerId, markService.claimAnswer(
                new ExamMarkClaimReqVO().setExaminationId(examinationId), MARKER_USER_ID, false));
    }

    @Test
    public void testReturnRemark_invalid() {
        // 准备参数：纯客观题的答卷，不需要人工阅卷
        Long examinationId = createExam(false, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        ExamMarkReturnReqVO reqVO = new ExamMarkReturnReqVO().setAnswerId(answerId).setReason("复核");

        // 调用，并断言异常
        assertServiceException(() -> markService.returnRemark(reqVO, ADMIN_USER_ID), EXAM_MARK_RETURN_NOT_FINISHED);

        // 调用，并断言异常：考试已归档
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setStatus(ExamExaminationStatusEnum.ARCHIVED.getStatus()));
        assertServiceException(() -> markService.returnRemark(reqVO, ADMIN_USER_ID), EXAM_NOT_PUBLISHED);
    }

    @Test
    public void testPublishAnswerScore() {
        // 准备参数：手动公布成绩
        Long examinationId = createExam(true, exam -> exam.setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        Long answerId = submitAnswer(examinationId, USER_ID_A, true);

        // 调用，并断言异常：待阅卷时不能公布
        assertServiceException(() -> markService.publishAnswerScore(answerId), EXAM_MARK_PUBLISH_NOT_FINISHED);
        scoreEssay(answerId, "5", MARKER_USER_ID);
        markService.finishAnswer(answerId, MARKER_USER_ID, false);
        assertServiceException(() -> answerService.validateAnswerVisible(answerId, USER_ID_A), ANSWER_NOT_VISIBLE);

        // 调用，并断言：公布后考生可见；可以重复调用
        markService.publishAnswerScore(answerId);
        markService.publishAnswerScore(answerId);
        assertEquals(answerId, answerService.validateAnswerVisible(answerId, USER_ID_A).getId());

        // 调用，并断言异常：违纪作废的答卷不能公布
        answerService.violateAnswer(answerId, "替考", ADMIN_USER_ID);
        assertServiceException(() -> markService.publishAnswerScore(answerId), EXAM_MARK_PUBLISH_NOT_FINISHED);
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
        return convertMap(answerService.getAnswerQuestionList(answerId),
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
