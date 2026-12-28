package cn.iocoder.yudao.module.exam.service.paper;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperPreviewRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.paper.ExamPaperMapper;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link ExamPaperServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamPaperServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamPaperMapper paperMapper;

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

}
