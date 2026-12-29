package cn.iocoder.yudao.module.exam.service.practice;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeBankRespVO;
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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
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

    /**
     * 仅用于保存刷题记录：唯一索引冲突时事务已回滚，需要在事务外重新查询首次的结果
     */
    @Resource
    private TransactionTemplate transactionTemplate;

    // ========== 统计 ==========

    @Override
    public List<ExamPortalPracticeBankRespVO> getPracticeBankList(Long userId) {
        List<ExamBankDO> banks = bankService.getPracticeBankList(userId);
        if (CollUtil.isEmpty(banks)) {
            return Collections.emptyList();
        }
        // 1. 查询题库的试题数，以及本人的刷题统计
        Map<Long, Map<Integer, Long>> typeCountMap = questionService.getEnableQuestionTypeCountMapByBankIds(
                convertSet(banks, ExamBankDO::getId));
        Map<Long, Long> practicedCountMap = practiceRecordMapper.selectQuestionCountMapGroupByBankId(
                userId, CommonStatusEnum.ENABLE.getStatus());
        Map<Long, Map<Integer, Long>> resultCountMap = practiceRecordMapper.selectCountMapGroupByBankIdAndResult(userId);
        Map<Long, Long> wrongCountMap = userQuestionService.getWrongCountMapByBankId(userId);

        // 2. 拼接数据
        return convertList(banks, bank -> {
            Map<Integer, Long> typeCounts = typeCountMap.getOrDefault(bank.getId(), Collections.emptyMap());
            return new ExamPortalPracticeBankRespVO().setId(bank.getId()).setName(bank.getName())
                    .setAllDept(CollUtil.isEmpty(bank.getPracticeDeptIds()))
                    .setQuestionCount(typeCounts.values().stream().mapToLong(Long::longValue).sum())
                    .setTypeCounts(typeCounts)
                    .setPracticedCount(practicedCountMap.getOrDefault(bank.getId(), 0L))
                    .setRightRate(getRightRate(resultCountMap.getOrDefault(bank.getId(), Collections.emptyMap())))
                    .setWrongCount(wrongCountMap.getOrDefault(bank.getId(), 0L));
        });
    }

    /**
     * 计算正确率；待自评的不参与计算
     */
    private BigDecimal getRightRate(Map<Integer, Long> resultCountMap) {
        long totalCount = resultCountMap.entrySet().stream().filter(entry -> ObjUtil.notEqual(
                entry.getKey(), ExamAnswerResultEnum.NONE.getResult())).mapToLong(Map.Entry::getValue).sum();
        long rightCount = resultCountMap.getOrDefault(ExamAnswerResultEnum.RIGHT.getResult(), 0L);
        return NumberUtils.percent(BigDecimal.valueOf(rightCount), BigDecimal.valueOf(totalCount), 1);
    }

    // ========== 刷题 ==========

    @Override
    public ExamPortalPracticeStartRespVO startPractice(Long userId, ExamPortalPracticeStartReqVO startReqVO) {
        ExamPortalPracticeStartRespVO respVO = new ExamPortalPracticeStartRespVO()
                .setGroupUuid(IdUtil.fastSimpleUUID()).setStartIndex(0);
        // 情况一：错题重练；试题来自本人的错题，不要求题库开放刷题。有错题时才返回题库名，避免泄露未开放的题库
        if (isWrongMode(startReqVO.getMode())) {
            fillQuestionIds(respVO, userQuestionService.getWrongQuestionIdList(userId, startReqVO.getBankId()));
            ExamBankDO bank = startReqVO.getBankId() != null ? bankService.getBank(startReqVO.getBankId()) : null;
            return respVO.setBankName(bank != null ? bank.getName() : null);
        }

        // 情况二：顺序、随机练习
        ExamBankDO bank = bankService.validateBankPractice(startReqVO.getBankId(), userId);
        respVO.setBankName(bank.getName());
        List<Long> questionIds = new ArrayList<>(questionService.getEnableQuestionIdListByBankId(bank.getId()));
        if (ObjUtil.equal(startReqVO.getMode(), ExamPracticeModeEnum.RANDOM.getMode())) {
            Collections.shuffle(questionIds);
            return fillQuestionIds(respVO, questionIds);
        }
        Collections.sort(questionIds);
        if (!Boolean.TRUE.equals(startReqVO.getRestart())) {
            respVO.setStartIndex(getOrderStartIndex(userId, bank.getId(), questionIds));
        }
        return fillQuestionIds(respVO, questionIds);
    }

    private ExamPortalPracticeStartRespVO fillQuestionIds(ExamPortalPracticeStartRespVO respVO, List<Long> questionIds) {
        if (CollUtil.isEmpty(questionIds)) {
            throw exception(PRACTICE_QUESTION_EMPTY);
        }
        return respVO.setQuestionIds(questionIds);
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
    public ExamPortalPracticeQuestionRespVO getPracticeQuestion(Long userId, Long questionId, Integer mode) {
        ExamQuestionDO question = validateQuestionPractice(userId, questionId, mode);
        ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(userId, questionId);
        // 逐个设置字段，避免返回答案与解析
        return new ExamPortalPracticeQuestionRespVO().setId(question.getId()).setType(question.getType())
                .setDifficulty(question.getDifficulty()).setStem(question.getStem()).setOptions(question.getOptions())
                .setBlankCount(ObjUtil.equal(question.getType(), ExamQuestionTypeEnum.BLANK.getType())
                        ? ExamQuestionUtils.getBlankCount(question.getStem()) : null)
                .setFavorite(userQuestion != null && userQuestion.getFavorite());
    }

    @Override
    public ExamPortalPracticeAnswerRespVO answerPractice(Long userId, ExamPortalPracticeAnswerReqVO answerReqVO) {
        // 1. 已作答过，返回首次的结果；需要先判断，避免错题移出后无法重复提交
        ExamPracticeRecordDO record = practiceRecordMapper.selectByUserIdAndGroupUuidAndQuestionId(
                userId, answerReqVO.getGroupUuid(), answerReqVO.getQuestionId());
        if (record != null) {
            return buildAnswer(record);
        }
        ExamQuestionDO question = validateQuestionPractice(userId, answerReqVO.getQuestionId(), answerReqVO.getMode());

        // 2. 判分，并保存刷题记录
        try {
            return buildAnswer(transactionTemplate.execute(status -> createRecord(userId, question, answerReqVO)));
        } catch (DuplicateKeyException ex) {
            // 并发重复提交，返回首次的结果；不是重复提交导致的冲突，继续抛出
            record = practiceRecordMapper.selectByUserIdAndGroupUuidAndQuestionId(
                    userId, answerReqVO.getGroupUuid(), answerReqVO.getQuestionId());
            if (record == null) {
                throw ex;
            }
            return buildAnswer(record);
        }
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
    public ExamPortalPracticeAnswerRespVO selfJudgePractice(Long userId, ExamPortalPracticeSelfJudgeReqVO judgeReqVO) {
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
        if (practiceRecordMapper.updateResultByIdAndResult(
                record.getId(), ExamAnswerResultEnum.NONE.getResult(), result) == 0) {
            throw exception(PRACTICE_RECORD_NOT_EXISTS);
        }
        updateUserQuestion(record.setResult(result), question);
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
                    ? userQuestionService.getUserQuestion(record.getUserId(), question.getId()) : null;
            if (userQuestion != null) {
                userQuestionService.createWrongQuestion(record.getUserId(), question,
                        userQuestion.getLastWrongSourceType(), userQuestion.getLastWrongSourceId());
            } else {
                userQuestionService.createWrongQuestion(record.getUserId(), question,
                        ExamWrongSourceTypeEnum.PRACTICE.getType(), record.getId());
            }
        } else if (isWrongMode(record.getMode())) {
            userQuestionService.updateWrongQuestionRight(record.getUserId(), question.getId());
        }
    }

    private ExamPortalPracticeAnswerRespVO buildAnswer(ExamPracticeRecordDO record) {
        ExamQuestionDO question = questionService.getQuestion(record.getQuestionId());
        ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(
                record.getUserId(), record.getQuestionId());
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
            ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(userId, questionId);
            if (userQuestion == null || !Boolean.TRUE.equals(userQuestion.getWrong())) {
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
