package cn.iocoder.yudao.module.lms.dal.mysql.cert;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.enums.cert.LmsCertificateStatusEnum;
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

    // TODO @AI：这个是不是不用注释噢？agents md；
    /**
     * 查询证书分页
     *
     * @param reqVO        分页查询
     * @param userIds      持证用户编号数组；为空表示不过滤
     * @param now          当前时间
     * @param expiringTime 临期的截止时间
     * @return 证书分页
     */
    default PageResult<LmsCertificateDO> selectPage(LmsCertificatePageReqVO reqVO, Collection<Long> userIds,
                                                    LocalDateTime now, LocalDateTime expiringTime) {
        LambdaQueryWrapperX<LmsCertificateDO> query = new LambdaQueryWrapperX<LmsCertificateDO>()
                .inIfPresent(LmsCertificateDO::getUserId, userIds)
                .eqIfPresent(LmsCertificateDO::getCourseId, reqVO.getCourseId())
                .eqIfPresent(LmsCertificateDO::getPlanId, reqVO.getPlanId())
                .betweenIfPresent(LmsCertificateDO::getIssueTime, reqVO.getIssueTime());
        // 状态由撤销标记和到期时间推导
        LmsCertificateStatusEnum status = LmsCertificateStatusEnum.valueOfStatus(reqVO.getStatus());
        // TODO @AI：jdk8 兼容性，agents md 记录下；不要使用超过 jdk8 的语法；
        if (status != null) {
            query.eq(LmsCertificateDO::getRevoked, status == LmsCertificateStatusEnum.REVOKED);
            switch (status) {
                case VALID -> query.and(wrapper -> wrapper.isNull(LmsCertificateDO::getExpireTime)
                        .or().gt(LmsCertificateDO::getExpireTime, expiringTime));
                case EXPIRING -> query.gt(LmsCertificateDO::getExpireTime, now).le(LmsCertificateDO::getExpireTime, expiringTime);
                case EXPIRED -> query.le(LmsCertificateDO::getExpireTime, now);
                default -> { }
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
     * 撤销证书；已撤销的不更新
     *
     * @param id        证书编号
     * @param updateObj 更新对象
     * @return 更新的行数
     */
    default int updateRevokedById(Long id, LmsCertificateDO updateObj) {
        return update(updateObj.setRevoked(true), new LambdaUpdateWrapper<LmsCertificateDO>()
                .eq(LmsCertificateDO::getId, id).eq(LmsCertificateDO::getRevoked, false));
    }

    /**
     * 恢复证书，清空撤销信息；未撤销的不更新
     *
     * @param id 证书编号
     * @return 更新的行数
     */
    default int updateRestoredById(Long id) {
        return update(new LmsCertificateDO().setRevoked(false), new LambdaUpdateWrapper<LmsCertificateDO>()
                .eq(LmsCertificateDO::getId, id).eq(LmsCertificateDO::getRevoked, true)
                .set(LmsCertificateDO::getRevokeTime, null)
                .set(LmsCertificateDO::getRevokeUserId, null)
                .set(LmsCertificateDO::getRevokeReason, null));
    }

    default Long selectCountByExpireTimeBetween(LocalDateTime beginTime, LocalDateTime endTime) {
        return selectCount(new LambdaQueryWrapperX<LmsCertificateDO>()
                .eq(LmsCertificateDO::getRevoked, false)
                .gt(LmsCertificateDO::getExpireTime, beginTime)
                .le(LmsCertificateDO::getExpireTime, endTime));
    }

}
