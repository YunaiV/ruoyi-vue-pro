package cn.iocoder.yudao.module.lms.dal.mysql.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * LMS 证书 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCertificateMapper extends BaseMapperX<LmsCertificateDO> {

    default PageResult<LmsCertificateDO> selectPage(LmsCertificatePageReqVO reqVO, Collection<Long> userIds,
                                                    LocalDateTime now, LocalDateTime expiringTime) {
        LambdaQueryWrapperX<LmsCertificateDO> query = new LambdaQueryWrapperX<LmsCertificateDO>()
                .inIfPresent(LmsCertificateDO::getUserId, userIds)
                .eqIfPresent(LmsCertificateDO::getCourseId, reqVO.getCourseId())
                .eqIfPresent(LmsCertificateDO::getPlanId, reqVO.getPlanId())
                .betweenIfPresent(LmsCertificateDO::getIssueTime, reqVO.getIssueTime());
        // 状态由撤销标记和到期时间推导
        LmsCertificateStatusEnum status = LmsCertificateStatusEnum.valueOfStatus(reqVO.getStatus());
        if (status != null) {
            query.eq(LmsCertificateDO::getRevoked, status == LmsCertificateStatusEnum.REVOKED);
            switch (status) {
                case VALID:
                    query.and(wrapper -> wrapper.isNull(LmsCertificateDO::getExpireTime)
                            .or().gt(LmsCertificateDO::getExpireTime, expiringTime));
                    break;
                case EXPIRING:
                    query.gt(LmsCertificateDO::getExpireTime, now).le(LmsCertificateDO::getExpireTime, expiringTime);
                    break;
                case EXPIRED:
                    query.le(LmsCertificateDO::getExpireTime, now);
                    break;
                default:
                    break;
            }
        }
        return selectPage(reqVO, query.orderByDesc(LmsCertificateDO::getId));
    }

    default PageResult<LmsCertificateDO> selectPageByUserId(PageParam pageParam, Long userId) {
        return selectPage(pageParam, new LambdaQueryWrapperX<LmsCertificateDO>()
                .eq(LmsCertificateDO::getUserId, userId)
                .orderByDesc(LmsCertificateDO::getId));
    }

    default LmsCertificateDO selectBySourceTypeAndSourceId(Integer sourceType, Long sourceId) {
        return selectOne(LmsCertificateDO::getSourceType, sourceType, LmsCertificateDO::getSourceId, sourceId);
    }

    default List<LmsCertificateDO> selectListBySourceTypeAndSourceIds(Integer sourceType, Collection<Long> sourceIds) {
        return selectList(new LambdaQueryWrapperX<LmsCertificateDO>()
                .eq(LmsCertificateDO::getSourceType, sourceType)
                .in(LmsCertificateDO::getSourceId, sourceIds));
    }

    /**
     * 统计学员有效的证书数量：未撤销，且永久有效或未到期
     *
     * @param userId 学员用户编号
     * @param now    当前时间
     * @return 证书数量
     */
    default Long selectValidCountByUserId(Long userId, LocalDateTime now) {
        return selectCount(new LambdaQueryWrapperX<LmsCertificateDO>()
                .eq(LmsCertificateDO::getUserId, userId)
                .eq(LmsCertificateDO::getRevoked, false)
                .and(wrapper -> wrapper.isNull(LmsCertificateDO::getExpireTime)
                        .or().gt(LmsCertificateDO::getExpireTime, now)));
    }

    default LmsCertificateDO selectByVerifyCode(String verifyCode) {
        return selectOne(LmsCertificateDO::getVerifyCode, verifyCode);
    }

    default int updateByIdAndRevoked(Long id, Boolean revoked, LmsCertificateDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsCertificateDO>()
                .eq(LmsCertificateDO::getId, id).eq(LmsCertificateDO::getRevoked, revoked));
    }

    default int updateRestoredByIdAndRevoked(Long id) {
        LmsCertificateDO updateObj = new LmsCertificateDO().setRevoked(false);
        return update(updateObj, new LambdaUpdateWrapperX<LmsCertificateDO>()
                .eq(LmsCertificateDO::getId, id).eq(LmsCertificateDO::getRevoked, true)
                .setNullIfAbsent(updateObj, LmsCertificateDO::getRevokeTime, LmsCertificateDO::getRevokeUserId,
                        LmsCertificateDO::getRevokeReason));
    }

}
