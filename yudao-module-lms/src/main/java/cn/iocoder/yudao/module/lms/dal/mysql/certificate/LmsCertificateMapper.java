package cn.iocoder.yudao.module.lms.dal.mysql.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;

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

    default LmsCertificateDO selectByVerifyCode(String verifyCode) {
        return selectOne(LmsCertificateDO::getVerifyCode, verifyCode);
    }

    /**
     * 按编号与撤销标记，更新证书；撤销标记不匹配的不更新
     *
     * @param id        证书编号
     * @param revoked   更新前的撤销标记
     * @param updateObj 更新对象
     * @return 更新的行数
     */
    default int updateByIdAndRevoked(Long id, Boolean revoked, LmsCertificateDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsCertificateDO>()
                .eq(LmsCertificateDO::getId, id).eq(LmsCertificateDO::getRevoked, revoked));
    }

    /**
     * 恢复已撤销的证书，清空撤销信息；未撤销的不更新
     *
     * @param id 证书编号
     * @return 更新的行数
     */
    default int updateRestoredByIdAndRevoked(Long id) {
        LmsCertificateDO updateObj = new LmsCertificateDO().setRevoked(false);
        return update(updateObj, new LambdaUpdateWrapper<LmsCertificateDO>()
                .eq(LmsCertificateDO::getId, id).eq(LmsCertificateDO::getRevoked, true)
                .set(LmsCertificateDO::getRevokeTime, null)
                .set(LmsCertificateDO::getRevokeUserId, null)
                .set(LmsCertificateDO::getRevokeReason, null));
    }

}
