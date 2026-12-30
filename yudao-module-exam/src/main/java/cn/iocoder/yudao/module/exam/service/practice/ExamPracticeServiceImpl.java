package cn.iocoder.yudao.module.exam.service.practice;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeQuestionRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamPracticeRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamPracticeRecordMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamPracticeModeEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamWrongSourceTypeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamScoreResultRespBO;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import cn.iocoder.yudao.module.exam.util.ExamScoreUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 刷题 Service 实现类
 *
 * 1. 开始、取题、作答都需要校验题库对本人开放，不能只在题库列表过滤；错题重练、收藏专项改为校验试题在本人的题本中
 * 2. 只有背题模式在取题时返回答案与解析；背题模式不能作答，因此不写入刷题记录，也不影响错题本
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamPracticeServiceImpl implements ExamPracticeService {

    @Resource
    private ExamPracticeRecordMapper practiceRecordMapper;

    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    // ========== 统计 ==========

    @Override
    public Map<Long, Long> getPracticedQuestionCountMap(Long userId) {
        return practiceRecordMapper.selectQuestionCountMapGroupByBankId(userId, CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    public Map<Long, Map<Integer, Long>> getPracticeResultCountMap(Long userId) {
        return practiceRecordMapper.selectCountMapGroupByBankIdAndResult(userId);
    }

    @Override
    public Map<Long, Long> getPracticeUserCountMapByBankIds(Collection<Long> bankIds) {
        if (CollUtil.isEmpty(bankIds)) {
            return Collections.emptyMap();
        }
        return practiceRecordMapper.selectUserCountMapGroupByBankId(bankIds);
    }

    @Override
    public Map<Long, Long> getPracticeUserCountMap() {
        return practiceRecordMapper.selectUserCountMapGroupByBankId(null);
    }

    // ========== 刷题 ==========

    @Override
    public ExamPortalPracticeStartRespVO startPractice(ExamPortalPracticeStartReqVO startReqVO, Long userId) {
        ExamPortalPracticeStartRespVO respVO = new ExamPortalPracticeStartRespVO()
                .setGroupUuid(IdUtil.fastSimpleUUID()).setStartIndex(0);
        // 情况一：错题重练、收藏专项；试题来自本人的题本，不要求题库开放刷题。有试题时才返回题库名，避免泄露未开放的题库
        if (isUserQuestionMode(startReqVO.getMode())) {
            List<Long> userQuestionIds = isWrongMode(startReqVO.getMode())
                    ? userQuestionService.getWrongQuestionIdList(startReqVO.getBankId(), userId)
                    : userQuestionService.getFavoriteQuestionIdList(startReqVO.getBankId(), userId);
            fillQuestionIds(respVO, userQuestionIds);
            ExamBankDO bank = startReqVO.getBankId() != null ? bankService.getBank(startReqVO.getBankId()) : null;
            respVO.setBankName(bank != null ? bank.getName() : null);
            return respVO;
        }

        // 情况二：顺序、随机、未练、背题；需要题库对本人开放刷题
        ExamBankDO bank = bankService.validateBankPractice(startReqVO.getBankId(), userId);
        respVO.setBankName(bank.getName());
        List<Long> questionIds = new ArrayList<>(questionService.getEnableQuestionIdListByBankId(bank.getId()));
        if (ObjUtil.equal(startReqVO.getMode(), ExamPracticeModeEnum.RANDOM.getMode())) {
            Collections.shuffle(questionIds);
            fillQuestionIds(respVO, questionIds);
            return respVO;
        }
        Collections.sort(questionIds);
        if (ObjUtil.equal(startReqVO.getMode(), ExamPracticeModeEnum.UNPRACTICED.getMode())) {
            questionIds = getUnpracticedQuestionIdList(userId, bank.getId(), questionIds);
        } else if (ObjUtil.equal(startReqVO.getMode(), ExamPracticeModeEnum.ORDER.getMode())
                && !Boolean.TRUE.equals(startReqVO.getRestart())) {
            respVO.setStartIndex(getOrderStartIndex(userId, bank.getId(), questionIds));
        }
        fillQuestionIds(respVO, questionIds);
        return respVO;
    }

    private void fillQuestionIds(ExamPortalPracticeStartRespVO respVO, List<Long> questionIds) {
        if (CollUtil.isEmpty(questionIds)) {
            throw exception(PRACTICE_QUESTION_EMPTY);
        }
        respVO.setQuestionIds(questionIds);
    }

    /**
     * 筛选未练过的试题；题库有试题、但已全部练完时，单独提示
     */
    private List<Long> getUnpracticedQuestionIdList(Long userId, Long bankId, List<Long> questionIds) {
        if (CollUtil.isEmpty(questionIds)) {
            return questionIds;
        }
        Set<Long> practicedQuestionIds = new HashSet<>(
                practiceRecordMapper.selectPracticedQuestionIdsByUserIdAndBankId(userId, bankId));
        List<Long> unpracticedQuestionIds = filterList(questionIds,
                questionId -> !practicedQuestionIds.contains(questionId));
        if (CollUtil.isEmpty(unpracticedQuestionIds)) {
            throw exception(PRACTICE_UNPRACTICED_EMPTY);
        }
        return unpracticedQuestionIds;
    }

    /**
     * 查询顺序练习的开始位置：最近一次练习的下一题；已练完时，从第 1 题开始
     */
    private int getOrderStartIndex(Long userId, Long bankId, List<Long> questionIds) {
        ExamPracticeRecordDO record = practiceRecordMapper.selectLastByUserIdAndBankIdAndMode(
                userId, bankId, ExamPracticeModeEnum.ORDER.getMode());
        if (record == null) {
            return 0;
        }
        for (int i = 0; i < questionIds.size(); i++) {
            if (questionIds.get(i) > record.getQuestionId()) {
                return i;
            }
        }
        return 0;
    }

    @Override
    public ExamPortalPracticeQuestionRespVO getPracticeQuestion(Long questionId, Integer mode, Long userId) {
        ExamQuestionDO question = validateQuestionPractice(userId, questionId, mode);
        ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(questionId, userId);
        // 逐个设置字段，避免返回答案与解析
        ExamPortalPracticeQuestionRespVO respVO = new ExamPortalPracticeQuestionRespVO()
                .setId(question.getId()).setType(question.getType())
                .setDifficulty(question.getDifficulty()).setStem(question.getStem())
                .setMediaConfig(question.getMediaConfig()).setOptions(question.getOptions())
                .setBlankCount(ObjUtil.equal(question.getType(), ExamQuestionTypeEnum.BLANK.getType())
                        ? ExamQuestionUtils.getBlankCount(question.getStem()) : null)
                .setFavorite(userQuestion != null && userQuestion.getFavorite());
        // 只有背题模式返回答案与解析；其它模式作答后才能看到
        if (isReciteMode(mode)) {
            respVO.setStandardAnswer(question.getStandardAnswer()).setScoreRule(question.getScoreRule())
                    .setAnalysis(question.getAnalysis());
        }
        return respVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamPortalPracticeAnswerRespVO answerPractice(ExamPortalPracticeAnswerReqVO answerReqVO, Long userId) {
        // 1.1 背题模式已展示答案，不能作答
        if (isReciteMode(answerReqVO.getMode())) {
            throw exception(PRACTICE_RECITE_ANSWER_NOT_ALLOWED);
        }
        // 1.2 已作答过，返回首次的结果；需要先判断，避免错题移出后无法重复提交
        ExamPracticeRecordDO record = practiceRecordMapper.selectByUserIdAndGroupUuidAndQuestionId(
                userId, answerReqVO.getGroupUuid(), answerReqVO.getQuestionId());
        if (record != null) {
            return buildAnswer(record);
        }
        ExamQuestionDO question = validateQuestionPractice(userId, answerReqVO.getQuestionId(), answerReqVO.getMode());

        // 2. 判分，并保存刷题记录
        record = createRecord(userId, question, answerReqVO);
        return buildAnswer(record);
    }

    private ExamPracticeRecordDO createRecord(Long userId, ExamQuestionDO question,
                                              ExamPortalPracticeAnswerReqVO answerReqVO) {
        List<String> userAnswer = ExamScoreUtils.normalizeAnswer(question.getType(), answerReqVO.getUserAnswer());
        boolean manualEssay = !ExamQuestionUtils.isAutoMark(question.getType(), question.getScoreRule());
        Integer judgeResult;
        if (manualEssay) {
            // 非自动判分简答题即使空作答点击“查看参考答案”，也进入待自评，不直接判错入错题本
            judgeResult = ExamAnswerResultEnum.NONE.getResult();
        } else {
            ExamScoreResultRespBO result = ExamScoreUtils.evaluate(BeanUtils.toBean(question, ExamQuestionDO.Snapshot.class),
                    userAnswer, question.getDefaultScore());
            judgeResult = Boolean.TRUE.equals(result.getManual()) ? ExamAnswerResultEnum.NONE.getResult()
                    : result.getResult();
        }
        ExamPracticeRecordDO record = new ExamPracticeRecordDO().setUserId(userId)
                .setGroupUuid(answerReqVO.getGroupUuid()).setMode(answerReqVO.getMode())
                .setBankId(question.getBankId()).setQuestionId(question.getId()).setQuestionType(question.getType())
                .setUserAnswer(userAnswer).setResult(judgeResult);
        practiceRecordMapper.insert(record);
        updateUserQuestion(record, question);
        return record;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamPortalPracticeAnswerRespVO selfJudgePractice(ExamPortalPracticeSelfJudgeReqVO judgeReqVO, Long userId) {
        // 1. 校验是本人待自评的记录
        ExamPracticeRecordDO record = practiceRecordMapper.selectByUserIdAndGroupUuidAndQuestionId(
                userId, judgeReqVO.getGroupUuid(), judgeReqVO.getQuestionId());
        ExamQuestionDO question = record != null ? questionService.getQuestion(record.getQuestionId()) : null;
        if (question == null) {
            throw exception(PRACTICE_RECORD_NOT_EXISTS);
        }

        // 2. 更新结果；只有首次自评有效
        Integer result = Boolean.TRUE.equals(judgeReqVO.getRight()) ? ExamAnswerResultEnum.RIGHT.getResult()
                : ExamAnswerResultEnum.WRONG.getResult();
        int updateCount = practiceRecordMapper.updateResultByIdAndResult(
                record.getId(), ExamAnswerResultEnum.NONE.getResult(), result);
        if (updateCount == 0) {
            throw exception(PRACTICE_RECORD_NOT_EXISTS);
        }
        record.setResult(result);
        updateUserQuestion(record, question);
        return buildAnswer(record);
    }

    /**
     * 更新错题本：部分正确按答错处理；只有错题重练时，答对才计入连对次数
     */
    private void updateUserQuestion(ExamPracticeRecordDO record, ExamQuestionDO question) {
        if (ObjUtil.equal(record.getResult(), ExamAnswerResultEnum.NONE.getResult())) {
            return;
        }
        if (ObjUtil.notEqual(record.getResult(), ExamAnswerResultEnum.RIGHT.getResult())) {
            // 错题重练、收藏专项答错时，保留最近答错来源，避免提前看到考试未公布的答案；只收藏、未答错过的没有来源
            ExamUserQuestionDO userQuestion = isUserQuestionMode(record.getMode())
                    ? userQuestionService.getUserQuestion(question.getId(), record.getUserId()) : null;
            if (userQuestion != null && userQuestion.getLastWrongSourceType() != null) {
                userQuestionService.createWrongQuestion(record.getUserId(), question,
                        userQuestion.getLastWrongSourceType(), userQuestion.getLastWrongSourceId());
            } else {
                userQuestionService.createWrongQuestion(record.getUserId(), question,
                        ExamWrongSourceTypeEnum.PRACTICE.getType(), record.getId());
            }
        } else if (isWrongMode(record.getMode())) {
            userQuestionService.updateWrongQuestionRight(question.getId(), record.getUserId());
        }
    }

    private ExamPortalPracticeAnswerRespVO buildAnswer(ExamPracticeRecordDO record) {
        ExamQuestionDO question = questionService.getQuestion(record.getQuestionId());
        ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(
                record.getQuestionId(), record.getUserId());
        // 错题重练、收藏专项时，最近答错来源为考试、且考试答案未公布的，不返回答案与解析
        boolean answerVisible = question != null
                && (!isUserQuestionMode(record.getMode()) || userQuestionService.isAnswerVisible(userQuestion));
        return new ExamPortalPracticeAnswerRespVO().setQuestionId(record.getQuestionId()).setResult(record.getResult())
                .setUserAnswer(record.getUserAnswer()).setStandardAnswer(answerVisible ? question.getStandardAnswer() : null)
                .setAnalysis(answerVisible ? question.getAnalysis() : null)
                .setWrong(userQuestion != null && userQuestion.getWrong())
                .setRightStreak(userQuestion != null ? userQuestion.getRightStreak() : 0)
                .setWrongRemoveStreak(userQuestionService.getWrongRemoveRightStreak());
    }

    @VisibleForTesting
    ExamQuestionDO validateQuestionPractice(Long userId, Long questionId, Integer mode) {
        ExamQuestionDO question = questionService.getQuestion(questionId);
        if (question == null) {
            throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
        }
        if (isWrongMode(mode)) {
            ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(questionId, userId);
            if (userQuestion == null || !userQuestion.getWrong()) {
                throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
            }
            return question;
        }
        if (isFavoriteMode(mode)) {
            ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(questionId, userId);
            if (userQuestion == null || !userQuestion.getFavorite()) {
                throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
            }
            return question;
        }
        if (CommonStatusEnum.isDisable(question.getStatus())) {
            throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
        }
        bankService.validateBankPractice(question.getBankId(), userId);
        return question;
    }

    // TODO @AI：类似这种，我们是抽小方法好点？还是枚举里增加一个判断？讨论下先。
    private boolean isWrongMode(Integer mode) {
        return ObjUtil.equal(mode, ExamPracticeModeEnum.WRONG.getMode());
    }

    private boolean isFavoriteMode(Integer mode) {
        return ObjUtil.equal(mode, ExamPracticeModeEnum.FAVORITE.getMode());
    }

    private boolean isReciteMode(Integer mode) {
        return ObjUtil.equal(mode, ExamPracticeModeEnum.RECITE.getMode());
    }

    /**
     * 判断试题是否来自本人的题本：错题重练、收藏专项
     */
    private boolean isUserQuestionMode(Integer mode) {
        return isWrongMode(mode) || isFavoriteMode(mode);
    }

}
