package cn.iocoder.yudao.module.exam.service.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerNoticeRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStateRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerEventMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamQuestionMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamSubmitTypeEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamQuestionScoreStatRespBO;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamScoreResultRespBO;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import cn.iocoder.yudao.module.exam.util.ExamScoreUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 考生答卷 Service 实现类
 *
 * 加锁顺序统一为：考生、答卷、答卷试题
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class ExamAnswerServiceImpl implements ExamAnswerService {

    /**
     * 违纪作废时，吊销证书的原因
     */
    private static final String VIOLATION_REVOKE_REASON = "违纪作废";
    /**
     * 考场状态返回的监考通知类型
     */
    private static final List<Integer> NOTICE_EVENT_TYPES = Arrays.asList(
            ExamEventTypeEnum.WARN.getType(), ExamEventTypeEnum.EXTEND.getType());
    /**
     * 考场状态最多返回的监考通知数量
     */
    private static final int NOTICE_MAX_COUNT = 5;

    @Resource
    private ExamAnswerMapper answerMapper;
    @Resource
    private ExamAnswerQuestionMapper answerQuestionMapper;
    @Resource
    private ExamAnswerEventMapper answerEventMapper;

    @Resource
    private ExamAnswerAudioRedisDAO answerAudioRedisDAO;

    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamCertificateService certificateService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamUserQuestionService userQuestionService;

    @Resource
    private AdminUserApi adminUserApi;

    @Resource
    private PasswordEncoder passwordEncoder;
    /**
     * 仅用于需要在事务外继续处理的场景：开考在事务外抽题洗牌；收卷与交卷在事务提交后才同步错题、颁发证书，失败时不影响成绩；
     * 收卷、交卷与违纪作废在事务外查询考生编号，使事务的首个查询就是加锁，避免锁等待后仍读取到旧快照
     */
    @Resource
    private TransactionTemplate transactionTemplate;

    // ========== 考生作答：开考 ==========

    @Override
    public Long startAnswer(ExamPortalAnswerStartReqVO startReqVO, String userIp, Long userId) {
        // 1.1 校验考试、考生
        ExamExaminationDO exam = examService.validateExamPublished(startReqVO.getExaminationId());
        ExamCandidateDO candidate = candidateService.validateCandidate(exam.getId(), userId);
        // 1.2 已有答题中的答卷，直接返回，不需要再输入口令（首次开考免查答卷表）
        ExamAnswerDO answeringAnswer = candidate.getAttemptCount() > 0
                ? answerMapper.selectByCandidateIdAndStatus(
                candidate.getId(), ExamAnswerStatusEnum.ANSWERING.getStatus()) : null;
        if (answeringAnswer != null
                && !ExamAnswerUtils.isTimeout(exam, answeringAnswer, LocalDateTime.now())) {
            return answeringAnswer.getId();
        }
        // 1.3 答题中的答卷已超时，先收卷
        if (answeringAnswer != null) {
            submitAnswer(answeringAnswer.getId(), ExamSubmitTypeEnum.TIMEOUT.getType());
            candidate = candidateService.getCandidate(candidate.getId());
        }
        // 1.4 校验是否允许开考，以及口令
        validateStartable(exam, candidate);
        validatePassword(exam, startReqVO.getPassword());

        // 2. 在事务外抽题与洗牌，避免事务持锁期间执行题库查询与 CPU 洗牌
        long sortSeed = RandomUtil.getSecureRandom().nextLong();
        ExamPaperDO paper = paperService.getPaper(exam.getPaperId());
        List<ExamPaperQuestionDO> drawQuestions = paperService.drawPaperQuestionList(paper, sortSeed);
        List<ExamPaperQuestionDO> paperQuestions = ExamAnswerUtils.shuffleQuestionList(
                drawQuestions, exam.getAntiCheatConfig(), sortSeed);

        // 3. 开考；并发时，由考生行锁串行处理
        Long candidateId = candidate.getId();
        return transactionTemplate.execute(status -> createAnswer(
                exam.getId(), candidateId, paper, sortSeed, paperQuestions, userIp));
    }

    @VisibleForTesting
    void validateStartable(ExamExaminationDO exam, ExamCandidateDO candidate) {
        List<ExamAnswerDO> answers = candidate.getAttemptCount() > 0
                ? getAnswerListByCandidateId(candidate.getId()) : Collections.emptyList();
        Integer displayStatus = ExamAnswerUtils.getDisplayStatus(exam, candidate, answers);
        if (ObjUtil.equal(displayStatus, ExamPortalExamStatusEnum.READY.getStatus())
                || ObjUtil.equal(displayStatus, ExamPortalExamStatusEnum.RETAKE.getStatus())) {
            if (ExamAnswerUtils.isPaused(exam)) {
                throw exception(EXAM_EXAMINATION_PAUSED);
            }
            return;
        }
        if (ObjUtil.equal(displayStatus, ExamPortalExamStatusEnum.NOT_STARTED.getStatus())) {
            throw exception(ANSWER_EXAM_NOT_STARTED);
        }
        if (ObjUtil.equal(displayStatus, ExamPortalExamStatusEnum.WAIT_SCORE.getStatus())) {
            throw exception(ANSWER_PREVIOUS_NOT_FINISHED);
        }
        if (ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus())) {
            throw exception(ANSWER_VIOLATION);
        }
        if (LocalDateTimeUtils.isAfterOrEqual(LocalDateTime.now(), ExamAnswerUtils.getCandidateEndTime(exam, candidate))) {
            throw exception(ANSWER_EXAM_ENDED);
        }
        if (ObjUtil.equal(displayStatus, ExamPortalExamStatusEnum.ENDED.getStatus())) {
            throw exception(ANSWER_LATE);
        }
        throw exception(ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.PASSED.getStatus())
                ? ANSWER_PASSED : ATTEMPT_COUNT_EXCEED);
    }

    @VisibleForTesting
    void validatePassword(ExamExaminationDO exam, String password) {
        if (StrUtil.isEmpty(exam.getAccessPassword())) {
            return;
        }
        if (StrUtil.isEmpty(password) || !passwordEncoder.matches(password, exam.getAccessPassword())) {
            throw exception(ANSWER_PASSWORD_ERROR);
        }
    }

    /**
     * 创建答卷；需要在事务中调用，会锁定考生
     *
     * @return 答卷编号；已有答题中的答卷时，返回它的编号
     */
    private Long createAnswer(Long examinationId, Long candidateId, ExamPaperDO paper, long sortSeed,
                              List<ExamPaperQuestionDO> paperQuestions, String userIp) {
        // 1.1 锁定考生后，重新校验；避免重复开考，或与移出、撤回考试并发
        ExamCandidateDO candidate = candidateService.getCandidateForUpdate(candidateId);
        candidateService.validateCandidateNormal(candidate);
        if (candidate.getAttemptCount() > 0) {
            ExamAnswerDO answeringAnswer = answerMapper.selectByCandidateIdAndStatus(
                    candidateId, ExamAnswerStatusEnum.ANSWERING.getStatus());
            if (answeringAnswer != null) {
                return answeringAnswer.getId();
            }
        }
        ExamExaminationDO exam = examService.validateExamPublished(examinationId);
        validateStartable(exam, candidate);
        // 1.2 抽题后考试更换了试卷，按新试卷重新抽题
        if (ObjUtil.notEqual(paper.getId(), exam.getPaperId())) {
            paper = paperService.getPaper(exam.getPaperId());
            List<ExamPaperQuestionDO> drawQuestions = paperService.drawPaperQuestionList(paper, sortSeed);
            paperQuestions = ExamAnswerUtils.shuffleQuestionList(drawQuestions, exam.getAntiCheatConfig(), sortSeed);
        }

        // 2.1 插入答卷
        LocalDateTime now = LocalDateTime.now().withNano(0);
        ExamAnswerDO answer = new ExamAnswerDO().setExaminationId(examinationId).setPaperId(paper.getId())
                .setCandidateId(candidateId).setUserId(candidate.getUserId())
                .setAttemptIndex(candidate.getAttemptCount() + 1).setSessionToken("")
                .setStartTime(now).setDeadlineTime(ExamAnswerUtils.getDeadlineTime(exam, candidate, now))
                .setSwitchCount(0).setTotalCount(paperQuestions.size()).setFullScore(exam.getFullScore())
                .setObjectiveScore(BigDecimal.ZERO).setSubjectiveScore(BigDecimal.ZERO).setTotalScore(BigDecimal.ZERO)
                .setStatus(ExamAnswerStatusEnum.ANSWERING.getStatus())
                .setMarkStatus(ExamAnswerMarkStatusEnum.NONE.getStatus()).setUserIp(userIp);
        answerMapper.insert(answer);
        // 2.2 插入答卷试题
        List<ExamAnswerQuestionDO> questions = new ArrayList<>();
        for (ExamPaperQuestionDO paperQuestion : paperQuestions) {
            questions.add(new ExamAnswerQuestionDO().setAnswerId(answer.getId()).setExaminationId(examinationId)
                    .setQuestionId(paperQuestion.getQuestionId()).setSectionKey(paperQuestion.getSectionKey())
                    .setQuestionType(paperQuestion.getQuestionType()).setSort(questions.size() + 1)
                    .setFullScore(paperQuestion.getScore()).setSnapshot(paperQuestion.getSnapshot())
                    .setOptionOrder(ExamAnswerUtils.getOptionOrder(paperQuestion, exam.getAntiCheatConfig(), sortSeed))
                    .setUserAnswer(new ArrayList<>()).setFlagged(false)
                    .setResult(ExamAnswerResultEnum.NONE.getResult()).setAutoScore(BigDecimal.ZERO)
                    .setFinalScore(BigDecimal.ZERO).setMarkStatus(ExamQuestionMarkStatusEnum.AUTO.getStatus()));
        }
        answerQuestionMapper.insertBatch(questions);
        // 2.3 增加已考次数
        candidateService.updateCandidateAttemptCountIncr(candidateId);
        return answer.getId();
    }

    // ========== 考生作答：进入考场 ==========

    @Override
    public ExamPortalAnswerEnterRespVO enterAnswer(ExamPortalAnswerEnterReqVO enterReqVO, Long userId) {
        // 1. 校验本人的答卷；已超时的答卷，先收卷
        ExamAnswerDO answer = validateAnswer(enterReqVO.getAnswerId(), userId);
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        if (isAnswering(answer) && ExamAnswerUtils.isTimeout(exam, answer, LocalDateTime.now())) {
            submitAnswer(answer.getId(), ExamSubmitTypeEnum.TIMEOUT.getType());
            answer = validateAnswer(enterReqVO.getAnswerId(), userId);
        }
        ExamPortalAnswerEnterRespVO respVO = new ExamPortalAnswerEnterRespVO();

        // 2. 更新会话令牌：单设备作答时每次进入都生成新令牌，原设备在下次心跳、保存时被踢下线
        String sessionToken = StrUtil.isEmpty(answer.getSessionToken()) || ExamAnswerUtils.isSingleSession(exam)
                ? IdUtil.fastSimpleUUID() : answer.getSessionToken();
        LocalDateTime now = LocalDateTime.now();
        ExamAnswerDO updateObj = new ExamAnswerDO().setSessionToken(sessionToken).setLastHeartbeatTime(now);
        int updateCount = isAnswering(answer) ? answerMapper.updateByIdAndStatus(answer.getId(),
                ExamAnswerStatusEnum.ANSWERING.getStatus(), updateObj) : 0;
        if (updateCount == 0) {
            respVO.setResult(ExamPortalAnswerResultEnum.SUBMITTED.getResult());
            fillState(respVO, answer, exam, true);
            return respVO;
        }
        answer.setSessionToken(sessionToken).setLastHeartbeatTime(now);
        respVO.setResult(ExamPortalAnswerResultEnum.OK.getResult());
        fillState(respVO, answer, exam, true);

        // 3. 拼接试题
        ExamPaperDO paper = paperService.getPaper(answer.getPaperId());
        List<ExamAnswerQuestionDO> questions = answerQuestionMapper.selectListByAnswerId(answer.getId());
        Map<Long, Integer> audioPlayCountMap = answerAudioRedisDAO.getPlayCountMap(answer.getId());
        respVO.setSessionToken(sessionToken).setExaminationId(exam.getId()).setExamName(exam.getName())
                .setFullScore(answer.getFullScore())
                .setMinSubmitTime(answer.getStartTime().plusMinutes(exam.getMinSubmitMinutes()))
                .setWatermarkEnabled(ExamAnswerUtils.isWatermarkEnabled(exam))
                .setForbidCopy(ExamAnswerUtils.isForbidCopy(exam))
                .setSections(convertList(paper.getSections(), section -> new ExamPortalAnswerEnterRespVO.Section()
                        .setKey(section.getKey()).setTitle(section.getTitle())))
                .setQuestions(convertList(questions, question -> buildPortalAnswerQuestion(
                        question, audioPlayCountMap.getOrDefault(question.getId(), 0))));
        return respVO;
    }

    /**
     * 构建考场试题：只包含答题需要的字段，不返回标准答案、解析与判分规则
     *
     * @param question 答卷试题
     * @param audioPlayCount 听力音频已播放次数
     * @return 考场试题
     */
    private ExamPortalAnswerEnterRespVO.Question buildPortalAnswerQuestion(ExamAnswerQuestionDO question,
                                                                           Integer audioPlayCount) {
        ExamQuestionDO.Snapshot snapshot = question.getSnapshot();
        Map<String, ExamQuestionDO.Option> optionMap = convertMap(snapshot.getOptions(), ExamQuestionDO.Option::getKey);
        boolean blank = ObjUtil.equal(question.getQuestionType(), ExamQuestionTypeEnum.BLANK.getType());
        return new ExamPortalAnswerEnterRespVO.Question().setId(question.getId()).setSectionKey(question.getSectionKey())
                .setSort(question.getSort()).setType(question.getQuestionType()).setFullScore(question.getFullScore())
                .setRuleText(ExamAnswerUtils.getRuleText(snapshot)).setStem(snapshot.getStem())
                .setMediaConfig(snapshot.getMediaConfig()).setAudioPlayCount(audioPlayCount)
                .setOptions(convertList(question.getOptionOrder(), optionMap::get))
                .setBlankCount(blank ? ExamQuestionUtils.getBlankCount(snapshot.getStem()) : null)
                .setAllowAttachment(snapshot.getAllowAttachment()).setUserAnswer(question.getUserAnswer())
                .setFlagged(question.getFlagged());
    }

    // ========== 考生作答：作答 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamPortalAnswerStateRespVO saveAnswerList(ExamPortalAnswerSaveReqVO saveReqVO, Long userId) {
        // 1. 锁定答卷，与收卷互斥，避免判分后答案仍被修改
        ExamAnswerDO answer = validateAnswerForUpdate(saveReqVO.getAnswerId(), userId);
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        ExamPortalAnswerStateRespVO respVO = new ExamPortalAnswerStateRespVO()
                .setResult(getSessionResult(exam, answer, saveReqVO.getSessionToken()));
        fillState(respVO, answer, exam, false);
        // 考试暂停期间不保存作答，由前端保留未保存的答案，恢复后再提交
        if (!ExamPortalAnswerResultEnum.OK.getResult().equals(respVO.getResult()) || ExamAnswerUtils.isPaused(exam)) {
            return respVO;
        }

        // 2. 按答卷试题更新作答与标记；同一试题重复提交时，以最后一次为准
        List<ExamAnswerQuestionDO> questions = answerQuestionMapper.selectListByAnswerIdAndIds(
                answer.getId(), convertSet(saveReqVO.getItems(), ExamPortalAnswerItemReqVO::getId));
        Map<Long, ExamAnswerQuestionDO> questionMap = convertMap(questions, ExamAnswerQuestionDO::getId);
        Map<Long, ExamAnswerQuestionDO> updateMap = new LinkedHashMap<>();
        for (ExamPortalAnswerItemReqVO item : saveReqVO.getItems()) {
            List<String> userAnswer = ExamAnswerUtils.validateUserAnswer(questionMap.get(item.getId()), item.getUserAnswer());
            updateMap.put(item.getId(), new ExamAnswerQuestionDO().setId(item.getId())
                    .setUserAnswer(userAnswer).setFlagged(item.getFlagged()));
        }
        answerQuestionMapper.updateBatch(updateMap.values());
        return respVO;
    }

    @Override
    public ExamPortalAnswerStateRespVO heartbeat(ExamPortalAnswerBaseReqVO reqVO, Long userId) {
        // 1. 校验会话
        ExamAnswerDO answer = validateAnswer(reqVO.getAnswerId(), userId);
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        Integer result = getSessionResult(exam, answer, reqVO.getSessionToken());
        // 2.1 已超时：定时任务没有启用时，也能及时收卷；若刚好被补时、暂停导致未收卷，则重新读取并按最新状态返回
        if (isAnswering(answer) && ExamPortalAnswerResultEnum.SUBMITTED.getResult().equals(result)) {
            if (!submitAnswer(answer.getId(), ExamSubmitTypeEnum.TIMEOUT.getType())) {
                answer = validateAnswer(reqVO.getAnswerId(), userId);
                exam = examService.getExam(answer.getExaminationId());
                result = getSessionResult(exam, answer, reqVO.getSessionToken());
            }
        }
        // 2.2 正常：补查切屏上限，未达到时更新心跳时间
        if (ExamPortalAnswerResultEnum.OK.getResult().equals(result)) {
            if (submitIfSwitchExceeded(exam, answer)) {
                result = ExamPortalAnswerResultEnum.SUBMITTED.getResult();
            } else {
                ExamAnswerDO updateObj = new ExamAnswerDO().setLastHeartbeatTime(LocalDateTime.now());
                answerMapper.updateByIdAndStatus(answer.getId(), ExamAnswerStatusEnum.ANSWERING.getStatus(), updateObj);
            }
        }
        ExamPortalAnswerStateRespVO respVO = new ExamPortalAnswerStateRespVO().setResult(result);
        fillState(respVO, answer, exam, true);
        return respVO;
    }

    @Override
    public ExamPortalAnswerStateRespVO reportSwitch(ExamPortalAnswerBaseReqVO reqVO, String userIp, Long userId) {
        // 1. 校验会话
        ExamAnswerDO answer = validateAnswer(reqVO.getAnswerId(), userId);
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        ExamPortalAnswerStateRespVO respVO = new ExamPortalAnswerStateRespVO()
                .setResult(getSessionResult(exam, answer, reqVO.getSessionToken()));
        // 考试暂停期间，考生可以离开考场页面，不记录切屏
        if (ExamPortalAnswerResultEnum.OK.getResult().equals(respVO.getResult()) && !ExamAnswerUtils.isPaused(exam)) {
            // 2. 记录切屏事件，并增加切屏次数；达到上限时的收卷需要在事务外执行
            Long answerId = answer.getId();
            transactionTemplate.executeWithoutResult(status -> {
                answerEventMapper.insert(new ExamAnswerEventDO().setExaminationId(exam.getId()).setAnswerId(answerId)
                        .setEventType(ExamEventTypeEnum.SWITCH_SCREEN.getType()).setUserIp(userIp));
                answerMapper.updateSwitchCountIncr(answerId);
            });
            // 3. 达到上限，自动收卷
            answer = validateAnswer(answerId, userId);
            if (submitIfSwitchExceeded(exam, answer)) {
                respVO.setResult(ExamPortalAnswerResultEnum.SUBMITTED.getResult());
            }
        }
        fillState(respVO, answer, exam, true);
        return respVO;
    }

    /**
     * 切屏次数达到上限时，自动收卷；收卷放在事务外，避免判分时间过长。考试暂停期间不收卷
     *
     * @return 是否已收卷
     */
    private boolean submitIfSwitchExceeded(ExamExaminationDO exam, ExamAnswerDO answer) {
        int maxSwitchCount = ExamAnswerUtils.getMaxSwitchCount(exam);
        if (ObjUtil.equal(maxSwitchCount, ExamExaminationDO.UNLIMITED) || answer.getSwitchCount() < maxSwitchCount
                || ExamAnswerUtils.isPaused(exam)) {
            return false;
        }
        submitAnswer(answer.getId(), ExamSubmitTypeEnum.SWITCH.getType());
        // 收卷前考试可能刚被暂停，以答卷的最新状态为准
        ExamAnswerDO newAnswer = validateAnswerExists(answer.getId());
        return !isAnswering(newAnswer);
    }

    @Override
    public ExamPortalAnswerPlayAudioRespVO playAudio(ExamPortalAnswerPlayAudioReqVO reqVO, Long userId) {
        // 1.1 校验本人的答卷，且在答题中、会话有效
        ExamAnswerDO answer = validateAnswer(reqVO.getAnswerId(), userId);
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        Integer result = getSessionResult(exam, answer, reqVO.getSessionToken());
        if (ExamPortalAnswerResultEnum.SUBMITTED.getResult().equals(result)) {
            throw exception(ANSWER_NOT_ANSWERING);
        }
        if (ExamPortalAnswerResultEnum.KICKED.getResult().equals(result)) {
            throw exception(ANSWER_SESSION_INVALID);
        }
        if (ExamAnswerUtils.isPaused(exam)) {
            throw exception(EXAM_EXAMINATION_PAUSED);
        }
        // 1.2 校验试题属于该答卷，且有听力音频
        ExamAnswerQuestionDO question = answerQuestionMapper.selectByIdAndAnswerId(reqVO.getQuestionId(), answer.getId());
        ExamQuestionDO.MediaConfig mediaConfig = question != null ? question.getSnapshot().getMediaConfig() : null;
        if (mediaConfig == null || StrUtil.isEmpty(mediaConfig.getAudioUrl())) {
            throw exception(ANSWER_AUDIO_NOT_EXISTS);
        }

        // 2. 增加播放次数；超过上限时不增加
        Integer limit = mediaConfig.getAudioPlayLimit();
        int playCount = answerAudioRedisDAO.incrementPlayCount(answer.getId(), question.getId(), limit);
        if (playCount < 0) {
            throw exception(ANSWER_AUDIO_PLAY_EXCEED);
        }
        boolean limited = limit != null && limit > 0;
        return new ExamPortalAnswerPlayAudioRespVO().setAudioPlayCount(playCount)
                .setAudioPlayLimit(limited ? limit : null).setRemainingCount(limited ? limit - playCount : null);
    }

    // ========== 考生作答：交卷 ==========

    @Override
    public ExamPortalAnswerStateRespVO submitAnswer(ExamPortalAnswerBaseReqVO reqVO, Long userId) {
        Long candidateId = validateAnswer(reqVO.getAnswerId(), userId).getCandidateId();
        ExamPortalAnswerStateRespVO respVO = new ExamPortalAnswerStateRespVO();
        ExamExaminationDO[] examHolder = new ExamExaminationDO[1];
        boolean[] finished = new boolean[1];
        List<ExamAnswerQuestionDO> wrongQuestions = new ArrayList<>();
        // 1. 同一事务内按 考生 -> 答卷 的顺序加锁，收卷并自动判分
        ExamAnswerDO answer = transactionTemplate.execute(status -> {
            ExamCandidateDO candidate = candidateService.getCandidateForUpdate(candidateId);
            ExamAnswerDO lockedAnswer = answerMapper.selectByIdForUpdate(reqVO.getAnswerId());
            ExamExaminationDO exam = examService.getExam(lockedAnswer.getExaminationId());
            examHolder[0] = exam;
            respVO.setResult(getSessionResult(exam, lockedAnswer, reqVO.getSessionToken()));
            if (ExamPortalAnswerResultEnum.OK.getResult().equals(respVO.getResult())) {
                if (ExamAnswerUtils.isPaused(exam)) {
                    throw exception(EXAM_EXAMINATION_PAUSED);
                }
                validateMinSubmitTime(exam, lockedAnswer);
            }
            if (isAnswering(lockedAnswer) && !ExamPortalAnswerResultEnum.KICKED.getResult().equals(respVO.getResult())) {
                LocalDateTime now = LocalDateTime.now();
                boolean timeout = LocalDateTimeUtils.isAfterOrEqual(now, lockedAnswer.getDeadlineTime());
                finished[0] = judgeAnswer(exam, candidate, lockedAnswer,
                        timeout ? ExamSubmitTypeEnum.TIMEOUT.getType() : ExamSubmitTypeEnum.MANUAL.getType(),
                        timeout ? lockedAnswer.getDeadlineTime() : now, wrongQuestions);
            }
            return lockedAnswer;
        });

        // 2. 出分后，同步错题、颁发证书；放在事务外，失败时不影响成绩
        if (finished[0]) {
            handleAnswerFinished(examHolder[0], answer, wrongQuestions);
        }
        fillState(respVO, answer, examHolder[0], isAnswering(answer));
        return respVO;
    }

    @VisibleForTesting
    void validateMinSubmitTime(ExamExaminationDO exam, ExamAnswerDO answer) {
        LocalDateTime now = LocalDateTime.now();
        // 剩余时间不足时，到达截止时间也允许交卷
        if (ObjUtil.notEqual(exam.getMinSubmitMinutes(), ExamExaminationDO.UNLIMITED)
                && now.isBefore(answer.getDeadlineTime())
                && Duration.between(answer.getStartTime(), now).toMinutes() < exam.getMinSubmitMinutes()) {
            throw exception(ANSWER_MIN_SUBMIT, exam.getMinSubmitMinutes());
        }
    }

    @VisibleForTesting
    ExamAnswerDO validateAnswer(Long id, Long userId) {
        ExamAnswerDO answer = answerMapper.selectByIdAndUserId(id, userId);
        if (answer == null) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        return answer;
    }

    @VisibleForTesting
    ExamAnswerDO validateAnswerForUpdate(Long id, Long userId) {
        ExamAnswerDO answer = answerMapper.selectByIdForUpdate(id);
        if (answer == null || ObjUtil.notEqual(answer.getUserId(), userId)) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        return answer;
    }

    private Integer getSessionResult(ExamExaminationDO exam, ExamAnswerDO answer, String sessionToken) {
        if (!isAnswering(answer) || ExamAnswerUtils.isTimeout(exam, answer, LocalDateTime.now())) {
            return ExamPortalAnswerResultEnum.SUBMITTED.getResult();
        }
        return StrUtil.isNotEmpty(sessionToken) && sessionToken.equals(answer.getSessionToken())
                ? ExamPortalAnswerResultEnum.OK.getResult() : ExamPortalAnswerResultEnum.KICKED.getResult();
    }

    /**
     * 填充考场状态
     *
     * @param respVO 考场状态
     * @param answer 答卷
     * @param exam 考试
     * @param noticeRequired 是否返回切屏上限与监考通知；频繁调用的保存接口不需要返回
     */
    private void fillState(ExamPortalAnswerStateRespVO respVO, ExamAnswerDO answer, ExamExaminationDO exam,
                           boolean noticeRequired) {
        respVO.setServerTime(LocalDateTime.now()).setDeadlineTime(answer.getDeadlineTime())
                .setPaused(ExamAnswerUtils.isPaused(exam)).setSwitchCount(answer.getSwitchCount());
        if (!noticeRequired) {
            return;
        }
        // 只返回最近的监考通知，按发送时间正序；前端按事件编号去重
        List<ExamAnswerEventDO> events = answerEventMapper.selectListByAnswerIdAndEventTypes(
                answer.getId(), NOTICE_EVENT_TYPES, NOTICE_MAX_COUNT);
        events = CollUtil.reverseNew(events);
        respVO.setMaxSwitchCount(ExamAnswerUtils.getMaxSwitchCount(exam))
                .setNotices(convertList(events, event -> new ExamPortalAnswerNoticeRespVO().setId(event.getId())
                        .setEventType(event.getEventType()).setMessage(event.getPayload().getMessage())
                        .setMinutes(event.getPayload().getMinutes()).setCreateTime(event.getCreateTime())));
    }

    // ========== 收卷与判分 ==========

    @Override
    public boolean submitAnswer(Long id, Integer submitType) {
        ExamAnswerDO preAnswer = answerMapper.selectById(id);
        if (preAnswer == null || !isAnswering(preAnswer)) {
            return false;
        }
        // 1. 收卷并判分：按 考生 -> 答卷 的顺序加锁，与勘误、违纪作废等互斥
        ExamExaminationDO[] examHolder = new ExamExaminationDO[1];
        List<ExamAnswerQuestionDO> wrongQuestions = new ArrayList<>();
        ExamAnswerDO answer = transactionTemplate.execute(status -> {
            ExamCandidateDO candidate = candidateService.getCandidateForUpdate(preAnswer.getCandidateId());
            ExamAnswerDO lockedAnswer = answerMapper.selectByIdForUpdate(id);
            if (!isAnswering(lockedAnswer)) {
                return null;
            }
            LocalDateTime now = LocalDateTime.now();
            boolean timeout = ObjUtil.equal(submitType, ExamSubmitTypeEnum.TIMEOUT.getType());
            // 等待锁期间，可能刚完成补时
            if (timeout && now.isBefore(lockedAnswer.getDeadlineTime())) {
                return null;
            }
            examHolder[0] = examService.getExam(lockedAnswer.getExaminationId());
            // 考试暂停期间不自动收卷，只允许监考强制收卷
            if (ExamAnswerUtils.isPaused(examHolder[0])
                    && ObjUtil.notEqual(submitType, ExamSubmitTypeEnum.FORCE.getType())) {
                return null;
            }
            judgeAnswer(examHolder[0], candidate, lockedAnswer, submitType,
                    timeout ? lockedAnswer.getDeadlineTime() : now, wrongQuestions);
            return lockedAnswer;
        });
        if (answer == null) {
            return false;
        }

        // 2. 出分后，同步错题、颁发证书；放在事务外，失败时不影响成绩
        if (ExamAnswerUtils.isFinished(answer)) {
            handleAnswerFinished(examHolder[0], answer, wrongQuestions);
        }
        return true;
    }

    /**
     * 对答题中的答卷判分，流转为待阅卷或已完成；需要在调用方的事务内，且已锁定考生与答卷
     *
     * @param exam 考试，需要在锁内读取，才能使用最新的勘误
     * @param wrongQuestions 输出参数，收集答错、部分正确的试题，用于出分后同步错题
     * @return 是否已出分，即没有需要人工阅卷的试题
     */
    private boolean judgeAnswer(ExamExaminationDO exam, ExamCandidateDO candidate, ExamAnswerDO answer,
                                Integer submitType, LocalDateTime submitTime,
                                List<ExamAnswerQuestionDO> wrongQuestions) {
        Long id = answer.getId();
        Map<Long, ExamExaminationDO.Correction> correctionMap = convertMap(
                CollUtil.emptyIfNull(exam.getCorrections()), ExamExaminationDO.Correction::getQuestionId);

        // 1. 逐题判分，批量写回
        List<ExamAnswerQuestionDO> questions = answerQuestionMapper.selectListByAnswerId(id);
        List<ExamAnswerQuestionDO> updateList = new ArrayList<>(questions.size());
        BigDecimal objectiveScore = BigDecimal.ZERO;
        BigDecimal subjectiveScore = BigDecimal.ZERO;
        boolean manual = false;
        for (ExamAnswerQuestionDO question : questions) {
            ExamExaminationDO.Correction correction = correctionMap.get(question.getQuestionId());
            ExamScoreResultRespBO result = ExamScoreUtils.evaluateQuestion(question, correction);
            boolean questionManual = Boolean.TRUE.equals(result.getManual());
            manual = manual || questionManual;
            if (ObjUtil.equal(question.getQuestionType(), ExamQuestionTypeEnum.ESSAY.getType())) {
                subjectiveScore = subjectiveScore.add(result.getScore());
            } else {
                objectiveScore = objectiveScore.add(result.getScore());
            }
            if (ExamAnswerResultEnum.isWrong(result.getResult())) {
                wrongQuestions.add(new ExamAnswerQuestionDO().setId(question.getId())
                        .setQuestionId(question.getQuestionId()).setResult(result.getResult()));
            }
            updateList.add(new ExamAnswerQuestionDO().setId(question.getId())
                    .setSnapshot(correction != null ? question.getSnapshot() : null)
                    .setResult(result.getResult()).setAutoScore(result.getScore()).setFinalScore(result.getScore())
                    .setScoreRemark(result.getScoreRemark())
                    .setMarkStatus(questionManual ? ExamQuestionMarkStatusEnum.PENDING.getStatus()
                            : ExamQuestionMarkStatusEnum.AUTO.getStatus()));
        }
        answerQuestionMapper.updateBatch(updateList);

        // 2. 更新答卷的状态与分值；有待阅卷的试题时，不计算是否及格
        BigDecimal totalScore = objectiveScore.add(subjectiveScore);
        Integer status = manual ? ExamAnswerStatusEnum.MARKING.getStatus() : ExamAnswerStatusEnum.FINISHED.getStatus();
        Integer markStatus = manual ? ExamAnswerMarkStatusEnum.PENDING.getStatus()
                : ExamAnswerMarkStatusEnum.NONE.getStatus();
        Boolean passed = manual ? null : totalScore.compareTo(exam.getPassScore()) >= 0;
        answer.setStatus(status).setMarkStatus(markStatus).setSubmitType(submitType).setSubmitTime(submitTime)
                .setObjectiveScore(objectiveScore).setSubjectiveScore(subjectiveScore).setTotalScore(totalScore)
                .setPassed(passed);
        ExamAnswerDO updateObj = new ExamAnswerDO().setId(id).setStatus(status).setMarkStatus(markStatus)
                .setSubmitType(submitType).setSubmitTime(submitTime)
                .setObjectiveScore(objectiveScore).setSubjectiveScore(subjectiveScore).setTotalScore(totalScore)
                .setPassed(passed);
        answerMapper.updateById(updateObj);
        // 3. 更新考生的最终成绩
        candidateService.refreshCandidateScore(exam, candidate, answer);
        return !manual;
    }

    @Override
    public ExamAnswerDO refreshAnswerScore(ExamExaminationDO exam, Long id) {
        // 1. 按题型汇总：简答题为主观分，其它为客观分
        BigDecimal objectiveScore = BigDecimal.ZERO;
        BigDecimal subjectiveScore = BigDecimal.ZERO;
        boolean pending = false;
        List<ExamAnswerQuestionDO> questions = answerQuestionMapper.selectListByAnswerId(id);
        for (ExamAnswerQuestionDO question : questions) {
            if (ObjUtil.equal(question.getQuestionType(), ExamQuestionTypeEnum.ESSAY.getType())) {
                subjectiveScore = subjectiveScore.add(question.getFinalScore());
            } else {
                objectiveScore = objectiveScore.add(question.getFinalScore());
            }
            pending = pending || ObjUtil.equal(question.getMarkStatus(),
                    ExamQuestionMarkStatusEnum.PENDING.getStatus());
        }

        // 2. 更新答卷；还有待阅卷的试题时，不计算是否及格
        BigDecimal totalScore = objectiveScore.add(subjectiveScore);
        ExamAnswerDO updateObj = new ExamAnswerDO().setId(id).setObjectiveScore(objectiveScore)
                .setSubjectiveScore(subjectiveScore).setTotalScore(totalScore)
                .setPassed(pending ? null : totalScore.compareTo(exam.getPassScore()) >= 0);
        answerMapper.updateById(updateObj);
        return updateObj;
    }

    @Override
    public void handleAnswerFinished(Long answerId) {
        ExamAnswerDO answer = validateAnswerExists(answerId);
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        handleAnswerFinished(exam, answer, null);
    }

    @Override
    public void handleAnswerFinished(ExamExaminationDO exam, ExamAnswerDO answer,
                                     List<ExamAnswerQuestionDO> wrongQuestions) {
        // 1. 同步错题；答案未到可见时机时，由错题本隐藏答案与解析，永不公布答案的考试不同步
        if (ObjUtil.notEqual(exam.getStandardAnswerVisibleType(), ExamStandardAnswerVisibleTypeEnum.NEVER.getType())
                && (wrongQuestions == null || CollUtil.isNotEmpty(wrongQuestions))) {
            createWrongQuestionList(answer, wrongQuestions);
        }
        // 2. 颁发证书；成绩未公布、不及格时，由证书 Service 跳过
        ExamCandidateDO candidate = candidateService.getCandidate(answer.getCandidateId());
        certificateService.createCertificateByAuto(exam, candidate);
    }

    /**
     * 同步答卷的错题；失败时只记录日志，不影响成绩
     */
    private void createWrongQuestionList(ExamAnswerDO answer, List<ExamAnswerQuestionDO> wrongQuestions) {
        try {
            userQuestionService.createWrongQuestionListByAnswer(answer, wrongQuestions);
        } catch (Exception ex) {
            log.error("[createWrongQuestionList][答卷({}) 同步错题失败]", answer.getId(), ex);
        }
    }

    private boolean isAnswering(ExamAnswerDO answer) {
        return ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.ANSWERING.getStatus());
    }

    // ========== 监考处置 ==========

    @Override
    public void warnAnswer(Long id, String message, Long operatorUserId) {
        // 1. 校验答卷存在，且答题中
        ExamAnswerDO answer = validateAnswerExists(id);
        if (!isAnswering(answer)) {
            throw exception(ANSWER_NOT_ANSWERING);
        }

        // 2. 记录警告事件，由考场状态通知考生
        createOperatorEvent(answer, ExamEventTypeEnum.WARN.getType(),
                new ExamAnswerEventDO.Payload().setMessage(message), operatorUserId);
    }

    @Override
    public void extendAnswer(Long id, Integer minutes, String reason, Long operatorUserId) {
        // 1. 校验答卷存在；放在事务外，避免锁等待后仍读取到旧快照
        ExamAnswerDO oldAnswer = validateAnswerExists(id);

        transactionTemplate.executeWithoutResult(status -> {
            // 2. 按 考生 -> 答卷 的顺序加锁后，再查询考试
            ExamCandidateDO candidate = candidateService.getCandidateForUpdate(oldAnswer.getCandidateId());
            ExamAnswerDO answer = validateAnswerAnsweringForUpdate(id);
            ExamExaminationDO exam = examService.getExam(answer.getExaminationId());

            // 3. 更新考生的个人加时；超过考试的截止时间时，同时延后个人截止时间，否则补时会被截断
            LocalDateTime deadlineTime = answer.getDeadlineTime().plusMinutes(minutes);
            candidate.setExtraMinutes(candidate.getExtraMinutes() + minutes).setAdjustReason(reason);
            if (deadlineTime.isAfter(ExamAnswerUtils.getCandidateEndTime(exam, candidate))) {
                candidate.setCustomEndTime(deadlineTime);
            }
            candidateService.updateCandidateAdjust(candidate);

            // 4. 更新答卷的截止时间，并通知考生
            ExamAnswerDO updateObj = new ExamAnswerDO().setId(id).setDeadlineTime(deadlineTime);
            answerMapper.updateById(updateObj);
            createOperatorEvent(answer, ExamEventTypeEnum.EXTEND.getType(),
                    new ExamAnswerEventDO.Payload().setMessage(reason).setMinutes(minutes), operatorUserId);
        });
    }

    @Override
    public void forceSubmitAnswer(Long id, Long operatorUserId) {
        // 1. 校验答卷存在
        ExamAnswerDO answer = validateAnswerExists(id);
        // 2. 收卷；答卷不在答题中时，提示错误
        if (!submitAnswer(id, ExamSubmitTypeEnum.FORCE.getType())) {
            throw exception(ANSWER_NOT_ANSWERING);
        }
        // 3. 记录强制收卷事件
        createOperatorEvent(answer, ExamEventTypeEnum.FORCE_SUBMIT.getType(), null, operatorUserId);
    }

    @Override
    public void violateAnswer(Long id, String reason, Long operatorUserId) {
        // 1. 校验答卷存在，且考试已发布；放在事务外，避免锁等待后仍读取到旧快照
        ExamAnswerDO oldAnswer = validateAnswerExists(id);
        examService.validateExamPublished(oldAnswer.getExaminationId());

        transactionTemplate.executeWithoutResult(status -> {
            // 2. 按 考生 -> 答卷 的顺序加锁后，重新查询考试，使用最新的作答与勘误
            ExamCandidateDO candidate = candidateService.getCandidateForUpdate(oldAnswer.getCandidateId());
            ExamAnswerDO answer = answerMapper.selectByIdForUpdate(id);
            if (ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.INVALID.getStatus())) {
                throw exception(ANSWER_NOT_ANSWERING);
            }
            ExamExaminationDO exam = examService.validateExamPublished(answer.getExaminationId());

            // 3.1 答题中的答卷，先收卷判分；保留成绩，解除违纪时按阅卷状态恢复
            if (isAnswering(answer)) {
                judgeAnswer(exam, candidate, answer, ExamSubmitTypeEnum.FORCE.getType(), LocalDateTime.now(),
                        new ArrayList<>());
            }
            // 3.2 答卷作废
            ExamAnswerDO updateObj = new ExamAnswerDO().setId(id).setStatus(ExamAnswerStatusEnum.INVALID.getStatus());
            answerMapper.updateById(updateObj);

            // 4. 锁定考生的成绩，并吊销已颁发的证书
            candidateService.updateCandidateViolation(answer.getCandidateId());
            certificateService.revokeCertificateByExaminationIdAndUserId(exam.getId(), answer.getUserId(),
                    VIOLATION_REVOKE_REASON);
            createOperatorEvent(answer, ExamEventTypeEnum.VIOLATION.getType(),
                    new ExamAnswerEventDO.Payload().setMessage(reason), operatorUserId);
        });
    }

    @Override
    public void restoreInvalidAnswerList(Long candidateId) {
        // 按作废前的阅卷状态恢复：还有待阅卷的试题时，恢复为待阅卷
        List<ExamAnswerDO> answers = answerMapper.selectListByCandidateIds(Collections.singleton(candidateId));
        List<ExamAnswerDO> invalidAnswers = filterList(answers, answer -> ObjUtil.equal(
                answer.getStatus(), ExamAnswerStatusEnum.INVALID.getStatus()));
        for (ExamAnswerDO answer : invalidAnswers) {
            Integer status = ObjUtil.equal(answer.getMarkStatus(), ExamAnswerMarkStatusEnum.PENDING.getStatus())
                    ? ExamAnswerStatusEnum.MARKING.getStatus() : ExamAnswerStatusEnum.FINISHED.getStatus();
            ExamAnswerDO updateObj = new ExamAnswerDO().setId(answer.getId()).setStatus(status);
            answerMapper.updateById(updateObj);
        }
    }

    @VisibleForTesting
    ExamAnswerDO validateAnswerAnsweringForUpdate(Long id) {
        ExamAnswerDO answer = answerMapper.selectByIdForUpdate(id);
        if (answer == null) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        if (!isAnswering(answer)) {
            throw exception(ANSWER_NOT_ANSWERING);
        }
        return answer;
    }

    private void createOperatorEvent(ExamAnswerDO answer, Integer eventType, ExamAnswerEventDO.Payload payload,
                                     Long operatorUserId) {
        ExamAnswerEventDO event = new ExamAnswerEventDO().setExaminationId(answer.getExaminationId())
                .setAnswerId(answer.getId()).setEventType(eventType).setPayload(payload)
                .setOperatorUserId(operatorUserId);
        answerEventMapper.insert(event);
    }

    @Override
    public void updateAnswerDeadline(ExamExaminationDO exam, ExamCandidateDO candidate) {
        // 使用锁定查询，才能读取到其它事务刚提交的答卷
        ExamAnswerDO answer = answerMapper.selectByCandidateIdAndStatusForUpdate(
                candidate.getId(), ExamAnswerStatusEnum.ANSWERING.getStatus());
        if (answer == null) {
            return;
        }
        LocalDateTime deadlineTime = ExamAnswerUtils.getDeadlineTime(exam, candidate, answer.getStartTime());
        // 答题中的答卷只允许延后截止时间，避免个人调整或批量调整误缩短导致提前强收
        if (LocalDateTimeUtils.isBeforeOrEqual(deadlineTime, answer.getDeadlineTime())) {
            return;
        }
        ExamAnswerDO updateObj = new ExamAnswerDO().setId(answer.getId()).setDeadlineTime(deadlineTime);
        answerMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAnswerDeadlineByExaminationId(Long examinationId) {
        // 1. 查询答题中答卷的考生，按编号排序，避免死锁
        ExamExaminationDO exam = examService.getExam(examinationId);
        List<ExamAnswerDO> answers = answerMapper.selectListByExaminationIdAndStatuses(examinationId,
                Collections.singleton(ExamAnswerStatusEnum.ANSWERING.getStatus()));
        List<Long> candidateIds = CollUtil.sort(convertSet(answers, ExamAnswerDO::getCandidateId), Long::compareTo);
        // 2. 逐个锁定考生，更新答卷的截止时间
        for (Long candidateId : candidateIds) {
            ExamCandidateDO candidate = candidateService.getCandidateForUpdate(candidateId);
            updateAnswerDeadline(exam, candidate);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delayAnswerDeadlineByExaminationId(Long examinationId, Duration duration) {
        // 1. 查询答题中答卷的考生，按编号排序，避免死锁
        List<ExamAnswerDO> answers = answerMapper.selectListByExaminationIdAndStatuses(examinationId,
                Collections.singleton(ExamAnswerStatusEnum.ANSWERING.getStatus()));
        List<Long> candidateIds = CollUtil.sort(convertSet(answers, ExamAnswerDO::getCandidateId), Long::compareTo);
        // 2. 逐个锁定考生与答卷，顺延截止时间；等待锁期间，可能已被强制收卷
        for (Long candidateId : candidateIds) {
            candidateService.getCandidateForUpdate(candidateId);
            ExamAnswerDO answer = answerMapper.selectByCandidateIdAndStatusForUpdate(
                    candidateId, ExamAnswerStatusEnum.ANSWERING.getStatus());
            if (answer == null) {
                continue;
            }
            ExamAnswerDO updateObj = new ExamAnswerDO().setId(answer.getId())
                    .setDeadlineTime(answer.getDeadlineTime().plus(duration));
            answerMapper.updateById(updateObj);
        }
    }

    // ========== 阅卷 ==========

    @Override
    public void updateAnswerMarkFinished(Long id, Long markerUserId) {
        ExamAnswerDO updateObj = new ExamAnswerDO().setId(id)
                .setStatus(ExamAnswerStatusEnum.FINISHED.getStatus())
                .setMarkStatus(ExamAnswerMarkStatusEnum.FINISHED.getStatus())
                .setMarkerUserId(markerUserId).setMarkTime(LocalDateTime.now());
        answerMapper.updateById(updateObj);
    }

    @Override
    public boolean claimAnswer(Long id, Long markerUserId) {
        return answerMapper.updateMarkerUserIdByIdAndStatusAndMarkStatusIfNull(id, ExamAnswerStatusEnum.MARKING.getStatus(),
                ExamAnswerMarkStatusEnum.PENDING.getStatus(), markerUserId) > 0;
    }

    @Override
    public boolean releaseAnswer(Long id, Long markerUserId) {
        return answerMapper.updateMarkerUserIdToNullByIdAndStatusAndMarkStatusAndMarkerUserId(id,
                ExamAnswerStatusEnum.MARKING.getStatus(), ExamAnswerMarkStatusEnum.PENDING.getStatus(), markerUserId) > 0;
    }

    @Override
    public void returnAnswer(Long id, Collection<Long> answerQuestionIds, boolean releaseMarker) {
        // 1. 试题恢复为待阅，保留原得分与评语
        List<ExamAnswerQuestionDO> updateList = convertList(answerQuestionIds, answerQuestionId ->
                new ExamAnswerQuestionDO().setId(answerQuestionId)
                        .setMarkStatus(ExamQuestionMarkStatusEnum.PENDING.getStatus()));
        answerQuestionMapper.updateBatch(updateList);
        // 2. 答卷恢复为待阅卷
        answerMapper.updateMarkStatusToPendingByIdAndStatus(
                id, ExamAnswerStatusEnum.FINISHED.getStatus(), releaseMarker);
    }

    @Override
    public boolean updateAnswerScorePublished(Long id) {
        ExamAnswerDO updateObj = new ExamAnswerDO().setScorePublished(true);
        return answerMapper.updateByIdAndStatus(id, ExamAnswerStatusEnum.FINISHED.getStatus(), updateObj) > 0;
    }

    @Override
    public ExamAnswerDO getFirstUnclaimedAnswer(Long examinationId) {
        return answerMapper.selectFirstByExaminationIdAndStatusAndMarkStatusAndMarkerUserIdIsNull(examinationId,
                ExamAnswerStatusEnum.MARKING.getStatus(), ExamAnswerMarkStatusEnum.PENDING.getStatus());
    }

    @Override
    public void updateAnswerQuestion(ExamAnswerQuestionDO updateObj) {
        answerQuestionMapper.updateById(updateObj);
    }

    @Override
    public PageResult<ExamAnswerDO> getMarkAnswerPage(ExamMarkPageReqVO pageReqVO, Set<Long> examinationIds,
                                                      Long userId, boolean queryAll) {
        return answerMapper.selectPageByMark(pageReqVO, examinationIds, userId, queryAll);
    }

    @Override
    public Map<Long, Map<Integer, Long>> getAnswerQuestionMarkStatusCountMap(Collection<Long> answerIds) {
        if (CollUtil.isEmpty(answerIds)) {
            return Collections.emptyMap();
        }
        return answerQuestionMapper.selectCountMapGroupByAnswerIdAndMarkStatus(answerIds);
    }

    // ========== 校验 ==========

    @Override
    public ExamAnswerDO validateAnswerExists(Long id) {
        ExamAnswerDO answer = answerMapper.selectById(id);
        if (answer == null) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        return answer;
    }

    @Override
    public ExamAnswerDO validateAnswerVisible(Long id, Long userId) {
        // 1. 校验本人的答卷存在；不是本人的答卷，也提示不存在，避免泄露
        ExamAnswerDO answer = answerMapper.selectByIdAndUserId(id, userId);
        if (answer == null) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        // 2. 校验已出分，且成绩已公布，包含整场公布与单份公布
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        if (!ExamAnswerUtils.isFinished(answer) || !ExamAnswerUtils.isScoreVisible(exam, answer)) {
            throw exception(ANSWER_NOT_VISIBLE);
        }
        return answer;
    }

    // ========== 答卷查询 ==========

    @Override
    public ExamAnswerDO getAnswer(Long id) {
        return answerMapper.selectById(id);
    }

    @Override
    public ExamAnswerDO getAnswerForUpdate(Long id) {
        return answerMapper.selectByIdForUpdate(id);
    }

    @Override
    public ExamAnswerDO getAnswerByIdAndUserId(Long id, Long userId) {
        return answerMapper.selectByIdAndUserId(id, userId);
    }

    @Override
    public List<ExamAnswerDO> getAnswerList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return answerMapper.selectByIds(ids);
    }

    @Override
    public List<ExamAnswerDO> getAnswerListByCandidateId(Long candidateId) {
        return answerMapper.selectListByCandidateIds(Collections.singleton(candidateId));
    }

    @Override
    public Map<Long, List<ExamAnswerDO>> getAnswerListMapByCandidateIds(Collection<Long> candidateIds) {
        if (CollUtil.isEmpty(candidateIds)) {
            return Collections.emptyMap();
        }
        List<ExamAnswerDO> answers = answerMapper.selectListByCandidateIds(candidateIds);
        return convertMultiMap(answers, ExamAnswerDO::getCandidateId);
    }

    @Override
    public List<ExamAnswerDO> getAnswerListByExaminationId(Long examinationId) {
        return answerMapper.selectListByExaminationId(examinationId);
    }

    @Override
    public List<ExamAnswerDO> getFinishedAnswerListBySubmitTime(Long examinationId, LocalDateTime[] submitTime) {
        return answerMapper.selectListByExaminationIdAndStatusAndSubmitTime(
                examinationId, ExamAnswerStatusEnum.FINISHED.getStatus(), submitTime);
    }

    @Override
    public PageResult<ExamAnswerDO> getSubmittedAnswerPage(PageParam pageParam, Long userId) {
        return answerMapper.selectPageByUserIdAndNotStatus(pageParam, userId,
                ExamAnswerStatusEnum.ANSWERING.getStatus());
    }

    @Override
    public PageResult<ExamAnswerDO> getMonitorAnswerPage(ExamMonitorAnswerPageReqVO pageReqVO) {
        // 1. 按昵称筛选时，先查询匹配的用户
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getNickname())) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(pageReqVO.getNickname());
            userIds = convertSet(users, AdminUserRespDTO::getId);
            if (CollUtil.isEmpty(userIds)) {
                return PageResult.empty();
            }
        }

        // 2. 查询分页
        return answerMapper.selectPageByMonitor(pageReqVO, userIds,
                LocalDateTime.now().minusSeconds(ExamAnswerUtils.ONLINE_SECONDS));
    }

    @Override
    public List<Long> getTimeoutAnswerIdList(int limit) {
        // 排除暂停中的考试，避免它们占满每批数量，导致其它考试的答卷无法收卷
        Set<Long> pausedExaminationIds = examService.getPausedExaminationIds();
        List<ExamAnswerDO> answers = answerMapper.selectListByStatusAndDeadlineTimeBefore(
                ExamAnswerStatusEnum.ANSWERING.getStatus(),
                LocalDateTime.now().minusSeconds(ExamAnswerUtils.SUBMIT_GRACE_SECONDS), pausedExaminationIds, limit);
        return convertList(answers, ExamAnswerDO::getId);
    }

    @Override
    public LocalDateTime getMaxAnsweringDeadlineTime(Long examinationId) {
        ExamAnswerDO answer = answerMapper.selectLastByExaminationIdAndStatusOrderByDeadlineTime(
                examinationId, ExamAnswerStatusEnum.ANSWERING.getStatus());
        return answer != null ? answer.getDeadlineTime() : null;
    }

    @Override
    public Long getUnfinishedAnswerCountByExaminationId(Long examinationId) {
        return answerMapper.selectCountByExaminationIdAndStatuses(examinationId, Arrays.asList(
                ExamAnswerStatusEnum.ANSWERING.getStatus(), ExamAnswerStatusEnum.MARKING.getStatus()));
    }

    @Override
    public Long getAnswerCountByExaminationIdAndStatus(Long examinationId, Integer status,
                                                       LocalDateTime lastHeartbeatTime, Integer switchCount) {
        return answerMapper.selectCountByExaminationIdAndStatus(examinationId, status, lastHeartbeatTime, switchCount);
    }

    @Override
    public Map<Long, Map<Integer, Long>> getAnswerCountMapByExaminationIds(Collection<Long> examinationIds) {
        if (CollUtil.isEmpty(examinationIds)) {
            return Collections.emptyMap();
        }
        return answerMapper.selectCountMapGroupByExaminationIdAndStatus(examinationIds);
    }

    @Override
    public Map<Long, Long> getAttemptUserCountMapByExaminationIds(Collection<Long> examinationIds) {
        if (CollUtil.isEmpty(examinationIds)) {
            return Collections.emptyMap();
        }
        return answerMapper.selectUserCountMapGroupByExaminationId(examinationIds);
    }

    @Override
    public Map<Long, Long> getAttemptUserCountMap() {
        return answerMapper.selectUserCountMapGroupByExaminationId(null);
    }

    @Override
    public Long getAnswerCountByStatus(Integer status) {
        return answerMapper.selectCount(ExamAnswerDO::getStatus, status);
    }

    @Override
    public List<ExamHomeRespVO.MarkingExam> getMarkingStatList() {
        return answerMapper.selectMarkingStatListGroupByExaminationId(ExamAnswerStatusEnum.MARKING.getStatus());
    }

    @Override
    public Map<LocalDate, ExamHomeRespVO.Trend> getAnswerTrendMap(LocalDateTime beginTime, LocalDateTime endTime) {
        // 1. 查询交卷的答卷；已作废的答卷不参与统计
        List<ExamAnswerDO> answers = answerMapper.selectListBySubmitTimeAndStatusNe(beginTime, endTime,
                ExamAnswerStatusEnum.INVALID.getStatus());
        Map<LocalDate, List<ExamAnswerDO>> answerMap = convertMultiMap(answers,
                answer -> answer.getSubmitTime().toLocalDate());

        // 2. 按交卷日期汇总
        Map<LocalDate, ExamHomeRespVO.Trend> result = new HashMap<>();
        answerMap.forEach((date, dateAnswers) -> {
            List<ExamAnswerDO> finishedAnswers = filterList(dateAnswers, ExamAnswerUtils::isFinished);
            long passedCount = finishedAnswers.stream().filter(answer -> Boolean.TRUE.equals(answer.getPassed())).count();
            // 当天没有出分时，及格率为空，和 0% 区分
            result.put(date, new ExamHomeRespVO.Trend().setDate(date.toString())
                    .setSubmitCount((long) dateAnswers.size()).setFinishedCount((long) finishedAnswers.size())
                    .setPassRate(NumberUtils.percent(passedCount, finishedAnswers.size())));
        });
        return result;
    }

    @Override
    public List<ExamAnswerDO> getFinishedAnswerListByUserIdAndQuestionId(Long userId, Long questionId) {
        return answerMapper.selectListByUserIdAndQuestionIdAndStatus(
                userId, questionId, ExamAnswerStatusEnum.FINISHED.getStatus());
    }

    @Override
    public Map<Long, Long> getAnsweredCountMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return answerQuestionMapper.selectAnsweredCountMapGroupByAnswerId(ids, ExamAnswerQuestionDO.EMPTY_ANSWER);
    }

    // ========== 答卷试题查询 ==========

    @Override
    public ExamAnswerQuestionDO getAnswerQuestion(Long id) {
        return answerQuestionMapper.selectById(id);
    }

    @Override
    public List<ExamAnswerQuestionDO> getAnswerQuestionList(Long answerId) {
        return answerQuestionMapper.selectListByAnswerId(answerId);
    }

    @Override
    public List<ExamAnswerQuestionDO> getAnswerQuestionListByExaminationIdAndQuestionId(Long examinationId, Long questionId,
                                                                                   Collection<Integer> statuses) {
        return answerQuestionMapper.selectListByExaminationIdAndQuestionIdAndStatuses(examinationId, questionId, statuses);
    }

    @Override
    public ExamAnswerQuestionDO getAnswerQuestionByExaminationIdAndQuestionId(Long examinationId, Long questionId) {
        return answerQuestionMapper.selectFirstByExaminationIdAndQuestionId(examinationId, questionId);
    }

    @Override
    public List<ExamAnswerQuestionDO> getAnsweredQuestionListByExaminationId(Long examinationId) {
        return answerQuestionMapper.selectAnsweredListByExaminationId(examinationId, ExamAnswerQuestionDO.EMPTY_ANSWER);
    }

    @Override
    public List<ExamQuestionScoreStatRespBO> getQuestionScoreStatList(Long examinationId) {
        return answerQuestionMapper.selectScoreStatListByExaminationId(examinationId, ExamAnswerStatusEnum.FINISHED.getStatus());
    }

    @Override
    public Map<Integer, Long> getAnswerQuestionResultCountMapByQuestionId(Long questionId) {
        return answerQuestionMapper.selectCountMapGroupByResult(questionId, ExamAnswerStatusEnum.FINISHED.getStatus());
    }

    // ========== 答卷事件 ==========

    @Override
    public List<ExamAnswerEventDO> getAnswerEventList(Long answerId) {
        return answerEventMapper.selectListByAnswerId(answerId);
    }

    @Override
    public PageResult<ExamAnswerEventDO> getCheatEventPage(ExamCheatEventPageReqVO pageReqVO) {
        return answerEventMapper.selectPageByEventTypes(pageReqVO, ExamEventTypeEnum.CHEAT_TYPES);
    }

    @Override
    public Map<Integer, Long> getAnswerEventCountMap(Long examinationId) {
        return answerEventMapper.selectCountMapGroupByEventType(examinationId);
    }

}
