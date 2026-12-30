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
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 刷题 Service 实现类
 *
 * 开始、取题、作答都需要校验题库对本人开放，不能只在题库列表过滤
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
        // 情况一：错题重练；试题来自本人的错题，不要求题库开放刷题。有错题时才返回题库名，避免泄露未开放的题库
        if (isWrongMode(startReqVO.getMode())) {
            List<Long> wrongQuestionIds = userQuestionService.getWrongQuestionIdList(startReqVO.getBankId(), userId);
            fillQuestionIds(respVO, wrongQuestionIds);
            ExamBankDO bank = startReqVO.getBankId() != null ? bankService.getBank(startReqVO.getBankId()) : null;
            respVO.setBankName(bank != null ? bank.getName() : null);
            return respVO;
        }

        // 情况二：顺序、随机练习
        ExamBankDO bank = bankService.validateBankPractice(startReqVO.getBankId(), userId);
        respVO.setBankName(bank.getName());
        List<Long> questionIds = new ArrayList<>(questionService.getEnableQuestionIdListByBankId(bank.getId()));
        if (ObjUtil.equal(startReqVO.getMode(), ExamPracticeModeEnum.RANDOM.getMode())) {
            Collections.shuffle(questionIds);
            fillQuestionIds(respVO, questionIds);
            return respVO;
        }
        Collections.sort(questionIds);
        if (!Boolean.TRUE.equals(startReqVO.getRestart())) {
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
        return new ExamPortalPracticeQuestionRespVO().setId(question.getId()).setType(question.getType())
                .setDifficulty(question.getDifficulty()).setStem(question.getStem()).setOptions(question.getOptions())
                .setBlankCount(ObjUtil.equal(question.getType(), ExamQuestionTypeEnum.BLANK.getType())
                        ? ExamQuestionUtils.getBlankCount(question.getStem()) : null)
                .setFavorite(userQuestion != null && userQuestion.getFavorite());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamPortalPracticeAnswerRespVO answerPractice(ExamPortalPracticeAnswerReqVO answerReqVO, Long userId) {
        // 1. 已作答过，返回首次的结果；需要先判断，避免错题移出后无法重复提交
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
            // 错题重练答错时，保留最近答错来源，避免提前看到考试未公布的答案
            ExamUserQuestionDO userQuestion = isWrongMode(record.getMode())
                    ? userQuestionService.getUserQuestion(question.getId(), record.getUserId()) : null;
            if (userQuestion != null) {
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
        // 错题重练时，错题来自考试、且考试答案未公布的，不返回答案与解析
        boolean answerVisible = question != null
                && (!isWrongMode(record.getMode()) || userQuestionService.isAnswerVisible(userQuestion));
        return new ExamPortalPracticeAnswerRespVO().setQuestionId(record.getQuestionId()).setResult(record.getResult())
                .setUserAnswer(record.getUserAnswer()).setStandardAnswer(answerVisible ? question.getStandardAnswer() : null)
                .setAnalysis(answerVisible ? question.getAnalysis() : null)
                .setWrong(userQuestion != null && userQuestion.getWrong())
                .setRightStreak(userQuestion != null ? userQuestion.getRightStreak() : 0);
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
        if (CommonStatusEnum.isDisable(question.getStatus())) {
            throw exception(PRACTICE_QUESTION_NOT_ACCESSIBLE);
        }
        bankService.validateBankPractice(question.getBankId(), userId);
        return question;
    }

    private boolean isWrongMode(Integer mode) {
        return ObjUtil.equal(mode, ExamPracticeModeEnum.WRONG.getMode());
    }

}
