package cn.iocoder.yudao.module.exam.service.certificate;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateRevokeReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateTemplateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.mysql.certificate.ExamCertificateMapper;
import cn.iocoder.yudao.module.exam.dal.redis.no.ExamNoRedisDAO;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateIssueTypeEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.framework.pdf.core.ExamCertificatePdfRenderer;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 证书 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class ExamCertificateServiceImpl implements ExamCertificateService {

    // TODO @AI：属性注释补全
    /**
     * 即将到期的天数
     */
    private static final int EXPIRING_DAYS = 30;
    private static final LocalTime EXPIRE_LOCAL_TIME = LocalTime.of(23, 59, 59);
    private static final int FILE_NAME_MAX_LENGTH = 100;
    // TODO @AI：这种应该全局枚举，应该有地方的呀。ContentTypeEnum？
    private static final String ZIP_CONTENT_TYPE = "application/zip";
    /**
     * 单次打包下载的最大证书数；全部 PDF 先渲染到内存，避免数量过多耗尽内存
     */
    // TODO @AI：不限制数量；
    private static final int ZIP_MAX_COUNT = 200;

    @Resource
    private ExamCertificateMapper certificateMapper;

    @Resource
    private ExamNoRedisDAO noRedisDAO;

    @Resource
    private ExamCertificateTemplateService certificateTemplateService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Resource
    private ExamCertificatePdfRenderer certificatePdfRenderer;

    // ========== 颁发、吊销、补发 ==========

    @Override
    public void createCertificateByAuto(ExamExaminationDO exam, ExamCandidateDO candidate) {
        // 1. 校验考试配置了证书模板，且成绩已公布、考生及格
        if (exam.getCertificateTemplateId() == null || !ExamAnswerUtils.isScoreVisible(exam)
                || ObjUtil.notEqual(candidate.getPassStatus(), ExamPassStatusEnum.PASSED.getStatus())) {
            return;
        }
        // 2. 颁发证书；失败时只记录日志，不影响调用方的成绩处理
        try {
            createCertificate(exam, candidate, ExamCertificateIssueTypeEnum.AUTO.getType());
        } catch (Exception ex) {
            log.error("[createCertificateByAuto][考试({}) 考生({}) 自动颁发证书失败]", exam.getId(), candidate.getId(), ex);
        }
    }

    // TODO @AI：方法内注释；
    @Override
    public void createCertificateListByExaminationId(Long examinationId) {
        ExamExaminationDO exam = examService.getExam(examinationId);
        List<ExamCandidateDO> candidates = candidateService.getCandidateListByExaminationIdAndPassStatus(
                examinationId, ExamPassStatusEnum.PASSED.getStatus());
        for (ExamCandidateDO candidate : candidates) {
            createCertificateByAuto(exam, candidate);
        }
    }

    // TODO @AI：方法内注释；
    @Override
    public ExamCertificateIssueRespVO issueCertificateList(ExamCertificateIssueReqVO issueReqVO) {
        ExamExaminationDO exam = examService.validateExamExists(issueReqVO.getExaminationId());
        validateExamTemplate(exam);

        // 逐个颁发
        Set<Long> userIds = new LinkedHashSet<>(issueReqVO.getUserIds());
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        ExamCertificateIssueRespVO respVO = new ExamCertificateIssueRespVO();
        for (Long userId : userIds) {
            ExamCandidateDO candidate = candidateService.getCandidateByExaminationIdAndUserId(exam.getId(), userId);
            try {
                if (createCertificate(exam, candidate, ExamCertificateIssueTypeEnum.MANUAL.getType())) {
                    respVO.setSuccessCount(respVO.getSuccessCount() + 1);
                } else {
                    respVO.setSkipCount(respVO.getSkipCount() + 1);
                }
            } catch (ServiceException ex) {
                AdminUserRespDTO user = userMap.get(userId);
                respVO.getFailures().add(StrUtil.format("{}：{}",
                        user != null ? user.getNickname() : userId, ex.getMessage()));
            }
        }
        return respVO;
    }

    /**
     * 颁发证书
     *
     * @return 是否颁发；考生已有证书时返回 false，包含已吊销的证书
     */
    private boolean createCertificate(ExamExaminationDO exam, ExamCandidateDO candidate, Integer issueType) {
        // 1. 校验成绩，以及没有证书
        validateCandidatePassed(exam, candidate);
        if (certificateMapper.selectByExaminationIdAndUserId(exam.getId(), candidate.getUserId()) != null) {
            return false;
        }

        // 2. 插入证书
        ExamCertificateTemplateDO template = validateExamTemplate(exam);
        ExamCertificateDO certificate = buildCertificate(exam, candidate, template).setIssueType(issueType)
                .setCertificateNo(noRedisDAO.generateCertificateNo(template.getNoPrefix()));
        certificateMapper.insert(certificate);
        return true;
    }

    /**
     * 构建证书：使用最新的用户姓名与部门、考生成绩与模板，有效期从当前时间起算
     */
    private ExamCertificateDO buildCertificate(ExamExaminationDO exam, ExamCandidateDO candidate,
                                               ExamCertificateTemplateDO template) {
        AdminUserRespDTO user = adminUserApi.getUser(candidate.getUserId());
        if (user == null) {
            throw exception(CANDIDATE_USER_INVALID);
        }
        LocalDateTime now = LocalDateTime.now().withNano(0);
        int validDays = ObjUtil.defaultIfNull(template.getValidDays(), 0);
        return new ExamCertificateDO().setTemplateId(template.getId()).setExaminationId(exam.getId())
                .setAnswerId(candidate.getValidAnswerId()).setUserId(candidate.getUserId())
                .setDeptId(user.getDeptId()).setUserName(user.getNickname()).setExamName(exam.getName())
                .setFinalScore(candidate.getFinalScore())
                .setTemplateSnapshot(BeanUtils.toBean(template, ExamCertificateDO.TemplateSnapshot.class))
                .setIssueTime(now).setStatus(ExamCertificateStatusEnum.VALID.getStatus())
                // 到期当天仍然有效
                .setExpireTime(validDays == 0 ? null : now.toLocalDate().plusDays(validDays).atTime(EXPIRE_LOCAL_TIME));
    }

    @VisibleForTesting
    ExamCertificateTemplateDO validateExamTemplate(ExamExaminationDO exam) {
        if (exam.getCertificateTemplateId() == null) {
            throw exception(CERTIFICATE_EXAM_NO_TEMPLATE);
        }
        ExamCertificateTemplateDO template = certificateTemplateService.getCertificateTemplate(
                exam.getCertificateTemplateId());
        if (template == null) {
            throw exception(CERTIFICATE_TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    @VisibleForTesting
    void validateCandidatePassed(ExamExaminationDO exam, ExamCandidateDO candidate) {
        if (candidate == null || !ExamAnswerUtils.isScoreVisible(exam)
                || ObjUtil.notEqual(candidate.getPassStatus(), ExamPassStatusEnum.PASSED.getStatus())) {
            throw exception(CERTIFICATE_NOT_PASSED);
        }
    }

    // TODO @AI：方法内注释；类似校验的，一般都要写注释噢。。。
    @Override
    public void revokeCertificate(ExamCertificateRevokeReqVO revokeReqVO) {
        validateCertificateExists(revokeReqVO.getId());

        // 吊销；状态已变化时，更新 0 行
        if (certificateMapper.updateByIdAndStatus(revokeReqVO.getId(), ExamCertificateStatusEnum.VALID.getStatus(),
                new ExamCertificateDO().setStatus(ExamCertificateStatusEnum.REVOKED.getStatus())
                        .setRevokeReason(revokeReqVO.getReason()).setRevokeTime(LocalDateTime.now())) == 0) {
            throw exception(CERTIFICATE_STATUS_CHANGED);
        }
    }

    @Override
    public void revokeCertificateByExaminationIdAndUserId(Long examinationId, Long userId, String reason) {
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, userId);
        if (certificate == null
                || ObjUtil.notEqual(certificate.getStatus(), ExamCertificateStatusEnum.VALID.getStatus())) {
            return;
        }
        certificateMapper.updateByIdAndStatus(certificate.getId(), ExamCertificateStatusEnum.VALID.getStatus(),
                new ExamCertificateDO().setStatus(ExamCertificateStatusEnum.REVOKED.getStatus())
                        .setRevokeReason(reason).setRevokeTime(LocalDateTime.now()));
    }

    @Override
    public void reissueCertificate(Long id) {
        // 1. 校验证书存在，且考生的成绩及格
        ExamCertificateDO certificate = validateCertificateExists(id);
        ExamExaminationDO exam = examService.validateExamExists(certificate.getExaminationId());
        ExamCandidateDO candidate = candidateService.getCandidateByExaminationIdAndUserId(
                certificate.getExaminationId(), certificate.getUserId());
        validateCandidatePassed(exam, candidate);
        ExamCertificateTemplateDO template = validateExamTemplate(exam);

        // 2. 在原记录恢复，编号不变；保留最近一次的吊销原因与时间
        // TODO @AI：certificateMapper.updateReissueByIdAndStatus(id, ExamCertificateStatusEnum.REVOKED.getStatus(),
        //                buildCertificate(exam, candidate, template)
        //                        .setIssueType(ExamCertificateIssueTypeEnum.MANUAL.getType())) == 0 这种复杂表达式下，对象 buildCertificate(exam, candidate, template)
        //                        .setIssueType(ExamCertificateIssueTypeEnum.MANUAL.getType()) 的创建，要先有变量。agents md 加下；
        if (certificateMapper.updateReissueByIdAndStatus(id, ExamCertificateStatusEnum.REVOKED.getStatus(),
                buildCertificate(exam, candidate, template)
                        .setIssueType(ExamCertificateIssueTypeEnum.MANUAL.getType())) == 0) {
            throw exception(CERTIFICATE_STATUS_CHANGED);
        }
    }

    @VisibleForTesting
    ExamCertificateDO validateCertificateExists(Long id) {
        ExamCertificateDO certificate = certificateMapper.selectById(id);
        if (certificate == null) {
            throw exception(CERTIFICATE_NOT_EXISTS);
        }
        return certificate;
    }

    // ========== 查询 ==========

    @Override
    public PageResult<ExamCandidateDO> getPendingUserPage(ExamCertificatePendingUserPageReqVO pageReqVO) {
        ExamExaminationDO exam = examService.getExam(pageReqVO.getExaminationId());
        if (exam == null || exam.getCertificateTemplateId() == null || !ExamAnswerUtils.isScoreVisible(exam)) {
            return PageResult.empty();
        }
        return candidateService.getCandidatePageByNoCertificate(pageReqVO);
    }

    @Override
    public ExamCertificateDO getCertificate(Long id) {
        return certificateMapper.selectById(id);
    }

    @Override
    public PageResult<ExamCertificateDO> getCertificatePage(ExamCertificatePageReqVO pageReqVO) {
        return certificateMapper.selectPage(pageReqVO, getDeptIds(pageReqVO.getDeptId()));
    }

    @Override
    public List<ExamCertificateDO> getCertificateListByUserId(Long userId) {
        return certificateMapper.selectListByUserId(userId);
    }

    @Override
    public Long getValidCertificateCountByIssueTime(LocalDateTime beginTime, LocalDateTime endTime) {
        return certificateMapper.selectCountByStatusAndIssueTime(
                ExamCertificateStatusEnum.VALID.getStatus(), beginTime, endTime);
    }

    @Override
    public Long getExpiringCertificateCount() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expireEndTime = now.toLocalDate().plusDays(EXPIRING_DAYS + 1).atStartOfDay();
        return certificateMapper.selectCountByStatusAndExpireTime(ExamCertificateStatusEnum.VALID.getStatus(),
                now, expireEndTime);
    }

    /**
     * 查询部门及其全部下级部门的编号；部门为空时返回 null，表示不筛选
     */
    private Set<Long> getDeptIds(Long deptId) {
        if (deptId == null) {
            return null;
        }
        return deptApi.getSelfAndChildDeptIdList(Collections.singleton(deptId));
    }

    // ========== 下载 ==========

    @Override
    public void downloadCertificatePdf(Long id, HttpServletResponse response) throws IOException {
        writePdf(validateCertificateExists(id), response);
    }

    @Override
    public void downloadUserCertificatePdf(Long id, Long userId, HttpServletResponse response) throws IOException {
        // 不是本人的证书，也提示不存在，避免泄露
        ExamCertificateDO certificate = certificateMapper.selectByIdAndUserId(id, userId);
        if (certificate == null) {
            throw exception(CERTIFICATE_NOT_EXISTS);
        }
        writePdf(certificate, response);
    }

    // TODO @AI：方法注释；
    private void writePdf(ExamCertificateDO certificate, HttpServletResponse response) throws IOException {
        if (ObjUtil.equal(certificate.getStatus(), ExamCertificateStatusEnum.REVOKED.getStatus())) {
            throw exception(CERTIFICATE_REVOKED);
        }
        ServletUtils.writeAttachment(response, buildFileName(certificate), MediaType.APPLICATION_PDF_VALUE,
                renderPdf(certificate));
    }

    // TODO @AI：方法注释；
    private byte[] renderPdf(ExamCertificateDO certificate) {
        return certificatePdfRenderer.render(certificate,
                certificatePdfRenderer.getSealContent(certificate.getTemplateSnapshot().getSealUrl()));
    }

    // TODO @AI：方法注释；
    private String buildFileName(ExamCertificateDO certificate) {
        // 去掉文件名不支持的字符，也避免 ZIP 中出现目录
        // TODO @AI：这个是不是在 fileutils 之类的封装下噢；“certificate.getUserName().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_")”；
        String userName = certificate.getUserName().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        return StrUtil.subPre(userName, FILE_NAME_MAX_LENGTH) + "_" + certificate.getCertificateNo() + ".pdf";
    }

    @Override
    public void downloadCertificateZip(Long examinationId, Long deptId, HttpServletResponse response) throws IOException {
        // 1. 校验存在可下载的证书，且不超过单次上限
        ExamExaminationDO exam = examService.validateExamExists(examinationId);
        List<ExamCertificateDO> certificates = certificateMapper.selectListByExaminationIdAndDeptIdsAndStatus(
                examinationId, getDeptIds(deptId), ExamCertificateStatusEnum.VALID.getStatus());
        if (CollUtil.isEmpty(certificates)) {
            throw exception(CERTIFICATE_ZIP_EMPTY);
        }
        if (certificates.size() > ZIP_MAX_COUNT) {
            throw exception(CERTIFICATE_ZIP_TOO_MANY, ZIP_MAX_COUNT);
        }

        // 2. 先全部渲染，失败时直接返回业务异常，避免写出残缺的 ZIP
        List<byte[]> contents = new ArrayList<>(certificates.size());
        certificates.forEach(certificate -> contents.add(renderPdf(certificate)));

        // 3. 一次性写入 ZIP
        try (ZipOutputStream zip = new ZipOutputStream(ServletUtils.getAttachmentOutputStream(
                response, exam.getName() + "-证书.zip", ZIP_CONTENT_TYPE))) {
            zip.setLevel(Deflater.BEST_SPEED); // PDF 内容已压缩，不需要更高的压缩级别
            for (int i = 0; i < certificates.size(); i++) {
                zip.putNextEntry(new ZipEntry(buildFileName(certificates.get(i))));
                zip.write(contents.get(i));
                zip.closeEntry();
            }
        }
    }

}
