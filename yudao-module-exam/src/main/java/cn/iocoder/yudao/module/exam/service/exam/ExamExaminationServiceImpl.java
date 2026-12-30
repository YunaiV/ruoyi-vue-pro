package cn.iocoder.yudao.module.exam.service.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamPrePublishCheckRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperRuleStockRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPrePublishCheckItemEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPrePublishCheckLevelEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 考试场次 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamExaminationServiceImpl implements ExamExaminationService {

    /**
     * 复制考试时，名称追加的后缀
     */
    private static final String COPY_NAME_SUFFIX = " - 副本";

    @Resource
    private ExamExaminationMapper examMapper;

    @Resource
    private ExamCategoryService categoryService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamCandidateService candidateService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamAnswerService answerService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamCertificateService certificateService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamCertificateTemplateService certificateTemplateService;

    @Resource
    private AdminUserApi adminUserApi;

    @Resource
    private PasswordEncoder passwordEncoder;
    /**
     * 仅用于 {@link #updateExam(ExamExaminationSaveReqVO)}：事务提交后才批量颁发证书，避免长事务持有考试行锁
     */
    @Resource
    private TransactionTemplate transactionTemplate;

    // ========== 新增、更新、删除 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createExam(ExamExaminationSaveReqVO createReqVO) {
        // 1. 校验数据
        ExamPaperDO paper = validateExamSaveData(createReqVO, null);

        // 2. 插入考试
        ExamExaminationDO exam = buildExam(createReqVO).setFullScore(paper.getTotalScore())
                .setStatus(ExamExaminationStatusEnum.DRAFT.getStatus()).setCorrections(new ArrayList<>());
        exam.setAccessPassword(createReqVO.getPasswordRequired()
                ? passwordEncoder.encode(createReqVO.getAccessPassword()) : "");
        examMapper.insert(exam);
        return exam.getId();
    }

    @Override
    public void updateExam(ExamExaminationSaveReqVO updateReqVO) {
        // 1. 更新考试
        Boolean switchedToImmediate = transactionTemplate.execute(status -> updateExam0(updateReqVO));
        // 2. 已发布的考试改为出分即显时，在事务提交后颁发证书
        if (Boolean.TRUE.equals(switchedToImmediate)) {
            certificateService.createCertificateListByExaminationId(updateReqVO.getId());
        }
    }

    /**
     * 在事务中更新考试：校验数据与发布后锁定的字段，按状态更新，并按需重新计算答题中答卷的截止时间
     *
     * @param updateReqVO 更新信息
     * @return 是否由已发布、成绩未公布的考试改为出分即显；为 true 时，需要在事务提交后颁发证书
     */
    private boolean updateExam0(ExamExaminationSaveReqVO updateReqVO) {
        // 1.1 校验存在，且没有归档
        Long id = updateReqVO.getId();
        ExamExaminationDO exam = validateExamExists(id);
        if (ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.ARCHIVED.getStatus())) {
            throw exception(EXAM_NOT_PUBLISHED);
        }
        // 1.2 校验数据
        ExamPaperDO paper = validateExamSaveData(updateReqVO, exam);
        boolean published = ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.PUBLISHED.getStatus());
        if (published) {
            validateExamLockedFields(updateReqVO, exam);
        }

        // 2. 更新考试；按状态更新，避免与发布、撤回、归档互相覆盖
        ExamExaminationDO updateObj = buildExam(updateReqVO).setFullScore(paper.getTotalScore());
        if (!updateReqVO.getPasswordRequired()) {
            updateObj.setAccessPassword("");
        } else if (StrUtil.isNotEmpty(updateReqVO.getAccessPassword())) {
            updateObj.setAccessPassword(passwordEncoder.encode(updateReqVO.getAccessPassword()));
        }
        int updateCount = examMapper.updateExamByIdAndStatus(id, exam.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(EXAM_STATUS_CHANGED);
        }

        // 3. 截止时间变化时，重新计算答题中答卷的截止时间
        if (published && !exam.getEndTime().isEqual(updateReqVO.getEndTime())) {
            answerService.updateAnswerDeadlineByExaminationId(id);
        }
        return published && !ExamAnswerUtils.isScoreVisible(exam)
                && ObjUtil.equal(updateReqVO.getScoreVisibleType(), ExamScoreVisibleTypeEnum.IMMEDIATE.getType());
    }

    private ExamExaminationDO buildExam(ExamExaminationSaveReqVO reqVO) {
        ExamExaminationDO exam = BeanUtils.toBean(reqVO, ExamExaminationDO.class);
        // 只保留当前参考范围需要的配置，避免切换范围后留下旧数据
        boolean dept = ObjUtil.equal(reqVO.getScopeType(), ExamScopeTypeEnum.DEPT.getType());
        boolean user = ObjUtil.equal(reqVO.getScopeType(), ExamScopeTypeEnum.USER.getType());
        // 阅卷人仅保留 null 转空列表：更新时会跳过 null，导致被移除的阅卷人仍有阅卷权限
        exam.setCategoryId(ObjUtil.defaultIfNull(reqVO.getCategoryId(), 0L)).setAccessPassword(null)
                .setScopeDeptIds(dept ? reqVO.getScopeDeptIds() : new ArrayList<>())
                .setScopeUserIds(user ? reqVO.getScopeUserIds() : new ArrayList<>())
                .setMarkerUserIds(CollUtil.emptyIfNull(reqVO.getMarkerUserIds()))
                .setRankVisible(ObjUtil.defaultIfNull(reqVO.getRankVisible(), false));
        return exam;
    }

    @VisibleForTesting
    ExamPaperDO validateExamSaveData(ExamExaminationSaveReqVO reqVO, ExamExaminationDO exam) {
        // 1. 校验分类；已发布的考试未更换分类时，允许分类已停用
        boolean published = exam != null && ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.PUBLISHED.getStatus());
        if (!published || ObjUtil.notEqual(exam.getCategoryId(), reqVO.getCategoryId())) {
            categoryService.validateCategory(reqVO.getCategoryId(), ExamCategoryTypeEnum.EXAM.getType());
        }
        // 2. 校验试卷；已发布的考试不能更换试卷，因此允许试卷已停用
        ExamPaperDO paper = published ? paperService.getPaper(exam.getPaperId())
                : paperService.validatePaperPublished(reqVO.getPaperId());
        // 3. 校验及格分数；时间、参考范围只依赖请求自身字段，由 ExamExaminationSaveReqVO 的 @AssertTrue 校验
        if (reqVO.getPassScore().compareTo(paper.getTotalScore()) > 0) {
            throw exception(EXAM_PASS_SCORE_INVALID, paper.getTotalScore().stripTrailingZeros().toPlainString());
        }
        // 4. 校验口令
        boolean hasPassword = exam != null && StrUtil.isNotEmpty(exam.getAccessPassword());
        if (reqVO.getPasswordRequired() && !hasPassword
                && StrUtil.isBlank(reqVO.getAccessPassword())) {
            throw exception(EXAM_PASSWORD_REQUIRED);
        }
        // 5. 校验阅卷人
        validateExamMarker(reqVO.getMarkerUserIds(), paper);
        // 6. 校验证书模板；已发布的考试未更换证书模板时，允许模板已停用
        if (reqVO.getCertificateTemplateId() != null && (!published
                || ObjUtil.notEqual(exam.getCertificateTemplateId(), reqVO.getCertificateTemplateId()))) {
            certificateTemplateService.validateCertificateTemplateEnable(reqVO.getCertificateTemplateId());
        }
        return paper;
    }

    @VisibleForTesting
    void validateExamMarker(List<Long> markerUserIds, ExamPaperDO paper) {
        if (CollUtil.isEmpty(markerUserIds)) {
            if (paper.getObjectiveScore().compareTo(paper.getTotalScore()) < 0) {
                throw exception(EXAM_MARKER_REQUIRED);
            }
            return;
        }
        Set<Long> userIds = new HashSet<>(markerUserIds);
        List<AdminUserRespDTO> users = adminUserApi.getUserList(userIds);
        List<AdminUserRespDTO> enableUsers = filterList(users, user -> CommonStatusEnum.isEnable(user.getStatus()));
        if (enableUsers.size() != userIds.size()) {
            throw exception(CANDIDATE_USER_INVALID);
        }
    }

    /**
     * 校验发布后不能修改的字段；没有考生开考时，可以撤回后修改
     */
    @VisibleForTesting
    void validateExamLockedFields(ExamExaminationSaveReqVO reqVO, ExamExaminationDO exam) {
        validateExamLockedField(ObjUtil.equal(reqVO.getPaperId(), exam.getPaperId()), "试卷");
        validateExamLockedField(reqVO.getStartTime().isEqual(exam.getStartTime()), "开考时间");
        validateExamLockedField(ObjUtil.equal(reqVO.getDurationMinutes(), exam.getDurationMinutes()), "作答限时");
        validateExamLockedField(ObjUtil.equal(reqVO.getLateLimitMinutes(), exam.getLateLimitMinutes()), "允许迟到时间");
        validateExamLockedField(ObjUtil.equal(reqVO.getMinSubmitMinutes(), exam.getMinSubmitMinutes()), "最短交卷时间");
        validateExamLockedField(reqVO.getPassScore().compareTo(exam.getPassScore()) == 0, "及格分数");
        validateExamLockedField(ObjUtil.equal(reqVO.getMaxAttempts(), exam.getMaxAttempts()), "最多考试次数");
        validateExamLockedField(ObjUtil.equal(reqVO.getScoreStrategy(), exam.getScoreStrategy()), "取分策略");
        validateExamLockedField(isSameScope(buildExam(reqVO), exam), "参考范围");
        validateExamLockedField(isSameAntiCheatConfig(reqVO.getAntiCheatConfig(), exam.getAntiCheatConfig()), "防作弊配置");
        // 截止时间只能延后，避免答题中的考生被提前收卷
        validateExamLockedField(LocalDateTimeUtils.isAfterOrEqual(reqVO.getEndTime(), exam.getEndTime()), "截止时间，只能延后");
        // 成绩已可见（出分即显或已公布）后，不能再改变公布策略
        validateExamLockedField(!ExamAnswerUtils.isScoreVisible(exam)
                || ObjUtil.equal(reqVO.getScoreVisibleType(), exam.getScoreVisibleType()), "成绩公布策略");
    }

    /**
     * 判断两场考试的参考范围是否相同
     *
     * 范围类型不同视为不同；全部人员时不比较名单；指定部门、指定人员时按编号列表比较（顺序敏感，null 视为空列表）
     *
     * @param left 考试一，通常为本次提交构建的考试
     * @param right 考试二，通常为数据库中的考试
     * @return 是否相同
     */
    private boolean isSameScope(ExamExaminationDO left, ExamExaminationDO right) {
        if (ObjUtil.notEqual(left.getScopeType(), right.getScopeType())) {
            return false;
        }
        if (ObjUtil.equal(left.getScopeType(), ExamScopeTypeEnum.ALL.getType())) {
            return true;
        }
        return ObjUtil.equal(CollUtil.emptyIfNull(left.getScopeDeptIds()), CollUtil.emptyIfNull(right.getScopeDeptIds()))
                && ObjUtil.equal(CollUtil.emptyIfNull(left.getScopeUserIds()),
                CollUtil.emptyIfNull(right.getScopeUserIds()));
    }

    /**
     * 判断两份防作弊配置是否相同；未配置的字段按默认值比较，避免新增配置项后，已发布的旧考试无法修改
     *
     * @param left 配置一，通常为本次提交的配置
     * @param right 配置二，通常为数据库中的配置
     * @return 是否相同
     */
    private boolean isSameAntiCheatConfig(ExamExaminationDO.AntiCheatConfig left, ExamExaminationDO.AntiCheatConfig right) {
        return ObjUtil.equal(normalizeAntiCheatConfig(left), normalizeAntiCheatConfig(right));
    }

    /**
     * 补齐防作弊配置的默认值：开关默认关闭，切屏上限默认不限；返回副本，不修改原配置
     */
    private ExamExaminationDO.AntiCheatConfig normalizeAntiCheatConfig(ExamExaminationDO.AntiCheatConfig config) {
        if (config == null) {
            config = new ExamExaminationDO.AntiCheatConfig();
        }
        return new ExamExaminationDO.AntiCheatConfig()
                .setShuffleQuestion(Boolean.TRUE.equals(config.getShuffleQuestion()))
                .setShuffleOption(Boolean.TRUE.equals(config.getShuffleOption()))
                .setMaxSwitchCount(ObjUtil.defaultIfNull(config.getMaxSwitchCount(), ExamExaminationDO.UNLIMITED))
                .setSingleSession(Boolean.TRUE.equals(config.getSingleSession()))
                .setWatermarkEnabled(Boolean.TRUE.equals(config.getWatermarkEnabled()))
                .setForbidCopy(Boolean.TRUE.equals(config.getForbidCopy()));
    }

    @VisibleForTesting
    void validateExamLockedField(boolean valid, String name) {
        if (!valid) {
            throw exception(EXAM_FIELD_LOCKED, name);
        }
    }

    @Override
    public void deleteExam(Long id) {
        // 校验存在，且是草稿
        validateExamDraft(id);

        // 删除
        examMapper.deleteById(id);
    }

    @Override
    public ExamExaminationDO validateExamExists(Long id) {
        ExamExaminationDO exam = examMapper.selectById(id);
        if (exam == null) {
            throw exception(EXAM_NOT_EXISTS);
        }
        return exam;
    }

    @Override
    public ExamExaminationDO validateExamPublished(Long id) {
        ExamExaminationDO exam = validateExamExists(id);
        if (ObjUtil.notEqual(exam.getStatus(), ExamExaminationStatusEnum.PUBLISHED.getStatus())) {
            throw exception(EXAM_NOT_PUBLISHED);
        }
        return exam;
    }

    @Override
    public ExamExaminationDO validateExamReleased(Long id) {
        ExamExaminationDO exam = validateExamExists(id);
        if (!CollUtil.contains(ExamExaminationStatusEnum.RELEASED_STATUSES, exam.getStatus())) {
            throw exception(EXAM_NOT_PUBLISHED);
        }
        return exam;
    }

    @VisibleForTesting
    void validateExamNotPaused(ExamExaminationDO exam) {
        if (ExamAnswerUtils.isPaused(exam)) {
            throw exception(EXAM_EXAMINATION_PAUSED);
        }
    }

    @VisibleForTesting
    ExamExaminationDO validateExamPublishedForUpdate(Long id) {
        ExamExaminationDO exam = examMapper.selectByIdForUpdate(id);
        if (exam == null) {
            throw exception(EXAM_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(exam.getStatus(), ExamExaminationStatusEnum.PUBLISHED.getStatus())) {
            throw exception(EXAM_NOT_PUBLISHED);
        }
        return exam;
    }

    @VisibleForTesting
    ExamExaminationDO validateExamDraft(Long id) {
        ExamExaminationDO exam = validateExamExists(id);
        if (ObjUtil.notEqual(exam.getStatus(), ExamExaminationStatusEnum.DRAFT.getStatus())) {
            throw exception(EXAM_NOT_DRAFT);
        }
        return exam;
    }

    // ========== 发布、撤回、复制、归档 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer publishExam(Long id) {
        // 1.1 校验考试：草稿、未到截止时间
        ExamExaminationDO exam = validateExamDraft(id);
        if (LocalDateTimeUtils.isBeforeOrEqual(exam.getEndTime(), LocalDateTime.now())) {
            throw exception(EXAM_TIME_INVALID, "截止时间已过，请修改后再发布");
        }
        // 1.2 校验试卷、证书模板；它们可能在保存之后被停用
        ExamPaperDO paper = paperService.validatePaperPublished(exam.getPaperId());
        validateExamMarker(exam.getMarkerUserIds(), paper);
        if (exam.getCertificateTemplateId() != null) {
            certificateTemplateService.validateCertificateTemplateEnable(exam.getCertificateTemplateId());
        }
        // 1.3 查询参考范围内的用户
        List<AdminUserRespDTO> users = candidateService.getScopeUserList(exam);
        if (CollUtil.isEmpty(users)) {
            throw exception(EXAM_SCOPE_EMPTY);
        }

        // 2. 发布，并生成考生名单
        ExamExaminationDO updateObj = new ExamExaminationDO().setStatus(ExamExaminationStatusEnum.PUBLISHED.getStatus())
                .setPublishTime(LocalDateTime.now()).setFullScore(paper.getTotalScore());
        int updateCount = examMapper.updateByIdAndStatus(id, ExamExaminationStatusEnum.DRAFT.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(EXAM_NOT_DRAFT);
        }
        candidateService.createCandidateListByScope(id, users);
        return users.size();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawExam(Long id) {
        // 1. 先更新状态，与开考互斥；暂停中的考试需要先恢复，避免再次发布后仍是暂停状态
        validateExamNotPaused(validateExamPublished(id));
        ExamExaminationDO updateObj = new ExamExaminationDO().setStatus(ExamExaminationStatusEnum.DRAFT.getStatus());
        int updateCount = examMapper.updateByIdAndStatus(id, ExamExaminationStatusEnum.PUBLISHED.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(EXAM_NOT_PUBLISHED);
        }
        // 2. 移出全部考生；已有考生开考时，会抛出异常并回滚。再次发布时，按参考范围恢复
        candidateService.removeCandidateListByExaminationId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyExam(Long id) {
        // 1. 校验考试存在
        ExamExaminationDO exam = validateExamExists(id);

        // 2.1 计算新考试的时间与名称：开考时间默认为明天的整点，保持考试时长不变；名称追加后缀，超长时截断原名称
        LocalDateTime startTime = LocalDateTime.now().plusDays(1).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime endTime = startTime.plus(Duration.between(exam.getStartTime(), exam.getEndTime()));
        String name = StrUtil.subPre(exam.getName(), ExamExaminationDO.NAME_MAX_LENGTH - COPY_NAME_SUFFIX.length())
                + COPY_NAME_SUFFIX;
        // 2.2 复制为草稿：不复制口令、阅卷时间窗、成绩公布、勘误、发布与暂停信息
        ExamExaminationDO newExam = BeanUtils.toBean(exam, ExamExaminationDO.class);
        newExam.setId(null).setName(name).setStartTime(startTime).setEndTime(endTime)
                .setAccessPassword("").setMarkerUserIds(CollUtil.emptyIfNull(exam.getMarkerUserIds()))
                .setScorePublishTime(null).setCorrections(new ArrayList<>())
                .setStatus(ExamExaminationStatusEnum.DRAFT.getStatus()).setPublishTime(null)
                .setPaused(false).setPauseTime(null).setMarkStartTime(null).setMarkEndTime(null);
        newExam.clean();

        // 3. 插入新考试
        examMapper.insert(newExam);
        return newExam.getId();
    }

    @Override
    public void archiveExam(Long id) {
        // 1.1 校验考试没有暂停，且已结束
        ExamExaminationDO exam = validateExamPublished(id);
        validateExamNotPaused(exam);
        if (LocalDateTimeUtils.afterNow(getExamEffectiveEndTime(exam))) {
            throw exception(EXAM_TIME_INVALID, "考试未结束，无法归档");
        }
        // 1.2 校验答卷都已完成
        Long unfinishedCount = answerService.getUnfinishedAnswerCountByExaminationId(id);
        if (unfinishedCount > 0) {
            throw exception(EXAM_ARCHIVE_MARKING, unfinishedCount);
        }
        // 1.3 校验成绩已公布；考后公布的成绩，由定时任务在考试结束后公布
        if (!ExamAnswerUtils.isScoreVisible(exam)) {
            throw exception(EXAM_ARCHIVE_SCORE_NOT_PUBLISHED);
        }

        // 2. 归档
        ExamExaminationDO updateObj = new ExamExaminationDO().setStatus(ExamExaminationStatusEnum.ARCHIVED.getStatus());
        int updateCount = examMapper.updateByIdAndStatus(id, ExamExaminationStatusEnum.PUBLISHED.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(EXAM_NOT_PUBLISHED);
        }
    }

    // ========== 暂停、恢复 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void pauseExam(Long id) {
        // 1. 锁定考试，校验已发布、没有暂停，且未结束
        ExamExaminationDO exam = validateExamPublishedForUpdate(id);
        validateExamNotPaused(exam);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        if (LocalDateTimeUtils.isBeforeOrEqual(getExamEffectiveEndTime(exam), now)) {
            throw exception(EXAM_TIME_INVALID, "考试已结束，无法暂停");
        }

        // 2. 暂停
        ExamExaminationDO updateObj = new ExamExaminationDO().setId(id).setPaused(true).setPauseTime(now);
        examMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resumeExam(Long id) {
        // 1. 锁定考试，校验已暂停；避免多人同时恢复时，重复顺延
        ExamExaminationDO exam = validateExamPublishedForUpdate(id);
        if (!ExamAnswerUtils.isPaused(exam)) {
            throw exception(EXAM_NOT_PAUSED);
        }

        // 2. 按暂停的时长，顺延答题中答卷的截止时间
        Duration pauseDuration = Duration.between(exam.getPauseTime(), LocalDateTime.now().withNano(0));
        if (pauseDuration.getSeconds() > 0) {
            answerService.delayAnswerDeadlineByExaminationId(id, pauseDuration);
        }

        // 3. 恢复
        examMapper.updatePausedToFalseById(id);
    }

    // ========== 考前体检 ==========

    @Override
    public ExamPrePublishCheckRespVO getPrePublishCheck(Long id) {
        // 1. 校验考试存在；试卷可能已被删除，由检查项提示
        ExamExaminationDO exam = validateExamExists(id);
        ExamPaperDO paper = paperService.getPaper(exam.getPaperId());

        // 2. 逐项检查；没有阻断级的检查项时，可以发布
        List<ExamPrePublishCheckRespVO.Item> items = Arrays.asList(checkPaper(paper), checkPaperStock(paper),
                checkScore(exam), checkTime(exam), checkCandidate(exam), checkMarker(exam, paper),
                checkCertificateTemplate(exam));
        boolean passable = items.stream().noneMatch(item ->
                ExamPrePublishCheckLevelEnum.ERROR.getLevel().equals(item.getLevel()));
        return new ExamPrePublishCheckRespVO().setPassable(passable).setItems(items);
    }

    private ExamPrePublishCheckRespVO.Item checkPaper(ExamPaperDO paper) {
        ExamPrePublishCheckItemEnum item = ExamPrePublishCheckItemEnum.PAPER;
        if (paper == null) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "试卷不存在，请重新选择试卷");
        }
        if (ObjUtil.notEqual(paper.getStatus(), ExamPaperStatusEnum.PUBLISHED.getStatus())) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR,
                    StrUtil.format("试卷「{}」未发布或已停用", paper.getName()));
        }
        if (paper.getQuestionCount() == null || paper.getQuestionCount() <= 0) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR,
                    StrUtil.format("试卷「{}」没有试题", paper.getName()));
        }
        return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS,
                StrUtil.format("试卷「{}」已发布，共 {} 道题", paper.getName(), paper.getQuestionCount()));
    }

    private ExamPrePublishCheckRespVO.Item checkPaperStock(ExamPaperDO paper) {
        ExamPrePublishCheckItemEnum item = ExamPrePublishCheckItemEnum.PAPER_STOCK;
        if (paper == null) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "试卷不存在，无法检查抽题余量");
        }
        List<ExamPaperRuleStockRespVO> stocks = paperService.getPaperRuleStockListByPaperId(paper.getId());
        if (CollUtil.isEmpty(stocks)) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS, "试卷没有随机抽题规则，无需检查");
        }
        // 收集题量不足的规则
        List<String> messages = new ArrayList<>();
        for (int i = 0; i < stocks.size(); i++) {
            ExamPaperRuleStockRespVO stock = stocks.get(i);
            if (!stock.getEnough()) {
                messages.add(StrUtil.format("第 {} 条抽题规则题量不足，仅 {} 道可用", i + 1, stock.getAvailableCount()));
            }
        }
        if (CollUtil.isNotEmpty(messages)) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, CollUtil.join(messages, "；"));
        }
        return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS,
                StrUtil.format("{} 条抽题规则的题量均充足", stocks.size()));
    }

    private ExamPrePublishCheckRespVO.Item checkScore(ExamExaminationDO exam) {
        ExamPrePublishCheckItemEnum item = ExamPrePublishCheckItemEnum.SCORE;
        String fullScore = exam.getFullScore().stripTrailingZeros().toPlainString();
        String passScore = exam.getPassScore().stripTrailingZeros().toPlainString();
        if (exam.getFullScore().signum() <= 0) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "试卷满分必须大于 0");
        }
        if (exam.getPassScore().signum() < 0 || exam.getPassScore().compareTo(exam.getFullScore()) > 0) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR,
                    StrUtil.format("及格分数 {} 必须在 0 到满分 {} 之间", passScore, fullScore));
        }
        return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS,
                StrUtil.format("满分 {} 分，及格 {} 分", fullScore, passScore));
    }

    private ExamPrePublishCheckRespVO.Item checkTime(ExamExaminationDO exam) {
        ExamPrePublishCheckItemEnum item = ExamPrePublishCheckItemEnum.TIME;
        LocalDateTime now = LocalDateTime.now();
        // 1. 阻断：考试、阅卷的时间不正确
        if (LocalDateTimeUtils.isBeforeOrEqual(exam.getEndTime(), now)) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "截止时间已过，请修改后再发布");
        }
        if (LocalDateTimeUtils.isBeforeOrEqual(exam.getEndTime(), exam.getStartTime())) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "截止时间必须晚于开考时间");
        }
        if (Duration.ofMinutes(exam.getDurationMinutes())
                .compareTo(Duration.between(exam.getStartTime(), exam.getEndTime())) > 0) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "作答限时不能大于考试的开放时长");
        }
        if (exam.getMarkStartTime() != null && exam.getMarkEndTime() != null
                && LocalDateTimeUtils.isBeforeOrEqual(exam.getMarkEndTime(), exam.getMarkStartTime())) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "阅卷截止时间必须晚于阅卷开始时间");
        }
        // 2. 提醒：时间可用，但可能不符合预期
        if (exam.getMarkEndTime() != null
                && LocalDateTimeUtils.isBeforeOrEqual(exam.getMarkEndTime(), exam.getEndTime())) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.WARN, "阅卷截止时间不晚于考试截止时间，最后交卷的答卷可能无法批阅");
        }
        if (ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.DRAFT.getStatus())
                && LocalDateTimeUtils.isBeforeOrEqual(exam.getStartTime(), now)) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.WARN, "开考时间已过，发布后考生可以立即开考");
        }
        // 3. 通过
        return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS, "考试与阅卷的时间设置正确");
    }

    private ExamPrePublishCheckRespVO.Item checkCandidate(ExamExaminationDO exam) {
        // 草稿还没有考生名单，按参考范围计算；发布后以考生名单为准，包含手工追加的考生
        long count;
        if (ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.DRAFT.getStatus())) {
            List<AdminUserRespDTO> users = candidateService.getScopeUserList(exam);
            count = CollUtil.size(users);
        } else {
            Map<Long, Long> countMap = candidateService.getCandidateCountMapByExaminationIds(
                    Collections.singleton(exam.getId()));
            count = countMap.getOrDefault(exam.getId(), 0L);
        }
        ExamPrePublishCheckItemEnum item = ExamPrePublishCheckItemEnum.CANDIDATE;
        if (count == 0) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "参考范围内没有有效考生");
        }
        return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS, StrUtil.format("共 {} 名考生", count));
    }

    private ExamPrePublishCheckRespVO.Item checkMarker(ExamExaminationDO exam, ExamPaperDO paper) {
        ExamPrePublishCheckItemEnum item = ExamPrePublishCheckItemEnum.MARKER;
        if (paper == null) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, "试卷不存在，无法检查阅卷人");
        }
        try {
            validateExamMarker(exam.getMarkerUserIds(), paper);
        } catch (ServiceException ex) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, ex.getMessage());
        }
        if (CollUtil.isEmpty(exam.getMarkerUserIds())) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS, "试卷没有主观题，无需指定阅卷人");
        }
        return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS,
                StrUtil.format("已指定 {} 名阅卷人", exam.getMarkerUserIds().size()));
    }

    private ExamPrePublishCheckRespVO.Item checkCertificateTemplate(ExamExaminationDO exam) {
        ExamPrePublishCheckItemEnum item = ExamPrePublishCheckItemEnum.CERTIFICATE_TEMPLATE;
        if (exam.getCertificateTemplateId() == null) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS, "未配置证书模板，不颁发证书");
        }
        try {
            certificateTemplateService.validateCertificateTemplateEnable(exam.getCertificateTemplateId());
        } catch (ServiceException ex) {
            return buildCheckItem(item, ExamPrePublishCheckLevelEnum.ERROR, ex.getMessage());
        }
        return buildCheckItem(item, ExamPrePublishCheckLevelEnum.PASS, "证书模板已启用");
    }

    private ExamPrePublishCheckRespVO.Item buildCheckItem(ExamPrePublishCheckItemEnum item,
                                                          ExamPrePublishCheckLevelEnum level, String message) {
        return new ExamPrePublishCheckRespVO.Item(item.getType(), item.getName(), level.getLevel(), message);
    }

    // ========== 成绩公布 ==========

    @Override
    public void publishExamScore(Long id) {
        // 1.1 校验考试是手动公布，且答卷都已完成
        ExamExaminationDO exam = validateExamPublished(id);
        if (ObjUtil.notEqual(exam.getScoreVisibleType(), ExamScoreVisibleTypeEnum.MANUAL.getType())) {
            throw exception(EXAM_SCORE_PUBLISH_NOT_MANUAL);
        }
        Long unfinishedCount = answerService.getUnfinishedAnswerCountByExaminationId(id);
        if (unfinishedCount > 0) {
            throw exception(EXAM_SCORE_PUBLISH_MARKING, unfinishedCount);
        }
        // 1.2 记录公布时间；只有未公布时才会更新
        if (!updateExamScorePublishTime(id, LocalDateTime.now())) {
            throw exception(EXAM_SCORE_PUBLISHED);
        }

        // 2. 颁发证书
        certificateService.createCertificateListByExaminationId(id);
    }

    @Override
    public boolean updateExamScorePublishTime(Long id, LocalDateTime scorePublishTime) {
        return examMapper.updateScorePublishTimeIfNull(id, scorePublishTime) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createExamCorrection(Long id, ExamExaminationDO.Correction correction) {
        // 1. 锁定考试，避免多人同时勘误时互相覆盖
        ExamExaminationDO exam = examMapper.selectByIdForUpdate(id);
        if (exam == null) {
            throw exception(EXAM_NOT_EXISTS);
        }

        // 2. 更新勘误；同一道题勘误多次时，覆盖原来的勘误
        List<ExamExaminationDO.Correction> corrections = filterList(CollUtil.emptyIfNull(exam.getCorrections()),
                item -> ObjUtil.notEqual(item.getQuestionId(), correction.getQuestionId()));
        corrections.add(correction);
        ExamExaminationDO updateObj = new ExamExaminationDO().setId(id).setCorrections(corrections);
        examMapper.updateById(updateObj);
    }

    @Override
    public LocalDateTime getExamEffectiveEndTime(ExamExaminationDO exam) {
        // 1. 考试截止时间与个人截止时间，取较晚者
        LocalDateTime endTime = exam.getEndTime();
        LocalDateTime customEndTime = candidateService.getMaxCustomEndTime(exam.getId());
        if (customEndTime != null && customEndTime.isAfter(endTime)) {
            endTime = customEndTime;
        }
        // 2. 答题中答卷存在交卷宽限期，未过宽限期不视为考试结束，避免提前公布答案或归档
        LocalDateTime deadlineTime = answerService.getMaxAnsweringDeadlineTime(exam.getId());
        if (deadlineTime != null) {
            deadlineTime = deadlineTime.plusSeconds(ExamAnswerUtils.SUBMIT_GRACE_SECONDS);
        }
        return deadlineTime != null && deadlineTime.isAfter(endTime) ? deadlineTime : endTime;
    }

    @Override
    public boolean isAnswerVisible(ExamExaminationDO exam) {
        return ExamAnswerUtils.isScoreVisible(exam) && isStandardAnswerReleased(exam);
    }

    @Override
    public boolean isAnswerVisible(ExamExaminationDO exam, ExamAnswerDO answer) {
        return ExamAnswerUtils.isScoreVisible(exam, answer) && isStandardAnswerReleased(exam);
    }

    @Override
    public boolean isStandardAnswerReleased(ExamExaminationDO exam) {
        if (ObjUtil.equal(exam.getStandardAnswerVisibleType(), ExamStandardAnswerVisibleTypeEnum.NEVER.getType())) {
            return false;
        }
        if (ObjUtil.equal(exam.getStandardAnswerVisibleType(), ExamStandardAnswerVisibleTypeEnum.AFTER_SCORE.getType())) {
            return true;
        }
        // 考试结束后公布：暂停中的考试恢复后还会顺延，不视为结束
        return !ExamAnswerUtils.isPaused(exam)
                && LocalDateTimeUtils.isAfterOrEqual(LocalDateTime.now(), getExamEffectiveEndTime(exam));
    }

    @Override
    public boolean handleExamEnded(ExamExaminationDO exam) {
        // 1. 校验考试已结束；暂停中的考试恢复后还会顺延，不视为结束
        if (ExamAnswerUtils.isPaused(exam) || LocalDateTimeUtils.afterNow(getExamEffectiveEndTime(exam))) {
            return false;
        }
        // 2. 考试结束后公布的成绩：记录公布时间，并颁发证书；只有未公布时才会更新，因此可以重复调用
        if (ObjUtil.notEqual(exam.getScoreVisibleType(), ExamScoreVisibleTypeEnum.AFTER_EXAM.getType())
                || !updateExamScorePublishTime(exam.getId(), LocalDateTime.now())) {
            return false;
        }
        certificateService.createCertificateListByExaminationId(exam.getId());
        return true;
    }

    // ========== 查询 ==========

    @Override
    public ExamExaminationDO getExam(Long id) {
        return examMapper.selectById(id);
    }

    @Override
    public PageResult<ExamExaminationDO> getExamPage(ExamExaminationPageReqVO pageReqVO) {
        Set<Long> categoryIds = pageReqVO.getCategoryId() == null ? null
                : categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
        return examMapper.selectPage(pageReqVO, categoryIds, LocalDateTime.now());
    }

    @Override
    public List<ExamExaminationDO> getPublishedExamList() {
        return examMapper.selectListByStatuses(ExamExaminationStatusEnum.RELEASED_STATUSES);
    }

    @Override
    public List<ExamExaminationDO> getExamListByDisplayStatus(Integer displayStatus) {
        return examMapper.selectListByDisplayStatus(displayStatus, LocalDateTime.now());
    }

    @Override
    public List<ExamExaminationDO> getScoreUnpublishedEndedExamList(Long lastId, int limit) {
        return examMapper.selectListByScoreUnpublished(ExamExaminationStatusEnum.PUBLISHED.getStatus(),
                ExamScoreVisibleTypeEnum.AFTER_EXAM.getType(), LocalDateTime.now(), lastId, limit);
    }

    @Override
    public Set<Long> getPausedExaminationIds() {
        List<ExamExaminationDO> exams = examMapper.selectListByStatusAndPaused(
                ExamExaminationStatusEnum.PUBLISHED.getStatus(), true);
        return convertSet(exams, ExamExaminationDO::getId);
    }

    @Override
    public List<ExamExaminationDO> getExamList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return examMapper.selectByIds(ids);
    }

    @Override
    public Set<Long> getExamMarkerUserIds(Long id) {
        ExamExaminationDO exam = examMapper.selectById(id);
        return exam != null ? convertSet(exam.getMarkerUserIds()) : Collections.emptySet();
    }

    @Override
    public Set<Long> getExaminationIdsByMarkerUserId(Long userId) {
        List<ExamExaminationDO> exams = examMapper.selectListByMarkerUserId(userId);
        return convertSet(exams, ExamExaminationDO::getId);
    }

    @Override
    public Long getExamCountByCertificateTemplateId(Long certificateTemplateId) {
        return examMapper.selectCountByCertificateTemplateId(certificateTemplateId);
    }

    @Override
    public Long getExamCountByPaperId(Long paperId) {
        return examMapper.selectCountByPaperId(paperId);
    }

    @Override
    public Map<Long, Long> getExamCountMapByPaperIds(Collection<Long> paperIds) {
        if (CollUtil.isEmpty(paperIds)) {
            return Collections.emptyMap();
        }
        return examMapper.selectCountMapGroupByPaperId(paperIds);
    }

    @Override
    public Map<Long, Long> getExamCountMapByCategoryIds(Collection<Long> categoryIds) {
        if (CollUtil.isEmpty(categoryIds)) {
            return Collections.emptyMap();
        }
        return examMapper.selectCountMapGroupByCategoryId(categoryIds);
    }

}
