package cn.iocoder.yudao.module.lms.service.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateBatchIssueRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateIssueReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateRevokeReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;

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
     * 一键批量颁发计划结业证书；已颁发的学员跳过，单个学员颁发失败不影响其他学员
     *
     * @param planId 计划编号
     * @return 颁发结果汇总
     */
    LmsCertificateBatchIssueRespVO batchIssuePlanCertificates(Long planId);

    /**
     * 撤销证书
     *
     * @param revokeReqVO 撤销信息
     * @param userId      操作人用户编号
     */
    void revokeCertificate(LmsCertificateRevokeReqVO revokeReqVO, Long userId);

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
     * @param pageParam 分页参数
     * @param userId    用户编号
     * @return 证书分页
     */
    PageResult<LmsCertificateDO> getMyCertificatePage(PageParam pageParam, Long userId);

    /**
     * 按验真码查询证书，不区分租户
     *
     * @param verifyCode 验真码
     * @return 证书
     */
    LmsCertificateDO getCertificateByVerifyCode(String verifyCode);

    /**
     * 查询选课颁发的课程证书
     *
     * @param enrollmentId 选课编号
     * @return 课程证书；未颁发时返回 null
     */
    LmsCertificateDO getCourseCertificateByEnrollmentId(Long enrollmentId);

    /**
     * 统计学员有效的证书数量：未撤销，且永久有效或未到期
     *
     * @param userId 学员用户编号
     * @return 证书数量
     */
    Long getValidCertificateCountByUserId(Long userId);

}
