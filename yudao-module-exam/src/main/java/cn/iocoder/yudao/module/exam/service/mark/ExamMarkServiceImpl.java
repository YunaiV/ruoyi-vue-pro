package cn.iocoder.yudao.module.exam.service.mark;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkClaimReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkReturnReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.mark.ExamMarkRecordMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamQuestionMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkActionTypeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamScoreResultRespBO;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import cn.iocoder.yudao.module.exam.util.ExamScoreUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 阅卷 Service 实现类
 *
 * 阅卷人只能处理自己负责的考试；拥有“查看全部”权限的用户，不受阅卷人限制
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class ExamMarkServiceImpl implements ExamMarkService {

    @Resource
    private ExamMarkRecordMapper markRecordMapper;

    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamCertificateService certificateService;
    @Resource
    private ExamUserQuestionService userQuestionService;

    /**
     * 仅用于需要在事务提交后继续处理的场景：完成阅卷、改分在提交后才同步错题、颁发证书；勘误时每份答卷使用独立事务
     */
    @Resource
    private TransactionTemplate transactionTemplate;

    // ========== 列表 ==========

    @Override
    public List<ExamExaminationDO> getMarkExamList(boolean queryAll, Long userId) {
        List<ExamExaminationDO> exams = examService.getPublishedExamList();
        return queryAll ? exams : filterList(exams, exam -> CollUtil.contains(exam.getMarkerUserIds(), userId));
    }

    @Override
    public PageResult<ExamAnswerDO> getMarkAnswerPage(ExamMarkPageReqVO pageReqVO, Long userId, boolean queryAll) {
        // 没有“查看全部”权限时，只查询本人负责阅卷的考试
        Set<Long> examinationIds = queryAll ? null : examService.getExaminationIdsByMarkerUserId(userId);
        if (examinationIds != null && examinationIds.isEmpty()) {
            return PageResult.empty();
        }
        return answerService.getMarkAnswerPage(pageReqVO, examinationIds, userId, queryAll);
    }

    @VisibleForTesting
    void validateMarker(Long examinationId, Long userId, boolean queryAll) {
        if (!queryAll && !examService.getExamMarkerUserIds(examinationId).contains(userId)) {
            throw exception(MARK_NO_PERMISSION);
        }
    }

    @VisibleForTesting
    void validateMarkTimeWindow(ExamExaminationDO exam, boolean queryAll) {
        if (queryAll || isInMarkTimeWindow(exam)) {
            return;
        }
        String startTime = exam.getMarkStartTime() != null
                ? LocalDateTimeUtil.formatNormal(exam.getMarkStartTime()) : "不限";
        String endTime = exam.getMarkEndTime() != null
                ? LocalDateTimeUtil.formatNormal(exam.getMarkEndTime()) : "不限";
        throw exception(EXAM_MARK_NOT_IN_TIME_WINDOW, startTime, endTime);
    }

    private boolean isInMarkTimeWindow(ExamExaminationDO exam) {
        LocalDateTime now = LocalDateTime.now();
        return (exam.getMarkStartTime() == null || LocalDateTimeUtils.isAfterOrEqual(now, exam.getMarkStartTime()))
                && (exam.getMarkEndTime() == null || LocalDateTimeUtils.isBeforeOrEqual(now, exam.getMarkEndTime()));
    }

    private boolean isMarking(ExamAnswerDO answer) {
        return ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.MARKING.getStatus());
    }

    private boolean isClaimedByOther(ExamAnswerDO answer, Long userId) {
        return answer.getMarkerUserId() != null && ObjUtil.notEqual(answer.getMarkerUserId(), userId);
    }

    // ========== 详情 ==========

    @Override
    public ExamAnswerDO getMarkAnswer(Long answerId, Long userId, boolean queryAll) {
        // 1. 校验答卷存在，且是该考试的阅卷人
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        validateMarker(answer.getExaminationId(), userId, queryAll);
        // 2. 校验答卷状态：待阅卷时，该考试的阅卷人都可以批改；已完成时，只能查看自己批阅的
        if (isMarking(answer)) {
            return answer;
        }
        if (ObjUtil.notEqual(answer.getMarkStatus(), ExamAnswerMarkStatusEnum.FINISHED.getStatus())) {
            throw exception(MARK_NOT_PENDING);
        }
        if (!queryAll && ObjUtil.notEqual(answer.getMarkerUserId(), userId)) {
            throw exception(MARK_NO_PERMISSION);
        }
        return answer;
    }

    @Override
    public boolean isAnswerEditable(ExamExaminationDO exam, ExamAnswerDO answer, Long userId, boolean queryAll) {
        return isMarking(answer) && (queryAll || (!isClaimedByOther(answer, userId) && isInMarkTimeWindow(exam)));
    }

    // ========== 领取 ==========

    @Override
    public Long claimAnswer(ExamMarkClaimReqVO claimReqVO, Long userId, boolean queryAll) {
        // 1. 校验考试已发布、有阅卷权限，且在阅卷时间内
        ExamExaminationDO exam = examService.validateExamPublished(claimReqVO.getExaminationId());
        validateMarker(exam.getId(), userId, queryAll);
        validateMarkTimeWindow(exam, queryAll);

        // 2. 情况一：领取指定的答卷
        if (claimReqVO.getAnswerId() != null) {
            claimAnswer(claimReqVO.getAnswerId(), exam.getId(), userId);
            return claimReqVO.getAnswerId();
        }
        // 3. 情况二：领取最早交卷的答卷；被其他阅卷人抢先领取时，继续领取下一份
        while (true) {
            ExamAnswerDO answer = answerService.getFirstUnclaimedAnswer(exam.getId());
            if (answer == null) {
                throw exception(EXAM_MARK_POOL_EMPTY);
            }
            if (answerService.claimAnswer(answer.getId(), userId)) {
                return answer.getId();
            }
        }
    }

    /**
     * 领取指定的答卷；已由本人领取时，直接返回
     *
     * @param answerId 答卷编号
     * @param examinationId 考试编号
     * @param userId 用户编号
     */
    private void claimAnswer(Long answerId, Long examinationId, Long userId) {
        // 1. 校验答卷属于该考试
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        if (ObjUtil.notEqual(answer.getExaminationId(), examinationId)) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        // 2. 领取；只有待阅卷、未被领取时才会成功
        if (answerService.claimAnswer(answerId, userId)) {
            return;
        }
        // 3. 领取失败，按最新状态提示原因
        answer = answerService.validateAnswerExists(answerId);
        if (!isMarking(answer)) {
            throw exception(MARK_NOT_PENDING);
        }
        if (ObjUtil.notEqual(answer.getMarkerUserId(), userId)) {
            throw exception(EXAM_MARK_CLAIMED_BY_OTHER);
        }
    }

    @Override
    public void releaseAnswer(Long answerId, Long userId, boolean queryAll) {
        // 1. 校验有阅卷权限、待阅卷，且由本人领取
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        validateMarker(answer.getExaminationId(), userId, queryAll);
        if (!isMarking(answer)) {
            throw exception(MARK_NOT_PENDING);
        }
        if (answer.getMarkerUserId() == null) {
            throw exception(EXAM_MARK_NOT_CLAIMED);
        }
        if (!queryAll && isClaimedByOther(answer, userId)) {
            throw exception(EXAM_MARK_CLAIMED_BY_OTHER);
        }

        // 2. 退回；答卷刚被完成阅卷、退回时，更新 0 行
        if (!answerService.releaseAnswer(answerId, answer.getMarkerUserId())) {
            throw exception(MARK_NOT_PENDING);
        }
    }

    // ========== 打分 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void scoreQuestion(ExamMarkScoreReqVO scoreReqVO, Long userId, boolean queryAll) {
        // 1.1 锁定答卷，校验有阅卷权限、待阅卷，且没有被其他阅卷人领取
        validateAnswerMarkingForUpdate(scoreReqVO.getAnswerId(), userId, queryAll);
        // 1.2 校验试题需要人工阅卷，以及分数范围
        ExamAnswerQuestionDO question = validateQuestion(scoreReqVO.getId(), scoreReqVO.getAnswerId(),
                scoreReqVO.getScore());
        if (ObjUtil.equal(question.getMarkStatus(), ExamQuestionMarkStatusEnum.AUTO.getStatus())) {
            throw exception(MARK_NOT_PENDING);
        }

        // 2. 更新得分
        updateQuestionScore(question, scoreReqVO.getScore(), StrUtil.nullToEmpty(scoreReqVO.getRemark()), userId);
    }

    @Override
    public void finishAnswer(Long answerId, Long userId, boolean queryAll) {
        // 1. 校验答卷存在
        Long candidateId = answerService.validateAnswerExists(answerId).getCandidateId();
        transactionTemplate.executeWithoutResult(status -> {
            // 2. 锁定考生、答卷，校验仍有阅卷权限且全部已打分
            candidateService.getCandidateForUpdate(candidateId);
            ExamAnswerDO answer = validateAnswerMarkingForUpdate(answerId, userId, queryAll);
            List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionList(answerId);
            int pendingCount = filterList(questions, question -> ObjUtil.equal(
                    question.getMarkStatus(), ExamQuestionMarkStatusEnum.PENDING.getStatus())).size();
            if (pendingCount > 0) {
                throw exception(MARK_QUESTION_PENDING, pendingCount);
            }

            // 3. 更新答卷、考生的成绩；未领取的答卷，归属完成阅卷的阅卷人
            answerService.updateAnswerMarkFinished(answerId, userId);
            ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
            answerService.refreshAnswerScore(exam, answerId);
            candidateService.refreshCandidateScore(exam, candidateId);
        });

        // 4. 颁发证书、同步错题；在事务提交后执行，避免失败时影响成绩
        answerService.handleAnswerFinished(answerId);
    }

    @Override
    public ExamMarkAdjustRespVO adjustScore(ExamMarkAdjustReqVO adjustReqVO, Long userId) {
        // 1. 校验答卷存在，且考试已发布
        ExamAnswerDO oldAnswer = answerService.validateAnswerExists(adjustReqVO.getAnswerId());
        ExamExaminationDO exam = examService.validateExamPublished(oldAnswer.getExaminationId());
        ExamMarkAdjustRespVO respVO = transactionTemplate.execute(status -> {
            // 2.1 锁定考生、答卷，校验已完成
            ExamCandidateDO oldCandidate = candidateService.getCandidateForUpdate(oldAnswer.getCandidateId());
            ExamAnswerDO answer = answerService.getAnswerForUpdate(oldAnswer.getId());
            if (ObjUtil.notEqual(answer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus())) {
                throw exception(MARK_ADJUST_NOT_FINISHED);
            }
            // 2.2 校验分数有变化
            ExamAnswerQuestionDO question = validateQuestion(adjustReqVO.getId(), answer.getId(),
                    adjustReqVO.getScore());
            if (question.getFinalScore().compareTo(adjustReqVO.getScore()) == 0) {
                throw exception(MARK_SCORE_NOT_CHANGED);
            }

            // 3. 更新得分，并记录流水
            updateQuestionScore(question, adjustReqVO.getScore(), null, userId);
            ExamMarkRecordDO record = buildMarkRecord(answer, question, ExamMarkActionTypeEnum.ADJUST.getType(), userId)
                    .setOldScore(question.getFinalScore()).setNewScore(adjustReqVO.getScore())
                    .setReason(adjustReqVO.getReason());
            markRecordMapper.insert(record);
            if (adjustReqVO.getScore().compareTo(question.getFullScore()) == 0) {
                userQuestionService.removeWrongQuestionByAnswer(
                        answer.getUserId(), question.getQuestionId(), answer.getId());
            }

            // 4. 更新答卷、考生的成绩
            ExamAnswerDO newAnswer = answerService.refreshAnswerScore(exam, answer.getId());
            ExamCandidateDO newCandidate = candidateService.refreshCandidateScore(exam, answer.getCandidateId());
            return new ExamMarkAdjustRespVO().setOldTotalScore(answer.getTotalScore())
                    .setNewTotalScore(newAnswer.getTotalScore()).setOldPassStatus(oldCandidate.getPassStatus())
                    .setNewPassStatus(newCandidate.getPassStatus());
        });

        // 5. 改分后及格的，自动颁发证书；在事务提交后执行，避免失败时影响成绩
        if (ObjUtil.notEqual(respVO.getOldPassStatus(), ExamPassStatusEnum.PASSED.getStatus())
                && ObjUtil.equal(respVO.getNewPassStatus(), ExamPassStatusEnum.PASSED.getStatus())) {
            ExamCandidateDO candidate = candidateService.getCandidate(oldAnswer.getCandidateId());
            certificateService.createCertificateByAuto(exam, candidate);
        }
        return respVO;
    }

    // ========== 退回重阅、单份公布成绩 ==========

    @Override
    public void returnRemark(ExamMarkReturnReqVO returnReqVO, Long userId) {
        // 1. 校验答卷存在，且考试已发布；放在事务外，避免锁等待后仍读取到旧快照
        ExamAnswerDO oldAnswer = answerService.validateAnswerExists(returnReqVO.getAnswerId());
        ExamExaminationDO exam = examService.validateExamPublished(oldAnswer.getExaminationId());
        transactionTemplate.executeWithoutResult(status -> {
            // 2. 锁定考生、答卷，校验已完成人工阅卷
            candidateService.getCandidateForUpdate(oldAnswer.getCandidateId());
            ExamAnswerDO answer = answerService.getAnswerForUpdate(oldAnswer.getId());
            if (ObjUtil.notEqual(answer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus())
                    || ObjUtil.notEqual(answer.getMarkStatus(), ExamAnswerMarkStatusEnum.FINISHED.getStatus())) {
                throw exception(EXAM_MARK_RETURN_NOT_FINISHED);
            }

            // 3.1 答卷与需要人工阅卷的试题，恢复为待阅；改过分的客观题不需要重阅
            List<ExamAnswerQuestionDO> questions = filterList(answerService.getAnswerQuestionList(answer.getId()),
                    this::isManualQuestion);
            answerService.returnAnswer(answer.getId(), convertSet(questions, ExamAnswerQuestionDO::getId),
                    Boolean.TRUE.equals(returnReqVO.getReleaseMarker()));
            // 3.2 移出由这些试题产生的错题；重阅完成后，按新的得分重新同步
            questions.forEach(question -> userQuestionService.removeWrongQuestionByAnswer(
                    answer.getUserId(), question.getQuestionId(), answer.getId()));
            // 3.3 记录流水；针对整份答卷，因此不关联试题
            ExamMarkRecordDO record = new ExamMarkRecordDO().setExaminationId(answer.getExaminationId())
                    .setAnswerId(answer.getId()).setAnswerQuestionId(ExamMarkRecordDO.QUESTION_ID_ALL)
                    .setQuestionId(ExamMarkRecordDO.QUESTION_ID_ALL)
                    .setActionType(ExamMarkActionTypeEnum.RETURN_REMARK.getType())
                    .setOldScore(answer.getTotalScore()).setNewScore(answer.getTotalScore())
                    .setReason(returnReqVO.getReason()).setOperatorUserId(userId);
            markRecordMapper.insert(record);

            // 4. 重新计算考生的成绩；待阅卷的答卷不参与取分
            candidateService.refreshCandidateScore(exam, answer.getCandidateId());
        });
    }

    /**
     * 判断试题是否为人工阅卷题：已人工定分，且不能自动判分
     */
    private boolean isManualQuestion(ExamAnswerQuestionDO question) {
        if (ObjUtil.notEqual(question.getMarkStatus(), ExamQuestionMarkStatusEnum.MANUAL.getStatus())) {
            return false;
        }
        ExamScoreResultRespBO result = ExamScoreUtils.evaluateQuestion(question, null);
        return Boolean.TRUE.equals(result.getManual());
    }

    @Override
    public void publishAnswerScore(Long answerId) {
        // 1. 校验答卷存在，且考试已发布
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        ExamExaminationDO exam = examService.validateExamPublished(answer.getExaminationId());

        // 2. 公布成绩；只有已完成的答卷才会更新
        if (!answerService.updateAnswerScorePublished(answerId)) {
            throw exception(EXAM_MARK_PUBLISH_NOT_FINISHED);
        }

        // 3. 颁发证书；没有配置证书、不及格与已有证书时，由证书 Service 跳过
        ExamCandidateDO candidate = candidateService.getCandidate(answer.getCandidateId());
        certificateService.createCertificateByAuto(exam, candidate);
    }

    // ========== 校验与更新得分 ==========

    @VisibleForTesting
    ExamAnswerDO validateAnswerMarkingForUpdate(Long answerId, Long userId, boolean queryAll) {
        ExamAnswerDO answer = answerService.getAnswerForUpdate(answerId);
        if (answer == null) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        validateMarker(answer.getExaminationId(), userId, queryAll);
        if (!isMarking(answer)) {
            throw exception(MARK_NOT_PENDING);
        }
        if (!queryAll && isClaimedByOther(answer, userId)) {
            throw exception(EXAM_MARK_CLAIMED_BY_OTHER);
        }
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        validateMarkTimeWindow(exam, queryAll);
        return answer;
    }

    @VisibleForTesting
    ExamAnswerQuestionDO validateQuestion(Long id, Long answerId, BigDecimal score) {
        ExamAnswerQuestionDO question = answerService.getAnswerQuestion(id);
        if (question == null || ObjUtil.notEqual(question.getAnswerId(), answerId)) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        if (score.compareTo(question.getFullScore()) > 0) {
            throw exception(MARK_SCORE_INVALID, question.getFullScore().stripTrailingZeros().toPlainString());
        }
        return question;
    }

    /**
     * 更新答卷试题的人工得分：按得分重新计算作答结果，并标记为人工定分
     *
     * 人工定分后，勘误不会再覆盖该试题的得分
     *
     * @param question 答卷试题
     * @param score 得分
     * @param remark 阅卷评语；改分时为 null，不覆盖原评语
     * @param userId 阅卷人编号
     */
    private void updateQuestionScore(ExamAnswerQuestionDO question, BigDecimal score, String remark, Long userId) {
        Integer result = ExamScoreUtils.getResultByScore(score, question.getFullScore());
        ExamAnswerQuestionDO updateObj = new ExamAnswerQuestionDO().setId(question.getId())
                .setFinalScore(score).setResult(result).setScoreRemark("人工评分").setMarkRemark(remark)
                .setMarkStatus(ExamQuestionMarkStatusEnum.MANUAL.getStatus()).setMarkerUserId(userId)
                .setMarkTime(LocalDateTime.now());
        answerService.updateAnswerQuestion(updateObj);
    }

    /**
     * 构建阅卷流水的公共字段；旧分、新分与原因由调用方按操作类型补充
     *
     * @param answer 答卷
     * @param question 答卷试题
     * @param actionType 操作类型，参见 {@link ExamMarkActionTypeEnum}
     * @param userId 操作人编号
     * @return 阅卷流水
     */
    private ExamMarkRecordDO buildMarkRecord(ExamAnswerDO answer, ExamAnswerQuestionDO question,
                                             Integer actionType, Long userId) {
        return new ExamMarkRecordDO().setExaminationId(answer.getExaminationId()).setAnswerId(answer.getId())
                .setAnswerQuestionId(question.getId()).setQuestionId(question.getQuestionId())
                .setActionType(actionType).setOperatorUserId(userId);
    }

    // ========== 勘误 ==========

    @Override
    public ExamCorrectionResultRespVO createCorrection(ExamCorrectionSaveReqVO reqVO, Long userId) {
        // 1. 保存勘误；需要先提交，之后交卷的答卷才能按新答案判分
        ExamExaminationDO exam = examService.validateExamPublished(reqVO.getExaminationId());
        ExamExaminationDO.Correction correction = validateCorrection(exam, reqVO);
        examService.createExamCorrection(exam.getId(), correction);

        // 2. 逐份重新判分；每份答卷使用独立事务，单份失败不影响其它答卷
        ExamCorrectionResultRespVO respVO = new ExamCorrectionResultRespVO();
        List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionListByExaminationIdAndQuestionId(
                exam.getId(), correction.getQuestionId(), ExamAnswerStatusEnum.CORRECT_STATUSES);
        Map<Long, ExamAnswerDO> answerMap = answerService.getAnswerMap(
                convertSet(questions, ExamAnswerQuestionDO::getAnswerId));
        for (ExamAnswerQuestionDO question : questions) {
            ExamAnswerDO answer = answerMap.get(question.getAnswerId());
            if (answer == null) {
                log.warn("[createCorrection][考试({}) 答卷({}) 不存在，跳过重新判分]", exam.getId(), question.getAnswerId());
                continue;
            }
            // 2.1 重新判分
            CorrectResult result;
            try {
                result = transactionTemplate.execute(status -> correctQuestion(
                        exam, answer, question.getId(), correction, reqVO.getReason(), userId));
            } catch (Exception ex) {
                log.error("[createCorrection][考试({}) 答卷({}) 重新判分失败]", exam.getId(), question.getAnswerId(), ex);
                respVO.setFailCount(respVO.getFailCount() + 1);
                continue;
            }
            if (result == null) {
                continue;
            }
            // 2.2 事务提交后才统计，避免回滚的答卷同时计入成功与失败
            respVO.setTotalCount(respVO.getTotalCount() + 1);
            if (result.getScoreChange() > 0) {
                respVO.setUpCount(respVO.getUpCount() + 1);
            } else if (result.getScoreChange() < 0) {
                respVO.setDownCount(respVO.getDownCount() + 1);
            }
            // 2.3 已出分的答卷：新答错的试题加入错题本，及格后自动颁发证书
            handleCorrectFinished(exam, result);
        }
        return respVO;
    }

    /**
     * 处理重新判分后已出分的答卷；失败时只记录日志，不影响已提交的成绩与其它答卷
     *
     * @param exam 考试
     * @param result 重新判分的结果
     */
    private void handleCorrectFinished(ExamExaminationDO exam, CorrectResult result) {
        ExamAnswerDO answer = result.getAnswer();
        if (ObjUtil.notEqual(answer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus())) {
            return;
        }
        try {
            answerService.handleAnswerFinished(exam, answer, result.getWrongQuestions());
        } catch (Exception ex) {
            log.error("[handleCorrectFinished][考试({}) 答卷({}) 同步错题、颁发证书失败]", exam.getId(), answer.getId(), ex);
        }
    }

    /**
     * 重新判分单份答卷
     *
     * @return 重新判分的结果；跳过时返回 null
     */
    private CorrectResult correctQuestion(ExamExaminationDO exam, ExamAnswerDO answer, Long answerQuestionId,
                                          ExamExaminationDO.Correction correction, String reason, Long userId) {
        // 1. 锁定考生、答卷后，重新查询作答，避免与交卷、阅卷、改分互相覆盖
        candidateService.getCandidateForUpdate(answer.getCandidateId());
        ExamAnswerDO lockedAnswer = answerService.getAnswerForUpdate(answer.getId());
        // 仍在答题中的答卷，交卷时按新答案判分；人工定分的试题，以人工为准
        if (ObjUtil.notEqual(lockedAnswer.getStatus(), ExamAnswerStatusEnum.MARKING.getStatus())
                && ObjUtil.notEqual(lockedAnswer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus())) {
            return null;
        }
        ExamAnswerQuestionDO question = answerService.getAnswerQuestion(answerQuestionId);
        if (ObjUtil.notEqual(question.getMarkStatus(), ExamQuestionMarkStatusEnum.AUTO.getStatus())) {
            return null;
        }

        // 2. 重新判分
        ExamScoreResultRespBO result = ExamScoreUtils.evaluateQuestion(question, correction);
        ExamAnswerQuestionDO updateObj = new ExamAnswerQuestionDO().setId(question.getId())
                .setSnapshot(question.getSnapshot()).setResult(result.getResult())
                .setScoreRemark(result.getScoreRemark()).setAutoScore(result.getScore()).setFinalScore(result.getScore());
        answerService.updateAnswerQuestion(updateObj);
        // 勘误后答对的试题，移出由这份答卷产生的错题；新答错的试题，出分后加入错题本
        List<ExamAnswerQuestionDO> wrongQuestions = new ArrayList<>();
        if (ObjUtil.equal(result.getResult(), ExamAnswerResultEnum.RIGHT.getResult())) {
            userQuestionService.removeWrongQuestionByAnswer(
                    answer.getUserId(), question.getQuestionId(), answer.getId());
        } else if (ExamAnswerResultEnum.isWrong(result.getResult()) && !ExamAnswerResultEnum.isWrong(question.getResult())) {
            wrongQuestions.add(new ExamAnswerQuestionDO().setId(question.getId())
                    .setQuestionId(question.getQuestionId()).setResult(result.getResult()));
        }
        int scoreChange = result.getScore().compareTo(question.getFinalScore());
        if (scoreChange == 0) {
            return new CorrectResult(lockedAnswer, scoreChange, wrongQuestions);
        }

        // 3. 记录流水，并更新答卷、考生的成绩
        ExamMarkRecordDO record = buildMarkRecord(answer, question, ExamMarkActionTypeEnum.CORRECT.getType(), userId)
                .setOldScore(question.getFinalScore()).setNewScore(result.getScore()).setReason(reason);
        markRecordMapper.insert(record);
        answerService.refreshAnswerScore(exam, answer.getId());
        candidateService.refreshCandidateScore(exam, answer.getCandidateId());
        return new CorrectResult(lockedAnswer, scoreChange, wrongQuestions);
    }

    /**
     * 单份答卷重新判分的结果
     */
    @Data
    @AllArgsConstructor
    private static class CorrectResult {

        /**
         * 重新判分的答卷
         */
        private ExamAnswerDO answer;
        /**
         * 得分变化：大于 0 表示提高，小于 0 表示降低，等于 0 表示不变
         */
        private Integer scoreChange;
        /**
         * 勘误后新答错的试题
         */
        private List<ExamAnswerQuestionDO> wrongQuestions;

    }

    @VisibleForTesting
    ExamExaminationDO.Correction validateCorrection(ExamExaminationDO exam, ExamCorrectionSaveReqVO reqVO) {
        // 1. 校验试题在考试中，且不是简答题；简答题由阅卷人改分
        ExamPaperQuestionDO paperQuestion = getExamQuestion(exam, reqVO.getQuestionId());
        if (paperQuestion == null || ObjUtil.equal(
                paperQuestion.getQuestionType(), ExamQuestionTypeEnum.ESSAY.getType())) {
            throw exception(EXAM_QUESTION_NOT_EXISTS);
        }
        ExamExaminationDO.Correction correction = new ExamExaminationDO.Correction().setQuestionId(reqVO.getQuestionId())
                .setFullScore(reqVO.getFullScore());
        if (Boolean.TRUE.equals(reqVO.getFullScore())) {
            return correction;
        }

        // 2. 校验修正后的答案，和录题使用同一规则
        correction.setStandardAnswer(validateStandardAnswer(paperQuestion, reqVO.getStandardAnswer()));
        return correction;
    }

    /**
     * 获得考试中的试题：固定试题取试卷中冻结的快照；随机试题只存在于答卷中，取任一份答卷中的题型、满分与快照
     *
     * @param exam 考试
     * @param questionId 试题编号
     * @return 试卷试题；不在考试中时返回 null
     */
    private ExamPaperQuestionDO getExamQuestion(ExamExaminationDO exam, Long questionId) {
        // 1. 固定试题：取试卷中冻结的快照
        List<ExamPaperQuestionDO> paperQuestions = paperService.getPaperQuestionList(
                exam.getPaperId(), Collections.singleton(questionId));
        if (CollUtil.isNotEmpty(paperQuestions)) {
            return paperQuestions.get(0);
        }
        // 2. 随机试题：只存在于答卷中，取任一份答卷中的题型、满分与快照
        ExamAnswerQuestionDO answerQuestion = answerService.getAnswerQuestionByExaminationIdAndQuestionId(
                exam.getId(), questionId);
        if (answerQuestion == null) {
            return null;
        }
        return new ExamPaperQuestionDO().setQuestionId(questionId).setQuestionType(answerQuestion.getQuestionType())
                .setScore(answerQuestion.getFullScore()).setSnapshot(answerQuestion.getSnapshot());
    }

    /**
     * 校验勘误修正后的标准答案：基于试题快照与修正后的答案，复用录题的规范化与校验规则
     *
     * @param paperQuestion 考试中的试题
     * @param answer 修正后的标准答案
     * @return 规范化后的标准答案
     */
    @VisibleForTesting
    ExamQuestionDO.StandardAnswer validateStandardAnswer(ExamPaperQuestionDO paperQuestion, ExamQuestionDO.StandardAnswer answer) {
        // 1. 使用试题快照与修正后的答案，构造录题请求
        ExamQuestionSaveReqVO question = BeanUtils.toBean(paperQuestion.getSnapshot(), ExamQuestionSaveReqVO.class);
        question.setStandardAnswer(answer).setDefaultScore(paperQuestion.getScore());
        // 2. 规范化后，按录题规则校验
        ExamQuestionUtils.normalize(question);
        List<String> errors = ExamQuestionUtils.validate(question);
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(QUESTION_INVALID, CollUtil.join(errors, "；"));
        }
        return question.getStandardAnswer();
    }

    // ========== 阅卷流水 ==========

    @Override
    public List<ExamMarkRecordDO> getMarkRecordListByAnswerId(Long answerId) {
        return markRecordMapper.selectListByAnswerId(answerId);
    }

}
