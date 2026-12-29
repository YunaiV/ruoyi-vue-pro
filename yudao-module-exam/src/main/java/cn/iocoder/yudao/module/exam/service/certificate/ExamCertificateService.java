package cn.iocoder.yudao.module.exam.service.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateRevokeReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

// TODO @AI：“每场考试的每个考生只有 1 张证书；证书不能删除，吊销后在原记录补发，编号不变”这种只写在 service 实现类，agents md 记录下；接口上不写这种；
/**
 * 证书 Service 接口
 *
 * 每场考试的每个考生只有 1 张证书；证书不能删除，吊销后在原记录补发，编号不变
 *
 * @author 芋道源码
 */
public interface ExamCertificateService {

    /**
     * 成绩已公布、且考生及格时，自动颁发证书；已持证或已吊销时跳过，可以重复调用
     *
     * 失败时只记录日志，可以在证书记录手动颁发
     *
     * @param exam 考试
     * @param candidate 考生
     */
    void createCertificateByAuto(ExamExaminationDO exam, ExamCandidateDO candidate);

    /**
     * 成绩公布后，对考试中及格的考生自动颁发证书；可以重复调用
     *
     * @param examinationId 考试编号
     */
    void createCertificateListByExaminationId(Long examinationId);

    /**
     * 手动颁发证书；单个考生失败时，不影响其它考生
     *
     * @param issueReqVO 颁发信息
     * @return 颁发结果
     */
    ExamCertificateIssueRespVO issueCertificateList(@Valid ExamCertificateIssueReqVO issueReqVO);

    /**
     * 吊销证书
     *
     * @param revokeReqVO 吊销信息
     */
    void revokeCertificate(@Valid ExamCertificateRevokeReqVO revokeReqVO);

    /**
     * 吊销考生在考试中生效的证书；没有生效的证书时，直接返回
     *
     * @param examinationId 考试编号
     * @param userId 用户编号
     * @param reason 吊销原因
     */
    void revokeCertificateByExaminationIdAndUserId(Long examinationId, Long userId, String reason);

    /**
     * 补发已吊销的证书：使用最新的姓名、成绩与考试模板，编号不变，有效期重新起算
     *
     * @param id 编号
     */
    void reissueCertificate(Long id);

    /**
     * 查询证书
     *
     * @param id 编号
     * @return 证书
     */
    ExamCertificateDO getCertificate(Long id);

    /**
     * 查询已及格、成绩已公布且未持证的考生分页
     *
     * @param pageReqVO 分页查询
     * @return 考生分页
     */
    PageResult<ExamCandidateDO> getPendingUserPage(ExamCertificatePendingUserPageReqVO pageReqVO);

    /**
     * 查询证书分页
     *
     * @param pageReqVO 分页查询
     * @return 证书分页
     */
    PageResult<ExamCertificateDO> getCertificatePage(ExamCertificatePageReqVO pageReqVO);

    /**
     * 查询本人的证书列表，按颁发时间倒序
     *
     * @param userId 用户编号
     * @return 证书列表
     */
    List<ExamCertificateDO> getCertificateListByUserId(Long userId);

    /**
     * 查询指定颁发时间内，生效的证书数
     *
     * @param beginTime 开始时间，包含
     * @param endTime 结束时间，不包含
     * @return 数量
     */
    Long getValidCertificateCountByIssueTime(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询 30 天内到期的证书数
     *
     * @return 数量
     */
    Long getExpiringCertificateCount();

    /**
     * 下载证书 PDF；已吊销时不能下载
     *
     * @param id 编号
     * @param response 响应
     * @throws IOException 写入响应失败
     */
    void downloadCertificatePdf(Long id, HttpServletResponse response) throws IOException;

    /**
     * 下载本人的证书 PDF；已吊销时不能下载
     *
     * @param id 编号
     * @param userId 用户编号
     * @param response 响应
     * @throws IOException 写入响应失败
     */
    void downloadUserCertificatePdf(Long id, Long userId, HttpServletResponse response) throws IOException;

    /**
     * 打包下载考试的证书 PDF，只包含生效的证书；单次最多 200 张
     *
     * @param examinationId 考试编号
     * @param deptId 部门编号，包含下级部门；为空表示全部
     * @param response 响应
     * @throws IOException 写入响应失败
     */
    void downloadCertificateZip(Long examinationId, Long deptId, HttpServletResponse response) throws IOException;

}
