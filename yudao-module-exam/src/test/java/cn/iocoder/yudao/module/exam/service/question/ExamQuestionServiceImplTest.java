package cn.iocoder.yudao.module.exam.service.question;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionAiAnalysisReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionAiGenerateReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportItemRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionTextImportReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionUpdateBankReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.category.ExamCategoryMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamUserQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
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
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Flux;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ExamQuestionServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration({TransactionAutoConfiguration.class, // 开启事务，使 @Transactional 与 TransactionTemplate 生效
        MybatisPlusJoinAutoConfiguration.class}) // 支持联表查询；需要在 MyBatis Plus 之后加载，所以不放在 @Import 中
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamQuestionServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;
    private static final Long MARKER_USER_ID = 201L;
    private static final Long ADMIN_USER_ID = 1L;
    private static final String USER_IP = "127.0.0.1";
    /**
     * 等待 AI 流式结果的超时时间
     */
    private static final Duration AI_TIMEOUT = Duration.ofSeconds(5);

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamBankMapper bankMapper;
    @Resource
    private ExamQuestionMapper questionMapper;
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

    /**
     * 合法的文本：单选题的选项包含尖括号，判断题使用中文答案
     */
    private static final String TEXT = "1. [单选] 泛型列表是\nA. List<String>\nB. Map<K, V>\n答案：A\n\n"
            + "2. [判断] 电气火灾可以直接用水扑救\n答案：错";

    @Resource
    private ExamQuestionServiceImpl questionService;

    @Resource
    private ExamCategoryMapper categoryMapper;
    @Resource
    private ExamUserQuestionMapper userQuestionMapper;

    @Resource
    private GenericApplicationContext applicationContext;

    /**
     * 当前用例注册的对话模型 Bean 名称
     */
    private final List<String> chatModelBeanNames = new ArrayList<>();

    @AfterEach
    public void tearDown() {
        chatModelBeanNames.forEach(applicationContext::removeBeanDefinition);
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
    public void testCreateQuestion_success() {
        // 准备参数
        Long bankId = createBank("新增题库", false);
        Long knowledgeId = createKnowledge("灭火器材", 0L, CommonStatusEnum.ENABLE.getStatus());
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(bankId).setKnowledgeId(knowledgeId);

        // 调用
        Long questionId = questionService.createQuestion(reqVO);
        // 断言
        ExamQuestionDO question = questionMapper.selectById(questionId);
        assertNotNull(question);
        assertEquals(bankId, question.getBankId());
        assertEquals(knowledgeId, question.getKnowledgeId());
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), question.getType());
        assertEquals("119", question.getOptions().get(1).getContent());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testCreateQuestion_blankWeights() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = buildBlankReqVO(blank.getBankId(), new BigDecimal("1.5"), new BigDecimal("3"));
        reqVO.getScoreRule().setBlankContain(true);

        // 调用
        Long questionId = questionService.createQuestion(reqVO);
        // 断言：包含匹配、每空权重随判分规则存储
        ExamQuestionDO.ScoreRule scoreRule = questionMapper.selectById(questionId).getScoreRule();
        assertTrue(scoreRule.getBlankContain());
        assertEquals(2, scoreRule.getBlankWeights().size());
        assertEquals(0, new BigDecimal("1.5").compareTo(scoreRule.getBlankWeights().get(0)));
        assertEquals(0, new BigDecimal("3").compareTo(scoreRule.getBlankWeights().get(1)));
    }

    @Test
    public void testCreateQuestion_blankWeightsInvalid() {
        // 调用，并断言异常：数量与空位不一致
        assertServiceException(() -> questionService.createQuestion(
                        buildBlankReqVO(blank.getBankId(), new BigDecimal("1"))),
                QUESTION_INVALID, "每空权重有 1 个，空位有 2 个，数量必须一致");

        // 调用，并断言异常：只填写了一部分
        assertServiceException(() -> questionService.createQuestion(
                        buildBlankReqVO(blank.getBankId(), new BigDecimal("1"), null)),
                QUESTION_INVALID, "每空权重必须全部填写，且大于 0、不超过 1000，最多 2 位小数");
    }

    @Test
    public void testUpdateQuestion_keywordWeights() {
        // 准备参数：关键词包含中文竖线
        ExamQuestionSaveReqVO reqVO = new ExamQuestionSaveReqVO().setId(essay.getId()).setBankId(essay.getBankId())
                .setStem("简述触电急救").setStandardAnswer(new ExamQuestionDO.StandardAnswer().setText("先断电")
                        .setKeywords(Arrays.asList("断电｜切断电源", "120")))
                .setScoreRule(new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true)
                        .setKeywordWeights(Arrays.asList(new BigDecimal("2"), new BigDecimal("1"))));

        // 调用
        questionService.updateQuestion(reqVO);
        // 断言
        ExamQuestionDO question = questionMapper.selectById(essay.getId());
        assertEquals(Arrays.asList("断电|切断电源", "120"), question.getStandardAnswer().getKeywords());
        assertEquals(2, question.getScoreRule().getKeywordWeights().size());
        assertEquals(0, new BigDecimal("2").compareTo(question.getScoreRule().getKeywordWeights().get(0)));
    }

    @Test
    public void testSubmitAnswer_blankWeights() {
        // mock 数据：填空题的权重为 1、3，考生只答对第 1 空
        blank.setScoreRule(new ExamQuestionDO.ScoreRule().setBlankWeights(
                Arrays.asList(new BigDecimal("1"), new BigDecimal("3"))));
        questionMapper.updateById(new ExamQuestionDO().setId(blank.getId()).setScoreRule(blank.getScoreRule()));
        Long examinationId = createExam(false, reqVO -> {
        });

        // 调用
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        // 断言：试卷分值为 4 分，按权重得 1 分
        ExamAnswerQuestionDO answerQuestion = getAnswerQuestion(answerId, blank);
        assertEquals(ExamAnswerResultEnum.PARTIAL.getResult(), answerQuestion.getResult());
        assertEquals(0, BigDecimal.ONE.compareTo(answerQuestion.getFinalScore()));
    }

    @Test
    public void testCreateQuestion_mediaConfig() {
        // 准备参数：地址的首尾有空白
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setMediaConfig(new ExamQuestionDO.MediaConfig()
                .setAudioUrl(" https://www.iocoder.cn/listen.mp3 ").setAudioPlayLimit(2).setVideoUrl("/video.mp4"));

        // 调用
        Long questionId = questionService.createQuestion(reqVO);
        // 断言：去掉空白后存储
        ExamQuestionDO.MediaConfig mediaConfig = questionMapper.selectById(questionId).getMediaConfig();
        assertEquals("https://www.iocoder.cn/listen.mp3", mediaConfig.getAudioUrl());
        assertEquals(2, mediaConfig.getAudioPlayLimit());
        assertEquals("/video.mp4", mediaConfig.getVideoUrl());
    }

    @Test
    public void testCreateQuestion_mediaConfigInvalid() {
        // 准备参数：音频地址的协议、播放上限都不正确
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setMediaConfig(new ExamQuestionDO.MediaConfig()
                .setAudioUrl("javascript:alert(1)").setAudioPlayLimit(21));

        // 调用，并断言异常
        assertServiceException(() -> questionService.createQuestion(reqVO), QUESTION_INVALID,
                "题干音频地址必须以 http://、https:// 或 / 开头；听力限播次数必须在 1 到 20 之间");
    }

    @Test
    public void testUpdateQuestion_clearMediaConfig() {
        // mock 数据：配置了音频与视频的试题
        Long questionId = questionService.createQuestion(buildSingleReqVO(single.getBankId())
                .setMediaConfig(new ExamQuestionDO.MediaConfig().setAudioUrl("/listen.mp3").setAudioPlayLimit(2)
                        .setVideoUrl("/video.mp4")));

        // 调用：只删除音频
        questionService.updateQuestion(buildSingleReqVO(single.getBankId()).setId(questionId)
                .setMediaConfig(new ExamQuestionDO.MediaConfig().setAudioUrl("").setAudioPlayLimit(2)
                        .setVideoUrl("/video.mp4")));
        // 断言：播放上限随音频一起清空，视频保留
        ExamQuestionDO.MediaConfig mediaConfig = questionMapper.selectById(questionId).getMediaConfig();
        assertNull(mediaConfig.getAudioUrl());
        assertNull(mediaConfig.getAudioPlayLimit());
        assertEquals("/video.mp4", mediaConfig.getVideoUrl());

        // 调用：音频、视频都删除
        questionService.updateQuestion(buildSingleReqVO(single.getBankId()).setId(questionId).setMediaConfig(null));
        // 断言：不残留旧的地址
        assertEquals(new ExamQuestionDO.MediaConfig(), questionMapper.selectById(questionId).getMediaConfig());
    }

    @Test
    public void testCreateQuestion_bankDisabled() {
        // mock 数据
        Long bankId = createDisabledBank("停用题库");

        // 调用，并断言异常
        assertServiceException(() -> questionService.createQuestion(buildSingleReqVO(bankId)),
                BANK_DISABLED, "停用题库");
    }

    @Test
    public void testCreateQuestion_knowledgeDisabled() {
        // mock 数据
        Long knowledgeId = createKnowledge("停用知识点", 0L, CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> questionService.createQuestion(
                buildSingleReqVO(single.getBankId()).setKnowledgeId(knowledgeId)), CATEGORY_DISABLED, "停用知识点");
    }

    @Test
    public void testUpdateQuestion_success() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setId(single.getId())
                .setStem("修改后的题干").setDifficulty(ExamQuestionDifficultyEnum.HARD.getDifficulty());

        // 调用
        questionService.updateQuestion(reqVO);
        // 断言
        ExamQuestionDO question = questionMapper.selectById(single.getId());
        assertEquals("修改后的题干", question.getStem());
        assertEquals(ExamQuestionDifficultyEnum.HARD.getDifficulty(), question.getDifficulty());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testUpdateQuestion_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> questionService.updateQuestion(
                buildSingleReqVO(single.getBankId()).setId(-1L)), QUESTION_NOT_EXISTS);
    }

    @Test
    public void testUpdateQuestion_bankDisabledWithoutChange() {
        // mock 数据：试题所在的题库被停用
        Long bankId = createBank("原题库", false);
        Long questionId = questionService.createQuestion(buildSingleReqVO(bankId));
        bankMapper.updateById(new ExamBankDO().setId(bankId).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：题库没有变化，仍然拒绝
        assertServiceException(() -> questionService.updateQuestion(buildSingleReqVO(bankId).setId(questionId)),
                BANK_DISABLED, "原题库");
    }

    @Test
    public void testUpdateQuestion_knowledgeDisabledWithoutChange() {
        // mock 数据：试题关联的知识点被停用
        Long knowledgeId = createKnowledge("原知识点", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long questionId = questionService.createQuestion(buildSingleReqVO(single.getBankId()).setKnowledgeId(knowledgeId));
        categoryMapper.updateById(new ExamCategoryDO().setId(knowledgeId).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：知识点没有变化，仍然拒绝
        assertServiceException(() -> questionService.updateQuestion(buildSingleReqVO(single.getBankId())
                .setId(questionId).setKnowledgeId(knowledgeId)), CATEGORY_DISABLED, "原知识点");
    }

    @Test
    public void testUpdateQuestion_clearAnalysis() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setId(single.getId()).setAnalysis(null);

        // 调用
        questionService.updateQuestion(reqVO);
        // 断言
        assertEquals("", questionMapper.selectById(single.getId()).getAnalysis());
    }

    @Test
    public void testUpdateQuestion_lockType() {
        // 准备参数：传入其它题型
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setId(single.getId())
                .setType(ExamQuestionTypeEnum.JUDGE.getType());

        // 调用
        questionService.updateQuestion(reqVO);
        // 断言：沿用原题型，选项、答案按单选题保存
        ExamQuestionDO question = questionMapper.selectById(single.getId());
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), question.getType());
        assertEquals(2, question.getOptions().size());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testUpdateQuestion_changeBank() {
        // mock 数据：用户刷过该题
        Long bankId = createBank("目标题库", false);
        ExamUserQuestionDO userQuestion = createUserQuestion(USER_ID_A, single, true);

        // 调用
        questionService.updateQuestion(buildSingleReqVO(bankId).setId(single.getId()));
        // 断言：试题与用户刷题记录的题库同步变更
        assertEquals(bankId, questionMapper.selectById(single.getId()).getBankId());
        ExamUserQuestionDO dbUserQuestion = userQuestionMapper.selectById(userQuestion.getId());
        assertEquals(bankId, dbUserQuestion.getBankId());
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), dbUserQuestion.getQuestionType());
    }

    @Test
    public void testUpdateQuestionStatusList() {
        // 调用
        questionService.updateQuestionStatusList(Arrays.asList(single.getId(), multiple.getId()),
                CommonStatusEnum.DISABLE.getStatus());
        // 断言
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), questionMapper.selectById(single.getId()).getStatus());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), questionMapper.selectById(multiple.getId()).getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), questionMapper.selectById(blank.getId()).getStatus());
    }

    @Test
    public void testUpdateQuestionBankList_success() {
        // mock 数据
        Long bankId = createBank("移动目标题库", false);
        ExamUserQuestionDO userQuestion = createUserQuestion(USER_ID_A, single, true);
        // 准备参数
        ExamQuestionUpdateBankReqVO reqVO = new ExamQuestionUpdateBankReqVO();
        reqVO.setIds(Arrays.asList(single.getId(), multiple.getId()));
        reqVO.setBankId(bankId);

        // 调用
        questionService.updateQuestionBankList(reqVO);
        // 断言
        assertEquals(bankId, questionMapper.selectById(single.getId()).getBankId());
        assertEquals(bankId, questionMapper.selectById(multiple.getId()).getBankId());
        assertEquals(single.getBankId(), questionMapper.selectById(blank.getId()).getBankId());
        assertEquals(bankId, userQuestionMapper.selectById(userQuestion.getId()).getBankId());
    }

    @Test
    public void testUpdateQuestionBankList_bankDisabled() {
        // mock 数据
        Long bankId = createDisabledBank("停用目标题库");
        // 准备参数
        ExamQuestionUpdateBankReqVO reqVO = new ExamQuestionUpdateBankReqVO();
        reqVO.setIds(Collections.singletonList(single.getId()));
        reqVO.setBankId(bankId);

        // 调用，并断言异常
        assertServiceException(() -> questionService.updateQuestionBankList(reqVO), BANK_DISABLED, "停用目标题库");
        // 断言
        assertEquals(single.getBankId(), questionMapper.selectById(single.getId()).getBankId());
    }

    @Test
    public void testDeleteQuestion_success() {
        // 调用
        questionService.deleteQuestion(essay.getId());
        // 断言
        assertNull(questionMapper.selectById(essay.getId()));
    }

    @Test
    public void testDeleteQuestion_usedByPaper() {
        // mock 数据：试卷使用了单选题
        createPaper(false);

        // 调用，并断言异常
        assertServiceException(() -> questionService.deleteQuestion(single.getId()), QUESTION_USED_BY_PAPER, 1L);
        // 断言
        assertNotNull(questionMapper.selectById(single.getId()));
    }

    @Test
    public void testGetQuestionPage_knowledge() {
        // mock 数据：父知识点下有子知识点，另有一个无关的知识点
        Long bankId = createBank("分页题库", false);
        Long parentId = createKnowledge("父知识点", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long childId = createKnowledge("子知识点", parentId, CommonStatusEnum.ENABLE.getStatus());
        Long otherId = createKnowledge("其它知识点", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long parentQuestionId = questionService.createQuestion(buildSingleReqVO(bankId).setKnowledgeId(parentId));
        Long childQuestionId = questionService.createQuestion(buildSingleReqVO(bankId).setKnowledgeId(childId));
        Long otherQuestionId = questionService.createQuestion(buildSingleReqVO(bankId).setKnowledgeId(otherId));
        Long noneQuestionId = questionService.createQuestion(buildSingleReqVO(bankId));

        // 调用：按父知识点查询，包含它的下级
        ExamQuestionPageReqVO reqVO = new ExamQuestionPageReqVO();
        reqVO.setBankId(bankId);
        reqVO.setKnowledgeId(parentId);
        PageResult<ExamQuestionDO> pageResult = questionService.getQuestionPage(reqVO);
        // 断言
        assertEquals(2, pageResult.getTotal());
        assertEquals(new HashSet<>(Arrays.asList(parentQuestionId, childQuestionId)),
                convertSet(pageResult.getList(), ExamQuestionDO::getId));

        // 调用：知识点为 0，表示不限
        reqVO.setKnowledgeId(ExamQuestionDO.KNOWLEDGE_ID_NONE);
        pageResult = questionService.getQuestionPage(reqVO);
        // 断言
        assertEquals(4, pageResult.getTotal());
        assertEquals(new HashSet<>(Arrays.asList(parentQuestionId, childQuestionId, otherQuestionId, noneQuestionId)),
                convertSet(pageResult.getList(), ExamQuestionDO::getId));
    }

    @Test
    public void testUpdateQuestionStatusList_statusInvalid() {
        // 调用，并断言异常：状态不在枚举中
        assertServiceException(() -> questionService.updateQuestionStatusList(
                Collections.singletonList(single.getId()), 9), QUESTION_INVALID, "状态不正确");
        // 断言：状态没有变化
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), questionMapper.selectById(single.getId()).getStatus());
    }

    @Test
    public void testGetQuestionUseCount() {
        // mock 数据：单选题被 1 份试卷使用，考生 A 作答正确；考生 B 的错题本中有该题
        Long examinationId = createExam(false, reqVO -> {
        });
        submitAnswer(examinationId, USER_ID_A, false);
        createUserQuestion(USER_ID_B, single, true);

        // 调用，并断言：引用试卷数、判分结果数、答错人数，用于 Controller 拼装试题统计
        assertEquals(1L, paperService.getPaperCountByQuestionId(single.getId()));
        assertEquals(Collections.singletonMap(ExamAnswerResultEnum.RIGHT.getResult(), 1L),
                answerService.getAnswerQuestionResultCountMapByQuestionId(single.getId()));
        assertEquals(1L, userQuestionService.getWrongUserCountByQuestionId(single.getId()));
    }

    @Test
    public void testParseQuestionText_invalidRowDoesNotPolluteDuplicateCount() {
        // 准备参数：第 1 题缺答案（有错），第 2 题同题干但合法
        Long bankId = createBank("导入题库", false);
        String text = "1. [单选] 同题干测试\nA. 甲\nB. 乙\n\n2. [单选] 同题干测试\nA. 甲\nB. 乙\n答案：A";

        // 调用
        ExamQuestionImportRespVO respVO = questionService.parseQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(text).setSkipDuplicate(true));
        // 断言
        assertEquals(2, respVO.getItems().size());
        assertEquals(1, respVO.getErrorCount());
        assertEquals(1, respVO.getValidCount());
        assertEquals(0, respVO.getDuplicateCount());
        assertFalse(respVO.getItems().get(1).getDuplicate());
    }

    @Test
    public void testParseQuestionText_duplicateKnowledgeName() {
        // mock 数据：两个大类下各有一个同名知识点
        Long bankId = createBank("重名知识点题库", false);
        Long parentId1 = createKnowledge("大类一", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long parentId2 = createKnowledge("大类二", 0L, CommonStatusEnum.ENABLE.getStatus());
        createKnowledge("安全", parentId1, CommonStatusEnum.ENABLE.getStatus());
        createKnowledge("安全", parentId2, CommonStatusEnum.ENABLE.getStatus());
        // 准备参数
        String text = "1. [判断] 必须戴安全帽\n答案：正确\n知识点：安全";

        // 调用
        ExamQuestionImportRespVO respVO = questionService.parseQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(text));
        // 断言
        assertEquals(1, respVO.getErrorCount());
        assertTrue(respVO.getItems().get(0).getErrors().stream().anyMatch(msg -> msg.contains("重名")));
    }

    @Test
    public void testParseQuestionText_bankDisabled() {
        // mock 数据
        Long bankId = createDisabledBank("停用导入题库");

        // 调用，并断言异常
        assertServiceException(() -> questionService.parseQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT)), BANK_DISABLED, "停用导入题库");
    }

    @Test
    public void testImportQuestionText_success() {
        // 准备参数
        Long bankId = createBank("文本落库题库", false);

        // 调用
        ExamQuestionImportRespVO respVO = questionService.importQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT));
        // 断言：预检通过的试题真正落库，选项保留纯文本
        assertEquals(2, respVO.getImportCount());
        List<ExamQuestionDO> questions = questionMapper.selectList(ExamQuestionDO::getBankId, bankId);
        assertEquals(2, questions.size());
        ExamQuestionDO question = findByType(questions, ExamQuestionTypeEnum.SINGLE);
        assertEquals("List<String>", question.getOptions().get(0).getContent());
        assertEquals(Collections.singletonList("A"), question.getStandardAnswer().getValues());
        assertEquals(ExamQuestionTypeEnum.JUDGE.getType(), findByType(questions, ExamQuestionTypeEnum.JUDGE).getType());
    }

    @Test
    public void testImportQuestionText_skipDuplicate() {
        // mock 数据：题库中已有相同的试题
        Long bankId = createBank("查重题库", false);
        questionService.importQuestionText(new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT));

        // 调用：跳过疑似重复
        ExamQuestionImportRespVO skipRespVO = questionService.importQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT).setSkipDuplicate(true));
        // 断言
        assertEquals(2, skipRespVO.getDuplicateCount());
        assertEquals(0, skipRespVO.getImportCount());
        assertEquals(2L, questionMapper.selectCountByBankId(bankId));

        // 调用：不跳过疑似重复
        ExamQuestionImportRespVO importRespVO = questionService.importQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT).setSkipDuplicate(false));
        // 断言
        assertEquals(2, importRespVO.getImportCount());
        assertEquals(4L, questionMapper.selectCountByBankId(bankId));
    }

    @Test
    public void testParseExcelRow_allowAttachment() {
        // 准备参数
        ExamQuestionImportExcelVO yesRow = new ExamQuestionImportExcelVO().setType("简答题")
                .setStem("简述要求").setAnswer("按规范执行").setAllowAttachment("是");
        ExamQuestionImportExcelVO noRow = new ExamQuestionImportExcelVO().setType("简答题")
                .setStem("简述要求").setAnswer("按规范执行").setAllowAttachment("否");
        ExamQuestionImportExcelVO badRow = new ExamQuestionImportExcelVO().setType("简答题")
                .setStem("简述要求").setAnswer("按规范执行").setAllowAttachment("随便");

        // 调用
        ExamQuestionImportItemRespVO yesItem = questionService.parseExcelRow(yesRow);
        ExamQuestionImportItemRespVO noItem = questionService.parseExcelRow(noRow);
        ExamQuestionImportItemRespVO badItem = questionService.parseExcelRow(badRow);
        // 断言
        assertTrue(yesItem.getErrors().isEmpty());
        assertTrue(Boolean.TRUE.equals(yesItem.getQuestion().getAllowAttachment()));
        assertTrue(noItem.getErrors().isEmpty());
        assertFalse(Boolean.TRUE.equals(noItem.getQuestion().getAllowAttachment()));
        assertFalse(badItem.getErrors().isEmpty());
    }

    @Test
    public void testParseQuestionExcel_scoreRule() throws IOException {
        // 准备参数：填空题包含匹配，简答题关键词包含同义词
        List<ExamQuestionImportExcelVO> rows = readExcelRows(
                buildExcelRow("填空题", "燃烧需要____", null, null, "氧气|助燃物").setScoreRule("无序；包含匹配"),
                buildExcelRow("简答题", "简述触电急救", null, null, "先断电").setScoreRule("关键词:断电|切断电源｜拉闸,施救"));

        // 调用
        ExamQuestionImportRespVO respVO = questionService.parseQuestionExcel(blank.getBankId(), rows);
        // 断言
        assertEquals(2, respVO.getValidCount(), respVO.toString());
        ExamQuestionSaveReqVO blankQuestion = respVO.getItems().get(0).getQuestion();
        assertTrue(blankQuestion.getScoreRule().getBlankContain());
        assertFalse(blankQuestion.getScoreRule().getBlankOrdered());
        ExamQuestionSaveReqVO essayQuestion = respVO.getItems().get(1).getQuestion();
        assertEquals(Arrays.asList("断电|切断电源|拉闸", "施救"), essayQuestion.getStandardAnswer().getKeywords());
        assertTrue(essayQuestion.getScoreRule().getKeywordAutoScore());
    }

    @Test
    public void testParseQuestionExcel() throws IOException {
        // 准备参数：第 1 行合法，第 2 行缺少答案
        Long bankId = createBank("Excel 预检题库", false);
        List<ExamQuestionImportExcelVO> rows = readExcelRows(
                buildExcelRow("单选题", "a < 10 成立的是", "a < 10", "a > 10", "A"),
                buildExcelRow("单选题", "缺少答案的试题", "甲", "乙", null));

        // 调用
        ExamQuestionImportRespVO respVO = questionService.parseQuestionExcel(bankId, rows);
        // 断言：只预检，不落库
        assertEquals(2, respVO.getItems().size());
        assertEquals(1, respVO.getValidCount());
        assertEquals(1, respVO.getErrorCount());
        assertEquals(3, respVO.getItems().get(1).getStartLine());
        assertEquals("a < 10", respVO.getItems().get(0).getQuestion().getOptions().get(0).getContent());
        assertEquals(0L, questionMapper.selectCountByBankId(bankId));
    }

    @Test
    public void testParseQuestionExcel_bankDisabled() throws IOException {
        // mock 数据
        Long bankId = createDisabledBank("停用 Excel 题库");
        // 准备参数
        List<ExamQuestionImportExcelVO> rows = readExcelRows(buildExcelRow("单选题", "题干", "甲", "乙", "A"));

        // 调用，并断言异常
        assertServiceException(() -> questionService.parseQuestionExcel(bankId, rows),
                BANK_DISABLED, "停用 Excel 题库");
    }

    @Test
    public void testParseQuestionExcel_empty() {
        // mock 数据
        Long bankId = createBank("空 Excel 题库", false);

        // 调用，并断言异常
        assertServiceException(() -> questionService.parseQuestionExcel(bankId, Collections.emptyList()),
                QUESTION_IMPORT_EMPTY);
    }

    @Test
    public void testParseQuestionExcel_exceed() {
        // mock 数据
        Long bankId = createBank("超限 Excel 题库", false);
        // 准备参数：比上限多 1 行
        List<ExamQuestionImportExcelVO> rows = new ArrayList<>();
        for (int i = 0; i <= ExamQuestionDO.EXCEL_IMPORT_MAX_COUNT; i++) {
            rows.add(buildExcelRow("单选题", "题干" + i, "甲", "乙", "A"));
        }

        // 调用，并断言异常
        assertServiceException(() -> questionService.parseQuestionExcel(bankId, rows),
                QUESTION_IMPORT_EXCEED, ExamQuestionDO.EXCEL_IMPORT_MAX_COUNT);
    }

    @Test
    public void testImportQuestionExcel() throws IOException {
        // 准备参数：第 1 行合法，第 2 行缺少答案
        Long bankId = createBank("Excel 导入题库", false);
        List<ExamQuestionImportExcelVO> rows = readExcelRows(
                buildExcelRow("单选题", "泛型列表是", "List<String>", "Map<K, V>", "A"),
                buildExcelRow("单选题", "缺少答案的试题", "甲", "乙", null));

        // 调用
        ExamQuestionImportRespVO respVO = questionService.importQuestionExcel(bankId, rows, true);
        // 断言：只导入预检通过的行，选项保留纯文本
        assertEquals(1, respVO.getImportCount());
        assertEquals(1, respVO.getErrorCount());
        List<ExamQuestionDO> questions = questionMapper.selectList(ExamQuestionDO::getBankId, bankId);
        assertEquals(1, questions.size());
        assertEquals("List<String>", questions.get(0).getOptions().get(0).getContent());
        assertEquals("Map<K, V>", questions.get(0).getOptions().get(1).getContent());
    }

    @Test
    public void testIsAiEnabled_notConfigured() {
        // 调用，并断言：容器中没有 ChatModel 时，应用正常启动且不可用
        assertFalse(questionService.isAiEnabled());
    }

    @Test
    public void testIsAiEnabled_configured() {
        // mock 数据
        registerChatModel("chatModel", mock(ChatModel.class), false);

        // 调用，并断言
        assertTrue(questionService.isAiEnabled());
    }

    @Test
    public void testStreamAiGenerateQuestions_notConfigured() {
        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateQuestions(buildAiGenerateReqVO())
                .collectList().block(AI_TIMEOUT);
        // 断言：返回 1 个错误事件，不抛出异常
        assertAiError(results, EXAM_AI_NOT_CONFIGURED);
    }

    @Test
    public void testStreamAiGenerateAnalysis_notConfigured() {
        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateAnalysis(buildAiAnalysisReqVO())
                .collectList().block(AI_TIMEOUT);
        // 断言：返回 1 个错误事件，不抛出异常
        assertAiError(results, EXAM_AI_NOT_CONFIGURED);
    }

    @Test
    public void testStreamAiGenerateQuestions_multipleChatModels() {
        // mock 数据：两个模型都没有 @Primary，getIfAvailable 在这种情况下会抛出异常
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("第一个")));
        registerChatModel("chatModel1", chatModel, false);
        registerChatModel("chatModel2", mock(ChatModel.class), false);

        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateQuestions(buildAiGenerateReqVO())
                .collectList().block(AI_TIMEOUT);
        // 断言：使用第一个模型
        assertTrue(questionService.isAiEnabled());
        assertEquals(Collections.singletonList("第一个"), convertList(results, CommonResult::getCheckedData));
    }

    @Test
    public void testStreamAiGenerateQuestions_primaryChatModel() {
        // mock 数据：第二个模型为 @Primary
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("首选")));
        registerChatModel("chatModel1", mock(ChatModel.class), false);
        registerChatModel("chatModel2", chatModel, true);

        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateQuestions(buildAiGenerateReqVO())
                .collectList().block(AI_TIMEOUT);
        // 断言：优先使用 @Primary 的模型
        assertEquals(Collections.singletonList("首选"), convertList(results, CommonResult::getCheckedData));
    }

    @Test
    public void testStreamAiGenerateQuestions_success() {
        // mock 数据：逐字返回示例，换行会单独成块；并穿插没有结果、文本为 null、文本为空的块
        List<ChatResponse> chunks = new ArrayList<>();
        chunks.add(new ChatResponse(Collections.emptyList()));
        chunks.add(buildChunk(null));
        String[] texts = ExamQuestionServiceImpl.AI_GENERATE_EXAMPLE.split("");
        for (String text : texts) {
            chunks.add(buildChunk(text));
            chunks.add(buildChunk(""));
        }
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.fromIterable(chunks));
        registerChatModel("chatModel", chatModel, false);
        // 准备参数
        ExamQuestionAiGenerateReqVO reqVO = buildAiGenerateReqVO().setType(ExamQuestionTypeEnum.SINGLE.getType())
                .setDifficulty(ExamQuestionDifficultyEnum.HARD.getDifficulty()).setRequirement("结合办公场景");

        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateQuestions(reqVO)
                .collectList().block(AI_TIMEOUT);
        // 断言：只过滤空文本，换行原样保留
        assertEquals(Arrays.asList(texts), convertList(results, CommonResult::getCheckedData));
        // 断言：提示词包含格式要求与出题要求
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        String systemPrompt = promptCaptor.getValue().getSystemMessage().getText();
        assertTrue(systemPrompt.endsWith(ExamQuestionServiceImpl.AI_GENERATE_EXAMPLE));
        assertEquals("出题主题或背景材料：消防安全\n题型：全部为单选题\n难度：全部为困难\n题数：5 道\n额外要求：结合办公场景",
                promptCaptor.getValue().getUserMessage().getText());
    }

    @Test
    public void testStreamAiGenerateQuestions_importText() {
        // mock 数据：逐字返回示例
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.fromIterable(convertList(
                Arrays.asList(ExamQuestionServiceImpl.AI_GENERATE_EXAMPLE.split("")), this::buildChunk)));
        registerChatModel("chatModel", chatModel, false);
        Long bankId = createBank("AI 出题题库", false);

        // 调用：拼接增量文本，再按极速录题导入
        List<CommonResult<String>> results = questionService.streamAiGenerateQuestions(buildAiGenerateReqVO())
                .collectList().block(AI_TIMEOUT);
        String text = String.join("", convertList(results, CommonResult::getCheckedData));
        ExamQuestionImportRespVO respVO = questionService.importQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(text).setSkipDuplicate(true));
        // 断言：5 种题型全部无错误地导入
        assertEquals(0, respVO.getErrorCount());
        assertEquals(5, respVO.getImportCount());
        List<ExamQuestionDO> questions = questionMapper.selectList(ExamQuestionDO::getBankId, bankId);
        assertEquals(5, questions.size());
        questions.forEach(question -> assertFalse(question.getAnalysis().isEmpty()));
        ExamQuestionDO singleQuestion = findByType(questions, ExamQuestionTypeEnum.SINGLE);
        assertEquals("我国的火警电话是？", singleQuestion.getStem());
        assertEquals(4, singleQuestion.getOptions().size());
        assertEquals(Collections.singletonList("B"), singleQuestion.getStandardAnswer().getValues());
        assertEquals(ExamQuestionDifficultyEnum.EASY.getDifficulty(), singleQuestion.getDifficulty());
        assertEquals(0, new BigDecimal("2").compareTo(singleQuestion.getDefaultScore()));
        assertEquals(Arrays.asList("A", "B", "C"),
                findByType(questions, ExamQuestionTypeEnum.MULTIPLE).getStandardAnswer().getValues());
        assertEquals(Collections.singletonList(ExamQuestionUtils.JUDGE_FALSE),
                findByType(questions, ExamQuestionTypeEnum.JUDGE).getStandardAnswer().getValues());
        assertEquals(Arrays.asList(Arrays.asList("助燃物", "氧化剂"), Arrays.asList("引火源", "点火源")),
                findByType(questions, ExamQuestionTypeEnum.BLANK).getStandardAnswer().getBlanks());
        ExamQuestionDO essayQuestion = findByType(questions, ExamQuestionTypeEnum.ESSAY);
        assertEquals("先报警，再扑救初期火灾，最后组织疏散。", essayQuestion.getStandardAnswer().getText());
        assertEquals(Arrays.asList("报警|拨打 119", "扑救|灭火", "疏散|撤离"),
                essayQuestion.getStandardAnswer().getKeywords());
    }

    @Test
    public void testStreamAiGenerateQuestions_error() {
        // mock 数据：返回部分文本后，模型调用异常
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.concat(Flux.just(buildChunk("1. ")), Flux.error(new IllegalStateException("upstream-error"))));
        registerChatModel("chatModel", chatModel, false);

        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateQuestions(buildAiGenerateReqVO())
                .collectList().block(AI_TIMEOUT);
        // 断言：保留已生成的文本，最后返回错误事件，且不暴露异常信息
        assertEquals(2, results.size());
        assertEquals("1. ", results.get(0).getCheckedData());
        assertAiError(results.subList(1, 2), EXAM_AI_GENERATE_FAILED);
    }

    @Test
    public void testStreamAiGenerateAnalysis_success() {
        // mock 数据
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(buildChunk("火警电话"), buildChunk(""), buildChunk("\n"), buildChunk("为 119")));
        registerChatModel("chatModel", chatModel, false);

        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateAnalysis(buildAiAnalysisReqVO())
                .collectList().block(AI_TIMEOUT);
        // 断言
        assertEquals(Arrays.asList("火警电话", "\n", "为 119"), convertList(results, CommonResult::getCheckedData));
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        assertEquals("题型：单选题\n题干：火警电话是？\n选项：\nA. 110\nB. 119\n标准答案：B",
                promptCaptor.getValue().getUserMessage().getText());
    }

    @Test
    public void testStreamAiGenerateAnalysis_syncError() {
        // mock 数据：模型在返回 Flux 之前就抛出异常
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.stream(any(Prompt.class))).thenThrow(new UnsupportedOperationException("streaming is not supported"));
        registerChatModel("chatModel", chatModel, false);
        // 准备参数：没有选项与标准答案
        ExamQuestionAiAnalysisReqVO reqVO = buildAiAnalysisReqVO().setType(ExamQuestionTypeEnum.JUDGE.getType())
                .setOptions(null).setStandardAnswerText(null);

        // 调用
        List<CommonResult<String>> results = questionService.streamAiGenerateAnalysis(reqVO)
                .collectList().block(AI_TIMEOUT);
        // 断言
        assertAiError(results, EXAM_AI_GENERATE_FAILED);
    }

    /**
     * 向容器注册对话模型，用例结束后由 {@link #tearDown()} 移除
     */
    private void registerChatModel(String beanName, ChatModel chatModel, boolean primary) {
        BeanDefinitionBuilder builder = BeanDefinitionBuilder.genericBeanDefinition(ChatModel.class, () -> chatModel);
        builder.setPrimary(primary);
        applicationContext.registerBeanDefinition(beanName, builder.getBeanDefinition());
        chatModelBeanNames.add(beanName);
    }

    private ChatResponse buildChunk(String text) {
        return new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage(text))));
    }

    private ExamQuestionAiGenerateReqVO buildAiGenerateReqVO() {
        return new ExamQuestionAiGenerateReqVO().setTopic("消防安全").setCount(5);
    }

    private ExamQuestionAiAnalysisReqVO buildAiAnalysisReqVO() {
        return new ExamQuestionAiAnalysisReqVO().setType(ExamQuestionTypeEnum.SINGLE.getType()).setStem("火警电话是？")
                .setOptions(Arrays.asList(new ExamQuestionDO.Option("A", "110"), new ExamQuestionDO.Option("B", "119")))
                .setStandardAnswerText("B");
    }

    private void assertAiError(List<CommonResult<String>> results, ErrorCode errorCode) {
        assertEquals(1, results.size());
        assertEquals(errorCode.getCode(), results.get(0).getCode());
        assertEquals(errorCode.getMsg(), results.get(0).getMsg());
        assertNull(results.get(0).getData());
    }

    private ExamQuestionSaveReqVO buildSingleReqVO(Long bankId) {
        return new ExamQuestionSaveReqVO().setBankId(bankId).setKnowledgeId(ExamQuestionDO.KNOWLEDGE_ID_NONE)
                .setType(ExamQuestionTypeEnum.SINGLE.getType())
                .setDifficulty(ExamQuestionDifficultyEnum.MEDIUM.getDifficulty()).setStem("火警电话是？")
                .setOptions(Arrays.asList(new ExamQuestionDO.Option("A", "110"), new ExamQuestionDO.Option("B", "119")))
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("B")))
                .setAnalysis("火警电话为 119").setDefaultScore(new BigDecimal("2"))
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private ExamQuestionSaveReqVO buildBlankReqVO(Long bankId, BigDecimal... weights) {
        return new ExamQuestionSaveReqVO().setBankId(bankId).setType(ExamQuestionTypeEnum.BLANK.getType())
                .setStem("燃烧需要____和____").setStandardAnswer(new ExamQuestionDO.StandardAnswer().setBlanks(
                        Arrays.asList(Collections.singletonList("可燃物"), Collections.singletonList("助燃物"))))
                .setScoreRule(new ExamQuestionDO.ScoreRule().setBlankWeights(Arrays.asList(weights)));
    }

    private Long createDisabledBank(String name) {
        Long bankId = createBank(name, false);
        bankMapper.updateById(new ExamBankDO().setId(bankId).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        return bankId;
    }

    private Long createKnowledge(String name, Long parentId, Integer status) {
        ExamCategoryDO category = new ExamCategoryDO().setType(ExamCategoryTypeEnum.KNOWLEDGE.getType())
                .setParentId(parentId).setName(name).setSort(1).setStatus(status);
        categoryMapper.insert(category);
        return category.getId();
    }

    private ExamUserQuestionDO createUserQuestion(Long userId, ExamQuestionDO question, boolean wrong) {
        ExamUserQuestionDO userQuestion = new ExamUserQuestionDO().setUserId(userId).setQuestionId(question.getId())
                .setBankId(question.getBankId()).setQuestionType(question.getType()).setWrong(wrong)
                .setWrongCount(wrong ? 1 : 0).setRightStreak(0).setFavorite(false);
        userQuestionMapper.insert(userQuestion);
        return userQuestion;
    }

    private ExamQuestionDO findByType(List<ExamQuestionDO> questions, ExamQuestionTypeEnum type) {
        return questions.stream().filter(question -> type.getType().equals(question.getType())).findFirst()
                .orElseThrow(() -> new AssertionError("缺少题型 " + type.getName()));
    }

    private ExamQuestionImportExcelVO buildExcelRow(String type, String stem, String optionA, String optionB,
                                                    String answer) {
        return new ExamQuestionImportExcelVO().setType(type).setStem(stem).setOptionA(optionA).setOptionB(optionB)
                .setAnswer(answer).setDefaultScore("2");
    }

    /**
     * 写出 Excel 再按 Controller 的方式读回，覆盖 Excel 中特殊字符的读写
     */
    private List<ExamQuestionImportExcelVO> readExcelRows(ExamQuestionImportExcelVO... rows) throws IOException {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            FesodSheet.write(output, ExamQuestionImportExcelVO.class).sheet("试题列表").doWrite(Arrays.asList(rows));
            MockMultipartFile file = new MockMultipartFile("file", "试题.xlsx", null, output.toByteArray());
            return ExcelUtils.read(file, ExamQuestionImportExcelVO.class, ExamQuestionDO.EXCEL_IMPORT_MAX_COUNT + 1);
        }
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
