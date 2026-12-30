package cn.iocoder.yudao.module.exam.service.practice;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeQuestionRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamPracticeRecordMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamUserQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamPracticeModeEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamWrongSourceTypeEnum;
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
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@link ExamPracticeServiceImpl} 的单元测试；包含个人题本
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration({TransactionAutoConfiguration.class, // 开启事务，使 @Transactional 与 TransactionTemplate 生效
        MybatisPlusJoinAutoConfiguration.class}) // 支持联表查询；需要在 MyBatis Plus 之后加载，所以不放在 @Import 中
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class, ExamPracticeServiceImpl.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamPracticeServiceImplTest extends BaseDbAndRedisUnitTest {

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
    private ExamAnswerService answerService;

    @Resource
    private ExamBankMapper bankMapper;
    @Resource
    private ExamQuestionMapper questionMapper;
    @Resource
    private ExamAnswerQuestionMapper answerQuestionMapper;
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
    private ExamPracticeServiceImpl practiceService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamPracticeRecordMapper practiceRecordMapper;
    @Resource
    private ExamUserQuestionMapper userQuestionMapper;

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
    public void testStartPractice_orderContinue() {
        // 准备参数：已顺序练习第 1 题
        ExamPortalPracticeStartReqVO reqVO = new ExamPortalPracticeStartReqVO().setMode(ExamPracticeModeEnum.ORDER.getMode())
                .setBankId(single.getBankId());
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");

        // 调用，并断言：从第 2 题继续；重新开始时从第 1 题开始
        assertEquals(1, practiceService.startPractice(reqVO, USER_ID_A).getStartIndex());
        assertEquals(0, practiceService.startPractice(reqVO.setRestart(true), USER_ID_A).getStartIndex());
        assertEquals(4, practiceService.startPractice(reqVO, USER_ID_A).getQuestionIds().size());
    }

    @Test
    public void testPractice_bankNotOpen() {
        // 准备参数：关闭刷题
        String groupUuid = newGroupUuid();
        bankMapper.updateById(new ExamBankDO().setId(single.getBankId()).setPracticeEnabled(false));

        // 调用，并断言异常：开始、取题、作答都不能访问
        assertServiceException(() -> practiceService.startPractice(new ExamPortalPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.RANDOM.getMode()).setBankId(single.getBankId()), USER_ID_A), PRACTICE_BANK_NOT_OPEN);
        assertServiceException(() -> practiceService.getPracticeQuestion(single.getId(), ExamPracticeModeEnum.ORDER.getMode(),
                USER_ID_A), PRACTICE_BANK_NOT_OPEN);
        assertServiceException(() -> answer(ExamPracticeModeEnum.ORDER, groupUuid, single, "A"),
                PRACTICE_BANK_NOT_OPEN);

        // 调用，并断言异常：伪造错题模式，也不能获取未做错的试题
        assertServiceException(() -> practiceService.getPracticeQuestion(single.getId(), ExamPracticeModeEnum.WRONG.getMode(),
                USER_ID_A), PRACTICE_QUESTION_NOT_ACCESSIBLE);
        assertServiceException(() -> userQuestionService.updateFavorite(single.getId(), true, USER_ID_A),
                PRACTICE_QUESTION_NOT_ACCESSIBLE);
    }

    @Test
    public void testGetPracticeQuestion_noAnswerLeak() {
        // 准备参数：填空题在错题本中，且已收藏，使 5 种作答模式都可以取题
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), blank, "错误", "错误");
        userQuestionService.updateFavorite(blank.getId(), true, USER_ID_A);

        for (ExamPracticeModeEnum mode : ExamPracticeModeEnum.values()) {
            if (mode == ExamPracticeModeEnum.RECITE) {
                continue;
            }
            // 调用
            ExamPortalPracticeQuestionRespVO respVO = practiceService.getPracticeQuestion(blank.getId(), mode.getMode(), USER_ID_A);
            // 断言
            assertNull(respVO.getStandardAnswer(), mode.getName());
            assertNull(respVO.getScoreRule(), mode.getName());
            assertNull(respVO.getAnalysis(), mode.getName());
            assertFalse(JsonUtils.toJsonString(respVO).contains("机密解析"), mode.getName());
            assertEquals(2, respVO.getBlankCount());
        }
    }

    @Test
    public void testGetPracticeQuestion_mediaConfig() {
        // mock 数据：填空题配置了音频与视频，在错题本中，且已收藏，使 6 种模式都可以取题
        questionMapper.updateById(new ExamQuestionDO().setId(blank.getId()).setMediaConfig(new ExamQuestionDO.MediaConfig()
                .setAudioUrl("https://www.iocoder.cn/listen.mp3").setAudioPlayLimit(2).setVideoUrl("/video.mp4")));
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), blank, "错误", "错误");
        userQuestionService.updateFavorite(blank.getId(), true, USER_ID_A);

        for (ExamPracticeModeEnum mode : ExamPracticeModeEnum.values()) {
            // 调用
            ExamPortalPracticeQuestionRespVO respVO = practiceService.getPracticeQuestion(blank.getId(), mode.getMode(), USER_ID_A);
            // 断言
            assertEquals("https://www.iocoder.cn/listen.mp3", respVO.getMediaConfig().getAudioUrl(), mode.getName());
            assertEquals(2, respVO.getMediaConfig().getAudioPlayLimit(), mode.getName());
            assertEquals("/video.mp4", respVO.getMediaConfig().getVideoUrl(), mode.getName());
        }
    }

    @Test
    public void testAnswerPractice_repeat() {
        // 准备参数
        String groupUuid = newGroupUuid();
        assertEquals(ExamAnswerResultEnum.WRONG.getResult(),
                answer(ExamPracticeModeEnum.ORDER, groupUuid, single, "B").getResult());

        // 调用：看到答案后，在同一会话重复提交
        ExamPortalPracticeAnswerRespVO respVO = answer(ExamPracticeModeEnum.ORDER, groupUuid, single, "A");
        // 断言：返回首次的结果
        assertEquals(ExamAnswerResultEnum.WRONG.getResult(), respVO.getResult());
        assertEquals(Collections.singletonList("B"), respVO.getUserAnswer());
        assertEquals(1L, practiceRecordMapper.selectCount());
        assertEquals(1, getUserQuestion(single).getWrongCount());
    }

    @Test
    public void testAnswerPractice_wrongRemove() {
        // 准备参数：答错 1 次
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "B");

        // 调用，并断言：顺序练习答对，不计入连对次数
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");
        assertEquals(0, getUserQuestion(single).getRightStreak());

        // 调用，并断言：错题重练答对 2 次后答错，连对次数清零
        assertEquals(1, answer(ExamPracticeModeEnum.WRONG, newGroupUuid(), single, "A").getRightStreak());
        assertEquals(2, answer(ExamPracticeModeEnum.WRONG, newGroupUuid(), single, "A").getRightStreak());
        assertEquals(0, answer(ExamPracticeModeEnum.WRONG, newGroupUuid(), single, "C").getRightStreak());

        // 调用，并断言：连对 3 次后移出，累计错误次数保留
        for (int i = 0; i < 3; i++) {
            answer(ExamPracticeModeEnum.WRONG, newGroupUuid(), single, "A");
        }
        assertFalse(getUserQuestion(single).getWrong());
        assertEquals(2, getUserQuestion(single).getWrongCount());

        // 调用，并断言异常：移出后没有错题
        assertServiceException(() -> practiceService.startPractice(new ExamPortalPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.WRONG.getMode()), USER_ID_A), PRACTICE_QUESTION_EMPTY);
    }

    @Test
    public void testAnswerPractice_wrongRemoveConfig() {
        // mock 方法：连对 2 次移出
        when(configApi.getConfigValueByKey(ExamUserQuestionServiceImpl.WRONG_REMOVE_RIGHT_STREAK_KEY)).thenReturn("2");
        // 准备参数：答错 1 次
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "B");

        // 调用，并断言：连对 1 次，仍在错题本中
        ExamPortalPracticeAnswerRespVO respVO = answer(ExamPracticeModeEnum.WRONG, newGroupUuid(), single, "A");
        assertTrue(respVO.getWrong());
        assertEquals(1, respVO.getRightStreak());
        assertEquals(2, respVO.getWrongRemoveStreak());

        // 调用，并断言：连对 2 次后移出
        respVO = answer(ExamPracticeModeEnum.WRONG, newGroupUuid(), single, "A");
        assertFalse(respVO.getWrong());
        assertFalse(getUserQuestion(single).getWrong());
    }

    @Test
    public void testStartPractice_unpracticed() {
        // 准备参数：A 练过单选题 2 次；B 练过多选题；另有 1 道停用的试题
        ExamPortalPracticeStartReqVO reqVO = new ExamPortalPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.UNPRACTICED.getMode()).setBankId(single.getBankId());
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");
        answer(ExamPracticeModeEnum.RANDOM, newGroupUuid(), single, "B");
        practiceService.answerPractice(new ExamPortalPracticeAnswerReqVO().setGroupUuid(newGroupUuid())
                .setMode(ExamPracticeModeEnum.ORDER.getMode()).setQuestionId(multiple.getId())
                .setUserAnswer(Collections.singletonList("A")), USER_ID_B);
        ExamQuestionDO disabledQuestion = createJudgeQuestion(single.getBankId());
        disableQuestion(disabledQuestion);

        // 调用，并断言：只排除本人练过的试题，按题号升序
        ExamPortalPracticeStartRespVO respVO = practiceService.startPractice(reqVO, USER_ID_A);
        assertEquals(Arrays.asList(multiple.getId(), blank.getId(), essay.getId()), respVO.getQuestionIds());
        assertEquals(0, respVO.getStartIndex());
        assertEquals("题库", respVO.getBankName());

        // 调用，并断言异常：全部练完
        answer(ExamPracticeModeEnum.UNPRACTICED, newGroupUuid(), multiple, "A", "B");
        answer(ExamPracticeModeEnum.UNPRACTICED, newGroupUuid(), blank, "甲", "乙");
        answer(ExamPracticeModeEnum.UNPRACTICED, newGroupUuid(), essay, "我的作答");
        assertServiceException(() -> practiceService.startPractice(reqVO, USER_ID_A), PRACTICE_UNPRACTICED_EMPTY);

        // 调用，并断言异常：题库没有试题、题库未开放
        Long emptyBankId = createBank("空题库", true);
        assertServiceException(() -> practiceService.startPractice(new ExamPortalPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.UNPRACTICED.getMode()).setBankId(emptyBankId), USER_ID_A), PRACTICE_QUESTION_EMPTY);
        bankMapper.updateById(new ExamBankDO().setId(single.getBankId()).setPracticeEnabled(false));
        assertServiceException(() -> practiceService.startPractice(reqVO, USER_ID_A), PRACTICE_BANK_NOT_OPEN);
    }

    @Test
    public void testStartPractice_unpracticedQuestionMoved() {
        // 准备参数：练过单选题后，把它移动到题库 2
        Long bankId2 = createBank("题库 2", true);
        ExamQuestionDO question = createJudgeQuestion(bankId2);
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");
        questionMapper.updateById(new ExamQuestionDO().setId(single.getId()).setBankId(bankId2));

        // 调用
        ExamPortalPracticeStartRespVO respVO = practiceService.startPractice(new ExamPortalPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.UNPRACTICED.getMode()).setBankId(bankId2), USER_ID_A);
        // 断言：按试题当前所在的题库排除，与题库的已练题数一致
        assertEquals(Collections.singletonList(question.getId()), respVO.getQuestionIds());
        assertEquals(1L, practiceService.getPracticedQuestionCountMap(USER_ID_A).get(bankId2));
    }

    @Test
    public void testStartPractice_favorite() {
        // 准备参数：依次收藏题库 1 的单选题、多选题，题库 2 的判断题；另收藏 1 道后续停用的试题
        Long bankId1 = single.getBankId();
        Long bankId2 = createBank("题库 2", true);
        ExamQuestionDO question = createJudgeQuestion(bankId2);
        ExamQuestionDO disabledQuestion = createJudgeQuestion(bankId1);
        for (ExamQuestionDO item : Arrays.asList(single, multiple, question, disabledQuestion)) {
            userQuestionService.updateFavorite(item.getId(), true, USER_ID_A);
        }
        LocalDateTime now = LocalDateTime.now().withNano(0);
        updateFavoriteTime(single, now.minusMinutes(3));
        updateFavoriteTime(multiple, now.minusMinutes(2));
        updateFavoriteTime(question, now.minusMinutes(1));
        disableQuestion(disabledQuestion);
        ExamPortalPracticeStartReqVO reqVO = new ExamPortalPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.FAVORITE.getMode());

        // 调用，并断言：全部收藏，最近收藏的在前，不返回题库名
        ExamPortalPracticeStartRespVO respVO = practiceService.startPractice(reqVO, USER_ID_A);
        assertEquals(Arrays.asList(question.getId(), multiple.getId(), single.getId()), respVO.getQuestionIds());
        assertNull(respVO.getBankName());

        // 调用，并断言：题库关闭刷题后，仍可以按题库练习本人收藏的试题
        bankMapper.updateById(new ExamBankDO().setId(bankId1).setPracticeEnabled(false));
        respVO = practiceService.startPractice(reqVO.setBankId(bankId1), USER_ID_A);
        assertEquals(Arrays.asList(multiple.getId(), single.getId()), respVO.getQuestionIds());
        assertEquals("题库", respVO.getBankName());
        assertEquals(single.getId(), practiceService.getPracticeQuestion(single.getId(),
                ExamPracticeModeEnum.FAVORITE.getMode(), USER_ID_A).getId());
        assertEquals(ExamAnswerResultEnum.RIGHT.getResult(),
                answer(ExamPracticeModeEnum.FAVORITE, newGroupUuid(), single, "A").getResult());

        // 调用，并断言异常：没有收藏的用户，不能开始，也不会返回题库名
        assertServiceException(() -> practiceService.startPractice(reqVO, USER_ID_B), PRACTICE_QUESTION_EMPTY);
    }

    @Test
    public void testFavoritePractice_notFavorite() {
        // 准备参数：多选题答错后在题本中，但没有收藏；填空题收藏后取消；单选题不在题本中
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), multiple, "C");
        userQuestionService.updateFavorite(blank.getId(), true, USER_ID_A);
        userQuestionService.updateFavorite(blank.getId(), false, USER_ID_A);

        // 调用，并断言异常：伪造收藏模式，不能取题、作答
        for (ExamQuestionDO question : Arrays.asList(single, multiple, blank)) {
            assertServiceException(() -> practiceService.getPracticeQuestion(question.getId(),
                    ExamPracticeModeEnum.FAVORITE.getMode(), USER_ID_A), PRACTICE_QUESTION_NOT_ACCESSIBLE);
            assertServiceException(() -> answer(ExamPracticeModeEnum.FAVORITE, newGroupUuid(), question, "A"),
                    PRACTICE_QUESTION_NOT_ACCESSIBLE);
        }
        // 断言：没有新增刷题记录
        assertEquals(1L, practiceRecordMapper.selectCount());
    }

    @Test
    public void testFavoritePractice_answerNotVisible() {
        // 准备参数：考试中答错填空题并收藏，之后考试答案改为不可见
        Long examinationId = createExam(false, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        userQuestionService.updateFavorite(blank.getId(), true, USER_ID_A);
        examMapper.updateById(new ExamExaminationDO().setId(examinationId)
                .setStandardAnswerVisibleType(ExamStandardAnswerVisibleTypeEnum.NEVER.getType()));

        // 调用，并断言：连续答错 2 次，都不返回答案与解析，且保留考试来源
        for (int i = 0; i < 2; i++) {
            ExamPortalPracticeAnswerRespVO respVO = answer(ExamPracticeModeEnum.FAVORITE, newGroupUuid(), blank, "错误", "错误");
            assertEquals(ExamAnswerResultEnum.WRONG.getResult(), respVO.getResult());
            assertNull(respVO.getStandardAnswer());
            assertNull(respVO.getAnalysis());
        }
        assertEquals(ExamWrongSourceTypeEnum.EXAM.getType(), getUserQuestion(blank).getLastWrongSourceType());
        assertEquals(answerId, getUserQuestion(blank).getLastWrongSourceId());
    }

    @Test
    public void testFavoritePractice_wrong() {
        // 准备参数：只收藏，没有答错过
        userQuestionService.updateFavorite(single.getId(), true, USER_ID_A);

        // 调用
        ExamPortalPracticeAnswerRespVO respVO = answer(ExamPracticeModeEnum.FAVORITE, newGroupUuid(), single, "B");
        // 断言：进入错题本，来源为刷题；收藏不受影响
        assertTrue(respVO.getWrong());
        assertEquals(Collections.singletonList("A"), respVO.getStandardAnswer().getValues());
        assertEquals(ExamWrongSourceTypeEnum.PRACTICE.getType(), getUserQuestion(single).getLastWrongSourceType());
        assertTrue(getUserQuestion(single).getFavorite());
    }

    @Test
    public void testRecitePractice() {
        // 准备参数：已顺序练习第 1 题
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");
        Integer reciteMode = ExamPracticeModeEnum.RECITE.getMode();
        ExamPortalPracticeStartReqVO reqVO = new ExamPortalPracticeStartReqVO().setMode(reciteMode).setBankId(single.getBankId());

        // 调用，并断言：返回全部启用的试题，从第 1 题开始
        ExamPortalPracticeStartRespVO startRespVO = practiceService.startPractice(reqVO, USER_ID_A);
        assertEquals(Arrays.asList(single.getId(), multiple.getId(), blank.getId(), essay.getId()), startRespVO.getQuestionIds());
        assertEquals(0, startRespVO.getStartIndex());

        // 调用，并断言：返回答案、判分规则与解析
        ExamPortalPracticeQuestionRespVO questionRespVO = practiceService.getPracticeQuestion(multiple.getId(), reciteMode, USER_ID_A);
        assertEquals(Arrays.asList("A", "B"), questionRespVO.getStandardAnswer().getValues());
        assertEquals(ExamPartialScoreModeEnum.HALF.getMode(), questionRespVO.getScoreRule().getPartialScoreMode());
        assertEquals("机密解析", questionRespVO.getAnalysis());

        // 调用，并断言异常：不能作答
        assertServiceException(() -> answer(ExamPracticeModeEnum.RECITE, newGroupUuid(), multiple, "C"),
                PRACTICE_RECITE_ANSWER_NOT_ALLOWED);
        // 断言：不写入刷题记录与错题本
        assertEquals(1L, practiceRecordMapper.selectCount());
        assertEquals(0L, userQuestionMapper.selectCount());

        // 调用，并断言异常：题库关闭刷题后，不能开始，也不能获取答案
        bankMapper.updateById(new ExamBankDO().setId(single.getBankId()).setPracticeEnabled(false));
        assertServiceException(() -> practiceService.startPractice(reqVO, USER_ID_A), PRACTICE_BANK_NOT_OPEN);
        assertServiceException(() -> practiceService.getPracticeQuestion(multiple.getId(), reciteMode, USER_ID_A),
                PRACTICE_BANK_NOT_OPEN);
    }

    @Test
    public void testSelfJudgePractice() {
        // 准备参数
        String groupUuid = newGroupUuid();
        assertEquals(ExamAnswerResultEnum.NONE.getResult(),
                answer(ExamPracticeModeEnum.ORDER, groupUuid, essay, "我的作答").getResult());
        assertNull(getUserQuestion(essay));
        ExamPortalPracticeSelfJudgeReqVO reqVO = new ExamPortalPracticeSelfJudgeReqVO().setGroupUuid(groupUuid)
                .setQuestionId(essay.getId()).setRight(false);

        // 调用，并断言异常：不能自评其他人的记录
        assertServiceException(() -> practiceService.selfJudgePractice(reqVO, USER_ID_B), PRACTICE_RECORD_NOT_EXISTS);

        // 调用，并断言：自评答错，进入错题本
        practiceService.selfJudgePractice(reqVO, USER_ID_A);
        assertTrue(getUserQuestion(essay).getWrong());

        // 调用，并断言异常：不能重复自评
        assertServiceException(() -> practiceService.selfJudgePractice(reqVO.setRight(true), USER_ID_A),
                PRACTICE_RECORD_NOT_EXISTS);
    }

    @Test
    public void testGetPracticeCountMap() {
        // 准备参数：单选题答对 2 次，多选题答错 1 次
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");
        answer(ExamPracticeModeEnum.RANDOM, newGroupUuid(), single, "A");
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), multiple, "C");

        // 调用
        Map<Long, Long> practicedCountMap = practiceService.getPracticedQuestionCountMap(USER_ID_A);
        Map<Integer, Long> resultCountMap = practiceService.getPracticeResultCountMap(USER_ID_A).get(single.getBankId());
        // 断言：练习过的试题数按试题去重，判分结果按次数统计
        assertEquals(2L, practicedCountMap.get(single.getBankId()));
        assertEquals(2L, resultCountMap.get(ExamAnswerResultEnum.RIGHT.getResult()));
        assertEquals(1L, resultCountMap.get(ExamAnswerResultEnum.WRONG.getResult()));
        assertEquals(1L, userQuestionService.getWrongCountMapByBankId(USER_ID_A).get(single.getBankId()));

        // 调用，并断言：其他人没有刷题记录
        assertTrue(practiceService.getPracticedQuestionCountMap(USER_ID_B).isEmpty());
        assertTrue(practiceService.getPracticeResultCountMap(USER_ID_B).isEmpty());
    }

    @Test
    public void testGetPracticeUserCountMap() {
        // 准备参数：题库 1 有 2 人刷题，其中 A 刷 2 次；题库 2 只有 A 刷题；题库 3 没有人刷题
        Long bankId1 = single.getBankId();
        Long bankId2 = createBank("题库 2", true);
        Long bankId3 = createBank("题库 3", true);
        ExamQuestionDO question = createQuestion(bankId2, ExamQuestionTypeEnum.JUDGE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("TRUE")), new ExamQuestionDO.ScoreRule());
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "B");
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), question, "TRUE");
        practiceService.answerPractice(new ExamPortalPracticeAnswerReqVO().setGroupUuid(newGroupUuid())
                .setMode(ExamPracticeModeEnum.ORDER.getMode()).setQuestionId(single.getId())
                .setUserAnswer(Collections.singletonList("A")), USER_ID_B);

        // 调用，并断言：只统计指定的题库，同一用户只计 1 人
        assertEquals(Collections.singletonMap(bankId1, 2L),
                practiceService.getPracticeUserCountMapByBankIds(Arrays.asList(bankId1, bankId3)));
        assertTrue(practiceService.getPracticeUserCountMapByBankIds(Collections.emptyList()).isEmpty());

        // 调用，并断言：统计全部题库
        Map<Long, Long> countMap = practiceService.getPracticeUserCountMap();
        assertEquals(2, countMap.size());
        assertEquals(2L, countMap.get(bankId1));
        assertEquals(1L, countMap.get(bankId2));
    }

    @Test
    public void testGetUserQuestionPage() {
        // 准备参数：单选题只收藏，多选题只答错，填空题既收藏又答错
        userQuestionService.updateFavorite(single.getId(), true, USER_ID_A);
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), multiple, "C");
        userQuestionService.updateFavorite(blank.getId(), true, USER_ID_A);
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), blank, "错误", "错误");
        assertEquals(3L, userQuestionMapper.selectCount());

        // 调用，并断言：按错题、收藏、题干关键字筛选
        assertEquals(2L, getUserQuestionTotal(new ExamPortalUserQuestionPageReqVO().setWrong(true)));
        assertEquals(2L, getUserQuestionTotal(new ExamPortalUserQuestionPageReqVO().setFavorite(true)));
        assertEquals(1L, getUserQuestionTotal(new ExamPortalUserQuestionPageReqVO().setWrong(true).setFavorite(true)));
        assertEquals(1L, getUserQuestionTotal(new ExamPortalUserQuestionPageReqVO().setFavorite(true).setKeyword("单选")));
        assertEquals(0L, getUserQuestionTotal(new ExamPortalUserQuestionPageReqVO().setFavorite(true).setKeyword("不存在")));

        // 调用，并断言：移出错题本，不影响收藏
        userQuestionService.removeWrongQuestion(blank.getId(), USER_ID_A);
        assertFalse(getUserQuestion(blank).getWrong());
        assertTrue(getUserQuestion(blank).getFavorite());

        // 调用，并断言：取消收藏，不影响错题
        userQuestionService.updateFavorite(multiple.getId(), true, USER_ID_A);
        userQuestionService.updateFavorite(multiple.getId(), false, USER_ID_A);
        assertTrue(getUserQuestion(multiple).getWrong());
        assertFalse(getUserQuestion(multiple).getFavorite());
    }

    @Test
    public void testCreateWrongQuestionListByAnswer() {
        // 准备参数：填空题部分正确
        Long examinationId = createExam(false, exam -> {});
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        assertTrue(getUserQuestion(blank).getWrong());
        assertNull(getUserQuestion(single));
        assertEquals(1, getUserQuestion(blank).getWrongCount());

        // 调用，并断言：改分后移出；之后又在其它地方答错时，不移出
        userQuestionService.removeWrongQuestionByAnswer(USER_ID_A, blank.getId(), answerId);
        assertFalse(getUserQuestion(blank).getWrong());
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), blank, "错误", "错误");
        userQuestionService.removeWrongQuestionByAnswer(USER_ID_A, blank.getId(), answerId);
        assertTrue(getUserQuestion(blank).getWrong());
    }

    @Test
    public void testCreateWrongQuestionListByAnswer_answerNotVisible() {
        // 准备参数：答案不可见的考试
        Long examinationId = createExam(false, exam -> exam.setStandardAnswerVisibleType(ExamStandardAnswerVisibleTypeEnum.NEVER.getType()));

        // 调用
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言：不进入错题本，避免通过错题重练获取答案
        assertEquals(0L, userQuestionMapper.selectCount());
    }

    @Test
    public void testWrongPractice_disabledQuestion() {
        // 准备参数：答错后，试题被停用
        ExamQuestionDO question = createQuestion(single.getBankId(), ExamQuestionTypeEnum.JUDGE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("TRUE")), new ExamQuestionDO.ScoreRule());
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), question, "FALSE");
        questionMapper.updateById(new ExamQuestionDO().setId(question.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言：仅停用、未删除的试题，仍然可以重练，且计入错题数
        assertEquals(Collections.singletonList(question.getId()),
                userQuestionService.getWrongQuestionIdList(null, USER_ID_A));
        assertEquals(1L, userQuestionService.getWrongCountMapByBankId(USER_ID_A).get(single.getBankId()));

        // 调用，并断言：已删除的试题，不能重练，且错题计数为 0
        questionMapper.deleteById(question.getId());
        assertTrue(userQuestionService.getWrongQuestionIdList(null, USER_ID_A).isEmpty());
        assertEquals(0L, userQuestionService.getWrongCountMapByBankId(USER_ID_A)
                .getOrDefault(single.getBankId(), 0L));
    }

    @Test
    public void testSelfJudgePractice_emptyEssay() {
        // 调用：简答题不作答，直接看答案
        ExamPortalPracticeAnswerRespVO respVO = answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), essay);
        // 断言：进入待自评
        assertEquals(ExamAnswerResultEnum.NONE.getResult(), respVO.getResult());
    }

    @Test
    public void testUpdateFavorite_questionDeleted() {
        // 准备参数：收藏后，试题被删除
        ExamQuestionDO question = createQuestion(single.getBankId(), ExamQuestionTypeEnum.JUDGE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("TRUE")), new ExamQuestionDO.ScoreRule());
        userQuestionService.updateFavorite(question.getId(), true, USER_ID_A);
        questionMapper.deleteById(question.getId());

        // 调用：仍然允许取消收藏
        userQuestionService.updateFavorite(question.getId(), false, USER_ID_A);
        // 断言
        assertFalse(getUserQuestion(question).getFavorite());
    }

    private Long getUserQuestionTotal(ExamPortalUserQuestionPageReqVO pageReqVO) {
        return userQuestionService.getUserQuestionPage(pageReqVO, USER_ID_A).getTotal();
    }

    private ExamUserQuestionDO getUserQuestion(ExamQuestionDO question) {
        return userQuestionService.getUserQuestion(question.getId(), USER_ID_A);
    }

    private ExamPortalPracticeAnswerRespVO answer(ExamPracticeModeEnum mode, String groupUuid, ExamQuestionDO question,
                                            String... userAnswer) {
        return practiceService.answerPractice(new ExamPortalPracticeAnswerReqVO().setGroupUuid(groupUuid)
                .setMode(mode.getMode()).setQuestionId(question.getId()).setUserAnswer(Arrays.asList(userAnswer)), USER_ID_A);
    }

    private ExamQuestionDO createJudgeQuestion(Long bankId) {
        return createQuestion(bankId, ExamQuestionTypeEnum.JUDGE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("TRUE")), new ExamQuestionDO.ScoreRule());
    }

    private void disableQuestion(ExamQuestionDO question) {
        questionMapper.updateById(new ExamQuestionDO().setId(question.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
    }

    private void updateFavoriteTime(ExamQuestionDO question, LocalDateTime favoriteTime) {
        userQuestionMapper.updateFavoriteById(getUserQuestion(question).getId(), true, favoriteTime);
    }

    private String newGroupUuid() {
        return IdUtil.fastSimpleUUID();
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
