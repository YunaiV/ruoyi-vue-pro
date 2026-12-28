package cn.iocoder.yudao.module.lms.service.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateIssueReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateRevokeReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateStatusEnum;

import java.time.LocalDateTime;

/**
 * LMS 证书 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCertificateService {

    /**
     * 完课后颁发课程证书，与完课同一事务；未完课、未绑定模板或已颁发时跳过
     *
     * @param enrollmentId 选课编号
     */
    void issueCourseCertificate(Long enrollmentId);

    /**
     * 结业后颁发计划证书，与结业同一事务；未结业、未绑定模板或已颁发时跳过
     *
     * @param planUserId 计划学员编号
     */
    void issuePlanCertificate(Long planUserId);

    /**
     * 手动补发证书；未绑定模板时使用内置的默认模板
     *
     * @param issueReqVO 补发信息
     * @return 证书编号
     */
    Long issueCertificate(LmsCertificateIssueReqVO issueReqVO);

    /**
     * 撤销证书
     *
     * @param operatorId  操作人用户编号
     * @param revokeReqVO 撤销信息
     */
    void revokeCertificate(Long operatorId, LmsCertificateRevokeReqVO revokeReqVO);

    /**
     * 恢复已撤销的证书，并清空撤销信息
     *
     * @param id 证书编号
     */
    void restoreCertificate(Long id);

    /**
     * 查询证书分页
     *
     * @param pageReqVO 分页查询
     * @return 证书分页
     */
    PageResult<LmsCertificateDO> getCertificatePage(LmsCertificatePageReqVO pageReqVO);

    /**
     * 查询本人的证书分页
     *
     * @param userId    用户编号
     * @param pageParam 分页参数
     * @return 证书分页
     */
    PageResult<LmsCertificateDO> getMyCertificatePage(Long userId, PageParam pageParam);

    /**
     * 按验真码查询证书，不区分租户
     *
     * @param verifyCode 验真码
     * @return 证书
     */
    LmsCertificateDO getCertificateByVerifyCode(String verifyCode);

    /**
     * 推导证书的展示状态
     *
     * @param certificate 证书
     * @return 展示状态
     */
    static Integer getStatus(LmsCertificateDO certificate) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiringTime = now.plusDays(LmsCertificateDO.EXPIRING_DAYS);
        return LmsCertificateStatusEnum.valueOf(certificate.getRevoked(), certificate.getExpireTime(),
                now, expiringTime).getStatus();
    }

}
