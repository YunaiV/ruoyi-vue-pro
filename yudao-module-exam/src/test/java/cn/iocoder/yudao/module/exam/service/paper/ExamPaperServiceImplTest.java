package cn.iocoder.yudao.module.exam.service.paper;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperPreviewRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperRuleStockReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperRuleStockRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperRuleDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperRuleMapper;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO.RULE_ID_FIXED;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link ExamPaperServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(ExamPaperServiceImpl.class)
public class ExamPaperServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ExamPaperServiceImpl paperService;

    @Resource
    private ExamPaperMapper paperMapper;
    @Resource
    private ExamPaperRuleMapper paperRuleMapper;
    @Resource
    private ExamPaperQuestionMapper paperQuestionMapper;

    @MockitoBean
    private ExamCategoryService categoryService;
    @MockitoBean
    private ExamBankService bankService;
    @MockitoBean
    private ExamQuestionService questionService;
    @MockitoBean
    private ExamExaminationService examService;

    /**
     * 模拟的题库与试题；按编号存储，修改后 mock 的 Service 返回最新内容
     */
    private final Map<Long, ExamBankDO> bankMap = new HashMap<>();
    private final Map<Long, ExamQuestionDO> questionMap = new HashMap<>();
    private long idSequence;

    /**
     * 固定题库中的单选、多选、简答各 1 题
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO essay;

    @BeforeEach
    public void setUp() {
        // mock 方法：题库、试题
        when(bankService.getBankMap(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return convertMap(filterList(bankMap.values(), bank -> ids.contains(bank.getId())), ExamBankDO::getId);
        });
        when(questionService.getQuestionList(anyCollection())).thenAnswer(
                invocation -> getQuestionList(invocation.getArgument(0)));
        when(questionService.getQuestionMap(anyCollection())).thenAnswer(
                invocation -> convertMap(getQuestionList(invocation.getArgument(0)), ExamQuestionDO::getId));
        when(questionService.getEnableQuestionIdListByRule(any(), any(), any(), any())).thenAnswer(invocation -> {
            Long bankId = invocation.getArgument(0);
            Integer type = invocation.getArgument(1);
            return convertList(filterList(questionMap.values(), question -> question.getBankId().equals(bankId)
                    && question.getType().equals(type)
                    && CommonStatusEnum.isEnable(question.getStatus())), ExamQuestionDO::getId);
        });

        // mock 数据：试题
        Long bankId = createBank();
        single = createQuestion(bankId, ExamQuestionTypeEnum.SINGLE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")), new ExamQuestionDO.ScoreRule());
        multiple = createQuestion(bankId, ExamQuestionTypeEnum.MULTIPLE,
                new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList("A", "B")),
                new ExamQuestionDO.ScoreRule().setPartialScoreMode(ExamPartialScoreModeEnum.HALF.getMode()));
        essay = createQuestion(bankId, ExamQuestionTypeEnum.ESSAY,
                new ExamQuestionDO.StandardAnswer().setText("参考答案"), new ExamQuestionDO.ScoreRule());
    }

    @Test
    public void testCreatePaper_categoryNone() {
        // 准备参数：不选分类
        ExamPaperSaveReqVO reqVO = new ExamPaperSaveReqVO().setName("安全试卷").setSuggestMinutes(60);

        // 调用
        Long paperId = paperService.createPaper(reqVO);
        // 断言：未分类，且为草稿
        ExamPaperDO paper = paperMapper.selectById(paperId);
        assertEquals(ExamPaperDO.CATEGORY_ID_NONE, paper.getCategoryId());
        assertEquals(ExamPaperStatusEnum.DRAFT.getStatus(), paper.getStatus());
        assertEquals(ExamPaperModeEnum.FIXED.getMode(), paper.getMode());
    }

    @Test
    public void testUpdatePaper_notDraft() {
        // mock 数据：已发布的试卷
        Long paperId = createFixedPaper();
        // 准备参数
        ExamPaperSaveReqVO reqVO = new ExamPaperSaveReqVO().setId(paperId).setName("新名称").setSuggestMinutes(60);

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaper(reqVO), PAPER_NOT_DRAFT);
    }

    @Test
    public void testUpdatePaper_clearRemark() {
        // mock 数据：设置了备注的草稿
        Long paperId = createDraftPaper();
        paperService.updatePaper(new ExamPaperSaveReqVO().setId(paperId).setName("试卷")
                .setSuggestMinutes(60).setRemark("备注"));
        assertEquals("备注", paperMapper.selectById(paperId).getRemark());

        // 调用：清空备注
        paperService.updatePaper(new ExamPaperSaveReqVO().setId(paperId).setName("试卷").setSuggestMinutes(90));
        // 断言
        ExamPaperDO paper = paperMapper.selectById(paperId);
        assertEquals(90, paper.getSuggestMinutes());
        assertNull(paper.getRemark());
    }

    @Test
    public void testUpdatePaperCompose_rebuild() {
        // mock 数据：组卷 1 次
        Long paperId = createDraftPaper();
        paperService.updatePaperCompose(buildFixedComposeReqVO(paperId, Arrays.asList(single, multiple)));

        // 调用：再次组卷，只保留单选题
        paperService.updatePaperCompose(buildFixedComposeReqVO(paperId, Collections.singletonList(single)));
        // 断言：旧的试题被逻辑删除后重建，汇总信息重新计算
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectListByPaperIdAndRuleId(paperId, RULE_ID_FIXED);
        assertEquals(Collections.singletonList(single.getId()), convertList(questions, ExamPaperQuestionDO::getQuestionId));
        ExamPaperDO paper = paperMapper.selectById(paperId);
        assertEquals(1, paper.getQuestionCount());
        assertEquals(0, new BigDecimal("2").compareTo(paper.getTotalScore()));
    }

    @Test
    public void testUpdatePaperCompose_notDraft() {
        // mock 数据：已发布的试卷
        Long paperId = createFixedPaper();

        // 调用，并断言异常：发布后不能修改，也不能再次发布
        assertServiceException(() -> paperService.updatePaperCompose(
                buildFixedComposeReqVO(paperId, Collections.singletonList(single))), PAPER_NOT_DRAFT);
        assertServiceException(() -> paperService.publishPaper(paperId), PAPER_NOT_DRAFT);
    }

    @Test
    public void testUpdatePaperCompose_bankDisabled() {
        // mock 数据：停用的题库
        Long bankId = createBank();
        bankMap.get(bankId).setStatus(CommonStatusEnum.DISABLE.getStatus());
        Long paperId = createDraftPaper();

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaperCompose(buildRandomComposeReqVO(paperId, bankId, 1)),
                PAPER_QUESTION_INVALID, "抽题规则关联的题库不存在或已停用");
    }

    @Test
    public void testUpdatePaperCompose_partialScoreModeInvalid() {
        // 准备参数：覆写多选题的漏选判分方式为非法值
        Long paperId = createDraftPaper();
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, Collections.singletonList(multiple));
        reqVO.getQuestions().get(0).setScoreRule(new ExamQuestionDO.ScoreRule().setPartialScoreMode(99));

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaperCompose(reqVO), PAPER_QUESTION_INVALID,
                "漏选判分方式不正确");
    }

    @Test
    public void testUpdatePaperCompose_keywordAutoScoreWithoutKeywords() {
        // 准备参数：原题没有关键词，覆写为开启关键词初评
        Long paperId = createDraftPaper();
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, Collections.singletonList(essay));
        reqVO.getQuestions().get(0).setScoreRule(new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true));

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaperCompose(reqVO), PAPER_QUESTION_INVALID,
                "开启关键词初评时，至少填写 1 个关键词");
    }

    @Test
    public void testUpdatePaperCompose_normalizeScoreRule() {
        // 准备参数：覆写单选题的判分规则，带上不适用的字段
        Long paperId = createDraftPaper();
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, Collections.singletonList(single));
        reqVO.getQuestions().get(0).setScoreRule(new ExamQuestionDO.ScoreRule().setPartialScoreMode(99)
                .setKeywordAutoScore(true));

        // 调用
        paperService.updatePaperCompose(reqVO);
        // 断言：不适用的字段被清空
        ExamQuestionDO.ScoreRule scoreRule = paperService.getPaperCompose(paperId).getQuestions().get(0).getScoreRule();
        assertNull(scoreRule.getPartialScoreMode());
        assertNull(scoreRule.getKeywordAutoScore());
    }

    @Test
    public void testPublishPaper_freezeFixedSnapshot() {
        // mock 数据：发布固定卷，单选题配置了听力音频
        single.setMediaConfig(new ExamQuestionDO.MediaConfig().setAudioUrl("/listen.mp3").setAudioPlayLimit(2));
        Long paperId = createFixedPaper();
        ExamPaperDO paper = paperMapper.selectById(paperId);
        assertEquals(ExamPaperStatusEnum.PUBLISHED.getStatus(), paper.getStatus());
        assertNotNull(paper.getPublishTime());
        assertEquals(2, paper.getQuestionCount());
        assertEquals(0, new BigDecimal("6").compareTo(paper.getTotalScore()));

        // 调用：发布后修改、停用原题
        single.setStem("修改后的题干").setMediaConfig(null).setStatus(CommonStatusEnum.DISABLE.getStatus());
        List<ExamPaperQuestionDO> questions = paperService.drawPaperQuestionList(paper, 7L);
        // 断言：使用冻结的快照
        assertEquals(2, questions.size());
        assertEquals("单选题____和____", questions.get(0).getSnapshot().getStem());
        assertEquals("/listen.mp3", questions.get(0).getSnapshot().getMediaConfig().getAudioUrl());
        assertEquals(2, questions.get(0).getSnapshot().getMediaConfig().getAudioPlayLimit());
    }

    @Test
    public void testPublishPaper_typeChanged() {
        // mock 数据：覆写多选题的判分规则后，原题改为单选题
        Long paperId = createDraftPaper();
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, Collections.singletonList(multiple));
        reqVO.getQuestions().get(0).setScoreRule(new ExamQuestionDO.ScoreRule()
                .setPartialScoreMode(ExamPartialScoreModeEnum.NONE.getMode()));
        paperService.updatePaperCompose(reqVO);
        multiple.setType(ExamQuestionTypeEnum.SINGLE.getType()).setScoreRule(new ExamQuestionDO.ScoreRule());

        // 调用，并断言异常
        assertServiceException(() -> paperService.publishPaper(paperId), PAPER_QUESTION_INVALID,
                "第 1 道固定试题的题型已变更，请重新组卷");
    }

    @Test
    public void testPublishPaper_scoreRuleInvalid() {
        // mock 数据：覆写填空题的每空权重后，原题删除了 1 个空位
        ExamQuestionDO blank = createQuestion(single.getBankId(), ExamQuestionTypeEnum.BLANK,
                new ExamQuestionDO.StandardAnswer().setBlanks(
                        Arrays.asList(Collections.singletonList("甲"), Collections.singletonList("乙"))),
                new ExamQuestionDO.ScoreRule());
        Long paperId = createDraftPaper();
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, Collections.singletonList(blank));
        reqVO.getQuestions().get(0).setScoreRule(new ExamQuestionDO.ScoreRule()
                .setBlankWeights(Arrays.asList(new BigDecimal("1"), new BigDecimal("2"))));
        paperService.updatePaperCompose(reqVO);
        blank.getStandardAnswer().setBlanks(Collections.singletonList(Collections.singletonList("甲")));

        // 调用，并断言异常
        assertServiceException(() -> paperService.publishPaper(paperId), PAPER_QUESTION_INVALID,
                "第 1 道固定试题的判分规则已失效，请重新设置：每空权重有 2 个，空位有 1 个，数量必须一致");
    }

    @Test
    public void testPublishPaper_randomDrawLive() {
        // mock 数据：题池 10 题，随机抽 4 题
        Long bankId = createBank();
        List<ExamQuestionDO> questions = createSingleList(bankId, 10);
        Long paperId = createDraftPaper();
        paperService.updatePaperCompose(buildRandomComposeReqVO(paperId, bankId, 4));

        // 调用
        paperService.publishPaper(paperId);
        // 断言：只校验题量，不写入随机候选题
        ExamPaperDO paper = paperMapper.selectById(paperId);
        assertEquals(4, paper.getQuestionCount());
        assertEquals(0, new BigDecimal("8").compareTo(paper.getTotalScore()));
        assertTrue(paperQuestionMapper.selectList(ExamPaperQuestionDO::getPaperId, paperId).isEmpty());
        // 断言：开考时从题库实时抽题，相同种子的结果相同
        List<Long> drawIds = drawIds(paper);
        assertEquals(4, convertSet(drawIds).size());
        assertEquals(drawIds, drawIds(paper));
        ExamPaperRuleDO rule = paperRuleMapper.selectListByPaperId(paperId).get(0);
        paperService.drawPaperQuestionList(paper, 7L).forEach(question -> {
            assertEquals(rule.getId(), question.getRuleId());
            assertEquals(0, new BigDecimal("2").compareTo(question.getScore()));
            assertNotNull(question.getSnapshot());
        });

        // 调用：停用抽中的 1 题
        questionMap.get(drawIds.get(0)).setStatus(CommonStatusEnum.DISABLE.getStatus());
        // 断言：不再抽到停用的试题
        assertFalse(drawIds(paper).contains(drawIds.get(0)));
        assertEquals(10, questions.size());
    }

    @Test
    public void testPublishPaper_ruleNotEnough() {
        // mock 数据：题池 3 题，随机抽 4 题
        Long bankId = createBank();
        createSingleList(bankId, 3);
        Long paperId = createDraftPaper();
        paperService.updatePaperCompose(buildRandomComposeReqVO(paperId, bankId, 4));

        // 调用，并断言异常
        assertServiceException(() -> paperService.publishPaper(paperId), PAPER_RULE_NOT_ENOUGH,
                "第 1 条规则还差 1 题");
        // 断言：仍为草稿
        assertEquals(ExamPaperStatusEnum.DRAFT.getStatus(), paperMapper.selectById(paperId).getStatus());
    }

    @Test
    public void testDrawPaperQuestionList_ruleNotEnoughAfterPublish() {
        // mock 数据：发布后，题池中的试题被停用
        Long bankId = createBank();
        List<ExamQuestionDO> questions = createSingleList(bankId, 2);
        Long paperId = createDraftPaper();
        paperService.updatePaperCompose(buildRandomComposeReqVO(paperId, bankId, 2));
        paperService.publishPaper(paperId);
        questions.get(0).setStatus(CommonStatusEnum.DISABLE.getStatus());
        ExamPaperDO paper = paperMapper.selectById(paperId);

        // 调用，并断言异常
        assertServiceException(() -> paperService.drawPaperQuestionList(paper, 7L), PAPER_RULE_NOT_ENOUGH,
                "请调整抽题规则或补充试题");
    }

    @Test
    public void testDeletePaper_usedByExam() {
        // mock 数据
        Long paperId = createFixedPaper();
        // mock 方法：被 1 场考试使用
        when(examService.getExamCountByPaperId(paperId)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> paperService.deletePaper(paperId), PAPER_USED_BY_EXAM, 1L);
    }

    @Test
    public void testDeletePaper_success() {
        // mock 数据：混合卷
        Long bankId = createBank();
        createSingleList(bankId, 3);
        Long paperId = createDraftPaper();
        ExamPaperComposeSaveReqVO reqVO = buildRandomComposeReqVO(paperId, bankId, 2);
        reqVO.getSections().add(new ExamPaperComposeSaveReqVO.Section().setKey("s1").setTitle("固定大题")
                .setMode(ExamPaperModeEnum.FIXED.getMode()));
        reqVO.setQuestions(Collections.singletonList(buildPaperQuestion(single, "2")));
        paperService.updatePaperCompose(reqVO);

        // 调用
        paperService.deletePaper(paperId);
        // 断言：试卷、规则、试题均被删除
        assertNull(paperMapper.selectById(paperId));
        assertTrue(paperRuleMapper.selectListByPaperId(paperId).isEmpty());
        assertTrue(paperQuestionMapper.selectListByPaperIdAndRuleId(paperId, RULE_ID_FIXED).isEmpty());
    }

    @Test
    public void testGetPaperPreview_withAnswer() {
        // mock 数据：单选题配置了题干视频
        single.setMediaConfig(new ExamQuestionDO.MediaConfig().setVideoUrl("/video.mp4"));
        Long paperId = createFixedPaper();

        // 调用
        ExamPaperPreviewRespVO respVO = paperService.getPaperPreview(paperId);
        // 断言：包含答案与解析，由前端按需隐藏
        assertEquals("试卷", respVO.getName());
        List<ExamPaperPreviewRespVO.Question> questions = respVO.getSections().get(0).getQuestions();
        assertEquals(2, questions.size());
        assertEquals(1, questions.get(0).getSort());
        assertEquals("/video.mp4", questions.get(0).getMediaConfig().getVideoUrl());
        questions.forEach(question -> {
            assertNotNull(question.getStandardAnswer());
            assertEquals("机密解析", question.getAnalysis());
        });
    }

    @Test
    public void testCopyPaper() {
        // mock 数据：已发布的试卷
        Long paperId = createFixedPaper();

        // 调用
        Long newPaperId = paperService.copyPaper(paperId);
        // 断言：新试卷为草稿，复制固定试题但不复制快照
        assertNotEquals(paperId, newPaperId);
        ExamPaperDO newPaper = paperMapper.selectById(newPaperId);
        assertEquals("试卷 - 副本", newPaper.getName());
        assertEquals(ExamPaperStatusEnum.DRAFT.getStatus(), newPaper.getStatus());
        List<ExamPaperQuestionDO> questions = paperQuestionMapper.selectListByPaperIdAndRuleId(newPaperId, RULE_ID_FIXED);
        assertEquals(Arrays.asList(single.getId(), multiple.getId()),
                convertList(questions, ExamPaperQuestionDO::getQuestionId));
        questions.forEach(question -> assertNull(question.getSnapshot()));
    }

    @Test
    public void testUpdatePaperStatus_draft() {
        // mock 数据
        Long paperId = createDraftPaper();

        // 调用，并断言异常：草稿不能停用，也不能切换为草稿
        assertServiceException(() -> paperService.updatePaperStatus(paperId,
                ExamPaperStatusEnum.DISABLED.getStatus()), PAPER_STATUS_ERROR);
        assertServiceException(() -> paperService.updatePaperStatus(paperId,
                ExamPaperStatusEnum.DRAFT.getStatus()), PAPER_STATUS_ERROR);
        // 断言：仍为草稿
        assertEquals(ExamPaperStatusEnum.DRAFT.getStatus(), paperMapper.selectById(paperId).getStatus());
    }

    @Test
    public void testUpdatePaperStatus_invalid() {
        // mock 数据
        Long paperId = createFixedPaper();

        // 调用，并断言异常：状态不在枚举中
        assertServiceException(() -> paperService.updatePaperStatus(paperId, 9), PAPER_STATUS_ERROR);
        // 断言：仍为已发布
        assertEquals(ExamPaperStatusEnum.PUBLISHED.getStatus(), paperMapper.selectById(paperId).getStatus());
    }

    @Test
    public void testUpdatePaperStatus_success() {
        // mock 数据
        Long paperId = createFixedPaper();

        // 调用：停用
        paperService.updatePaperStatus(paperId, ExamPaperStatusEnum.DISABLED.getStatus());
        // 断言
        assertEquals(ExamPaperStatusEnum.DISABLED.getStatus(), paperMapper.selectById(paperId).getStatus());

        // 调用：重新启用
        paperService.updatePaperStatus(paperId, ExamPaperStatusEnum.PUBLISHED.getStatus());
        // 断言
        assertEquals(ExamPaperStatusEnum.PUBLISHED.getStatus(), paperMapper.selectById(paperId).getStatus());
    }

    @Test
    public void testGetPaperRuleStockList() {
        // mock 数据：题池 5 题
        Long bankId = createBank();
        List<ExamQuestionDO> questions = createSingleList(bankId, 5);
        // 准备参数：抽 4 题，其中 2 题已作为固定试题
        ExamPaperRuleStockReqVO reqVO = new ExamPaperRuleStockReqVO()
                .setRules(buildRandomComposeReqVO(null, bankId, 4).getRules())
                .setQuestionIds(Arrays.asList(questions.get(0).getId(), questions.get(1).getId()));

        // 调用
        List<ExamPaperRuleStockRespVO> list = paperService.getPaperRuleStockList(reqVO);
        // 断言
        assertEquals(1, list.size());
        assertEquals(5, list.get(0).getTotalCount());
        assertEquals(3, list.get(0).getAvailableCount());
        assertFalse(list.get(0).getEnough());
    }

    @Test
    public void testGetPaperRuleStockListByPaperId() {
        // mock 数据：题池 3 题；随机抽 2 题，其中 1 题已作为固定试题
        Long bankId = createBank();
        List<ExamQuestionDO> questions = createSingleList(bankId, 3);
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("随机卷").setSuggestMinutes(60));
        ExamPaperComposeSaveReqVO reqVO = buildRandomComposeReqVO(paperId, bankId, 2);
        reqVO.getSections().add(new ExamPaperComposeSaveReqVO.Section().setKey("s1").setTitle("固定大题")
                .setMode(ExamPaperModeEnum.FIXED.getMode()));
        reqVO.setQuestions(Collections.singletonList(buildPaperQuestion(questions.get(0), "2")));
        paperService.updatePaperCompose(reqVO);

        // 调用
        List<ExamPaperRuleStockRespVO> list = paperService.getPaperRuleStockListByPaperId(paperId);
        // 断言
        assertEquals(1, list.size());
        assertEquals(3, list.get(0).getTotalCount());
        assertEquals(2, list.get(0).getAvailableCount());
        assertTrue(list.get(0).getEnough());

        // 调用，并断言：没有抽题规则
        assertTrue(paperService.getPaperRuleStockListByPaperId(createFixedPaper()).isEmpty());
    }

    @Test
    public void testGetPaperCountByQuestionId() {
        // mock 数据：2 份试卷使用单选题
        createFixedPaper();
        createFixedPaper();

        // 调用，并断言
        assertEquals(2L, paperService.getPaperCountByQuestionId(single.getId()));
        assertEquals(0L, paperService.getPaperCountByQuestionId(essay.getId()));
    }

    private List<Long> drawIds(ExamPaperDO paper) {
        return convertList(paperService.drawPaperQuestionList(paper, 7L), ExamPaperQuestionDO::getQuestionId);
    }

    private List<ExamQuestionDO> getQuestionList(Collection<Long> ids) {
        return filterList(questionMap.values(), question -> ids.contains(question.getId()));
    }

    private Long createBank() {
        ExamBankDO bank = new ExamBankDO().setId(++idSequence).setName("题库" + idSequence)
                .setPracticeEnabled(false).setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMap.put(bank.getId(), bank);
        return bank.getId();
    }

    private ExamQuestionDO createQuestion(Long bankId, ExamQuestionTypeEnum type, ExamQuestionDO.StandardAnswer answer,
                                          ExamQuestionDO.ScoreRule rule) {
        boolean choice = type == ExamQuestionTypeEnum.SINGLE || type == ExamQuestionTypeEnum.MULTIPLE;
        ExamQuestionDO question = new ExamQuestionDO().setId(++idSequence).setBankId(bankId)
                .setKnowledgeId(ExamQuestionDO.KNOWLEDGE_ID_NONE).setType(type.getType()).setDifficulty(2)
                .setStem(type.getName() + "____和____").setStandardAnswer(answer).setScoreRule(rule)
                .setOptions(choice ? Arrays.asList(new ExamQuestionDO.Option("A", "选项一"),
                        new ExamQuestionDO.Option("B", "选项二"), new ExamQuestionDO.Option("C", "选项三")) : null)
                .setAnalysis("机密解析").setAllowAttachment(false)
                .setDefaultScore(new BigDecimal("2")).setStatus(CommonStatusEnum.ENABLE.getStatus());
        questionMap.put(question.getId(), question);
        return question;
    }

    private List<ExamQuestionDO> createSingleList(Long bankId, int count) {
        List<ExamQuestionDO> questions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            questions.add(createQuestion(bankId, ExamQuestionTypeEnum.SINGLE,
                    new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")),
                    new ExamQuestionDO.ScoreRule()));
        }
        return questions;
    }

    private Long createDraftPaper() {
        return paperService.createPaper(new ExamPaperSaveReqVO().setName("试卷").setSuggestMinutes(60));
    }

    /**
     * 新增并发布固定卷：单选 2 分、多选 4 分
     */
    private Long createFixedPaper() {
        Long paperId = createDraftPaper();
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, Arrays.asList(single, multiple));
        reqVO.getQuestions().get(1).setScore(new BigDecimal("4"));
        paperService.updatePaperCompose(reqVO);
        paperService.publishPaper(paperId);
        return paperId;
    }

    private ExamPaperComposeSaveReqVO.Question buildPaperQuestion(ExamQuestionDO question, String score) {
        return new ExamPaperComposeSaveReqVO.Question().setSectionKey("s1").setQuestionId(question.getId())
                .setScore(new BigDecimal(score));
    }

    private ExamPaperComposeSaveReqVO buildFixedComposeReqVO(Long paperId, List<ExamQuestionDO> questions) {
        return new ExamPaperComposeSaveReqVO().setId(paperId)
                .setSections(new ArrayList<>(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section()
                        .setKey("s1").setTitle("固定大题").setMode(ExamPaperModeEnum.FIXED.getMode()))))
                .setRules(new ArrayList<>())
                .setQuestions(convertList(questions, question -> buildPaperQuestion(question, "2")));
    }

    private ExamPaperComposeSaveReqVO buildRandomComposeReqVO(Long paperId, Long bankId, int count) {
        return new ExamPaperComposeSaveReqVO().setId(paperId)
                .setSections(new ArrayList<>(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section()
                        .setKey("r1").setTitle("随机大题").setMode(ExamPaperModeEnum.RANDOM.getMode()))))
                .setRules(Collections.singletonList(new ExamPaperComposeSaveReqVO.Rule().setSectionKey("r1")
                        .setBankId(bankId).setQuestionType(ExamQuestionTypeEnum.SINGLE.getType())
                        .setQuestionCount(count).setScore(new BigDecimal("2"))))
                .setQuestions(new ArrayList<>());
    }

}
