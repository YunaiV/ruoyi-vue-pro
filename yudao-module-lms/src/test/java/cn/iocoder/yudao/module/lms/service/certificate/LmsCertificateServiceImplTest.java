package cn.iocoder.yudao.module.lms.service.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateIssueReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateRevokeReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.certificate.LmsCertificateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.certificate.LmsCertificateTemplateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanUserMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateSourceTypeEnum;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCertificateServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCertificateServiceImpl.class, LmsCertificateTemplateServiceImpl.class,
        LmsEnrollmentServiceImpl.class, LmsPlanUserServiceImpl.class})
public class LmsCertificateServiceImplTest extends BaseDbUnitTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;

    @Resource
    private LmsCertificateService certificateService;

    @Resource
    private LmsCertificateMapper certificateMapper;
    @Resource
    private LmsCertificateTemplateMapper certificateTemplateMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;
    @Resource
    private LmsPlanUserMapper planUserMapper;

    @MockitoBean
    private LmsCourseService courseService;
    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsCourseLessonService courseLessonService;
    @MockitoBean
    private LmsFavoriteService favoriteService;
    @MockitoBean
    private LmsCreditRecordService creditRecordService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    @Test
    public void testIssueCourseCertificate_idempotent() {
        LmsEnrollmentDO enrollment = createFinishedEnrollment(365);

        // 重复触发只颁发一次
        certificateService.issueCourseCertificate(enrollment.getId());
        certificateService.issueCourseCertificate(enrollment.getId());
        assertEquals(1, certificateMapper.selectCount());
        LmsCertificateDO certificate = getCourseCertificate(enrollment);
        assertEquals(STUDENT_ID, certificate.getUserId());
        assertNull(certificate.getPlanId());
        assertEquals("培训证书", certificate.getTemplateSnapshot().getTitle());
        assertEquals(24, certificate.getVerifyCode().length());
        assertEquals(LmsCertificateStatusEnum.VALID.getStatus(), LmsCertificateService.getStatus(certificate));
        // 人工颁发也不允许重复
        assertServiceException(() -> certificateService.issueCertificate(
                buildIssueReqVO(LmsCertificateSourceTypeEnum.COURSE, enrollment.getId())), CERTIFICATE_ALREADY_ISSUED);
    }

    @Test
    public void testIssueCertificate_invalidSource() {
        // 未完课不允许发证
        LmsEnrollmentDO enrollment = createEnrollment(randomLongId(), LmsEnrollmentStatusEnum.NOT_STARTED);
        assertServiceException(() -> certificateService.issueCertificate(
                buildIssueReqVO(LmsCertificateSourceTypeEnum.COURSE, enrollment.getId())), CERTIFICATE_SOURCE_INVALID);
    }

    @Test
    public void testIssueCourseCertificate_templateNotExists() {
        // mock 数据：绑定的模板不存在
        LmsEnrollmentDO enrollment = createFinishedEnrollment(1024L, 0);

        // 调用
        certificateService.issueCourseCertificate(enrollment.getId());
        // 断言：使用内置的默认模板，且不写入模板表
        LmsCertificateDO certificate = getCourseCertificate(enrollment);
        assertEquals("培训结业证书", certificate.getTemplateSnapshot().getTitle());
        assertNull(certificate.getExpireTime());
        assertEquals(0, certificateTemplateMapper.selectCount());
    }

    @Test
    public void testIssueCertificate_templateNotBound() {
        // mock 数据：课程没有绑定模板
        LmsEnrollmentDO enrollment = createFinishedEnrollment(0L, 0);

        // 调用，并断言：不自动发证
        certificateService.issueCourseCertificate(enrollment.getId());
        assertEquals(0, certificateMapper.selectCount());

        // 调用，并断言：人工颁发时，使用内置的默认模板
        Long id = certificateService.issueCertificate(
                buildIssueReqVO(LmsCertificateSourceTypeEnum.COURSE, enrollment.getId()));
        assertEquals("培训结业证书", certificateMapper.selectById(id).getTemplateSnapshot().getTitle());
    }

    @Test
    public void testIssuePlanCertificate_idempotent() {
        // mock 数据：已结业的学员
        LmsPlanDO plan = new LmsPlanDO().setId(randomLongId()).setName("新员工培训")
                .setCertificateTemplateId(createCertificateTemplate().getId()).setCertificateValidDays(0);
        LmsPlanUserDO planUser = new LmsPlanUserDO().setPlanId(plan.getId()).setUserId(STUDENT_ID).setDeptId(10L)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(LmsPlanUserStatusEnum.PASSED.getStatus())
                .setEnrollTime(LocalDateTime.now());
        planUserMapper.insert(planUser);
        // mock 方法
        when(planService.getPlan(eq(plan.getId()))).thenReturn(plan);

        // 调用：重复触发
        certificateService.issuePlanCertificate(planUser.getId());
        certificateService.issuePlanCertificate(planUser.getId());
        // 断言：只颁发一次
        assertEquals(1, certificateMapper.selectCount());
        LmsCertificateDO certificate = certificateMapper.selectBySourceTypeAndSourceId(
                LmsCertificateSourceTypeEnum.PLAN.getType(), planUser.getId());
        assertEquals(plan.getId(), certificate.getPlanId());
        assertEquals(plan.getName(), certificate.getPlanTitle());
    }

    @Test
    public void testRevokeAndRestoreCertificate() {
        // mock 数据
        LmsEnrollmentDO enrollment = createFinishedEnrollment(365);
        certificateService.issueCourseCertificate(enrollment.getId());
        LmsCertificateDO old = getCourseCertificate(enrollment);
        // 准备参数
        LmsCertificateRevokeReqVO revokeReqVO = new LmsCertificateRevokeReqVO();
        revokeReqVO.setId(old.getId());
        revokeReqVO.setReason("信息有误");

        // 调用，并断言异常：未撤销时不允许恢复
        assertServiceException(() -> certificateService.restoreCertificate(old.getId()), CERTIFICATE_NOT_REVOKED);

        // 调用，并断言：撤销后，不允许重复撤销，也不允许重新颁发
        certificateService.revokeCertificate(ADMIN_ID, revokeReqVO);
        assertEquals(ADMIN_ID, certificateMapper.selectById(old.getId()).getRevokeUserId());
        assertServiceException(() -> certificateService.revokeCertificate(ADMIN_ID, revokeReqVO), CERTIFICATE_REVOKED);
        assertServiceException(() -> certificateService.issueCertificate(
                buildIssueReqVO(LmsCertificateSourceTypeEnum.COURSE, enrollment.getId())), CERTIFICATE_ALREADY_ISSUED);

        // 调用，并断言：原地恢复，清空撤销信息，验真码与到期时间不变
        certificateService.restoreCertificate(old.getId());
        assertEquals(1, certificateMapper.selectCount());
        LmsCertificateDO certificate = certificateMapper.selectById(old.getId());
        assertFalse(certificate.getRevoked());
        assertNull(certificate.getRevokeTime());
        assertNull(certificate.getRevokeUserId());
        assertNull(certificate.getRevokeReason());
        assertEquals(old.getVerifyCode(), certificate.getVerifyCode());
        assertEquals(old.getExpireTime(), certificate.getExpireTime());
    }

    @Test
    public void testGetMyCertificatePage() {
        // mock 数据：发证后，修改模板的标题
        LmsCertificateTemplateDO template = createCertificateTemplate();
        createCourseCertificate(template.getId(), 0);
        certificateTemplateMapper.updateById(new LmsCertificateTemplateDO().setId(template.getId()).setTitle("新标题"));

        // 调用
        PageResult<LmsCertificateDO> pageResult = certificateService.getMyCertificatePage(STUDENT_ID, new PageParam());
        // 断言：使用发证时的模板快照
        assertEquals(1, pageResult.getTotal());
        assertEquals("培训证书", pageResult.getList().get(0).getTemplateSnapshot().getTitle());

        // 调用，并断言：不返回他人的证书
        assertEquals(0, certificateService.getMyCertificatePage(OTHER_STUDENT_ID, new PageParam()).getTotal());
    }

    @Test
    public void testGetCertificatePage_userName() {
        // 准备参数
        LmsEnrollmentDO enrollment = createFinishedEnrollment(0);
        certificateService.issueCourseCertificate(enrollment.getId());
        LmsCertificatePageReqVO reqVO = new LmsCertificatePageReqVO();
        AdminUserRespDTO student = buildUser(STUDENT_ID, "张三丰");
        AdminUserRespDTO otherStudent = buildUser(OTHER_STUDENT_ID, "李四");
        // mock 方法
        when(adminUserApi.getUserListByNickname(eq("张三"))).thenReturn(Collections.singletonList(student));
        when(adminUserApi.getUserListByNickname(eq("李四"))).thenReturn(Collections.singletonList(otherStudent));
        when(adminUserApi.getUserListByNickname(eq("不存在"))).thenReturn(Collections.emptyList());

        // 调用，并断言：没有姓名条件时不过滤
        assertEquals(1, certificateService.getCertificatePage(reqVO).getTotal());

        // 调用，并断言：按昵称匹配的用户过滤
        reqVO.setUserName("张三");
        assertEquals(1, certificateService.getCertificatePage(reqVO).getTotal());
        reqVO.setUserName("李四");
        assertEquals(0, certificateService.getCertificatePage(reqVO).getTotal());

        // 调用，并断言：没有匹配的用户时，返回空分页
        reqVO.setUserName("不存在");
        assertEquals(0, certificateService.getCertificatePage(reqVO).getTotal());
    }

    @Test
    public void testGetCertificatePage_status() {
        // mock 数据：有效、临期、已过期、已撤销各一张
        Long templateId = createCertificateTemplate().getId();
        Long validId = createCourseCertificate(templateId, 365).getId();
        Long expiringId = createCourseCertificate(templateId, 10).getId();
        Long expiredId = createCourseCertificate(templateId, 10).getId();
        certificateMapper.updateById(new LmsCertificateDO().setId(expiredId).setExpireTime(LocalDateTime.now().minusDays(1)));
        Long revokedId = createCourseCertificate(templateId, 365).getId();
        certificateMapper.updateRevokedById(revokedId, new LmsCertificateDO().setRevokeTime(LocalDateTime.now())
                .setRevokeUserId(ADMIN_ID).setRevokeReason("信息有误"));

        // 调用，并断言：按展示状态过滤
        assertEquals(Collections.singletonList(validId), getCertificateIds(LmsCertificateStatusEnum.VALID));
        assertEquals(Collections.singletonList(expiringId), getCertificateIds(LmsCertificateStatusEnum.EXPIRING));
        assertEquals(Collections.singletonList(expiredId), getCertificateIds(LmsCertificateStatusEnum.EXPIRED));
        assertEquals(Collections.singletonList(revokedId), getCertificateIds(LmsCertificateStatusEnum.REVOKED));
    }

    @Test
    public void testGetCertificateByVerifyCode() {
        LmsEnrollmentDO enrollment = createFinishedEnrollment(0);
        certificateService.issueCourseCertificate(enrollment.getId());
        LmsCertificateDO certificate = getCourseCertificate(enrollment);

        assertEquals(certificate.getId(), certificateService.getCertificateByVerifyCode(certificate.getVerifyCode()).getId());
        assertServiceException(() -> certificateService.getCertificateByVerifyCode("NOT_EXISTS"), CERTIFICATE_NOT_EXISTS);
        assertServiceException(() -> certificateService.getCertificateByVerifyCode(""), CERTIFICATE_NOT_EXISTS);
    }

    private LmsEnrollmentDO createFinishedEnrollment(Integer validDays) {
        return createFinishedEnrollment(createCertificateTemplate().getId(), validDays);
    }

    private LmsEnrollmentDO createFinishedEnrollment(Long templateId, Integer validDays) {
        LmsCourseDO course = new LmsCourseDO().setId(randomLongId()).setName("安全生产")
                .setCertificateTemplateId(templateId).setCertificateValidDays(validDays);
        when(courseService.getCourse(eq(course.getId()))).thenReturn(course);
        return createEnrollment(course.getId(), LmsEnrollmentStatusEnum.FINISHED);
    }

    private LmsEnrollmentDO createEnrollment(Long courseId, LmsEnrollmentStatusEnum status) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(STUDENT_ID).setDeptId(10L).setCourseId(courseId)
                .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(status.getStatus()).setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private LmsCertificateTemplateDO createCertificateTemplate() {
        LmsCertificateTemplateDO template = new LmsCertificateTemplateDO().setName("通用培训模板")
                .setTitle("培训证书").setContent("{userName} 已完成 {sourceTitle}").setIssuerName("培训中心");
        certificateTemplateMapper.insert(template);
        return template;
    }

    private LmsCertificateDO createCourseCertificate(Long templateId, Integer validDays) {
        LmsEnrollmentDO enrollment = createFinishedEnrollment(templateId, validDays);
        certificateService.issueCourseCertificate(enrollment.getId());
        return getCourseCertificate(enrollment);
    }

    private List<Long> getCertificateIds(LmsCertificateStatusEnum status) {
        LmsCertificatePageReqVO reqVO = new LmsCertificatePageReqVO();
        reqVO.setStatus(status.getStatus());
        return convertList(certificateService.getCertificatePage(reqVO).getList(), LmsCertificateDO::getId);
    }

    private LmsCertificateDO getCourseCertificate(LmsEnrollmentDO enrollment) {
        return certificateMapper.selectBySourceTypeAndSourceId(LmsCertificateSourceTypeEnum.COURSE.getType(), enrollment.getId());
    }

    private static AdminUserRespDTO buildUser(Long id, String nickname) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setNickname(nickname);
        return user;
    }

    private static LmsCertificateIssueReqVO buildIssueReqVO(LmsCertificateSourceTypeEnum sourceType, Long sourceId) {
        LmsCertificateIssueReqVO reqVO = new LmsCertificateIssueReqVO();
        reqVO.setSourceType(sourceType.getType());
        reqVO.setSourceId(sourceId);
        return reqVO;
    }

}
