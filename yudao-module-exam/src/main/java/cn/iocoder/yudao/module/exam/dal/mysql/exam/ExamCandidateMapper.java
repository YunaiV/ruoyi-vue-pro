package cn.iocoder.yudao.module.exam.dal.mysql.exam;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScorePageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试考生 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamCandidateMapper extends BaseMapperX<ExamCandidateDO> {

    default PageResult<ExamCandidateDO> selectPage(ExamCandidatePageReqVO reqVO, Collection<Long> userIds) {
        LambdaQueryWrapperX<ExamCandidateDO> query = new LambdaQueryWrapperX<ExamCandidateDO>()
                .eq(ExamCandidateDO::getExaminationId, reqVO.getExaminationId())
                .inIfPresent(ExamCandidateDO::getUserId, userIds)
                .eqIfPresent(ExamCandidateDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ExamCandidateDO::getPassStatus, reqVO.getPassStatus());
        query.orderByAsc(ExamCandidateDO::getStatus).orderByAsc(ExamCandidateDO::getId);
        if (Boolean.TRUE.equals(reqVO.getAttempted())) {
            query.gt(ExamCandidateDO::getAttemptCount, 0);
        } else if (Boolean.FALSE.equals(reqVO.getAttempted())) {
            query.eq(ExamCandidateDO::getAttemptCount, 0);
        }
        return selectPage(reqVO, query);
    }

    default PageResult<ExamCandidateDO> selectPageByScore(ExamScorePageReqVO reqVO, Collection<Long> userIds,
                                                           Collection<Long> validAnswerIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamCandidateDO>()
                .eqIfPresent(ExamCandidateDO::getExaminationId, reqVO.getExaminationId())
                .inIfPresent(ExamCandidateDO::getUserId, userIds)
                .inIfPresent(ExamCandidateDO::getValidAnswerId, validAnswerIds)
                .eqIfPresent(ExamCandidateDO::getPassStatus, reqVO.getPassStatus())
                .eq(ExamCandidateDO::getStatus, ExamCandidateStatusEnum.NORMAL.getStatus())
                .orderByDesc(ExamCandidateDO::getId));
    }

    default ExamCandidateDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ExamCandidateDO::getId, id);
    }

    default ExamCandidateDO selectByExaminationIdAndUserId(Long examinationId, Long userId) {
        return selectOne(ExamCandidateDO::getExaminationId, examinationId, ExamCandidateDO::getUserId, userId);
    }

    default List<ExamCandidateDO> selectListByExaminationId(Long examinationId) {
        return selectList(ExamCandidateDO::getExaminationId, examinationId);
    }

    default List<ExamCandidateDO> selectListByExaminationIdAndStatus(Long examinationId, Integer status) {
        return selectList(ExamCandidateDO::getExaminationId, examinationId, ExamCandidateDO::getStatus, status);
    }

    default List<ExamCandidateDO> selectListByExaminationIdAndUserIds(Long examinationId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<ExamCandidateDO>()
                .eq(ExamCandidateDO::getExaminationId, examinationId)
                .in(ExamCandidateDO::getUserId, userIds));
    }

    default List<ExamCandidateDO> selectListByUserIdAndStatus(Long userId, Integer status) {
        return selectList(ExamCandidateDO::getUserId, userId, ExamCandidateDO::getStatus, status);
    }

    default ExamCandidateDO selectLastCustomEndTime(Long examinationId) {
        return selectFirstOne(new LambdaQueryWrapperX<ExamCandidateDO>()
                .eq(ExamCandidateDO::getExaminationId, examinationId)
                .eq(ExamCandidateDO::getStatus, ExamCandidateStatusEnum.NORMAL.getStatus())
                .isNotNull(ExamCandidateDO::getCustomEndTime)
                .orderByDesc(ExamCandidateDO::getCustomEndTime));
    }

    default Map<Long, Long> selectCountMapGroupByExaminationId(Collection<Long> examinationIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamCandidateDO>()
                .select("examination_id, COUNT(id) AS total_count")
                .in("examination_id", examinationIds)
                .eq("status", ExamCandidateStatusEnum.NORMAL.getStatus())
                .groupBy("examination_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "examination_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default Long selectCountByExaminationIdAndStatusAndAttemptCount(Long examinationId, Integer status, Integer attemptCount) {
        return selectCount(new LambdaQueryWrapperX<ExamCandidateDO>()
                .eq(ExamCandidateDO::getExaminationId, examinationId)
                .eq(ExamCandidateDO::getStatus, status)
                .eq(ExamCandidateDO::getAttemptCount, attemptCount));
    }

    default int updateListStatusByExaminationId(Long examinationId, Integer status) {
        ExamCandidateDO updateObj = new ExamCandidateDO().setStatus(status);
        return update(updateObj, new LambdaUpdateWrapper<ExamCandidateDO>()
                .eq(ExamCandidateDO::getExaminationId, examinationId));
    }

    /**
     * 移出未开考且正常状态的考生
     */
    default int updateStatusByIdAndNotAttempted(Long id, Integer status, String reason) {
        ExamCandidateDO updateObj = new ExamCandidateDO().setStatus(status).setAdjustReason(reason);
        return update(updateObj, new LambdaUpdateWrapper<ExamCandidateDO>()
                .eq(ExamCandidateDO::getId, id)
                .eq(ExamCandidateDO::getStatus, ExamCandidateStatusEnum.NORMAL.getStatus())
                .eq(ExamCandidateDO::getAttemptCount, 0));
    }

    default int updateAttemptCountIncr(Long id) {
        return update(null, new LambdaUpdateWrapper<ExamCandidateDO>()
                .eq(ExamCandidateDO::getId, id)
                .setIncrBy(ExamCandidateDO::getAttemptCount, 1));
    }

    /**
     * 原地恢复已移出的未开考考生，清空旧的移出原因与个人调整
     */
    default int updateRestore(ExamCandidateDO updateObj) {
        ExamCandidateDO restoreObj = new ExamCandidateDO().setStatus(updateObj.getStatus())
                .setExtraMinutes(0).setExtraAttempts(0).setAdjustReason("");
        return update(restoreObj, new LambdaUpdateWrapper<ExamCandidateDO>()
                .eq(ExamCandidateDO::getId, updateObj.getId())
                .set(ExamCandidateDO::getCustomEndTime, null, JDBC_TYPE_TIMESTAMP));
    }

    /**
     * 更新个人调整；个人截止时间允许清空
     */
    default int updateAdjust(ExamCandidateDO updateObj) {
        ExamCandidateDO adjustObj = new ExamCandidateDO().setExtraMinutes(updateObj.getExtraMinutes())
                .setExtraAttempts(updateObj.getExtraAttempts()).setAdjustReason(updateObj.getAdjustReason());
        return update(adjustObj, new LambdaUpdateWrapper<ExamCandidateDO>()
                .eq(ExamCandidateDO::getId, updateObj.getId())
                .set(ExamCandidateDO::getCustomEndTime, updateObj.getCustomEndTime(), JDBC_TYPE_TIMESTAMP));
    }

    /**
     * 更新最终成绩；没有出分时，有效答卷与成绩为空
     */
    default int updateScore(Long id, Long validAnswerId, BigDecimal finalScore, Integer passStatus) {
        ExamCandidateDO updateObj = new ExamCandidateDO().setPassStatus(passStatus);
        return update(updateObj, new LambdaUpdateWrapper<ExamCandidateDO>()
                .eq(ExamCandidateDO::getId, id)
                .set(ExamCandidateDO::getValidAnswerId, validAnswerId, JDBC_TYPE_BIGINT)
                .set(ExamCandidateDO::getFinalScore, finalScore, JDBC_TYPE_DECIMAL));
    }

    default List<ExamCandidateDO> selectListByExaminationIdAndPassStatus(Long examinationId, Integer passStatus) {
        return selectList(new LambdaQueryWrapperX<ExamCandidateDO>()
                .eq(ExamCandidateDO::getExaminationId, examinationId)
                .eq(ExamCandidateDO::getStatus, ExamCandidateStatusEnum.NORMAL.getStatus())
                .eq(ExamCandidateDO::getPassStatus, passStatus)
                .orderByAsc(ExamCandidateDO::getId));
    }

    default PageResult<ExamCandidateDO> selectPageByNoCertificate(ExamCertificatePendingUserPageReqVO reqVO,
                                                                  Collection<Long> userIds) {
        MPJLambdaWrapperX<ExamCandidateDO> query = new MPJLambdaWrapperX<>();
        query.selectAll(ExamCandidateDO.class)
                .leftJoin(ExamCertificateDO.class, on -> on
                        .eq(ExamCertificateDO::getExaminationId, ExamCandidateDO::getExaminationId)
                        .eq(ExamCertificateDO::getUserId, ExamCandidateDO::getUserId))
                .eq(ExamCandidateDO::getExaminationId, reqVO.getExaminationId())
                .eq(ExamCandidateDO::getStatus, ExamCandidateStatusEnum.NORMAL.getStatus())
                .eq(ExamCandidateDO::getPassStatus, ExamPassStatusEnum.PASSED.getStatus())
                .isNull(ExamCertificateDO::getId);
        query.inIfPresent(ExamCandidateDO::getUserId, userIds);
        query.orderByAsc(ExamCandidateDO::getId);
        return selectJoinPage(reqVO, ExamCandidateDO.class, query);
    }

    default LocalDateTime selectMaxCustomEndTime(Long examinationId) {
        ExamCandidateDO candidate = selectLastCustomEndTime(examinationId);
        return candidate != null ? candidate.getCustomEndTime() : null;
    }

}
