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
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateImportExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateImportRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScorePageReqVO;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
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

    // ========== 名单维护 ==========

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
            List<AdminUserRespDTO> users = adminUserApi.getUserList(exam.getScopeUserIds());
            return filterList(users, user -> CommonStatusEnum.isEnable(user.getStatus()));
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
        // 1.1 校验考试已发布
        examService.validateExamPublished(addReqVO.getExaminationId());
        // 1.2 校验用户都存在，且已启用
        Set<Long> userIds = new HashSet<>(addReqVO.getUserIds());
        adminUserApi.validateUserList(userIds);

        // 2. 追加；已移出的考生原地恢复
        return saveCandidateList(addReqVO.getExaminationId(), userIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExamCandidateImportRespVO importCandidateList(Long examinationId,
                                                         List<ExamCandidateImportExcelVO> importList) {
        // 1.1 校验考试已发布
        examService.validateExamPublished(examinationId);
        // 1.2 校验导入数据非空
        if (CollUtil.isEmpty(importList)) {
            throw exception(CANDIDATE_IMPORT_LIST_IS_EMPTY);
        }

        // 2. 查询启用的用户，以及状态正常的考生；已移出的考生不算在名单中，导入时原地恢复
        List<AdminUserRespDTO> users = adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus());
        Map<String, AdminUserRespDTO> usernameUserMap = buildImportUserMap(users, AdminUserRespDTO::getUsername);
        Map<String, AdminUserRespDTO> mobileUserMap = buildImportUserMap(users, AdminUserRespDTO::getMobile);
        List<ExamCandidateDO> candidates = getCandidateListByExaminationId(examinationId);
        Set<Long> existNormalUserIds = convertSet(candidates, ExamCandidateDO::getUserId);

        // 3. 逐行匹配用户
        List<String> createNames = new ArrayList<>();
        List<String> skipNames = new ArrayList<>();
        Map<String, String> failureNames = new LinkedHashMap<>();
        Set<Long> toSaveUserIds = new LinkedHashSet<>();
        for (int i = 0; i < importList.size(); i++) {
            ExamCandidateImportExcelVO importVO = importList.get(i);
            String username = StrUtil.trimToEmpty(importVO.getUsername());
            String mobile = StrUtil.trimToEmpty(importVO.getMobile());
            // 3.1 跳过空行，并校验账号、手机号至少填写一项；第 1 行是表头，因此数据从第 2 行开始
            int rowNo = i + 2;
            if (StrUtil.isAllBlank(username, mobile)) {
                if (StrUtil.isNotBlank(importVO.getNickname())) {
                    failureNames.put(StrUtil.format("第 {} 行", rowNo), "登录账号和手机号不能同时为空");
                }
                continue;
            }
            // 3.2 匹配用户；账号、手机号都命中时，必须是同一个用户
            String rowName = StrUtil.format("第 {} 行（{}）", rowNo, StrUtil.blankToDefault(username, mobile));
            AdminUserRespDTO usernameUser = usernameUserMap.get(username);
            AdminUserRespDTO mobileUser = mobileUserMap.get(mobile);
            if (usernameUser != null && mobileUser != null
                    && ObjUtil.notEqual(usernameUser.getId(), mobileUser.getId())) {
                failureNames.put(rowName, "登录账号与手机号不匹配同一用户");
                continue;
            }
            AdminUserRespDTO user = ObjUtil.defaultIfNull(usernameUser, mobileUser);
            if (user == null) {
                failureNames.put(rowName, "用户不存在或已禁用");
                continue;
            }
            // 3.3 跳过已在名单中，或文件内重复的用户
            String name = StrUtil.format("{}（{}）", user.getNickname(), user.getUsername());
            if (existNormalUserIds.contains(user.getId()) || !toSaveUserIds.add(user.getId())) {
                skipNames.add(name);
                continue;
            }
            createNames.add(name);
        }

        // 4. 新增考生；已移出的考生原地恢复
        saveCandidateList(examinationId, toSaveUserIds);
        return new ExamCandidateImportRespVO().setCreateNames(createNames).setSkipNames(skipNames)
                .setFailureNames(failureNames);
    }

    /**
     * 按账号或手机号构建导入匹配的用户 Map，忽略该字段为空的用户
     */
    private Map<String, AdminUserRespDTO> buildImportUserMap(List<AdminUserRespDTO> users,
                                                             Function<AdminUserRespDTO, String> keyFunc) {
        List<AdminUserRespDTO> keyUsers = filterList(users, user -> StrUtil.isNotBlank(keyFunc.apply(user)));
        return convertMap(keyUsers, keyFunc);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer syncCandidateList(Long examinationId) {
        // 1. 校验考试已发布
        ExamExaminationDO exam = examService.validateExamPublished(examinationId);

        // 2. 查询参考范围内、不在名单中的用户；已移出的考生是管理员的明确操作，不自动恢复
        List<ExamCandidateDO> candidates = candidateMapper.selectListByExaminationId(examinationId);
        Set<Long> existUserIds = convertSet(candidates, ExamCandidateDO::getUserId);
        List<AdminUserRespDTO> scopeUsers = getScopeUserList(exam);
        List<AdminUserRespDTO> users = filterList(scopeUsers, user -> !existUserIds.contains(user.getId()));

        // 3. 追加到名单
        return saveCandidateList(examinationId, convertSet(users, AdminUserRespDTO::getId));
    }

    /**
     * 保存考生名单：不存在时插入，已移出时原地恢复，正常时忽略
     */
    private Integer saveCandidateList(Long examinationId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return 0;
        }
        // 1. 按用户对比已有名单：不在名单中的为新增，已在名单中的待恢复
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
        // 1. 校验考试已发布，且个人截止时间晚于开考时间
        ExamExaminationDO exam = examService.validateExamPublished(adjustReqVO.getExaminationId());
        if (adjustReqVO.getCustomEndTime() != null
                && LocalDateTimeUtils.isBeforeOrEqual(adjustReqVO.getCustomEndTime(), exam.getStartTime())) {
            throw exception(CANDIDATE_END_TIME_INVALID);
        }

        // 2. 按编号顺序锁定并逐个调整考生，避免死锁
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
        int updateCount = candidateMapper.updateStatusByIdAndNotAttempted(id,
                ExamCandidateStatusEnum.REMOVED.getStatus(), reason);
        if (updateCount == 0) {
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
        candidateMapper.updateListStatusByExaminationId(examinationId, ExamCandidateStatusEnum.REMOVED.getStatus());
    }

    // ========== 成绩 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelCandidateViolation(Long id) {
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
        ExamCandidateDO candidate = candidateMapper.selectById(id);
        return refreshCandidateScore(exam, candidate, null);
    }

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
            List<ExamAnswerDO> answers = answerService.getAnswerListByCandidateId(candidate.getId());
            answer = getValidAnswer(exam, answers);
        }

        // 3. 按有效答卷计算考核结果，并更新考生的成绩；没有有效答卷时为待考核
        Integer passStatus = answer == null ? ExamPassStatusEnum.PENDING.getStatus()
                : answer.getTotalScore().compareTo(exam.getPassScore()) >= 0
                ? ExamPassStatusEnum.PASSED.getStatus() : ExamPassStatusEnum.FAILED.getStatus();
        Long validAnswerId = answer != null ? answer.getId() : null;
        BigDecimal finalScore = answer != null ? answer.getTotalScore() : null;
        candidateMapper.updateScore(candidate.getId(), validAnswerId, finalScore, passStatus);
        candidate.setValidAnswerId(validAnswerId).setFinalScore(finalScore).setPassStatus(passStatus);
        return candidate;
    }

    /**
     * 按取分策略，查询有效答卷
     *
     * 首次分、末次分：只看对应的那份答卷，未出分时返回 null，避免先使用其它答卷的成绩
     */
    private ExamAnswerDO getValidAnswer(ExamExaminationDO exam, List<ExamAnswerDO> answers) {
        // 1. 筛选已交卷的答卷，按作答次数正序
        List<ExamAnswerDO> submitAnswers = filterList(answers,
                answer -> ExamAnswerStatusEnum.SUBMITTED_STATUSES.contains(answer.getStatus()));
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
        if (userIds != null && CollUtil.isEmpty(userIds)) {
            return PageResult.empty();
        }
        return candidateMapper.selectPage(pageReqVO, userIds);
    }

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
    public PageResult<ExamCandidateDO> getScoreCandidatePage(ExamScorePageReqVO pageReqVO, Collection<Long> userIds,
                                                             Collection<Long> validAnswerIds) {
        if ((userIds != null && userIds.isEmpty()) || (validAnswerIds != null && validAnswerIds.isEmpty())) {
            return PageResult.empty();
        }
        return candidateMapper.selectPageByScore(pageReqVO, userIds, validAnswerIds);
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
    public List<ExamCandidateDO> getCandidateListByExaminationIdAndUserIds(Long examinationId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return candidateMapper.selectListByExaminationIdAndUserIds(examinationId, userIds);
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

    @Override
    public boolean isCandidateScorePublished(ExamCandidateDO candidate) {
        if (candidate.getValidAnswerId() == null) {
            return false;
        }
        ExamAnswerDO answer = answerService.getAnswer(candidate.getValidAnswerId());
        return answer != null && Boolean.TRUE.equals(answer.getScorePublished());
    }

}
