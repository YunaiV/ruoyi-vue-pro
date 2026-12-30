package cn.iocoder.yudao.module.exam.service.practice;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamUserQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamWrongSourceTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.PRACTICE_QUESTION_NOT_ACCESSIBLE;

/**
 * 个人题本 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamUserQuestionServiceImpl implements ExamUserQuestionService {

    /**
     * 参数配置键：错题重练连对多少次后，移出错题
     */
    public static final String WRONG_REMOVE_RIGHT_STREAK_KEY = "exam.practice.wrong.remove.streak";
    /**
     * 移出错题的连对次数：默认值；未配置或配置不合法时使用
     */
    public static final int DEFAULT_WRONG_REMOVE_RIGHT_STREAK = 3;
    /**
     * 移出错题的连对次数：最大值
     */
    private static final int MAX_WRONG_REMOVE_RIGHT_STREAK = 20;

    @Resource
    private ExamUserQuestionMapper userQuestionMapper;

    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamExaminationService examService;

    @Resource
    private ConfigApi configApi;

    // ========== 错题 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createWrongQuestionListByAnswer(ExamAnswerDO answer, List<ExamAnswerQuestionDO> wrongQuestions) {
        // 1. 筛选答错、部分正确的试题；已删除的试题无法重练，因此不同步
        Long answerId = answer.getId();
        if (wrongQuestions == null) {
            List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionList(answerId);
            wrongQuestions = filterList(questions, question -> ExamAnswerResultEnum.isWrong(question.getResult()));
        }
        if (CollUtil.isEmpty(wrongQuestions)) {
            return;
        }
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionSimpleMap(
                convertSet(wrongQuestions, ExamAnswerQuestionDO::getQuestionId));
        if (CollUtil.isEmpty(questionMap)) {
            return;
        }

        // 2. 已有记录的批量更新，没有记录的批量插入
        Long userId = answer.getUserId();
        List<ExamUserQuestionDO> existList = userQuestionMapper.selectListByUserIdAndQuestionIds(
                userId, questionMap.keySet());
        Map<Long, ExamUserQuestionDO> existMap = convertMap(existList, ExamUserQuestionDO::getQuestionId);
        LocalDateTime now = LocalDateTime.now();
        List<Long> existIds = new ArrayList<>();
        List<ExamUserQuestionDO> createList = new ArrayList<>();
        for (Long questionId : questionMap.keySet()) {
            ExamUserQuestionDO exist = existMap.get(questionId);
            if (exist != null) {
                existIds.add(exist.getId());
                continue;
            }
            ExamQuestionDO question = questionMap.get(questionId);
            createList.add(buildUserQuestion(userId, question).setWrong(true).setWrongCount(1)
                    .setLastWrongTime(now).setLastWrongSourceType(ExamWrongSourceTypeEnum.EXAM.getType())
                    .setLastWrongSourceId(answerId));
        }
        if (CollUtil.isNotEmpty(existIds)) {
            userQuestionMapper.updateWrongByIds(existIds, ExamWrongSourceTypeEnum.EXAM.getType(), answerId, now);
        }
        if (CollUtil.isNotEmpty(createList)) {
            userQuestionMapper.insertBatch(createList);
        }
    }

    @Override
    public void createWrongQuestion(Long userId, ExamQuestionDO question, Integer sourceType, Long sourceId) {
        LocalDateTime now = LocalDateTime.now();
        ExamUserQuestionDO createObj = buildUserQuestion(userId, question).setWrong(true).setWrongCount(1)
                .setLastWrongTime(now).setLastWrongSourceType(sourceType).setLastWrongSourceId(sourceId);
        saveUserQuestion(userId, question.getId(),
                id -> userQuestionMapper.updateWrongById(id, sourceType, sourceId, now), createObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWrongQuestionRight(Long questionId, Long userId) {
        userQuestionMapper.updateRightStreakIncr(userId, questionId);
        userQuestionMapper.updateWrongRemoveByRightStreakGe(userId, questionId, getWrongRemoveRightStreak());
    }

    @Override
    public Integer getWrongRemoveRightStreak() {
        String value = StrUtil.trim(configApi.getConfigValueByKey(WRONG_REMOVE_RIGHT_STREAK_KEY));
        if (!NumberUtil.isInteger(value)) {
            return DEFAULT_WRONG_REMOVE_RIGHT_STREAK;
        }
        int rightStreak = Integer.parseInt(value);
        return rightStreak >= 1 && rightStreak <= MAX_WRONG_REMOVE_RIGHT_STREAK
                ? rightStreak : DEFAULT_WRONG_REMOVE_RIGHT_STREAK;
    }

    @Override
    public void removeWrongQuestionByAnswer(Long userId, Long questionId, Long answerId) {
        userQuestionMapper.updateWrongRemoveBySource(userId, questionId,
                ExamWrongSourceTypeEnum.EXAM.getType(), answerId);
    }

    @Override
    public void removeWrongQuestion(Long questionId, Long userId) {
        int updateCount = userQuestionMapper.updateWrongRemove(userId, questionId);
        if (updateCount == 0) {
            throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
        }
    }

    // ========== 收藏 ==========

    @Override
    public void updateFavorite(Long questionId, Boolean favorite, Long userId) {
        LocalDateTime now = LocalDateTime.now();
        // 已存在记录时直接按主键更新，允许取消收藏已被软删除的试题
        ExamUserQuestionDO exist = userQuestionMapper.selectByUserIdAndQuestionId(userId, questionId);
        if (exist != null) {
            userQuestionMapper.updateFavoriteById(exist.getId(), favorite, now);
            return;
        }
        if (!Boolean.TRUE.equals(favorite)) {
            return;
        }
        ExamQuestionDO question = validateQuestionAccessible(userId, questionId);
        ExamUserQuestionDO createObj = buildUserQuestion(userId, question).setFavorite(true).setFavoriteTime(now);
        saveUserQuestion(userId, questionId,
                id -> userQuestionMapper.updateFavoriteById(id, true, now), createObj);
    }

    /**
     * 校验试题对本人可见，避免通过遍历试题编号，获取未开放的试题
     */
    @VisibleForTesting
    ExamQuestionDO validateQuestionAccessible(Long userId, Long questionId) {
        ExamQuestionDO question = questionService.getQuestion(questionId);
        if (question == null) {
            throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
        }
        // 情况一：已在个人题本中，说明之前已经校验过
        if (userQuestionMapper.selectByUserIdAndQuestionId(userId, questionId) != null) {
            return question;
        }
        // 情况二：试题启用且所在的题库对本人开放刷题
        List<ExamBankDO> banks = bankService.getPracticeBankList(userId);
        List<Long> bankIds = convertList(banks, ExamBankDO::getId);
        if (CommonStatusEnum.isEnable(question.getStatus()) && bankIds.contains(question.getBankId())) {
            return question;
        }
        // 情况三：在本人的答卷中，且答案已可见
        List<ExamAnswerDO> answers = answerService.getFinishedAnswerListByUserIdAndQuestionId(userId, questionId);
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(
                convertSet(answers, ExamAnswerDO::getExaminationId));
        for (ExamAnswerDO answer : answers) {
            ExamExaminationDO exam = examMap.get(answer.getExaminationId());
            if (exam != null && examService.isAnswerVisible(exam, answer)) {
                return question;
            }
        }
        throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
    }

    private ExamUserQuestionDO buildUserQuestion(Long userId, ExamQuestionDO question) {
        return new ExamUserQuestionDO().setUserId(userId).setQuestionId(question.getId())
                .setBankId(question.getBankId()).setQuestionType(question.getType())
                .setWrong(false).setWrongCount(0).setRightStreak(0).setFavorite(false);
    }

    /**
     * 保存个人题本：已有记录时按主键更新，否则插入
     */
    private void saveUserQuestion(Long userId, Long questionId, LongFunction<Integer> updater,
                                  ExamUserQuestionDO createObj) {
        ExamUserQuestionDO exist = userQuestionMapper.selectByUserIdAndQuestionId(userId, questionId);
        if (exist != null) {
            updater.apply(exist.getId());
            return;
        }
        userQuestionMapper.insert(createObj);
    }

    @Override
    public void updateQuestionBankAndType(Long questionId, Long bankId, Integer questionType) {
        userQuestionMapper.updateBankIdAndTypeByQuestionId(questionId, bankId, questionType);
    }

    @Override
    public void updateQuestionBankList(Collection<Long> questionIds, Long bankId) {
        if (CollUtil.isEmpty(questionIds)) {
            return;
        }
        userQuestionMapper.updateBankIdByQuestionIds(questionIds, bankId);
    }

    // ========== 查询 ==========

    @Override
    public ExamUserQuestionDO getUserQuestion(Long questionId, Long userId) {
        return userQuestionMapper.selectByUserIdAndQuestionId(userId, questionId);
    }

    @Override
    public boolean isAnswerVisible(ExamUserQuestionDO userQuestion) {
        if (userQuestion == null
                || ObjUtil.notEqual(userQuestion.getLastWrongSourceType(), ExamWrongSourceTypeEnum.EXAM.getType())) {
            return true;
        }
        ExamAnswerDO answer = answerService.getAnswerByIdAndUserId(
                userQuestion.getLastWrongSourceId(), userQuestion.getUserId());
        if (answer == null) {
            return true;
        }
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        if (exam == null) {
            return true;
        }
        return examService.isAnswerVisible(exam, answer);
    }

    @Override
    public Map<Long, Boolean> getAnswerVisibleMap(List<ExamUserQuestionDO> userQuestions) {
        if (CollUtil.isEmpty(userQuestions)) {
            return Collections.emptyMap();
        }
        // 1. 批量查询最近答错来源为考试的答卷
        List<ExamUserQuestionDO> examSourceList = filterList(userQuestions, userQuestion -> ObjUtil.equal(
                userQuestion.getLastWrongSourceType(), ExamWrongSourceTypeEnum.EXAM.getType()));
        Map<Long, ExamAnswerDO> answerMap = answerService.getAnswerMap(
                convertSet(examSourceList, ExamUserQuestionDO::getLastWrongSourceId));
        // 2. 按考试维度，一次算完是否已到公布答案的时机
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(
                convertSet(answerMap.values(), ExamAnswerDO::getExaminationId));
        Map<Long, Boolean> releasedMap = convertMap(examMap.values(), ExamExaminationDO::getId,
                examService::isStandardAnswerReleased);
        // 3. 逐条判断：来源不是考试、答卷不存在或不是本人、考试已删除时，均可见
        return convertMap(userQuestions, ExamUserQuestionDO::getId, userQuestion -> {
            if (ObjUtil.notEqual(userQuestion.getLastWrongSourceType(), ExamWrongSourceTypeEnum.EXAM.getType())) {
                return true;
            }
            ExamAnswerDO answer = answerMap.get(userQuestion.getLastWrongSourceId());
            if (answer == null || ObjUtil.notEqual(answer.getUserId(), userQuestion.getUserId())) {
                return true;
            }
            ExamExaminationDO exam = examMap.get(answer.getExaminationId());
            return exam == null || (releasedMap.get(exam.getId()) && ExamAnswerUtils.isScoreVisible(exam, answer));
        });
    }

    @Override
    public PageResult<ExamUserQuestionDO> getUserQuestionPage(ExamPortalUserQuestionPageReqVO pageReqVO, Long userId) {
        return userQuestionMapper.selectPage(pageReqVO, userId);
    }

    @Override
    public List<Long> getWrongQuestionIdList(Long bankId, Long userId) {
        List<ExamUserQuestionDO> wrongList = userQuestionMapper.selectListByWrong(userId, bankId);
        List<Long> questionIds = convertList(wrongList, ExamUserQuestionDO::getQuestionId);
        // 过滤已删除的试题
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionSimpleMap(questionIds);
        return filterList(questionIds, questionId -> ObjUtil.isNotNull(questionMap.get(questionId)));
    }

    @Override
    public List<Long> getFavoriteQuestionIdList(Long bankId, Long userId) {
        List<ExamUserQuestionDO> favoriteList = userQuestionMapper.selectListByFavorite(userId, bankId);
        List<Long> questionIds = convertList(favoriteList, ExamUserQuestionDO::getQuestionId);
        // 过滤已删除、已停用的试题
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionSimpleMap(questionIds);
        return filterList(questionIds, questionId -> {
            ExamQuestionDO question = questionMap.get(questionId);
            return question != null && CommonStatusEnum.isEnable(question.getStatus());
        });
    }

    @Override
    public Map<Long, Long> getFavoriteQuestionCountMap(Long userId) {
        return userQuestionMapper.selectFavoriteCountMapGroupByBankId(userId, CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    public Map<Long, Long> getWrongCountMapByBankId(Long userId) {
        return userQuestionMapper.selectWrongCountMapGroupByBankId(userId);
    }

    @Override
    public Long getWrongUserCountByQuestionId(Long questionId) {
        return userQuestionMapper.selectCountByQuestionIdAndWrong(questionId, true);
    }

}
