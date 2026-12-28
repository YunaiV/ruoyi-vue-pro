package cn.iocoder.yudao.module.exam.service.certificate;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateRevokeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.mysql.certificate.ExamCertificateMapper;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateBackgroundEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateIssueTypeEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateStatusEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * {@link ExamCertificateServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamCertificateServiceImplTest extends BaseExamServiceTest {

    @Resource
    private ExamCertificateService certificateService;
    @Resource
    private ExamCertificateTemplateService certificateTemplateService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamMarkService markService;

    @Resource
    private ExamCertificateMapper certificateMapper;

    private Long templateId;

    @BeforeEach
    public void setUp() {
        templateId = certificateTemplateService.createCertificateTemplate(buildTemplate());
    }

    @Test
    public void testCreateCertificateByAuto() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));

        // 调用：及格后自动颁发
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言：到期当天 23:59:59 前有效
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertTrue(certificate.getCertificateNo().matches("SAFE\\d{14}"), certificate.getCertificateNo());
        assertEquals(ExamCertificateIssueTypeEnum.AUTO.getType(), certificate.getIssueType());
        assertEquals(certificate.getIssueTime().toLocalDate().plusDays(30).atTime(LocalTime.of(23, 59, 59)),
                certificate.getExpireTime());
        assertEquals("芋道科技", certificate.getTemplateSnapshot().getOrganizationName());

        // 调用，并断言：重复颁发时跳过
        certificateService.createCertificateByAuto(examService.getExam(examinationId),
                candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A));
        assertEquals(1L, certificateMapper.selectCount());
    }

    @Test
    public void testRevokeAndReissue_twice() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        ExamCertificateRevokeReqVO revokeReqVO = new ExamCertificateRevokeReqVO().setId(certificate.getId())
                .setReason("信息有误");

        // 调用，并断言异常：生效的证书不能补发
        assertServiceException(() -> certificateService.reissueCertificate(certificate.getId()),
                CERTIFICATE_STATUS_CHANGED);
        for (int i = 0; i < 2; i++) {
            // 调用，并断言：吊销；自动颁发、手动颁发都不会恢复已吊销的证书
            certificateService.revokeCertificate(revokeReqVO);
            assertServiceException(() -> certificateService.revokeCertificate(revokeReqVO),
                    CERTIFICATE_STATUS_CHANGED);
            certificateService.createCertificateByAuto(examService.getExam(examinationId),
                    candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A));
            assertEquals(ExamCertificateStatusEnum.REVOKED.getStatus(),
                    certificateMapper.selectById(certificate.getId()).getStatus());
            // 调用，并断言：补发；模板改为永久有效后，到期时间清空，编号不变
            certificateTemplateService.updateCertificateTemplate(
                    buildTemplate().setId(templateId).setValidDays(0).setOrganizationName("新的机构" + i));
            certificateService.reissueCertificate(certificate.getId());
            ExamCertificateDO newCertificate = certificateMapper.selectById(certificate.getId());
            assertEquals(ExamCertificateStatusEnum.VALID.getStatus(), newCertificate.getStatus());
            assertEquals(certificate.getCertificateNo(), newCertificate.getCertificateNo());
            assertEquals("新的机构" + i, newCertificate.getTemplateSnapshot().getOrganizationName());
            assertNull(newCertificate.getExpireTime());
            assertEquals("信息有误", newCertificate.getRevokeReason());
        }
        assertEquals(1L, certificateMapper.selectCount());
    }

    @Test
    public void testReissueCertificate_userDeleted() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals("用户" + USER_ID_A, certificate.getUserName());
        assertEquals(10L, certificate.getDeptId());
        certificateService.revokeCertificate(new ExamCertificateRevokeReqVO().setId(certificate.getId())
                .setReason("信息有误"));
        // mock 方法：用户已删除
        when(adminUserApi.getUser(USER_ID_A)).thenReturn(null);

        // 调用
        certificateService.reissueCertificate(certificate.getId());
        // 断言：沿用原证书的姓名、部门
        ExamCertificateDO newCertificate = certificateMapper.selectById(certificate.getId());
        assertEquals(ExamCertificateStatusEnum.VALID.getStatus(), newCertificate.getStatus());
        assertEquals(certificate.getUserName(), newCertificate.getUserName());
        assertEquals(certificate.getDeptId(), newCertificate.getDeptId());
    }

    @Test
    public void testIssueCertificateList_userDeleted() {
        // 准备参数：发布时没有模板，因此没有自动颁发
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        updateExamTemplate(examinationId);
        // mock 方法：用户已删除
        when(adminUserApi.getUser(USER_ID_A)).thenReturn(null);
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());

        // 调用
        ExamCertificateIssueRespVO respVO = certificateService.issueCertificateList(new ExamCertificateIssueReqVO()
                .setExaminationId(examinationId).setUserIds(Collections.singletonList(USER_ID_A)));
        // 断言：返回失败原因，没有插入证书
        assertEquals(0, respVO.getSuccessCount());
        assertEquals(Collections.singletonList(USER_ID_A + "：" + CANDIDATE_USER_INVALID.getMsg()), respVO.getFailures());
        assertEquals(0L, certificateMapper.selectCount());
    }

    @Test
    public void testIssueCertificateList() {
        // 准备参数：发布时没有模板；B 没有参加考试
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateIssueReqVO reqVO = new ExamCertificateIssueReqVO().setExaminationId(examinationId)
                .setUserIds(Arrays.asList(USER_ID_A, USER_ID_B));

        // 调用，并断言异常：考试没有关联模板
        assertServiceException(() -> certificateService.issueCertificateList(reqVO), CERTIFICATE_EXAM_NO_TEMPLATE);

        // 准备参数：关联模板
        updateExamTemplate(examinationId);
        ExamCertificatePendingUserPageReqVO pageReqVO = new ExamCertificatePendingUserPageReqVO().setExaminationId(examinationId);
        assertEquals(1L, candidateService.getCandidatePageByNoCertificate(pageReqVO).getTotal());

        // 调用
        ExamCertificateIssueRespVO respVO = certificateService.issueCertificateList(reqVO);
        // 断言：B 失败，不影响 A
        assertEquals(1, respVO.getSuccessCount());
        assertEquals(1, respVO.getFailures().size());
        assertEquals(0L, candidateService.getCandidatePageByNoCertificate(pageReqVO).getTotal());

        // 调用，并断言：重复颁发时跳过
        assertEquals(1, certificateService.issueCertificateList(reqVO).getSkipCount());
    }

    private void updateExamTemplate(Long examinationId) {
        ExamExaminationDO exam = examService.getExam(examinationId);
        examService.updateExam(buildExamSaveReqVO(exam.getPaperId(), false).setId(examinationId)
                .setVersion(exam.getVersion()).setStartTime(exam.getStartTime()).setEndTime(exam.getEndTime())
                .setCertificateTemplateId(templateId));
    }

    @Test
    public void testIsCertificateAffected() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);

        // 调用，并断言：仍然及格，但和证书上的成绩不同
        assertTrue(adjustScore(answerId, "3"));

        // 调用，并断言：变为不及格
        assertTrue(adjustScore(answerId, "0"));

        // 调用，并断言：恢复为证书上的成绩
        assertFalse(adjustScore(answerId, "4"));

        // 调用，并断言：证书已吊销，不受影响
        certificateService.revokeCertificate(new ExamCertificateRevokeReqVO().setReason("信息有误")
                .setId(certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getId()));
        assertFalse(adjustScore(answerId, "3"));
    }

    private Boolean adjustScore(Long answerId, String score) {
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, multiple);
        return markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerId).setId(question.getId())
                .setVersion(question.getVersion()).setScore(new BigDecimal(score)).setReason("复核"),
                ADMIN_USER_ID).getCertificateAffected();
    }

    @Test
    public void testDownloadUserCertificatePdf() throws IOException {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        Long id = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getId();
        // mock 方法
        byte[] content = new byte[]{1, 2, 3};
        when(certificatePdfRenderer.render(any(), any())).thenReturn(content);
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用，并断言
        certificateService.downloadUserCertificatePdf(id, USER_ID_A, response);
        assertArrayEquals(content, response.getContentAsByteArray());

        // 调用，并断言异常：不能下载其他人的证书
        assertServiceException(() -> certificateService.downloadUserCertificatePdf(id, USER_ID_B, response),
                CERTIFICATE_NOT_EXISTS);

        // 调用，并断言异常：已吊销
        certificateService.revokeCertificate(new ExamCertificateRevokeReqVO().setId(id).setReason("原因"));
        assertServiceException(() -> certificateService.downloadUserCertificatePdf(id, USER_ID_A, response),
                CERTIFICATE_REVOKED);
        assertServiceException(() -> certificateService.downloadCertificatePdf(id, response), CERTIFICATE_REVOKED);
    }

    @Test
    public void testDownloadCertificateZip() throws IOException {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用，并断言异常：没有可以下载的证书
        assertServiceException(() -> certificateService.downloadCertificateZip(examinationId, null, response),
                CERTIFICATE_ZIP_EMPTY);

        // 准备参数：两名考生都有证书，其中一名的姓名包含特殊字符
        submitAnswer(examinationId, USER_ID_A, false);
        submitAnswer(examinationId, USER_ID_B, false);
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        certificateMapper.updateById(new ExamCertificateDO().setId(certificate.getId()).setUserName("张/三..\\"));
        // mock 方法
        when(certificatePdfRenderer.render(any(), any())).thenReturn(new byte[]{1});

        // 调用
        certificateService.downloadCertificateZip(examinationId, null, response);
        // 断言：文件名不包含目录分隔符
        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                names.add(entry.getName());
            }
        }
        assertEquals(2, names.size());
        assertTrue(names.contains("张_三.._" + "_" + certificate.getCertificateNo() + ".pdf"), names.toString());
    }

    @Test
    public void testDownloadCertificateZip_fontInvalid() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        MockHttpServletResponse response = new MockHttpServletResponse();
        // mock 方法
        doThrow(new IllegalStateException("字体不可用")).when(certificatePdfRenderer).validate(any());

        // 调用，并断言异常：连续调用 3 次，每次失败后都释放名额
        for (int i = 0; i < 3; i++) {
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> certificateService.downloadCertificateZip(examinationId, null, response));
            assertEquals("字体不可用", ex.getMessage());
        }
        // 断言：没有写入响应，可以正常返回错误提示
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @Test
    public void testGetCertificatePage_expireTime() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        submitAnswer(examinationId, USER_ID_B, false);
        certificateMapper.updateById(new ExamCertificateDO().setExpireTime(LocalDateTime.now().minusDays(1))
                .setId(certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getId()));
        certificateMapper.updateById(new ExamCertificateDO().setExpireTime(LocalDateTime.now().plusDays(5))
                .setId(certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_B).getId()));

        // 调用，并断言：按到期时间的范围筛选
        LocalDateTime now = LocalDateTime.now();
        List<ExamCertificateDO> certificates = certificateService.getCertificatePage(new ExamCertificatePageReqVO()
                .setExpireTime(new LocalDateTime[]{now, now.plusDays(30)})).getList();
        assertEquals(Collections.singletonList(USER_ID_B), convertList(certificates, ExamCertificateDO::getUserId));
        certificates = certificateService.getCertificatePage(new ExamCertificatePageReqVO()
                .setExpireTime(new LocalDateTime[]{now.minusDays(30), now})).getList();
        assertEquals(Collections.singletonList(USER_ID_A), convertList(certificates, ExamCertificateDO::getUserId));
        assertEquals(1L, certificateService.getExpiringCertificateCount());

        // 调用，并断言：30 天边界当日刚颁发的 validDays=30 证书应命中 30 天内到期
        ExamCertificateDO certB = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_B);
        certificateMapper.updateById(new ExamCertificateDO().setId(certB.getId())
                .setExpireTime(LocalDateTime.now().toLocalDate().plusDays(30).atTime(23, 59, 59)));
        assertEquals(1L, certificateService.getExpiringCertificateCount());

        // 调用，并断言：核验需要完整的编号
        String certificateNo = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getCertificateNo();
        assertNotNull(certificateService.getCertificateByCertificateNo(certificateNo));
        assertNull(certificateService.getCertificateByCertificateNo(certificateNo.substring(0, 12)));
    }

    @Test
    public void testGenerateCertificateNo_overlappingPrefixAfterRedisReset() {
        // 准备参数：先用长前缀生成冲突格式证书号，再清 Redis 给短前缀发证
        String today = LocalDateTime.now().toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE);
        ExamCertificateTemplateSaveReqVO shortTplReq = buildTemplate().setNoPrefix("S2");
        Long shortTplId = certificateTemplateService.createCertificateTemplate(shortTplReq);
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(shortTplId));
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateDO certA = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        // 模拟存在长前缀 S2{today}A 的证书号（字符 'A' > '0'）
        certificateMapper.updateById(new ExamCertificateDO().setId(certA.getId())
                .setCertificateNo("S2" + today + "A" + today + "000001"));
        stringRedisTemplate.delete(stringRedisTemplate.keys("exam:*"));

        // 调用，并断言：为 B 自动颁证不应抛出 NumberFormatException
        submitAnswer(examinationId, USER_ID_B, false);
        ExamCertificateDO certB = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_B);
        assertEquals("S2" + today + "000001", certB.getCertificateNo());
    }

    @Test
    public void testGenerateCertificateNo_syncAfterRedisReset() {
        // 准备参数：A 已颁发 1 号，之后 Redis 中的序号丢失
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateDO certificateA = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertTrue(certificateA.getCertificateNo().endsWith("000001"), certificateA.getCertificateNo());
        stringRedisTemplate.delete(stringRedisTemplate.keys("exam:*"));

        // 调用，并断言：编号冲突后，按库内的最大编号校准并重试
        submitAnswer(examinationId, USER_ID_B, false);
        ExamCertificateDO certificateB = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_B);
        assertTrue(certificateB.getCertificateNo().endsWith("000002"), certificateB.getCertificateNo());
    }

    @Test
    public void testDeleteCertificateTemplate_used() {
        // 准备参数：已被考试使用
        createExam(false, exam -> exam.setCertificateTemplateId(templateId));

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(templateId),
                CERTIFICATE_TEMPLATE_USED, 1L);
    }

    private ExamCertificateTemplateSaveReqVO buildTemplate() {
        return new ExamCertificateTemplateSaveReqVO().setName("模板").setOrganizationName("芋道科技")
                .setBackgroundKey(ExamCertificateBackgroundEnum.CLASSIC.getKey()).setNoPrefix("SAFE").setValidDays(30)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

}
