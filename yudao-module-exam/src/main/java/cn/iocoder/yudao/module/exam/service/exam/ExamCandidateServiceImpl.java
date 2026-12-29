package cn.iocoder.yudao.module.exam.service.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAddReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidatePageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.diffList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 考试考生 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamCandidateServiceImpl implements ExamCandidateService {

    @Resource
    private ExamCandidateMapper candidateMapper;

    @Resource
    private ExamExaminationService examService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamAnswerService answerService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamCertificateService certificateService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    // TODO DONE @AI：非必要的情况下，不要使用 transactionTemplate；尽量使用 注解 解决，减少复杂性。agents md加下；已删除 TransactionTemplate，统一改用 @Transactional(rollbackFor = Exception.class)，并写入 AGENTS.md

    // ========== 名单维护 ==========

    // TODO DONE @AI：DataPermissionUtils.executeIgnore 项目里先都去掉，exam 模块，我已经加了一些过滤了；类似这种先不搞；exam 模块已全部去掉 DataPermissionUtils.executeIgnore
    @Override
    public List<AdminUserRespDTO> getScopeUserList(ExamExaminationDO exam) {
        if (ObjUtil.equal(exam.getScopeType(), ExamScopeTypeEnum.DEPT.getType())) {
            if (CollUtil.isEmpty(exam.getScopeDeptIds())) {
                return Collections.emptyList();
            }
            Set<Long> deptIds = deptApi.getSelfAndChildDeptIdList(exam.getScopeDeptIds());
            List<AdminUserRespDTO> users = adminUserApi.getUserListByDeptIds(deptIds);
            return filterList(users, user -> CommonStatusEnum.isEnable(user.getStatus()));
        }
        if (ObjUtil.equal(exam.getScopeType(), ExamScopeTypeEnum.USER.getType())) {
            if (CollUtil.isEmpty(exam.getScopeUserIds())) {
                return Collections.emptyList();
            }
            return filterList(adminUserApi.getUserList(exam.getScopeUserIds()),
                    user -> CommonStatusEnum.isEnable(user.getStatus()));
        }
        return adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createCandidateListByScope(Long examinationId, List<AdminUserRespDTO> users) {
        saveCandidateList(examinationId, convertSet(users, AdminUserRespDTO::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer addCandidateList(ExamCandidateAddReqVO addReqVO) {
        // TODO DONE @AI：方法注释；已补充步骤注释
        // 1.1 校验考试已发布
        examService.validateExamPublished(addReqVO.getExaminationId());
        // 1.2 校验用户都存在，且已启用
        // TODO DONE @AI：是不是validate userlist 接口就够了噢？我记得有的呀。；已核对 AdminUserServiceImpl#validateUserList 会校验存在且启用，改为直接复用
        Set<Long> userIds = new HashSet<>(addReqVO.getUserIds());
        adminUserApi.validateUserList(userIds);

        // 2. 追加；已移出的考生原地恢复
        return saveCandidateList(addReqVO.getExaminationId(), userIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer syncCandidateList(Long examinationId) {
        // TODO DONE @AI：方法注释；已补充步骤注释
        // 1. 校验考试已发布
        ExamExaminationDO exam = examService.validateExamPublished(examinationId);

        // 2. 查询参考范围内、不在名单中的用户；已移出的考生是管理员的明确操作，不自动恢复
        Set<Long> existUserIds = convertSet(candidateMapper.selectListByExaminationId(examinationId), ExamCandidateDO::getUserId);
        List<AdminUserRespDTO> users = filterList(getScopeUserList(exam),
                user -> !existUserIds.contains(user.getId()));

        // 3. 追加到名单
        return saveCandidateList(examinationId, convertSet(users, AdminUserRespDTO::getId));
    }

    // TODO DONE @AI：这个方法有点长，需要写下方法内注释；agents md 也总结下这种情况；已补充步骤注释，并写入 AGENTS.md
    /**
     * 保存考生名单：不存在时插入，已移出时原地恢复，正常时忽略
     */
    private Integer saveCandidateList(Long examinationId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return 0;
        }
        // 1. 按用户对比已有名单：不在名单中的为新增，已在名单中的待恢复
        // TODO DONE @AI：是不是使用 diffList 噢，更符合项目的风格噢。agents md 加下；已改用 CollectionUtils.diffList，并写入 AGENTS.md
        List<ExamCandidateDO> oldList = candidateMapper.selectListByExaminationId(examinationId);
        List<ExamCandidateDO> newList = convertList(userIds, userId -> new ExamCandidateDO()
                .setExaminationId(examinationId).setUserId(userId));
        List<List<ExamCandidateDO>> diffList = diffList(oldList, newList, (oldVal, newVal) -> {
            boolean same = ObjUtil.equal(oldVal.getUserId(), newVal.getUserId());
            if (same) {
                newVal.setId(oldVal.getId()).setStatus(oldVal.getStatus());
            }
            return same;
        });

        // 2. 新增不在名单中的用户
        List<ExamCandidateDO> createList = diffList.get(0);
        createList.forEach(candidate -> candidate.setStatus(ExamCandidateStatusEnum.NORMAL.getStatus())
                .setExtraMinutes(0).setExtraAttempts(0).setAttemptCount(0)
                .setPassStatus(ExamPassStatusEnum.PENDING.getStatus()));
        if (CollUtil.isNotEmpty(createList)) {
            candidateMapper.insertBatch(createList);
        }

        // 3. 原地恢复已移出的考生；状态正常的考生忽略，不在本次用户中的考生保持不变
        List<ExamCandidateDO> restoreList = filterList(diffList.get(1), candidate -> ObjUtil.notEqual(
                candidate.getStatus(), ExamCandidateStatusEnum.NORMAL.getStatus()));
        for (ExamCandidateDO candidate : restoreList) {
            candidate.setStatus(ExamCandidateStatusEnum.NORMAL.getStatus());
            candidateMapper.updateRestore(candidate);
        }
        return createList.size() + restoreList.size();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjustCandidateList(ExamCandidateAdjustReqVO adjustReqVO) {
        // TODO DONE @AI：方法 注释；已补充步骤注释
        // 1. 校验考试已发布，且个人截止时间晚于开考时间
        ExamExaminationDO exam = examService.validateExamPublished(adjustReqVO.getExaminationId());
        // TODO DONE @AI：是不是应该 before 或者怎么样？减少取反。agents md；已改用 LocalDateTimeUtils.isBeforeOrEqual，并写入 AGENTS.md
        if (adjustReqVO.getCustomEndTime() != null
                && LocalDateTimeUtils.isBeforeOrEqual(adjustReqVO.getCustomEndTime(), exam.getStartTime())) {
            throw exception(CANDIDATE_END_TIME_INVALID);
        }

        // 2. 按编号顺序锁定并逐个调整考生，避免死锁
        // TODO DONE @AI：是不是先搞成变量，再 for 循环。agents md 加下；已先提取排序后的 ids 变量再循环，并写入 AGENTS.md
        List<Long> ids = CollUtil.sort(new HashSet<>(adjustReqVO.getIds()), Long::compareTo);
        for (Long id : ids) {
            // 2.1 校验考生
            ExamCandidateDO candidate = candidateMapper.selectByIdForUpdate(id);
            validateCandidateNormal(candidate, exam.getId());
            // 2.2 更新考生；只调整传入的项，避免批量调整时覆盖考生已有的调整
            if (adjustReqVO.getExtraMinutes() != null) {
                candidate.setExtraMinutes(adjustReqVO.getExtraMinutes());
            }
            if (adjustReqVO.getExtraAttempts() != null) {
                candidate.setExtraAttempts(adjustReqVO.getExtraAttempts());
            }
            if (Boolean.TRUE.equals(adjustReqVO.getUpdateCustomEndTime())) {
                candidate.setCustomEndTime(adjustReqVO.getCustomEndTime());
            }
            candidate.setAdjustReason(adjustReqVO.getReason());
            candidateMapper.updateAdjust(candidate);
            // 2.3 更新答题中答卷的截止时间
            answerService.updateAnswerDeadline(exam, candidate);
        }
    }

    @VisibleForTesting
    void validateCandidateNormal(ExamCandidateDO candidate, Long examinationId) {
        if (candidate == null || ObjUtil.notEqual(candidate.getExaminationId(), examinationId)
                || ObjUtil.notEqual(candidate.getStatus(), ExamCandidateStatusEnum.NORMAL.getStatus())) {
            throw exception(CANDIDATE_NOT_EXISTS);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeCandidate(Long id, String reason) {
        // 校验存在、状态正常
        ExamCandidateDO candidate = candidateMapper.selectById(id);
        if (candidate == null
                || ObjUtil.notEqual(candidate.getStatus(), ExamCandidateStatusEnum.NORMAL.getStatus())) {
            throw exception(CANDIDATE_NOT_EXISTS);
        }
        examService.validateExamPublished(candidate.getExaminationId());

        // 移出
        if (candidateMapper.updateStatusByIdAndNotAttempted(id,
                ExamCandidateStatusEnum.REMOVED.getStatus(), reason) == 0) {
            throw exception(CANDIDATE_HAS_ANSWER);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeCandidateListByExaminationId(Long examinationId) {
        // 锁定考生后再判断，避免与开考并发
        List<ExamCandidateDO> candidates = candidateMapper.selectListForUpdate(ExamCandidateDO::getExaminationId, examinationId);
        if (candidates.stream().anyMatch(candidate -> candidate.getAttemptCount() > 0)) {
            throw exception(EXAM_HAS_ANSWER);
        }

        // 移出
        candidateMapper.updateStatusByExaminationId(examinationId, ExamCandidateStatusEnum.REMOVED.getStatus());
    }

    // ========== 成绩 ==========

    // TODO DONE @AI：为什么不放在一个事务里呀。；已改为单个 @Transactional 事务；自动发证由 ExamCertificateService 内部记录日志兜底，失败不影响解除违纪
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelCandidateViolation(Long id) {
        // TODO DONE @AI：这这里少个注释？；已补充步骤注释
        // 1.1 校验考生存在，且考试已发布
        ExamCandidateDO oldCandidate = candidateMapper.selectById(id);
        if (oldCandidate == null) {
            throw exception(CANDIDATE_NOT_EXISTS);
        }
        ExamExaminationDO exam = examService.validateExamPublished(oldCandidate.getExaminationId());
        // 1.2 锁定考生，并校验违纪
        ExamCandidateDO candidate = candidateMapper.selectByIdForUpdate(id);
        if (ObjUtil.notEqual(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus())) {
            throw exception(CANDIDATE_NOT_VIOLATION);
        }

        // 2. 恢复作废的答卷，再按有效答卷重新计算成绩
        answerService.restoreInvalidAnswerList(id);
        candidate.setPassStatus(ExamPassStatusEnum.PENDING.getStatus());
        refreshCandidateScore(exam, candidate, null);

        // 3. 恢复为及格时，自动颁发证书
        certificateService.createCertificateByAuto(exam, candidate);
    }

    @Override
    public ExamCandidateDO refreshCandidateScore(ExamExaminationDO exam, Long id) {
        return refreshCandidateScore(exam, candidateMapper.selectById(id), null);
    }

    // TODO DONE @AI：方法内注释？！；已补充步骤注释
    @Override
    public ExamCandidateDO refreshCandidateScore(ExamExaminationDO exam, ExamCandidateDO candidate,
                                                 ExamAnswerDO finishedAnswer) {
        // 1. 违纪的成绩已锁定，只能由管理员解除
        if (ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus())) {
            return candidate;
        }

        // 2. 查询有效答卷：首考刚完成判分的答卷直接使用，免查历史答卷列表；否则按取分策略查询
        ExamAnswerDO answer;
        if (finishedAnswer != null && ObjUtil.equal(candidate.getAttemptCount(), 1)
                && ExamAnswerUtils.isFinished(finishedAnswer)) {
            answer = finishedAnswer;
        } else {
            answer = getValidAnswer(exam, answerService.getAnswerListByCandidateId(candidate.getId()));
        }

        // 3. 按有效答卷计算考核结果，并更新考生的成绩；没有有效答卷时为待考核
        Integer passStatus = answer == null ? ExamPassStatusEnum.PENDING.getStatus()
                : answer.getTotalScore().compareTo(exam.getPassScore()) >= 0
                ? ExamPassStatusEnum.PASSED.getStatus() : ExamPassStatusEnum.FAILED.getStatus();
        Long validAnswerId = answer != null ? answer.getId() : null;
        BigDecimal finalScore = answer != null ? answer.getTotalScore() : null;
        candidateMapper.updateScore(candidate.getId(), validAnswerId, finalScore, passStatus);
        // TODO DONE @AI：agents md，不要链式调用，然后返回；有点怪。；已改为先设值、再单独 return，并写入 AGENTS.md
        candidate.setValidAnswerId(validAnswerId).setFinalScore(finalScore).setPassStatus(passStatus);
        return candidate;
    }

    /**
     * 按取分策略，查询有效答卷
     *
     * 首次分、末次分：只看对应的那份答卷，未出分时返回 null，避免先使用其它答卷的成绩
     */
    // TODO DONE @AI：方法内注释；已补充步骤注释
    private ExamAnswerDO getValidAnswer(ExamExaminationDO exam, List<ExamAnswerDO> answers) {
        // 1. 筛选已交卷的答卷，按作答次数正序
        List<Integer> submitStatuses = Arrays.asList(ExamAnswerStatusEnum.MARKING.getStatus(),
                ExamAnswerStatusEnum.FINISHED.getStatus());
        List<ExamAnswerDO> submitAnswers = filterList(answers,
                answer -> submitStatuses.contains(answer.getStatus()));
        if (CollUtil.isEmpty(submitAnswers)) {
            return null;
        }
        submitAnswers.sort(Comparator.comparing(ExamAnswerDO::getAttemptIndex));

        // 2. 最高分：在已出分的答卷中取最高分；分数相同时，取较早的答卷
        if (ObjUtil.equal(exam.getScoreStrategy(), ExamScoreStrategyEnum.HIGHEST.getStrategy())) {
            return filterList(submitAnswers, ExamAnswerUtils::isFinished).stream()
                    .max(Comparator.comparing(ExamAnswerDO::getTotalScore)
                            .thenComparing(answer -> -answer.getAttemptIndex())).orElse(null);
        }

        // 3. 首次分、末次分：取对应的那份答卷，未出分时返回 null
        ExamAnswerDO answer = ObjUtil.equal(exam.getScoreStrategy(), ExamScoreStrategyEnum.LAST.getStrategy())
                ? CollUtil.getLast(submitAnswers) : CollUtil.getFirst(submitAnswers);
        return ExamAnswerUtils.isFinished(answer) ? answer : null;
    }

    @Override
    public void updateCandidateViolation(Long id) {
        candidateMapper.updateScore(id, null, BigDecimal.ZERO, ExamPassStatusEnum.VIOLATION.getStatus());
    }

    @Override
    public void updateCandidateAttemptCountIncr(Long id) {
        candidateMapper.updateAttemptCountIncr(id);
    }

    @Override
    public void updateCandidateAdjust(ExamCandidateDO candidate) {
        candidateMapper.updateAdjust(candidate);
    }

    // ========== 校验 ==========

    @Override
    public ExamCandidateDO validateCandidate(Long examinationId, Long userId) {
        ExamCandidateDO candidate = candidateMapper.selectByExaminationIdAndUserId(examinationId, userId);
        validateCandidateNormal(candidate);
        return candidate;
    }

    @Override
    public void validateCandidateNormal(ExamCandidateDO candidate) {
        if (candidate == null
                || ObjUtil.notEqual(candidate.getStatus(), ExamCandidateStatusEnum.NORMAL.getStatus())) {
            throw exception(CANDIDATE_NOT_EXISTS);
        }
    }

    // ========== 查询 ==========

    @Override
    public ExamCandidateDO getCandidate(Long id) {
        return candidateMapper.selectById(id);
    }

    @Override
    public ExamCandidateDO getCandidateForUpdate(Long id) {
        return candidateMapper.selectByIdForUpdate(id);
    }

    @Override
    public ExamCandidateDO getCandidateByExaminationIdAndUserId(Long examinationId, Long userId) {
        return candidateMapper.selectByExaminationIdAndUserId(examinationId, userId);
    }

    @Override
    public PageResult<ExamCandidateDO> getCandidatePage(ExamCandidatePageReqVO pageReqVO) {
        Set<Long> userIds = getUserIds(pageReqVO.getNickname(), pageReqVO.getDeptId());
        // TODO DONE @AI：CollUtil 判断；已改用 CollUtil.isEmpty；null 表示无筛选条件，空集合表示无匹配
        if (userIds != null && CollUtil.isEmpty(userIds)) {
            return PageResult.empty();
        }
        return candidateMapper.selectPage(pageReqVO, userIds);
    }

    // TODO DONE @AI：数据权限，简化掉；已去掉 DataPermissionUtils.executeIgnore
    // TODO DONE @AI：如果这个比较多，是不是 getChildDeptList 也提供一个类似的 default 方法？这样复用貌似更好？！；已在 DeptApi 新增 default 方法 getSelfAndChildDeptIdList，删除本类与证书 Service 中重复的私有方法
    /**
     * 按昵称、部门（包含下级部门），查询用户编号集合；没有筛选条件时返回 null，和没有匹配的用户区分
     */
    private Set<Long> getUserIds(String nickname, Long deptId) {
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(nickname)) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(nickname);
            userIds = convertSet(users, AdminUserRespDTO::getId);
        }
        if (deptId != null) {
            Set<Long> deptIds = deptApi.getSelfAndChildDeptIdList(Collections.singleton(deptId));
            List<AdminUserRespDTO> deptUsers = adminUserApi.getUserListByDeptIds(deptIds);
            Set<Long> deptUserIds = convertSet(deptUsers, AdminUserRespDTO::getId);
            userIds = userIds == null ? deptUserIds : CollUtil.intersectionDistinct(userIds, deptUserIds);
        }
        return userIds;
    }

    @Override
    public PageResult<ExamCandidateDO> getCandidatePageByNoCertificate(
            ExamCertificatePendingUserPageReqVO pageReqVO) {
        Set<Long> userIds = getUserIds(pageReqVO.getNickname(), null);
        if (userIds != null && CollUtil.isEmpty(userIds)) {
            return PageResult.empty();
        }
        return candidateMapper.selectPageByNoCertificate(pageReqVO, userIds);
    }

    @Override
    public List<ExamCandidateDO> getCandidateListByExaminationId(Long examinationId) {
        return candidateMapper.selectListByExaminationIdAndStatus(examinationId, ExamCandidateStatusEnum.NORMAL.getStatus());
    }

    @Override
    public List<ExamCandidateDO> getCandidateListByExaminationIdAndPassStatus(Long examinationId, Integer passStatus) {
        return candidateMapper.selectListByExaminationIdAndPassStatus(examinationId, passStatus);
    }

    @Override
    public List<ExamCandidateDO> getCandidateListByUserId(Long userId) {
        return candidateMapper.selectListByUserIdAndStatus(userId, ExamCandidateStatusEnum.NORMAL.getStatus());
    }

    @Override
    public List<ExamCandidateDO> getCandidateList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return candidateMapper.selectByIds(ids);
    }

    @Override
    public Map<Long, Long> getCandidateCountMapByExaminationIds(Collection<Long> examinationIds) {
        if (CollUtil.isEmpty(examinationIds)) {
            return Collections.emptyMap();
        }
        return candidateMapper.selectCountMapGroupByExaminationId(examinationIds);
    }

    @Override
    public Long getNotAttemptedCandidateCount(Long examinationId) {
        return candidateMapper.selectCountByExaminationIdAndStatusAndAttemptCount(
                examinationId, ExamCandidateStatusEnum.NORMAL.getStatus(), 0);
    }

    @Override
    public LocalDateTime getMaxCustomEndTime(Long examinationId) {
        return candidateMapper.selectMaxCustomEndTime(examinationId);
    }

}
