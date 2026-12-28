package cn.iocoder.yudao.module.exam.service.paper;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperCopyRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperPreviewRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperRuleStockReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperRuleStockRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.category.ExamCategoryMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link ExamPaperServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamPaperServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamPaperMapper paperMapper;
    @Resource
    private ExamCategoryMapper categoryMapper;

    @Test
    public void testPublishPaper_freezeRandomPool() {
        // 准备参数：题池 10 题，随机抽 4 题
        Long bankId = createBank("随机题库", false);
        List<ExamQuestionDO> questions = createSingleList(bankId, 10);
        Long paperId = createRandomPaper(bankId, 4);
        paperService.publishPaper(paperId, 1);
        ExamPaperDO paper = paperMapper.selectById(paperId);
        assertEquals(4, paper.getQuestionCount());
        assertEquals(0, new BigDecimal("8").compareTo(paper.getTotalScore()));
        List<Long> oldIds = drawIds(paper);

        // 调用：发布后停用、删除、修改试题
        questions.forEach(question -> questionMapper.updateById(new ExamQuestionDO().setId(question.getId())
                .setStem("修改后的题干").setStatus(CommonStatusEnum.DISABLE.getStatus())));
        questionMapper.deleteById(questions.get(0).getId());
        // 断言：候选题已冻结，相同种子的抽题结果、题干都不变
        assertEquals(oldIds, drawIds(paper));
        paperService.drawPaperQuestionList(paper, 7L).forEach(
                question -> assertEquals("单选题____和____", question.getSnapshot().getStem()));
        assertEquals(4, convertSet(oldIds).size());
    }

    @Test
    public void testPublishPaper_ruleNotEnough() {
        // 准备参数
        Long bankId = createBank("随机题库", false);
        createSingleList(bankId, 3);
        Long paperId = createRandomPaper(bankId, 4);

        // 调用，并断言异常
        assertServiceException(() -> paperService.publishPaper(paperId, 1), PAPER_RULE_NOT_ENOUGH,
                "第 1 条规则还差 1 题");
        // 断言：失败后仍为草稿
        assertEquals(ExamPaperStatusEnum.DRAFT.getStatus(), paperMapper.selectById(paperId).getStatus());
    }

    @Test
    public void testUpdatePaperCompose_versionConflict() {
        // 准备参数
        Long bankId = createBank("随机题库", false);
        createSingleList(bankId, 5);
        Long paperId = createRandomPaper(bankId, 2);

        // 调用，并断言异常：使用旧版本保存、发布
        assertServiceException(() -> paperService.updatePaperCompose(buildComposeReqVO(paperId, 0, bankId, 3)),
                PAPER_VERSION_CONFLICT);
        assertServiceException(() -> paperService.publishPaper(paperId, 0), PAPER_VERSION_CONFLICT);

        // 调用，并断言异常：发布后不能修改
        paperService.publishPaper(paperId, 1);
        assertServiceException(() -> paperService.updatePaperCompose(buildComposeReqVO(paperId, 2, bankId, 3)),
                PAPER_NOT_DRAFT);
    }

    @Test
    public void testDeletePaper_usedByExam() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        Long paperId = examService.getExam(examinationId).getPaperId();

        // 调用，并断言异常
        assertServiceException(() -> paperService.deletePaper(paperId), PAPER_USED_BY_EXAM, 1L);
    }

    @Test
    public void testGetPaperPreview_withoutAnswer() {
        // 准备参数
        Long paperId = createPaper(true);

        // 调用
        ExamPaperPreviewRespVO respVO = paperService.getPaperPreview(paperId, 1L, false);
        // 断言
        assertEquals(1L, respVO.getSeed());
        respVO.getSections().get(0).getQuestions().forEach(question -> {
            assertNull(question.getStandardAnswer());
            assertNull(question.getAnalysis());
        });
    }

    @Test
    public void testUpdatePaper_categoryDisabled() {
        // mock 数据：在启用的分类下新增试卷
        ExamCategoryDO category = new ExamCategoryDO().setType(ExamCategoryTypeEnum.PAPER.getType())
                .setParentId(ExamCategoryDO.PARENT_ID_ROOT).setName("安全类").setSort(1)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(category);
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("安全试卷")
                .setCategoryId(category.getId()).setSuggestMinutes(60));
        // mock 数据：停用分类
        categoryMapper.updateById(new ExamCategoryDO().setId(category.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 准备参数：分类没有变化
        ExamPaperSaveReqVO updateReqVO = new ExamPaperSaveReqVO().setId(paperId).setName("安全试卷")
                .setCategoryId(category.getId()).setSuggestMinutes(60);

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaper(updateReqVO), CATEGORY_DISABLED, "安全类");
    }

    @Test
    public void testCopyPaper_invalidQuestionIds() {
        // mock 数据：发布试卷后，停用其中的单选题
        Long paperId = createPaper(false);
        questionMapper.updateById(new ExamQuestionDO().setId(single.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用
        ExamPaperCopyRespVO respVO = paperService.copyPaper(paperId);
        // 断言：返回已停用的试题；新试卷为草稿
        assertEquals(Collections.singletonList(single.getId()), respVO.getInvalidQuestionIds());
        ExamPaperDO newPaper = paperMapper.selectById(respVO.getId());
        assertEquals("试卷 - 副本", newPaper.getName());
        assertEquals(ExamPaperStatusEnum.DRAFT.getStatus(), newPaper.getStatus());
        assertEquals(3, paperService.getPaperCompose(respVO.getId()).getQuestions().size());
    }

    @Test
    public void testUpdatePaperStatus_draft() {
        // 准备参数
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("草稿卷").setSuggestMinutes(60));

        // 调用，并断言异常：草稿不能停用，也不能切换为草稿
        assertServiceException(() -> paperService.updatePaperStatus(paperId,
                ExamPaperStatusEnum.DISABLED.getStatus()), PAPER_STATUS_ERROR);
        assertServiceException(() -> paperService.updatePaperStatus(paperId,
                ExamPaperStatusEnum.DRAFT.getStatus()), PAPER_STATUS_ERROR);
        // 断言：仍为草稿
        assertEquals(ExamPaperStatusEnum.DRAFT.getStatus(), paperMapper.selectById(paperId).getStatus());
    }

    @Test
    public void testUpdatePaperStatus_success() {
        // 准备参数
        Long paperId = createPaper(false);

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
        Long bankId = createBank("随机题库", false);
        List<ExamQuestionDO> questions = createSingleList(bankId, 5);
        // 准备参数：抽 4 题，其中 2 题已作为固定试题
        ExamPaperRuleStockReqVO reqVO = new ExamPaperRuleStockReqVO()
                .setRules(buildComposeReqVO(null, 0, bankId, 4).getRules())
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
    public void testUpdatePaperCompose_knowledgeNotExists() {
        // 准备参数
        Long bankId = createBank("随机题库", false);
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("随机卷").setSuggestMinutes(60));
        ExamPaperComposeSaveReqVO reqVO = buildComposeReqVO(paperId, 0, bankId, 1);
        reqVO.getRules().get(0).setKnowledgeId(-1L);

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaperCompose(reqVO), CATEGORY_NOT_EXISTS);
    }

    @Test
    public void testUpdatePaperCompose_difficultyInvalid() {
        // 准备参数
        Long bankId = createBank("随机题库", false);
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("随机卷").setSuggestMinutes(60));
        ExamPaperComposeSaveReqVO reqVO = buildComposeReqVO(paperId, 0, bankId, 1);
        reqVO.getRules().get(0).setDifficulty(99);

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaperCompose(reqVO), PAPER_QUESTION_INVALID,
                "抽题规则的难度不正确");
    }

    @Test
    public void testUpdatePaperCompose_partialScoreModeInvalid() {
        // 准备参数：覆写多选题的漏选判分方式为非法值
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("固定卷").setSuggestMinutes(60));
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, multiple,
                new ExamQuestionDO.ScoreRule().setPartialScoreMode(99));

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaperCompose(reqVO), PAPER_QUESTION_INVALID,
                "漏选判分方式不正确");
    }

    @Test
    public void testUpdatePaperCompose_keywordAutoScoreWithoutKeywords() {
        // 准备参数：原题没有关键词，覆写为开启关键词初评
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("固定卷").setSuggestMinutes(60));
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, essay,
                new ExamQuestionDO.ScoreRule().setKeywordAutoScore(true));

        // 调用，并断言异常
        assertServiceException(() -> paperService.updatePaperCompose(reqVO), PAPER_QUESTION_INVALID,
                "开启关键词初评时，至少填写 1 个关键词");
    }

    @Test
    public void testUpdatePaperCompose_normalizeScoreRule() {
        // 准备参数：覆写单选题的判分规则，带上不适用的字段
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("固定卷").setSuggestMinutes(60));
        ExamPaperComposeSaveReqVO reqVO = buildFixedComposeReqVO(paperId, single,
                new ExamQuestionDO.ScoreRule().setPartialScoreMode(99).setKeywordAutoScore(true));

        // 调用
        paperService.updatePaperCompose(reqVO);
        // 断言：不适用的字段被清空
        ExamQuestionDO.ScoreRule scoreRule = paperService.getPaperCompose(paperId).getQuestions().get(0).getScoreRule();
        assertNull(scoreRule.getPartialScoreMode());
        assertNull(scoreRule.getKeywordAutoScore());
    }

    private List<Long> drawIds(ExamPaperDO paper) {
        return convertList(paperService.drawPaperQuestionList(paper, 7L), ExamPaperQuestionDO::getQuestionId);
    }

    private List<ExamQuestionDO> createSingleList(Long bankId, int count) {
        List<ExamQuestionDO> questions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            questions.add(createQuestion(bankId, ExamQuestionTypeEnum.SINGLE,
                    new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")), new ExamQuestionDO.ScoreRule()));
        }
        return questions;
    }

    private Long createRandomPaper(Long bankId, int count) {
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("随机卷").setSuggestMinutes(60));
        paperService.updatePaperCompose(buildComposeReqVO(paperId, 0, bankId, count));
        return paperId;
    }

    private ExamPaperComposeSaveReqVO buildComposeReqVO(Long paperId, int version, Long bankId, int count) {
        return new ExamPaperComposeSaveReqVO().setId(paperId).setVersion(version)
                .setSections(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section().setKey("r1")
                        .setTitle("随机大题").setMode(ExamPaperModeEnum.RANDOM.getMode())))
                .setRules(Collections.singletonList(new ExamPaperComposeSaveReqVO.Rule().setSectionKey("r1")
                        .setBankId(bankId).setQuestionType(ExamQuestionTypeEnum.SINGLE.getType())
                        .setQuestionCount(count).setScore(new BigDecimal("2"))))
                .setQuestions(new ArrayList<>());
    }

    private ExamPaperComposeSaveReqVO buildFixedComposeReqVO(Long paperId, ExamQuestionDO question,
                                                             ExamQuestionDO.ScoreRule scoreRule) {
        return new ExamPaperComposeSaveReqVO().setId(paperId).setVersion(0)
                .setSections(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section().setKey("s1")
                        .setTitle("固定大题").setMode(ExamPaperModeEnum.FIXED.getMode())))
                .setRules(new ArrayList<>())
                .setQuestions(Collections.singletonList(buildPaperQuestion(question, "2").setScoreRule(scoreRule)));
    }

}
