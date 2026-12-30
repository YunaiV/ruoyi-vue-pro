package cn.iocoder.yudao.module.exam.service.practice;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamUserQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl.DEFAULT_WRONG_REMOVE_RIGHT_STREAK;
import static cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl.WRONG_REMOVE_RIGHT_STREAK_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * {@link ExamUserQuestionServiceImpl} 的单元测试；与刷题、考试联动的场景见 {@link ExamPracticeServiceImplTest}
 *
 * @author 芋道源码
 */
@Import(ExamUserQuestionServiceImpl.class)
public class ExamUserQuestionServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;

    @Resource
    private ExamUserQuestionServiceImpl userQuestionService;

    @Resource
    private ExamUserQuestionMapper userQuestionMapper;
    @Resource
    private ExamQuestionMapper questionMapper;

    @MockitoBean
    private ExamQuestionService questionService;
    @MockitoBean
    private ExamBankService bankService;
    @MockitoBean
    private ExamAnswerService answerService;
    @MockitoBean
    private ExamExaminationService examService;
    @MockitoBean
    private ConfigApi configApi;

    @Test
    public void testGetWrongRemoveRightStreak() {
        // 调用，并断言：合法值，包含边界与首尾空格
        assertWrongRemoveRightStreak("1", 1);
        assertWrongRemoveRightStreak(" 2 ", 2);
        assertWrongRemoveRightStreak("20", 20);

        // 调用，并断言：未配置、不是整数、越界时，使用默认值
        for (String value : Arrays.asList(null, "", " ", "abc", "2.5", "3次", "0", "-1", "21", "99999999999")) {
            assertWrongRemoveRightStreak(value, DEFAULT_WRONG_REMOVE_RIGHT_STREAK);
        }
    }

    private void assertWrongRemoveRightStreak(String value, int expected) {
        when(configApi.getConfigValueByKey(WRONG_REMOVE_RIGHT_STREAK_KEY)).thenReturn(value);
        assertEquals(expected, userQuestionService.getWrongRemoveRightStreak(), "配置值：" + value);
    }

    @Test
    public void testUpdateWrongQuestionRight_config() {
        // mock 方法：连对 2 次移出
        when(configApi.getConfigValueByKey(WRONG_REMOVE_RIGHT_STREAK_KEY)).thenReturn("2");
        // mock 数据
        createUserQuestion(USER_ID_A, 1L, 10L, true, false);

        // 调用，并断言：连对 1 次，不移出
        userQuestionService.updateWrongQuestionRight(1L, USER_ID_A);
        ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(1L, USER_ID_A);
        assertTrue(userQuestion.getWrong());
        assertEquals(1, userQuestion.getRightStreak());

        // 调用，并断言：连对 2 次，移出并清零
        userQuestionService.updateWrongQuestionRight(1L, USER_ID_A);
        userQuestion = userQuestionService.getUserQuestion(1L, USER_ID_A);
        assertFalse(userQuestion.getWrong());
        assertEquals(0, userQuestion.getRightStreak());
    }

    @Test
    public void testUpdateWrongQuestionRight_configInvalid() {
        // mock 方法：配置不合法
        when(configApi.getConfigValueByKey(WRONG_REMOVE_RIGHT_STREAK_KEY)).thenReturn("0");
        // mock 数据
        createUserQuestion(USER_ID_A, 1L, 10L, true, false);

        // 调用，并断言：连对 2 次不移出，连对 3 次移出
        userQuestionService.updateWrongQuestionRight(1L, USER_ID_A);
        userQuestionService.updateWrongQuestionRight(1L, USER_ID_A);
        assertTrue(userQuestionService.getUserQuestion(1L, USER_ID_A).getWrong());
        userQuestionService.updateWrongQuestionRight(1L, USER_ID_A);
        assertFalse(userQuestionService.getUserQuestion(1L, USER_ID_A).getWrong());
    }

    @Test
    public void testGetFavoriteQuestionCountMap() {
        // mock 数据：题库 10 有 2 道启用、1 道停用、1 道已删除的收藏，以及 1 道只答错的试题；题库 20 有 1 道收藏
        createUserQuestion(USER_ID_A, createQuestion(10L, CommonStatusEnum.ENABLE), 10L, false, true);
        createUserQuestion(USER_ID_A, createQuestion(10L, CommonStatusEnum.ENABLE), 10L, true, true);
        createUserQuestion(USER_ID_A, createQuestion(10L, CommonStatusEnum.DISABLE), 10L, false, true);
        Long deletedQuestionId = createQuestion(10L, CommonStatusEnum.ENABLE);
        createUserQuestion(USER_ID_A, deletedQuestionId, 10L, false, true);
        questionMapper.deleteById(deletedQuestionId);
        createUserQuestion(USER_ID_A, createQuestion(10L, CommonStatusEnum.ENABLE), 10L, true, false);
        createUserQuestion(USER_ID_A, createQuestion(20L, CommonStatusEnum.ENABLE), 20L, false, true);
        // mock 数据：其他人的收藏
        createUserQuestion(USER_ID_B, createQuestion(20L, CommonStatusEnum.ENABLE), 20L, false, true);

        // 调用
        Map<Long, Long> countMap = userQuestionService.getFavoriteQuestionCountMap(USER_ID_A);
        // 断言
        assertEquals(2, countMap.size());
        assertEquals(2L, countMap.get(10L));
        assertEquals(1L, countMap.get(20L));
    }

    @Test
    public void testGetFavoriteQuestionIdList_empty() {
        // 调用，并断言
        assertEquals(Collections.emptyList(), userQuestionService.getFavoriteQuestionIdList(null, USER_ID_A));
    }

    private void createUserQuestion(Long userId, Long questionId, Long bankId, boolean wrong, boolean favorite) {
        userQuestionMapper.insert(new ExamUserQuestionDO().setUserId(userId).setQuestionId(questionId).setBankId(bankId)
                .setQuestionType(ExamQuestionTypeEnum.SINGLE.getType()).setWrong(wrong).setWrongCount(wrong ? 1 : 0)
                .setRightStreak(0).setFavorite(favorite).setFavoriteTime(favorite ? LocalDateTime.now() : null));
    }

    private Long createQuestion(Long bankId, CommonStatusEnum status) {
        ExamQuestionDO question = new ExamQuestionDO().setBankId(bankId).setKnowledgeId(0L)
                .setType(ExamQuestionTypeEnum.SINGLE.getType()).setDifficulty(1).setStem("题干")
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")))
                .setScoreRule(new ExamQuestionDO.ScoreRule()).setAllowAttachment(false)
                .setDefaultScore(new BigDecimal("2")).setStatus(status.getStatus());
        questionMapper.insert(question);
        return question.getId();
    }

}
