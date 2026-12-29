package cn.iocoder.yudao.module.exam.service.mark;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.mark.ExamMarkRecordMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamQuestionMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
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
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 阅卷 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class ExamMarkServiceImpl implements ExamMarkService {

    /**
     * 勘误时需要重新判分的答卷状态
     *
     * 包含答题中：与勘误并发交卷的答卷，在锁定后可能已出分，需要重新判分
     */
    // TODO @AI：这个应该写到 ExamAnswerStatusEnum 里噢。agents md 记录下；
    private static final List<Integer> CORRECT_STATUSES = Arrays.asList(ExamAnswerStatusEnum.ANSWERING.getStatus(),
            ExamAnswerStatusEnum.MARKING.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus());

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

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    /**
     * 仅用于需要在事务提交后继续处理的场景：完成阅卷、改分在提交后才同步错题、颁发证书；勘误时每份答卷使用独立事务
     */
    @Resource
    private TransactionTemplate transactionTemplate;

    // ========== 列表 ==========

    @Override
    public List<ExamExaminationDO> getMarkExamList(Long userId, boolean queryAll) {
        List<ExamExaminationDO> exams = examService.getPublishedExamList();
        return queryAll ? exams : filterList(exams, exam -> CollUtil.contains(exam.getMarkerUserIds(), userId));
    }

    // TODO @AI：这个复杂逻辑，controller 有可能拼接么？agents md 加下这种规则。这样让 service 轻量化掉；
    @Override
    public PageResult<ExamMarkAnswerRespVO> getMarkAnswerPage(ExamMarkPageReqVO pageReqVO, Long userId, boolean queryAll) {
        // 1. 查询答卷
        Set<Long> examinationIds = queryAll ? null : examService.getExaminationIdsByMarkerUserId(userId);
        if (examinationIds != null && examinationIds.isEmpty()) {
            return PageResult.empty();
        }
        PageResult<ExamAnswerDO> pageResult = answerService.getMarkAnswerPage(
                pageReqVO, examinationIds, queryAll ? null : userId);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return new PageResult<>(pageResult.getTotal());
        }

        // 2. 拼接数据
        List<ExamAnswerDO> answers = pageResult.getList();
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(convertSet(answers, ExamAnswerDO::getExaminationId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSetByFlatMap(answers,
                answer -> Stream.of(answer.getUserId(), answer.getMarkerUserId())));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        Map<Long, Map<Integer, Long>> countMap = answerService.getAnswerQuestionMarkStatusCountMap(
                convertSet(answers, ExamAnswerDO::getId));
        return new PageResult<>(convertList(answers, answer -> {
            ExamExaminationDO exam = examMap.get(answer.getExaminationId());
            Map<Integer, Long> counts = countMap.getOrDefault(answer.getId(), Collections.emptyMap());
            long pendingCount = counts.getOrDefault(ExamQuestionMarkStatusEnum.PENDING.getStatus(), 0L);
            ExamMarkAnswerRespVO respVO = BeanUtils.toBean(answer, ExamMarkAnswerRespVO.class)
                    .setExamName(exam.getName()).setAnonymous(exam.getAnonymousMark()).setPendingCount(pendingCount)
                    .setManualCount(pendingCount + counts.getOrDefault(ExamQuestionMarkStatusEnum.MANUAL.getStatus(), 0L));
            MapUtils.findAndThen(userMap, answer.getMarkerUserId(),
                    user -> respVO.setMarkerUserName(user.getNickname()));
            if (!Boolean.TRUE.equals(exam.getAnonymousMark())) {
                MapUtils.findAndThen(userMap, answer.getUserId(), user -> {
                    respVO.setNickname(user.getNickname());
                    MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
                });
            }
            return respVO;
        }), pageResult.getTotal());
    }

    @VisibleForTesting
    void validateMarker(Long examinationId, Long userId, boolean queryAll) {
        if (!queryAll && !examService.getExamMarkerUserIds(examinationId).contains(userId)) {
            throw exception(MARK_NO_PERMISSION);
        }
    }

    private boolean isMarking(ExamAnswerDO answer) {
        return ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.MARKING.getStatus());
    }

    // ========== 详情 ==========

    @Override
    public ExamAnswerDetailRespVO getMarkAnswerDetail(Long answerId, Long userId, boolean queryAll) {
        // 1. 校验权限：待阅卷时，该考试的阅卷人都可以批改；已完成时，只能查看自己批阅的
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        validateMarker(answer.getExaminationId(), userId, queryAll);
        boolean marking = isMarking(answer);
        if (!marking && ObjUtil.notEqual(answer.getMarkStatus(), ExamAnswerMarkStatusEnum.FINISHED.getStatus())) {
            throw exception(MARK_NOT_PENDING);
        }
        if (!marking && !queryAll && ObjUtil.notEqual(answer.getMarkerUserId(), userId)) {
            throw exception(MARK_NO_PERMISSION);
        }

        // 2. 只返回打分需要的信息，不返回总分、及格线
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        ExamAnswerDetailRespVO respVO = new ExamAnswerDetailRespVO().setId(answerId)
                .setStartTime(answer.getStartTime()).setSubmitTime(answer.getSubmitTime())
                .setSubmitType(answer.getSubmitType()).setStatus(answer.getStatus())
                .setFullScore(answer.getFullScore()).setAnonymous(exam.getAnonymousMark())
                .setEditable(marking);
        if (!Boolean.TRUE.equals(exam.getAnonymousMark())) {
            fillCandidate(respVO, answer);
        }
        return fillQuestions(respVO, exam, answer);
    }

    // TODO @AI：这个在 controller 可以拼接么？
    @Override
    public ExamAnswerDetailRespVO getAnswerDetail(Long answerId) {
        ExamAnswerDO answer = answerService.validateAnswerExists(answerId);
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        boolean editable = ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.PUBLISHED.getStatus())
                && ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus());
        ExamAnswerDetailRespVO respVO = BeanUtils.toBean(answer, ExamAnswerDetailRespVO.class)
                .setAnonymous(false).setEditable(editable).setPassScore(exam.getPassScore());
        fillCandidate(respVO, answer);
        return fillQuestions(respVO, exam, answer);
    }

    // TODO @AI：方法注释；
    private void fillCandidate(ExamAnswerDetailRespVO respVO, ExamAnswerDO answer) {
        respVO.setAttemptIndex(answer.getAttemptIndex());
        AdminUserRespDTO user = adminUserApi.getUser(answer.getUserId());
        if (user == null) {
            return;
        }
        respVO.setNickname(user.getNickname());
        if (user.getDeptId() != null) {
            DeptRespDTO dept = deptApi.getDept(user.getDeptId());
            respVO.setDeptName(dept != null ? dept.getName() : null);
        }
    }

    // TODO @AI：方法注释；
    private ExamAnswerDetailRespVO fillQuestions(ExamAnswerDetailRespVO respVO, ExamExaminationDO exam, ExamAnswerDO answer) {
        ExamPaperDO paper = paperService.getPaper(answer.getPaperId());
        respVO.setExaminationId(exam.getId()).setExamName(exam.getName())
                .setSections(BeanUtils.toBean(paper.getSections(), ExamAnswerDetailRespVO.Section.class))
                .setQuestions(convertList(answerService.getAnswerQuestionList(answer.getId()),
                        this::buildQuestion));
        return respVO;
    }

    // TODO @AI：方法注释；
    private ExamAnswerDetailRespVO.Question buildQuestion(ExamAnswerQuestionDO question) {
        ExamQuestionDO.Snapshot snapshot = question.getSnapshot();
        Map<String, ExamQuestionDO.Option> optionMap = convertMap(snapshot.getOptions(), ExamQuestionDO.Option::getKey);
        return BeanUtils.toBean(question, ExamAnswerDetailRespVO.Question.class)
                .setType(question.getQuestionType()).setStem(snapshot.getStem())
                .setOptions(convertList(question.getOptionOrder(), optionMap::get)).setStandardAnswer(snapshot.getStandardAnswer())
                .setScoreRule(snapshot.getScoreRule()).setAnalysis(snapshot.getAnalysis());
    }

    // ========== 打分 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void scoreQuestion(ExamMarkScoreReqVO scoreReqVO, Long userId, boolean queryAll) {
        // 1.1 锁定答卷，校验有阅卷权限且待阅卷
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
        Long candidateId = answerService.validateAnswerExists(answerId).getCandidateId();
        transactionTemplate.executeWithoutResult(status -> {
            // 1. 锁定考生、答卷，校验仍有阅卷权限且全部已打分
            candidateService.getCandidateForUpdate(candidateId);
            ExamAnswerDO answer = validateAnswerMarkingForUpdate(answerId, userId, queryAll);
            List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionList(answerId);
            int pendingCount = filterList(questions, question -> ObjUtil.equal(
                    question.getMarkStatus(), ExamQuestionMarkStatusEnum.PENDING.getStatus())).size();
            if (pendingCount > 0) {
                throw exception(MARK_QUESTION_PENDING, pendingCount);
            }

            // 2. 更新答卷、考生的成绩
            answerService.updateAnswerMarkFinished(answerId, userId);
            ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
            answerService.refreshAnswerScore(exam, answerId);
            candidateService.refreshCandidateScore(exam, candidateId);
        });

        // 3. 颁发证书、同步错题；在事务提交后执行，避免失败时影响成绩
        answerService.handleAnswerFinished(answerId);
    }

    @Override
    public ExamMarkAdjustRespVO adjustScore(ExamMarkAdjustReqVO adjustReqVO, Long userId) {
        ExamAnswerDO oldAnswer = answerService.validateAnswerExists(adjustReqVO.getAnswerId());
        ExamExaminationDO exam = examService.validateExamPublished(oldAnswer.getExaminationId());
        ExamMarkAdjustRespVO respVO = transactionTemplate.execute(status -> {
            // 1.1 锁定考生、答卷，校验已完成
            ExamCandidateDO oldCandidate = candidateService.getCandidateForUpdate(oldAnswer.getCandidateId());
            ExamAnswerDO answer = answerService.getAnswerForUpdate(oldAnswer.getId());
            if (ObjUtil.notEqual(answer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus())) {
                throw exception(MARK_ADJUST_NOT_FINISHED);
            }
            // 1.2 校验分数有变化
            ExamAnswerQuestionDO question = validateQuestion(adjustReqVO.getId(), answer.getId(),
                    adjustReqVO.getScore());
            if (question.getFinalScore().compareTo(adjustReqVO.getScore()) == 0) {
                throw exception(MARK_SCORE_NOT_CHANGED);
            }

            // 2. 更新得分，并记录流水
            updateQuestionScore(question, adjustReqVO.getScore(), null, userId);
            markRecordMapper.insert(buildMarkRecord(answer, question,
                    ExamMarkActionTypeEnum.ADJUST.getType(), userId).setOldScore(question.getFinalScore())
                    .setNewScore(adjustReqVO.getScore()).setReason(adjustReqVO.getReason()));
            if (adjustReqVO.getScore().compareTo(question.getFullScore()) == 0) {
                userQuestionService.removeWrongQuestionByAnswer(
                        answer.getUserId(), question.getQuestionId(), answer.getId());
            }

            // 3. 更新答卷、考生的成绩
            ExamAnswerDO newAnswer = answerService.refreshAnswerScore(exam, answer.getId());
            ExamCandidateDO newCandidate = candidateService.refreshCandidateScore(exam, answer.getCandidateId());
            return new ExamMarkAdjustRespVO().setOldTotalScore(answer.getTotalScore())
                    .setNewTotalScore(newAnswer.getTotalScore()).setOldPassStatus(oldCandidate.getPassStatus())
                    .setNewPassStatus(newCandidate.getPassStatus());
        });

        // 4. 改分后及格的，自动颁发证书；在事务提交后执行，避免失败时影响成绩
        if (ObjUtil.notEqual(respVO.getOldPassStatus(), ExamPassStatusEnum.PASSED.getStatus())
                && ObjUtil.equal(respVO.getNewPassStatus(), ExamPassStatusEnum.PASSED.getStatus())) {
            certificateService.createCertificateByAuto(exam, candidateService.getCandidate(oldAnswer.getCandidateId()));
        }
        return respVO;
    }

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

    // TODO @AI：方法注释；
    private void updateQuestionScore(ExamAnswerQuestionDO question, BigDecimal score, String remark, Long userId) {
        Integer result = ExamScoreUtils.getResultByScore(score, question.getFullScore());
        answerService.updateAnswerQuestion(new ExamAnswerQuestionDO().setId(question.getId())
                .setFinalScore(score).setResult(result).setScoreRemark("人工评分").setMarkRemark(remark)
                .setMarkStatus(ExamQuestionMarkStatusEnum.MANUAL.getStatus()).setMarkerUserId(userId)
                .setMarkTime(LocalDateTime.now()));
    }

    // TODO @AI：方法注释；
    private ExamMarkRecordDO buildMarkRecord(ExamAnswerDO answer, ExamAnswerQuestionDO question,
                                             Integer actionType, Long userId) {
        return new ExamMarkRecordDO().setExaminationId(answer.getExaminationId()).setAnswerId(answer.getId())
                .setAnswerQuestionId(question.getId()).setQuestionId(question.getQuestionId())
                .setActionType(actionType).setOperatorUserId(userId);
    }

    // ========== 勘误 ==========

    // TODO DONE @AI：勘误为什么独立 service 呀。。。是不是要调整下噢；已合并入 ExamMarkService，删除独立 ExamCorrectionService
    @Override
    public ExamCorrectionResultRespVO createCorrection(ExamCorrectionSaveReqVO reqVO, Long userId) {
        // 1. 保存勘误；需要先提交，之后交卷的答卷才能按新答案判分
        ExamExaminationDO exam = examService.validateExamPublished(reqVO.getExaminationId());
        ExamExaminationDO.Correction correction = validateCorrection(exam, reqVO);
        examService.createExamCorrection(exam.getId(), correction);

        // 2. 逐份重新判分；每份答卷使用独立事务，单份失败不影响其它答卷
        ExamCorrectionResultRespVO respVO = new ExamCorrectionResultRespVO();
        List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionListByExaminationIdAndQuestionId(
                exam.getId(), correction.getQuestionId(), CORRECT_STATUSES);
        Map<Long, ExamAnswerDO> answerMap = answerService.getAnswerMap(
                convertSet(questions, ExamAnswerQuestionDO::getAnswerId));
        for (ExamAnswerQuestionDO question : questions) {
            ExamAnswerDO answer = answerMap.get(question.getAnswerId());
            try {
                List<ExamAnswerQuestionDO> wrongQuestions = new ArrayList<>();
                ExamAnswerDO newAnswer = transactionTemplate.execute(status -> correctQuestion(
                        exam, answer, question.getId(), correction, reqVO.getReason(), userId, respVO, wrongQuestions));
                // 3. 已出分的答卷：新答错的试题加入错题本，及格后自动颁发证书
                if (newAnswer != null && ObjUtil.equal(newAnswer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus())) {
                    answerService.handleAnswerFinished(exam, newAnswer, wrongQuestions);
                }
            } catch (Exception ex) {
                log.error("[createCorrection][考试({}) 答卷({}) 重新判分失败]", exam.getId(), answer.getId(), ex);
                respVO.setFailCount(respVO.getFailCount() + 1);
            }
        }
        return respVO;
    }

    /**
     * 重新判分单份答卷
     *
     * @param wrongQuestions 输出参数，勘误后新答错的试题
     * @return 重新判分的答卷；跳过时返回 null
     */
    private ExamAnswerDO correctQuestion(ExamExaminationDO exam, ExamAnswerDO answer, Long answerQuestionId,
                                         ExamExaminationDO.Correction correction, String reason, Long userId,
                                         ExamCorrectionResultRespVO respVO, List<ExamAnswerQuestionDO> wrongQuestions) {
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
        answerService.updateAnswerQuestion(new ExamAnswerQuestionDO().setId(question.getId())
                .setSnapshot(question.getSnapshot()).setResult(result.getResult())
                .setScoreRemark(result.getScoreRemark()).setAutoScore(result.getScore()).setFinalScore(result.getScore()));
        // 勘误后答对的试题，移出由这份答卷产生的错题；新答错的试题，出分后加入错题本
        if (ObjUtil.equal(result.getResult(), ExamAnswerResultEnum.RIGHT.getResult())) {
            userQuestionService.removeWrongQuestionByAnswer(
                    answer.getUserId(), question.getQuestionId(), answer.getId());
        } else if (ExamAnswerResultEnum.isWrong(result.getResult()) && !ExamAnswerResultEnum.isWrong(question.getResult())) {
            wrongQuestions.add(new ExamAnswerQuestionDO().setId(question.getId())
                    .setQuestionId(question.getQuestionId()).setResult(result.getResult()));
        }
        int change = result.getScore().compareTo(question.getFinalScore());
        respVO.setTotalCount(respVO.getTotalCount() + 1);
        if (change == 0) {
            return lockedAnswer;
        }

        // 3. 记录流水，并更新答卷、考生的成绩
        markRecordMapper.insert(buildMarkRecord(answer, question, ExamMarkActionTypeEnum.CORRECT.getType(), userId)
                .setOldScore(question.getFinalScore()).setNewScore(result.getScore()).setReason(reason));
        answerService.refreshAnswerScore(exam, answer.getId());
        candidateService.refreshCandidateScore(exam, answer.getCandidateId());
        if (change > 0) {
            respVO.setUpCount(respVO.getUpCount() + 1);
        } else {
            respVO.setDownCount(respVO.getDownCount() + 1);
        }
        return lockedAnswer;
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
        if (reqVO.getStandardAnswer() == null) {
            throw exception(EXAM_CORRECT_ANSWER_REQUIRED);
        }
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
    // TODO @AI：方法内注释；
    private ExamPaperQuestionDO getExamQuestion(ExamExaminationDO exam, Long questionId) {
        List<ExamPaperQuestionDO> paperQuestions = paperService.getPaperQuestionList(
                exam.getPaperId(), Collections.singleton(questionId));
        if (CollUtil.isNotEmpty(paperQuestions)) {
            return paperQuestions.get(0);
        }
        ExamAnswerQuestionDO answerQuestion = answerService.getAnswerQuestionByExaminationIdAndQuestionId(
                exam.getId(), questionId);
        if (answerQuestion == null) {
            return null;
        }
        return new ExamPaperQuestionDO().setQuestionId(questionId).setQuestionType(answerQuestion.getQuestionType())
                .setScore(answerQuestion.getFullScore()).setSnapshot(answerQuestion.getSnapshot());
    }

    // TODO @AI：方法注释；
    @VisibleForTesting
    ExamQuestionDO.StandardAnswer validateStandardAnswer(ExamPaperQuestionDO paperQuestion, ExamQuestionDO.StandardAnswer answer) {
        ExamQuestionSaveReqVO question = BeanUtils.toBean(paperQuestion.getSnapshot(), ExamQuestionSaveReqVO.class);
        question.setStandardAnswer(answer).setDefaultScore(paperQuestion.getScore());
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
