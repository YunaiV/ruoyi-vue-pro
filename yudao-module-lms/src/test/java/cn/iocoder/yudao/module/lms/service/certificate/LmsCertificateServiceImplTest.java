package cn.iocoder.yudao.module.lms.service.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateBatchIssueRespVO;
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
import cn.iocoder.yudao.module.lms.util.LmsCertificateUtils;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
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

    /**
     * 管理员用户编号
     */
    private static final Long ADMIN_ID = 1L;
    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 颁发失败的学员用户编号
     */
    private static final Long FAILURE_STUDENT_ID = 102L;
    /**
     * 在训学员用户编号
     */
    private static final Long TRAINING_STUDENT_ID = 103L;

    @Resource
    private LmsCertificateServiceImpl certificateService;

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
        // mock 数据：已完课的选课
        LmsEnrollmentDO enrollment = createFinishedEnrollment(createCertificateTemplate().getId(), 365);

        // 调用：重复触发
        certificateService.issueCourseCertificate(enrollment.getId());
        certificateService.issueCourseCertificate(enrollment.getId());
        // 断言：只颁发一次
        assertEquals(1, certificateMapper.selectCount());
        LmsCertificateDO certificate = getCourseCertificate(enrollment);
        assertEquals(STUDENT_ID, certificate.getUserId());
        assertNull(certificate.getPlanId());
        assertEquals("培训证书", certificate.getTemplateSnapshot().getTitle());
        assertEquals(LmsCertificateDO.VERIFY_CODE_LENGTH, certificate.getVerifyCode().length());
        assertEquals(LmsCertificateStatusEnum.VALID.getStatus(), LmsCertificateUtils.getStatus(certificate));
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
    public void testIssueCourseCertificate_templateNotBound() {
        // mock 数据：课程没有绑定模板
        LmsEnrollmentDO enrollment = createFinishedEnrollment(0L, 0);

        // 调用
        certificateService.issueCourseCertificate(enrollment.getId());
        // 断言：不自动发证
        assertEquals(0, certificateMapper.selectCount());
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
    public void testBatchIssuePlanCertificates_success() {
        // mock 数据：已颁发、待颁发、颁发失败的结业学员各一名，以及一名在训学员
        LmsPlanDO plan = buildPlan(createCertificateTemplate().getId());
        LmsPlanUserDO issuedUser = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.PASSED);
        LmsPlanUserDO pendingUser = createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserStatusEnum.PASSED);
        LmsPlanUserDO failureUser = createPlanUser(plan.getId(), FAILURE_STUDENT_ID, LmsPlanUserStatusEnum.PASSED);
        createPlanUser(plan.getId(), TRAINING_STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        // mock 方法
        when(planService.validatePlanExists(eq(plan.getId()))).thenReturn(plan);
        when(planService.getPlan(eq(plan.getId()))).thenReturn(plan);
        when(adminUserApi.getUserMap(any())).thenReturn(Collections.singletonMap(FAILURE_STUDENT_ID,
                buildUser(FAILURE_STUDENT_ID, "王五")));
        when(adminUserApi.getUser(eq(FAILURE_STUDENT_ID))).thenThrow(new RuntimeException("用户服务不可用"));
        // mock 数据：其中一名学员已颁发证书
        certificateService.issuePlanCertificate(issuedUser.getId());

        // 调用
        LmsCertificateBatchIssueRespVO result = certificateService.batchIssuePlanCertificates(plan.getId());
        // 断言：结果汇总，只统计结业学员
        assertEquals(3, result.getTotalCount());
        assertEquals(1, result.getSuccessCount());
        assertEquals(1, result.getSkipCount());
        assertEquals(1, result.getFailureCount());
        assertEquals(Collections.singletonList("王五：用户服务不可用"), result.getFailureReasons());
        // 断言：待颁发的学员新颁发证书；已颁发的不重复颁发；失败的学员没有证书
        assertEquals(2, certificateMapper.selectCount());
        LmsCertificateDO certificate = certificateMapper.selectBySourceTypeAndSourceId(
                LmsCertificateSourceTypeEnum.PLAN.getType(), pendingUser.getId());
        assertEquals(OTHER_STUDENT_ID, certificate.getUserId());
        assertEquals(plan.getId(), certificate.getPlanId());
        assertEquals(plan.getName(), certificate.getPlanTitle());
        assertEquals("培训证书", certificate.getTemplateSnapshot().getTitle());
        assertNull(certificateMapper.selectBySourceTypeAndSourceId(LmsCertificateSourceTypeEnum.PLAN.getType(), failureUser.getId()));
    }

    @Test
    public void testBatchIssuePlanCertificates_noPassedUser() {
        // mock 数据：只有在训学员
        LmsPlanDO plan = buildPlan(createCertificateTemplate().getId());
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        // mock 方法
        when(planService.validatePlanExists(eq(plan.getId()))).thenReturn(plan);

        // 调用
        LmsCertificateBatchIssueRespVO result = certificateService.batchIssuePlanCertificates(plan.getId());
        // 断言：全部为 0，且没有发证
        assertEquals(0, result.getTotalCount());
        assertEquals(0, result.getSuccessCount());
        assertEquals(0, result.getSkipCount());
        assertEquals(0, result.getFailureCount());
        assertTrue(result.getFailureReasons().isEmpty());
        assertEquals(0, certificateMapper.selectCount());
    }

    @Test
    public void testBatchIssuePlanCertificates_templateNotBound() {
        // mock 数据：计划没有绑定证书模板，有结业学员
        LmsPlanDO plan = buildPlan(0L);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.PASSED);
        // mock 方法
        when(planService.validatePlanExists(eq(plan.getId()))).thenReturn(plan);

        // 调用，并断言异常
        assertServiceException(() -> certificateService.batchIssuePlanCertificates(plan.getId()), CERTIFICATE_SOURCE_INVALID);
        // 断言：没有发证
        assertEquals(0, certificateMapper.selectCount());
    }

    @Test
    public void testIssueCertificate_templateNotBound() {
        // mock 数据：课程没有绑定模板
        LmsEnrollmentDO enrollment = createFinishedEnrollment(0L, 0);
        // 准备参数
        LmsCertificateIssueReqVO issueReqVO = buildIssueReqVO(enrollment.getId());

        // 调用
        Long id = certificateService.issueCertificate(issueReqVO);
        // 断言：人工颁发时，使用内置的默认模板
        assertEquals("培训结业证书", certificateMapper.selectById(id).getTemplateSnapshot().getTitle());
    }

    @Test
    public void testIssueCertificate_sourceInvalid() {
        // mock 数据：未完课的选课
        LmsEnrollmentDO enrollment = createEnrollment(randomLongId(), LmsEnrollmentStatusEnum.NOT_STARTED);
        // 准备参数
        LmsCertificateIssueReqVO issueReqVO = buildIssueReqVO(enrollment.getId());

        // 调用，并断言异常
        assertServiceException(() -> certificateService.issueCertificate(issueReqVO), CERTIFICATE_SOURCE_INVALID);
        // 断言：没有发证
        assertEquals(0, certificateMapper.selectCount());
    }

    @Test
    public void testIssueCertificate_alreadyIssued() {
        // mock 数据：已颁发证书
        LmsEnrollmentDO enrollment = createFinishedEnrollment(createCertificateTemplate().getId(), 365);
        certificateService.issueCourseCertificate(enrollment.getId());
        // 准备参数
        LmsCertificateIssueReqVO issueReqVO = buildIssueReqVO(enrollment.getId());

        // 调用，并断言异常
        assertServiceException(() -> certificateService.issueCertificate(issueReqVO), CERTIFICATE_ALREADY_ISSUED);
        // 断言：没有重复发证
        assertEquals(1, certificateMapper.selectCount());
    }

    @Test
    public void testIssueCertificate_revoked() {
        // mock 数据：证书已撤销
        LmsEnrollmentDO enrollment = createFinishedEnrollment(createCertificateTemplate().getId(), 365);
        certificateService.issueCourseCertificate(enrollment.getId());
        Long certificateId = getCourseCertificate(enrollment).getId();
        certificateService.revokeCertificate(buildRevokeReqVO(certificateId, "信息有误"), ADMIN_ID);
        // 准备参数
        LmsCertificateIssueReqVO issueReqVO = buildIssueReqVO(enrollment.getId());

        // 调用，并断言异常：撤销后不允许重新颁发，只能恢复
        assertServiceException(() -> certificateService.issueCertificate(issueReqVO), CERTIFICATE_ALREADY_ISSUED);
        // 断言：证书仍为已撤销
        assertEquals(1, certificateMapper.selectCount());
        assertTrue(certificateMapper.selectById(certificateId).getRevoked());
    }

    @Test
    public void testRevokeCertificate_success() {
        // mock 数据
        Long templateId = createCertificateTemplate().getId();
        Long id = createCourseCertificate(templateId, 365).getId();
        Long otherId = createCourseCertificate(templateId, 365).getId();

        // 调用
        certificateService.revokeCertificate(buildRevokeReqVO(id, "信息有误"), ADMIN_ID);
        // 断言：记录撤销信息
        LmsCertificateDO certificate = certificateMapper.selectById(id);
        assertTrue(certificate.getRevoked());
        assertEquals(ADMIN_ID, certificate.getRevokeUserId());
        assertEquals("信息有误", certificate.getRevokeReason());
        assertNotNull(certificate.getRevokeTime());
        // 断言：其他证书不受影响
        assertFalse(certificateMapper.selectById(otherId).getRevoked());
    }

    @Test
    public void testRevokeCertificate_revoked() {
        // mock 数据：证书已撤销
        Long id = createCourseCertificate(createCertificateTemplate().getId(), 365).getId();
        certificateService.revokeCertificate(buildRevokeReqVO(id, "信息有误"), ADMIN_ID);

        // 调用，并断言异常
        assertServiceException(() -> certificateService.revokeCertificate(buildRevokeReqVO(id, "重复撤销"), ADMIN_ID),
                CERTIFICATE_REVOKED);
        // 断言：原撤销原因未变
        assertEquals("信息有误", certificateMapper.selectById(id).getRevokeReason());
    }

    @Test
    public void testRestoreCertificate_success() {
        // mock 数据：证书已撤销
        LmsCertificateDO old = createCourseCertificate(createCertificateTemplate().getId(), 365);
        certificateService.revokeCertificate(buildRevokeReqVO(old.getId(), "信息有误"), ADMIN_ID);

        // 调用
        certificateService.restoreCertificate(old.getId());
        // 断言：原地恢复，并清空撤销信息
        assertEquals(1, certificateMapper.selectCount());
        LmsCertificateDO certificate = certificateMapper.selectById(old.getId());
        assertFalse(certificate.getRevoked());
        assertNull(certificate.getRevokeTime());
        assertNull(certificate.getRevokeUserId());
        assertNull(certificate.getRevokeReason());
        // 断言：验真码与到期时间不变
        assertEquals(old.getVerifyCode(), certificate.getVerifyCode());
        assertEquals(old.getExpireTime(), certificate.getExpireTime());
    }

    @Test
    public void testRestoreCertificate_notRevoked() {
        // mock 数据：证书未撤销
        Long id = createCourseCertificate(createCertificateTemplate().getId(), 365).getId();

        // 调用，并断言异常
        assertServiceException(() -> certificateService.restoreCertificate(id), CERTIFICATE_NOT_REVOKED);
        // 断言：证书状态未变
        assertFalse(certificateMapper.selectById(id).getRevoked());
    }

    @Test
    public void testGetMyCertificatePage() {
        // mock 数据：发证后，修改模板的标题
        LmsCertificateTemplateDO template = createCertificateTemplate();
        LmsCertificateDO certificate = createCourseCertificate(template.getId(), 0);
        certificateTemplateMapper.updateById(new LmsCertificateTemplateDO().setId(template.getId()).setTitle("新标题"));

        // 调用：持证人查询
        PageResult<LmsCertificateDO> pageResult = certificateService.getMyCertificatePage(new PageParam(), STUDENT_ID);
        // 断言：使用发证时的模板快照
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(certificate.getId()), convertList(pageResult.getList(), LmsCertificateDO::getId));
        assertEquals("培训证书", pageResult.getList().get(0).getTemplateSnapshot().getTitle());

        // 调用：其他学员查询
        pageResult = certificateService.getMyCertificatePage(new PageParam(), OTHER_STUDENT_ID);
        // 断言：不返回他人的证书
        assertEquals(0, pageResult.getTotal());
        assertTrue(pageResult.getList().isEmpty());
    }

    @Test
    public void testGetCertificatePage_userName() {
        // mock 数据
        Long id = createCourseCertificate(createCertificateTemplate().getId(), 0).getId();
        AdminUserRespDTO student = buildUser(STUDENT_ID, "张三丰");
        AdminUserRespDTO otherStudent = buildUser(OTHER_STUDENT_ID, "李四");
        // mock 方法
        when(adminUserApi.getUserListByNickname(eq("张三"))).thenReturn(Collections.singletonList(student));
        when(adminUserApi.getUserListByNickname(eq("李四"))).thenReturn(Collections.singletonList(otherStudent));
        when(adminUserApi.getUserListByNickname(eq("不存在"))).thenReturn(Collections.emptyList());

        // 调用，并断言：没有姓名条件时不过滤
        assertCertificatePage(new LmsCertificatePageReqVO(), id);

        // 调用，并断言：按昵称匹配的用户过滤
        assertCertificatePage(new LmsCertificatePageReqVO().setUserName("张三"), id);
        assertCertificatePage(new LmsCertificatePageReqVO().setUserName("李四"));

        // 调用，并断言：没有匹配的用户时，返回空分页
        assertCertificatePage(new LmsCertificatePageReqVO().setUserName("不存在"));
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
        certificateService.revokeCertificate(buildRevokeReqVO(revokedId, "信息有误"), ADMIN_ID);

        // 调用，并断言：按展示状态过滤
        assertCertificatePage(buildStatusReqVO(LmsCertificateStatusEnum.VALID), validId);
        assertCertificatePage(buildStatusReqVO(LmsCertificateStatusEnum.EXPIRING), expiringId);
        assertCertificatePage(buildStatusReqVO(LmsCertificateStatusEnum.EXPIRED), expiredId);
        assertCertificatePage(buildStatusReqVO(LmsCertificateStatusEnum.REVOKED), revokedId);
    }

    @Test
    public void testGetCertificateByVerifyCode_success() {
        // mock 数据：两张证书
        Long templateId = createCertificateTemplate().getId();
        LmsCertificateDO certificate = createCourseCertificate(templateId, 0);
        createCourseCertificate(templateId, 0);

        // 调用
        LmsCertificateDO result = certificateService.getCertificateByVerifyCode(certificate.getVerifyCode());
        // 断言
        assertEquals(certificate.getId(), result.getId());
    }

    @Test
    public void testGetCertificateByVerifyCode_notExists() {
        // 调用，并断言异常：验真码不存在或为空
        assertServiceException(() -> certificateService.getCertificateByVerifyCode("NOT_EXISTS"), CERTIFICATE_NOT_EXISTS);
        assertServiceException(() -> certificateService.getCertificateByVerifyCode(""), CERTIFICATE_NOT_EXISTS);
    }

    private void assertCertificatePage(LmsCertificatePageReqVO reqVO, Long... expectedIds) {
        PageResult<LmsCertificateDO> pageResult = certificateService.getCertificatePage(reqVO);
        assertEquals(expectedIds.length, pageResult.getTotal());
        List<Long> ids = convertList(pageResult.getList(), LmsCertificateDO::getId);
        assertEquals(Arrays.asList(expectedIds), ids);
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

    private static LmsPlanDO buildPlan(Long templateId) {
        return new LmsPlanDO().setId(randomLongId()).setName("新员工培训")
                .setCertificateTemplateId(templateId).setCertificateValidDays(0);
    }

    private LmsPlanUserDO createPlanUser(Long planId, Long userId, LmsPlanUserStatusEnum status) {
        LmsPlanUserDO planUser = new LmsPlanUserDO().setPlanId(planId).setUserId(userId).setDeptId(10L)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(status.getStatus())
                .setEnrollTime(LocalDateTime.now());
        planUserMapper.insert(planUser);
        return planUser;
    }

    private LmsCertificateDO createCourseCertificate(Long templateId, Integer validDays) {
        LmsEnrollmentDO enrollment = createFinishedEnrollment(templateId, validDays);
        certificateService.issueCourseCertificate(enrollment.getId());
        return getCourseCertificate(enrollment);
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

    private static LmsCertificateIssueReqVO buildIssueReqVO(Long enrollmentId) {
        return new LmsCertificateIssueReqVO().setSourceType(LmsCertificateSourceTypeEnum.COURSE.getType())
                .setSourceId(enrollmentId);
    }

    private static LmsCertificateRevokeReqVO buildRevokeReqVO(Long id, String reason) {
        return new LmsCertificateRevokeReqVO().setId(id).setReason(reason);
    }

    private static LmsCertificatePageReqVO buildStatusReqVO(LmsCertificateStatusEnum status) {
        return new LmsCertificatePageReqVO().setStatus(status.getStatus());
    }

}
