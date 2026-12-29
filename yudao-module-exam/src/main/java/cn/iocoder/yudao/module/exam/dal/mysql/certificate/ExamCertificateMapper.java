package cn.iocoder.yudao.module.exam.dal.mysql.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 证书 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamCertificateMapper extends BaseMapperX<ExamCertificateDO> {

    default PageResult<ExamCertificateDO> selectPage(ExamCertificatePageReqVO reqVO, Collection<Long> deptIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamCertificateDO>()
                .likeIfPresent(ExamCertificateDO::getCertificateNo, reqVO.getCertificateNo())
                .likeIfPresent(ExamCertificateDO::getUserName, reqVO.getUserName())
                .inIfPresent(ExamCertificateDO::getDeptId, deptIds)
                .eqIfPresent(ExamCertificateDO::getExaminationId, reqVO.getExaminationId())
                .eqIfPresent(ExamCertificateDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ExamCertificateDO::getIssueTime, reqVO.getIssueTime())
                .betweenIfPresent(ExamCertificateDO::getExpireTime, reqVO.getExpireTime())
                .orderByDesc(ExamCertificateDO::getId));
    }

    default ExamCertificateDO selectByExaminationIdAndUserId(Long examinationId, Long userId) {
        return selectOne(ExamCertificateDO::getExaminationId, examinationId, ExamCertificateDO::getUserId, userId);
    }

    default List<ExamCertificateDO> selectListByExaminationIdAndUserIds(Long examinationId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<ExamCertificateDO>()
                .eq(ExamCertificateDO::getExaminationId, examinationId)
                .in(ExamCertificateDO::getUserId, userIds));
    }

    default ExamCertificateDO selectByIdAndUserId(Long id, Long userId) {
        return selectOne(ExamCertificateDO::getId, id, ExamCertificateDO::getUserId, userId);
    }

    default List<ExamCertificateDO> selectListByUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<ExamCertificateDO>()
                .eq(ExamCertificateDO::getUserId, userId)
                .orderByDesc(ExamCertificateDO::getIssueTime));
    }

    default List<ExamCertificateDO> selectListByExaminationIdAndDeptIdsAndStatus(Long examinationId, Collection<Long> deptIds,
                                                                          Integer status) {
        return selectList(new LambdaQueryWrapperX<ExamCertificateDO>()
                .eq(ExamCertificateDO::getExaminationId, examinationId)
                .inIfPresent(ExamCertificateDO::getDeptId, deptIds)
                .eq(ExamCertificateDO::getStatus, status)
                .orderByAsc(ExamCertificateDO::getId));
    }

    default Long selectCountByStatusAndIssueTime(Integer status, LocalDateTime beginTime, LocalDateTime endTime) {
        return selectCount(new LambdaQueryWrapperX<ExamCertificateDO>()
                .eq(ExamCertificateDO::getStatus, status)
                .ge(ExamCertificateDO::getIssueTime, beginTime)
                .lt(ExamCertificateDO::getIssueTime, endTime));
    }

    default Long selectCountByStatusAndExpireTime(Integer status, LocalDateTime beginTime, LocalDateTime endTime) {
        return selectCount(new LambdaQueryWrapperX<ExamCertificateDO>()
                .eq(ExamCertificateDO::getStatus, status)
                .ge(ExamCertificateDO::getExpireTime, beginTime)
                .lt(ExamCertificateDO::getExpireTime, endTime));
    }

    default int updateByIdAndStatus(Long id, Integer status, ExamCertificateDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ExamCertificateDO>()
                .eq(ExamCertificateDO::getId, id).eq(ExamCertificateDO::getStatus, status));
    }

    /**
     * 补发：在原记录恢复；改为永久有效时，需要清空到期时间
     */
    default int updateReissueByIdAndStatus(Long id, Integer status, ExamCertificateDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<ExamCertificateDO>()
                .eq(ExamCertificateDO::getId, id).eq(ExamCertificateDO::getStatus, status)
                .setNullIfAbsent(ExamCertificateDO::getExpireTime, updateObj.getExpireTime()));
    }

}
