package cn.iocoder.yudao.module.exam.service.practice;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamPracticeRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamPracticeRecordMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamUserQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamPracticeModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamPracticeServiceImpl} 的单元测试；包含个人题本
 *
 * @author 芋道源码
 */
public class ExamPracticeServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamPracticeService practiceService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    @Resource
    private ExamPracticeRecordMapper practiceRecordMapper;
    @Resource
    private ExamUserQuestionMapper userQuestionMapper;

    @Test
    public void testStartPractice_orderContinue() {
        // 准备参数：已顺序练习第 1 题
        ExamPracticeStartReqVO reqVO = new ExamPracticeStartReqVO().setMode(ExamPracticeModeEnum.ORDER.getMode())
                .setBankId(single.getBankId());
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), single, "A");

        // 调用，并断言：从第 2 题继续；重新开始时从第 1 题开始
        assertEquals(1, practiceService.startPractice(USER_ID_A, reqVO).getStartIndex());
        assertEquals(0, practiceService.startPractice(USER_ID_A, reqVO.setRestart(true)).getStartIndex());
        assertEquals(4, practiceService.startPractice(USER_ID_A, reqVO).getQuestionIds().size());
    }

    @Test
    public void testPractice_bankNotOpen() {
        // 准备参数：关闭刷题
        String groupUuid = newGroupUuid();
        bankMapper.updateById(new ExamBankDO().setId(single.getBankId()).setPracticeEnabled(false));

        // 调用，并断言异常：开始、取题、作答都不能访问
        assertServiceException(() -> practiceService.startPractice(USER_ID_A, new ExamPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.RANDOM.getMode()).setBankId(single.getBankId())), PRACTICE_BANK_NOT_OPEN);
        assertServiceException(() -> practiceService.getPracticeQuestion(USER_ID_A, single.getId(),
                ExamPracticeModeEnum.ORDER.getMode()), PRACTICE_BANK_NOT_OPEN);
        assertServiceException(() -> answer(ExamPracticeModeEnum.ORDER, groupUuid, single, "A"),
                PRACTICE_BANK_NOT_OPEN);

        // 调用，并断言异常：伪造错题模式，也不能获取未做错的试题
        assertServiceException(() -> practiceService.getPracticeQuestion(USER_ID_A, single.getId(),
                ExamPracticeModeEnum.WRONG.getMode()), PRACTICE_QUESTION_NOT_ACCESSIBLE);
        assertServiceException(() -> userQuestionService.updateFavorite(USER_ID_A, single.getId(), true),
                PRACTICE_QUESTION_NOT_ACCESSIBLE);
    }

    @Test
    public void testGetPracticeQuestion_noAnswerLeak() {
        // 调用
        String json = JsonUtils.toJsonString(practiceService.getPracticeQuestion(USER_ID_A, blank.getId(),
                ExamPracticeModeEnum.ORDER.getMode()));
        // 断言
        assertFalse(json.contains("机密解析"));
        assertFalse(json.contains("answer"));
        assertFalse(json.contains("standardAnswer"));
        assertTrue(json.contains("\"blankCount\":2"));
    }

    @Test
    public void testAnswerPractice_repeat() {
        // 准备参数
        String groupUuid = newGroupUuid();
        assertEquals(ExamAnswerResultEnum.WRONG.getResult(),
                answer(ExamPracticeModeEnum.ORDER, groupUuid, single, "B").getResult());

        // 调用：看到答案后，在同一会话重复提交
        ExamPracticeAnswerRespVO respVO = answer(ExamPracticeModeEnum.ORDER, groupUuid, single, "A");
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
        assertServiceException(() -> practiceService.startPractice(USER_ID_A, new ExamPracticeStartReqVO()
                .setMode(ExamPracticeModeEnum.WRONG.getMode())), PRACTICE_QUESTION_EMPTY);
    }

    @Test
    public void testSelfJudgePractice() {
        // 准备参数
        String groupUuid = newGroupUuid();
        assertEquals(ExamAnswerResultEnum.NONE.getResult(),
                answer(ExamPracticeModeEnum.ORDER, groupUuid, essay, "我的作答").getResult());
        assertNull(getUserQuestion(essay));
        ExamPracticeSelfJudgeReqVO reqVO = new ExamPracticeSelfJudgeReqVO().setGroupUuid(groupUuid)
                .setQuestionId(essay.getId()).setRight(false);

        // 调用，并断言异常：不能自评其他人的记录
        assertServiceException(() -> practiceService.selfJudgePractice(USER_ID_B, reqVO), PRACTICE_RECORD_NOT_EXISTS);

        // 调用，并断言：自评答错，进入错题本
        practiceService.selfJudgePractice(USER_ID_A, reqVO);
        assertTrue(getUserQuestion(essay).getWrong());

        // 调用，并断言异常：不能重复自评
        assertServiceException(() -> practiceService.selfJudgePractice(USER_ID_A, reqVO.setRight(true)),
                PRACTICE_RECORD_NOT_EXISTS);
    }

    @Test
    public void testGetPracticeStat_continuousDays() {
        // 准备参数：昨天、前天、4 天前刷题，今天没有
        for (int days : Arrays.asList(1, 2, 2, 4)) {
            ExamPracticeRecordDO record = new ExamPracticeRecordDO().setUserId(USER_ID_A).setGroupUuid(newGroupUuid())
                    .setMode(1).setBankId(single.getBankId()).setQuestionId(single.getId()).setQuestionType(1)
                    .setUserAnswer(Collections.singletonList("A")).setDurationSeconds(1)
                    .setResult(days == 4 ? ExamAnswerResultEnum.WRONG.getResult()
                            : ExamAnswerResultEnum.RIGHT.getResult());
            record.setCreateTime(LocalDateTime.now().minusDays(days));
            practiceRecordMapper.insert(record);
        }

        // 调用
        ExamPracticeStatRespVO respVO = practiceService.getPracticeStat(USER_ID_A);
        // 断言
        assertEquals(90, respVO.getDays().size());
        assertEquals(2L, respVO.getDays().get(87).getCount());
        assertEquals(3, respVO.getPracticeDays());
        assertEquals(2, respVO.getContinuousDays());
        assertEquals(4L, respVO.getTotalCount());
        assertEquals("75.0", respVO.getRightRate().toString());
    }

    @Test
    public void testGetUserQuestionPage() {
        // 准备参数：单选题只收藏，多选题只答错，填空题既收藏又答错
        userQuestionService.updateFavorite(USER_ID_A, single.getId(), true);
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), multiple, "C");
        userQuestionService.updateFavorite(USER_ID_A, blank.getId(), true);
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), blank, "错误", "错误");
        assertEquals(3L, userQuestionMapper.selectCount());

        // 调用，并断言：按错题、收藏、题干关键字筛选
        assertEquals(2L, getUserQuestionTotal(new ExamUserQuestionPageReqVO().setWrong(true)));
        assertEquals(2L, getUserQuestionTotal(new ExamUserQuestionPageReqVO().setFavorite(true)));
        assertEquals(1L, getUserQuestionTotal(new ExamUserQuestionPageReqVO().setWrong(true).setFavorite(true)));
        assertEquals(1L, getUserQuestionTotal(new ExamUserQuestionPageReqVO().setFavorite(true).setKeyword("单选")));
        assertEquals(0L, getUserQuestionTotal(new ExamUserQuestionPageReqVO().setFavorite(true).setKeyword("不存在")));

        // 调用，并断言：移出错题本，不影响收藏
        userQuestionService.removeWrongQuestion(USER_ID_A, blank.getId());
        assertFalse(getUserQuestion(blank).getWrong());
        assertTrue(getUserQuestion(blank).getFavorite());

        // 调用，并断言：取消收藏，不影响错题
        userQuestionService.updateFavorite(USER_ID_A, multiple.getId(), true);
        userQuestionService.updateFavorite(USER_ID_A, multiple.getId(), false);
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
        assertTrue(answerMapper.selectById(answerId).getWrongSynced());

        // 调用：重复同步
        userQuestionService.createWrongQuestionListByAnswer(answerId);
        // 断言：不会重复累计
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
        // 准备参数：答错后，试题被删除
        ExamQuestionDO question = createQuestion(single.getBankId(), ExamQuestionTypeEnum.JUDGE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("TRUE")), new ExamQuestionDO.ScoreRule());
        answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), question, "FALSE");
        questionMapper.updateById(new ExamQuestionDO().setId(question.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        questionMapper.deleteById(question.getId());

        // 调用，并断言：已删除的试题，不能重练，且错题计数为 0
        assertTrue(userQuestionService.getWrongQuestionIdList(USER_ID_A, null).isEmpty());
        assertEquals(0L, userQuestionService.getWrongCountMapByBankId(USER_ID_A)
                .getOrDefault(single.getBankId(), 0L));
    }

    @Test
    public void testSelfJudgePractice_emptyEssay() {
        // 简答题不填直接看答案也应进入待自评 NONE
        ExamPracticeAnswerRespVO respVO = answer(ExamPracticeModeEnum.ORDER, newGroupUuid(), essay);
        assertEquals(ExamAnswerResultEnum.NONE.getResult(), respVO.getResult());
    }

    @Test
    public void testUpdateFavorite_questionDeleted() {
        // 准备参数：收藏后，试题被删除
        ExamQuestionDO question = createQuestion(single.getBankId(), ExamQuestionTypeEnum.JUDGE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("TRUE")), new ExamQuestionDO.ScoreRule());
        userQuestionService.updateFavorite(USER_ID_A, question.getId(), true);
        questionMapper.deleteById(question.getId());

        // 调用：仍然允许取消收藏
        userQuestionService.updateFavorite(USER_ID_A, question.getId(), false);
        // 断言
        assertFalse(getUserQuestion(question).getFavorite());
    }

    private Long getUserQuestionTotal(ExamUserQuestionPageReqVO pageReqVO) {
        return userQuestionService.getUserQuestionPage(pageReqVO, USER_ID_A).getTotal();
    }

    private ExamUserQuestionDO getUserQuestion(ExamQuestionDO question) {
        return userQuestionService.getUserQuestion(USER_ID_A, question.getId());
    }

    private ExamPracticeAnswerRespVO answer(ExamPracticeModeEnum mode, String groupUuid, ExamQuestionDO question,
                                            String... userAnswer) {
        return practiceService.answerPractice(USER_ID_A, new ExamPracticeAnswerReqVO().setGroupUuid(groupUuid)
                .setMode(mode.getMode()).setQuestionId(question.getId()).setUserAnswer(Arrays.asList(userAnswer)));
    }

    private String newGroupUuid() {
        return IdUtil.fastSimpleUUID();
    }

}
