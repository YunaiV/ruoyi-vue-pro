package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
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
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.validation.Valid;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试考生 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamCandidateService {

    /**
     * 查询参考范围内的启用用户
     *
     * @param exam 考试
     * @return 用户列表
     */
    List<AdminUserRespDTO> getScopeUserList(ExamExaminationDO exam);

    /**
     * 按参考范围生成考生名单；已移出的考生原地恢复
     *
     * @param examinationId 考试编号
     * @param users 用户列表
     */
    void createCandidateListByScope(Long examinationId, List<AdminUserRespDTO> users);

    /**
     * 手工追加考生；已移出的考生原地恢复
     *
     * @param addReqVO 追加信息
     * @return 实际追加的人数
     */
    Integer addCandidateList(@Valid ExamCandidateAddReqVO addReqVO);

    /**
     * 导入考生：按登录账号或手机号匹配启用的用户；已移出的考生原地恢复
     *
     * @param examinationId 考试编号
     * @param importList 导入的考生列表
     * @return 导入结果
     */
    ExamCandidateImportRespVO importCandidateList(Long examinationId, List<ExamCandidateImportExcelVO> importList);

    /**
     * 按参考范围同步名单，只增加新的用户
     *
     * @param examinationId 考试编号
     * @return 实际增加的人数
     */
    Integer syncCandidateList(Long examinationId);

    /**
     * 调整考生的加时、加考次数与截止时间，同时更新答题中答卷的截止时间
     *
     * @param adjustReqVO 调整信息
     */
    void adjustCandidateList(@Valid ExamCandidateAdjustReqVO adjustReqVO);

    /**
     * 移出考生，只支持未开考的考生
     *
     * @param id 编号
     * @param reason 移出原因
     */
    void removeCandidate(Long id, String reason);

    /**
     * 移出考试的全部考生，用于撤回考试
     *
     * @param examinationId 考试编号
     */
    void removeCandidateListByExaminationId(Long examinationId);

    /**
     * 解除考生的违纪标记：恢复作废的答卷，并重新计算最终成绩
     *
     * @param id 编号
     */
    void cancelCandidateViolation(Long id);

    /**
     * 按取分策略，重新计算考生的最终成绩；违纪的考生不更新。需要在事务中，先锁定考生再调用
     *
     * @param exam 考试
     * @param id 编号
     * @return 更新后的考生
     */
    ExamCandidateDO refreshCandidateScore(ExamExaminationDO exam, Long id);

    /**
     * 按取分策略更新已锁定考生的最终成绩；首考单份已完成答卷时免查历史答卷列表
     *
     * @param exam 考试
     * @param candidate 已锁定的考生
     * @param finishedAnswer 刚完成判分的答卷（可为空）
     * @return 更新后的考生
     */
    ExamCandidateDO refreshCandidateScore(ExamExaminationDO exam, ExamCandidateDO candidate, ExamAnswerDO finishedAnswer);

    /**
     * 标记考生违纪
     *
     * @param id 编号
     */
    void updateCandidateViolation(Long id);

    /**
     * 增加考生的已考次数
     *
     * @param id 编号
     */
    void updateCandidateAttemptCountIncr(Long id);

    /**
     * 更新考生的个人加时与截止时间
     *
     * @param candidate 考生
     */
    void updateCandidateAdjust(ExamCandidateDO candidate);

    /**
     * 校验用户在考试名单中，且没有被移出
     *
     * @param examinationId 考试编号
     * @param userId 用户编号
     * @return 考生
     */
    ExamCandidateDO validateCandidate(Long examinationId, Long userId);

    /**
     * 校验考生在考试名单中，且没有被移出
     *
     * @param candidate 考生
     */
    void validateCandidateNormal(ExamCandidateDO candidate);

    /**
     * 查询考生
     *
     * @param id 编号
     * @return 考生
     */
    ExamCandidateDO getCandidate(Long id);

    /**
     * 查询考生，并锁定
     *
     * @param id 编号
     * @return 考生
     */
    ExamCandidateDO getCandidateForUpdate(Long id);

    /**
     * 查询指定考试与用户的考生
     *
     * @param examinationId 考试编号
     * @param userId 用户编号
     * @return 考生
     */
    ExamCandidateDO getCandidateByExaminationIdAndUserId(Long examinationId, Long userId);

    /**
     * 查询考生分页
     *
     * @param pageReqVO 分页查询
     * @return 考生分页
     */
    PageResult<ExamCandidateDO> getCandidatePage(ExamCandidatePageReqVO pageReqVO);

    /**
     * 查询成绩的考生分页，只包含正常考生；不传考试编号时查询全部考试
     *
     * @param pageReqVO 分页查询
     * @param userIds 用户编号数组；为 null 时不过滤，为空数组时没有匹配的考生
     * @param validAnswerIds 有效答卷编号数组；为 null 时不过滤，为空数组时没有匹配的考生
     * @return 考生分页
     */
    PageResult<ExamCandidateDO> getScoreCandidatePage(ExamScorePageReqVO pageReqVO, Collection<Long> userIds,
                                                      Collection<Long> validAnswerIds);

    /**
     * 查询已及格、未持证的考生分页
     *
     * @param pageReqVO 分页查询
     * @return 考生分页
     */
    PageResult<ExamCandidateDO> getCandidatePageByNoCertificate(
            ExamCertificatePendingUserPageReqVO pageReqVO);

    /**
     * 查询考试的正常考生列表
     *
     * @param examinationId 考试编号
     * @return 考生列表
     */
    List<ExamCandidateDO> getCandidateListByExaminationId(Long examinationId);

    /**
     * 查询考试的指定考核结果的考生列表
     *
     * @param examinationId 考试编号
     * @param passStatus 考核结果
     * @return 考生列表
     */
    List<ExamCandidateDO> getCandidateListByExaminationIdAndPassStatus(Long examinationId, Integer passStatus);

    /**
     * 查询考试中指定用户的考生列表
     *
     * @param examinationId 考试编号
     * @param userIds 用户编号数组
     * @return 考生列表
     */
    List<ExamCandidateDO> getCandidateListByExaminationIdAndUserIds(Long examinationId, Collection<Long> userIds);

    /**
     * 查询考试中指定用户的考生 Map
     *
     * @param examinationId 考试编号
     * @param userIds 用户编号数组
     * @return 用户编号与考生的映射
     */
    default Map<Long, ExamCandidateDO> getCandidateMapByExaminationIdAndUserIds(Long examinationId,
                                                                                Collection<Long> userIds) {
        List<ExamCandidateDO> list = getCandidateListByExaminationIdAndUserIds(examinationId, userIds);
        return convertMap(list, ExamCandidateDO::getUserId);
    }

    /**
     * 查询用户的正常考生列表
     *
     * @param userId 用户编号
     * @return 考生列表
     */
    List<ExamCandidateDO> getCandidateListByUserId(Long userId);

    /**
     * 查询考生列表
     *
     * @param ids 编号数组
     * @return 考生列表
     */
    List<ExamCandidateDO> getCandidateList(Collection<Long> ids);

    /**
     * 查询考生 Map
     *
     * @param ids 编号数组
     * @return 考生 Map
     */
    default Map<Long, ExamCandidateDO> getCandidateMap(Collection<Long> ids) {
        return convertMap(getCandidateList(ids), ExamCandidateDO::getId);
    }

    /**
     * 查询考试的应考人数
     *
     * @param examinationIds 考试编号数组
     * @return 考试编号与应考人数的映射
     */
    Map<Long, Long> getCandidateCountMapByExaminationIds(Collection<Long> examinationIds);

    /**
     * 查询考试的未开考人数
     *
     * @param examinationId 考试编号
     * @return 人数
     */
    Long getNotAttemptedCandidateCount(Long examinationId);

    /**
     * 查询考试中最晚的个人截止时间
     *
     * @param examinationId 考试编号
     * @return 个人截止时间；没有时返回 null
     */
    LocalDateTime getMaxCustomEndTime(Long examinationId);

    /**
     * 判断考生的最终成绩是否已单份公布，以有效答卷为准
     *
     * @param candidate 考生
     * @return 是否已单份公布；没有有效答卷时返回 false
     */
    boolean isCandidateScorePublished(ExamCandidateDO candidate);

}
