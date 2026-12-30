package cn.iocoder.yudao.module.exam.service.certificate;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 证书 Service 实现类
 *
 * 每场考试的每个考生只有 1 张证书；证书不能删除，吊销后在原记录补发，编号不变
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class ExamCertificateServiceImpl implements ExamCertificateService {

    /**
     * 即将到期的天数
     */
    private static final int EXPIRING_DAYS = 30;
    /**
     * 到期当天的截止时刻；到期当天仍然有效
     */
    private static final LocalTime EXPIRE_LOCAL_TIME = LocalTime.of(23, 59, 59);
    /**
     * 下载文件名中考生姓名的最大长度，超出时截断
     */
    private static final int FILE_NAME_MAX_LENGTH = 100;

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
        if (exam.getCertificateTemplateId() == null
                || ObjUtil.notEqual(candidate.getPassStatus(), ExamPassStatusEnum.PASSED.getStatus())
                || !isScorePublished(exam, candidate)) {
            return;
        }
        // 2. 颁发证书；已有证书的跳过，包含已吊销的证书。失败时只记录日志，不影响调用方的成绩处理
        try {
            ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(
                    exam.getId(), candidate.getUserId());
            if (certificate != null) {
                return;
            }
            ExamCertificateTemplateDO template = validateExamTemplate(exam);
            AdminUserRespDTO user = adminUserApi.getUser(candidate.getUserId());
            createCertificate(exam, candidate, template, user, ExamCertificateIssueTypeEnum.AUTO.getType());
        } catch (Exception ex) {
            log.error("[createCertificateByAuto][考试({}) 考生({}) 自动颁发证书失败]", exam.getId(), candidate.getId(), ex);
        }
    }

    @Override
    public void createCertificateListByExaminationId(Long examinationId) {
        // 1. 校验考试存在，并查询及格考生
        ExamExaminationDO exam = examService.validateExamExists(examinationId);
        List<ExamCandidateDO> candidates = candidateService.getCandidateListByExaminationIdAndPassStatus(
                examinationId, ExamPassStatusEnum.PASSED.getStatus());
        // 2. 逐个自动颁发；单个失败只记录日志，不影响其它考生
        for (ExamCandidateDO candidate : candidates) {
            createCertificateByAuto(exam, candidate);
        }
    }

    @Override
    public ExamCertificateIssueRespVO issueCertificateList(ExamCertificateIssueReqVO issueReqVO) {
        // 1. 校验考试存在，且配置了证书模板
        ExamExaminationDO exam = examService.validateExamExists(issueReqVO.getExaminationId());
        ExamCertificateTemplateDO template = validateExamTemplate(exam);

        // 2. 批量查询考生、用户与已有证书
        Set<Long> userIds = new LinkedHashSet<>(issueReqVO.getUserIds());
        Map<Long, ExamCandidateDO> candidateMap = candidateService.getCandidateMapByExaminationIdAndUserIds(
                exam.getId(), userIds);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        List<ExamCertificateDO> certificates = certificateMapper.selectListByExaminationIdAndUserIds(
                exam.getId(), userIds);
        Set<Long> issuedUserIds = convertSet(certificates, ExamCertificateDO::getUserId);

        // 3. 逐个颁发；已有证书的跳过，校验失败的记录原因，不影响其它考生
        ExamCertificateIssueRespVO respVO = new ExamCertificateIssueRespVO();
        for (Long userId : userIds) {
            ExamCandidateDO candidate = candidateMap.get(userId);
            AdminUserRespDTO user = userMap.get(userId);
            try {
                validateCandidatePassed(exam, candidate);
                if (issuedUserIds.contains(userId)) {
                    respVO.setSkipCount(respVO.getSkipCount() + 1);
                    continue;
                }
                createCertificate(exam, candidate, template, user, ExamCertificateIssueTypeEnum.MANUAL.getType());
                respVO.setSuccessCount(respVO.getSuccessCount() + 1);
            } catch (ServiceException ex) {
                respVO.getFailures().add(StrUtil.format("{}：{}",
                        user != null ? user.getNickname() : userId, ex.getMessage()));
            }
        }
        return respVO;
    }

    /**
     * 颁发证书；调用方需要先校验考生及格、且没有证书
     *
     * @param exam 考试
     * @param candidate 考生
     * @param template 证书模板
     * @param user 考生对应的用户；不存在时抛出异常
     * @param issueType 颁发方式，参见 {@link ExamCertificateIssueTypeEnum}
     */
    private void createCertificate(ExamExaminationDO exam, ExamCandidateDO candidate,
                                   ExamCertificateTemplateDO template, AdminUserRespDTO user, Integer issueType) {
        ExamCertificateDO certificate = buildCertificate(exam, candidate, template, user).setIssueType(issueType)
                .setCertificateNo(noRedisDAO.generateCertificateNo(template.getNoPrefix()));
        certificateMapper.insert(certificate);
    }

    /**
     * 构建证书：使用最新的用户姓名与部门、考生成绩与模板，有效期从当前时间起算
     */
    private ExamCertificateDO buildCertificate(ExamExaminationDO exam, ExamCandidateDO candidate,
                                               ExamCertificateTemplateDO template, AdminUserRespDTO user) {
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
        if (candidate == null || ObjUtil.notEqual(candidate.getPassStatus(), ExamPassStatusEnum.PASSED.getStatus())
                || !isScorePublished(exam, candidate)) {
            throw exception(CERTIFICATE_NOT_PASSED);
        }
    }

    /**
     * 判断考生的成绩是否已公布，包含整场公布与单份公布
     */
    private boolean isScorePublished(ExamExaminationDO exam, ExamCandidateDO candidate) {
        return ExamAnswerUtils.isScoreVisible(exam) || candidateService.isCandidateScorePublished(candidate);
    }

    @Override
    public void revokeCertificate(ExamCertificateRevokeReqVO revokeReqVO) {
        // 1. 校验存在
        validateCertificateExists(revokeReqVO.getId());

        // 2. 吊销；只有有效的证书可以吊销，状态已变化时更新 0 行
        ExamCertificateDO updateObj = new ExamCertificateDO().setStatus(ExamCertificateStatusEnum.REVOKED.getStatus())
                .setRevokeReason(revokeReqVO.getReason()).setRevokeTime(LocalDateTime.now());
        int updateCount = certificateMapper.updateByIdAndStatus(revokeReqVO.getId(),
                ExamCertificateStatusEnum.VALID.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(CERTIFICATE_STATUS_CHANGED);
        }
    }

    @Override
    public void revokeCertificateByExaminationIdAndUserId(Long examinationId, Long userId, String reason) {
        // 1. 没有证书，或证书不是有效状态时，跳过
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, userId);
        if (certificate == null
                || ObjUtil.notEqual(certificate.getStatus(), ExamCertificateStatusEnum.VALID.getStatus())) {
            return;
        }

        // 2. 吊销
        ExamCertificateDO updateObj = new ExamCertificateDO().setStatus(ExamCertificateStatusEnum.REVOKED.getStatus())
                .setRevokeReason(reason).setRevokeTime(LocalDateTime.now());
        certificateMapper.updateByIdAndStatus(certificate.getId(), ExamCertificateStatusEnum.VALID.getStatus(), updateObj);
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
        AdminUserRespDTO user = adminUserApi.getUser(candidate.getUserId());
        ExamCertificateDO updateObj = buildCertificate(exam, candidate, template, user)
                .setIssueType(ExamCertificateIssueTypeEnum.MANUAL.getType());
        int updateCount = certificateMapper.updateReissueByIdAndStatus(id,
                ExamCertificateStatusEnum.REVOKED.getStatus(), updateObj);
        if (updateCount == 0) {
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
        ExamCertificateDO certificate = validateCertificateExists(id);
        writePdf(certificate, response);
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

    /**
     * 渲染证书 PDF，并作为附件写出；已吊销的证书不允许下载
     *
     * @param certificate 证书
     * @param response 响应
     */
    private void writePdf(ExamCertificateDO certificate, HttpServletResponse response) throws IOException {
        if (ObjUtil.equal(certificate.getStatus(), ExamCertificateStatusEnum.REVOKED.getStatus())) {
            throw exception(CERTIFICATE_REVOKED);
        }
        // 使用颁发时冻结的模板快照，印章图片按快照中的地址读取
        byte[] sealContent = certificatePdfRenderer.getSealContent(certificate.getTemplateSnapshot().getSealUrl());
        byte[] content = certificatePdfRenderer.render(certificate, sealContent);
        ServletUtils.writeAttachment(response, buildFileName(certificate), MediaType.APPLICATION_PDF_VALUE, content);
    }

    /**
     * 构建证书的下载文件名：考生姓名_证书编号.pdf
     *
     * @param certificate 证书
     * @return 文件名
     */
    private String buildFileName(ExamCertificateDO certificate) {
        String userName = FileNameUtil.cleanInvalid(certificate.getUserName());
        return StrUtil.subPre(userName, FILE_NAME_MAX_LENGTH) + "_" + certificate.getCertificateNo() + ".pdf";
    }

    @Override
    public void downloadCertificateZip(Long examinationId, Long deptId, HttpServletResponse response) throws IOException {
        // 1. 校验存在可下载的证书
        ExamExaminationDO exam = examService.validateExamExists(examinationId);
        List<ExamCertificateDO> certificates = certificateMapper.selectListByExaminationIdAndDeptIdsAndStatus(
                examinationId, getDeptIds(deptId), ExamCertificateStatusEnum.VALID.getStatus());
        if (CollUtil.isEmpty(certificates)) {
            throw exception(CERTIFICATE_ZIP_EMPTY);
        }

        // 2. 先全部渲染，失败时直接返回业务异常，避免写出残缺的 ZIP；相同地址的印章只读取 1 次，读取失败的也不重复读取
        List<byte[]> contents = new ArrayList<>(certificates.size());
        Map<String, byte[]> sealContentMap = new HashMap<>();
        for (ExamCertificateDO certificate : certificates) {
            String sealUrl = certificate.getTemplateSnapshot().getSealUrl();
            if (!sealContentMap.containsKey(sealUrl)) {
                sealContentMap.put(sealUrl, certificatePdfRenderer.getSealContent(sealUrl));
            }
            contents.add(certificatePdfRenderer.render(certificate, sealContentMap.get(sealUrl)));
        }

        // 3. 一次性写入 ZIP
        try (ZipOutputStream zip = new ZipOutputStream(ServletUtils.getAttachmentOutputStream(
                response, FileNameUtil.cleanInvalid(exam.getName()) + "-证书.zip", MediaType.APPLICATION_OCTET_STREAM_VALUE))) {
            zip.setLevel(Deflater.BEST_SPEED); // PDF 内容已压缩，不需要更高的压缩级别
            for (int i = 0; i < certificates.size(); i++) {
                zip.putNextEntry(new ZipEntry(buildFileName(certificates.get(i))));
                zip.write(contents.get(i));
                zip.closeEntry();
            }
        }
    }

}
