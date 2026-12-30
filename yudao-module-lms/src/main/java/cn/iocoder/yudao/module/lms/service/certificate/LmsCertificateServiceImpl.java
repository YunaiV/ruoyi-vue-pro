package cn.iocoder.yudao.module.lms.service.certificate;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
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
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateSourceTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 证书 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsCertificateServiceImpl implements LmsCertificateService {

    @Resource
    private LmsCertificateMapper certificateMapper;

    @Resource
    private LmsCertificateTemplateService certificateTemplateService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;

    @Resource
    private AdminUserApi adminUserApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void issueCourseCertificate(Long enrollmentId) {
        issueCourseCertificate0(enrollmentId, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void issuePlanCertificate(Long planUserId) {
        issuePlanCertificate0(planUserId, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long issueCertificate(LmsCertificateIssueReqVO issueReqVO) {
        return LmsCertificateSourceTypeEnum.COURSE.getType().equals(issueReqVO.getSourceType())
                ? issueCourseCertificate0(issueReqVO.getSourceId(), true)
                : issuePlanCertificate0(issueReqVO.getSourceId(), true);
    }

    @Override
    public LmsCertificateBatchIssueRespVO batchIssuePlanCertificates(Long planId) {
        // 1. 校验计划存在，且绑定证书模板
        LmsPlanDO plan = planService.validatePlanExists(planId);
        if (plan.getCertificateTemplateId() == null || plan.getCertificateTemplateId() <= 0) {
            throw exception(CERTIFICATE_SOURCE_INVALID);
        }

        // 2. 查询已结业的学员
        List<LmsPlanUserDO> passedUsers = planUserService.getPlanUserListByPlanIdAndStatus(
                planId, LmsPlanUserStatusEnum.PASSED.getStatus());
        List<String> failureReasons = new ArrayList<>();
        LmsCertificateBatchIssueRespVO result = new LmsCertificateBatchIssueRespVO().setTotalCount(passedUsers.size())
                .setSuccessCount(0).setSkipCount(0).setFailureCount(0).setFailureReasons(failureReasons);
        if (CollUtil.isEmpty(passedUsers)) {
            return result;
        }

        // 3. 批量查询已颁发的证书，以及学员昵称
        List<LmsCertificateDO> issuedCertificates = certificateMapper.selectListBySourceTypeAndSourceIds(
                LmsCertificateSourceTypeEnum.PLAN.getType(), convertSet(passedUsers, LmsPlanUserDO::getId));
        Set<Long> issuedSourceIds = convertSet(issuedCertificates, LmsCertificateDO::getSourceId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(passedUsers, LmsPlanUserDO::getUserId));

        // 4. 逐个颁发；不使用事务，每张证书单独落库，单个学员失败不影响其他学员
        int successCount = 0;
        int skipCount = 0;
        for (LmsPlanUserDO planUser : passedUsers) {
            if (issuedSourceIds.contains(planUser.getId())) {
                skipCount++;
                continue;
            }
            try {
                createCertificate(new LmsCertificateDO()
                                .setSourceType(LmsCertificateSourceTypeEnum.PLAN.getType()).setSourceId(planUser.getId())
                                .setUserId(planUser.getUserId()).setDeptId(planUser.getDeptId())
                                .setPlanId(plan.getId()).setPlanTitle(plan.getName()),
                        plan.getCertificateTemplateId(), plan.getCertificateValidDays(), true);
                successCount++;
            } catch (Exception ex) {
                log.error("[batchIssuePlanCertificates][计划({}) 学员({}) 颁发证书失败]", planId, planUser.getUserId(), ex);
                AdminUserRespDTO user = userMap.get(planUser.getUserId());
                String nickname = user != null ? user.getNickname() : String.valueOf(planUser.getUserId());
                failureReasons.add(nickname + "：" + ex.getMessage());
            }
        }
        return result.setSuccessCount(successCount).setSkipCount(skipCount).setFailureCount(failureReasons.size());
    }

    /**
     * 颁发课程证书
     *
     * @param enrollmentId 选课编号
     * @param manual       是否手动补发；自动颁发时，来源无效、未绑定模板或已颁发则跳过
     * @return 证书编号；跳过时为空
     */
    private Long issueCourseCertificate0(Long enrollmentId, boolean manual) {
        // 1. 校验选课已完课
        LmsEnrollmentDO enrollment = enrollmentService.getEnrollment(enrollmentId);
        LmsCourseDO course = null;
        if (enrollment != null && LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus())) {
            course = courseService.getCourse(enrollment.getCourseId());
        }
        if (course == null) {
            return skipOrThrowSourceInvalid(manual);
        }

        // 2. 颁发证书
        return createCertificate(new LmsCertificateDO()
                        .setSourceType(LmsCertificateSourceTypeEnum.COURSE.getType()).setSourceId(enrollment.getId())
                        .setUserId(enrollment.getUserId()).setDeptId(enrollment.getDeptId())
                        .setCourseId(course.getId()).setCourseTitle(course.getName()),
                course.getCertificateTemplateId(), course.getCertificateValidDays(), manual);
    }

    /**
     * 颁发计划证书
     *
     * @param planUserId 计划学员编号
     * @param manual     是否手动补发；自动颁发时，来源无效、未绑定模板或已颁发则跳过
     * @return 证书编号；跳过时为空
     */
    private Long issuePlanCertificate0(Long planUserId, boolean manual) {
        // 1. 校验学员已结业
        LmsPlanUserDO planUser = planUserService.getPlanUser(planUserId);
        LmsPlanDO plan = null;
        if (planUser != null && LmsPlanUserStatusEnum.PASSED.getStatus().equals(planUser.getStatus())) {
            plan = planService.getPlan(planUser.getPlanId());
        }
        if (plan == null) {
            return skipOrThrowSourceInvalid(manual);
        }

        // 2. 颁发证书
        return createCertificate(new LmsCertificateDO()
                        .setSourceType(LmsCertificateSourceTypeEnum.PLAN.getType()).setSourceId(planUser.getId())
                        .setUserId(planUser.getUserId()).setDeptId(planUser.getDeptId())
                        .setPlanId(plan.getId()).setPlanTitle(plan.getName()),
                plan.getCertificateTemplateId(), plan.getCertificateValidDays(), manual);
    }

    /**
     * 处理来源无效的情况；手动补发时抛出异常，自动颁发时跳过
     *
     * @param manual 是否手动补发
     * @return 固定为空，表示跳过
     */
    private static Long skipOrThrowSourceInvalid(boolean manual) {
        if (manual) {
            throw exception(CERTIFICATE_SOURCE_INVALID);
        }
        return null;
    }

    /**
     * 创建证书；同一来源已颁发时，不重复发证
     *
     * @param certificate 证书的来源信息
     * @param templateId  模板编号
     * @param validDays   有效天数
     * @param manual      是否手动补发；自动颁发时，未绑定模板或已颁发则跳过
     * @return 证书编号；跳过时为空
     */
    private Long createCertificate(LmsCertificateDO certificate, Long templateId, Integer validDays, boolean manual) {
        // 1.1 自动颁发时，没有绑定模板表示不发证
        boolean templateBound = templateId != null && templateId > 0;
        if (!manual && !templateBound) {
            return null;
        }
        // 1.2 同一来源只能颁发一次
        LmsCertificateDO existCertificate = certificateMapper.selectBySourceTypeAndSourceId(
                certificate.getSourceType(), certificate.getSourceId());
        if (existCertificate != null) {
            if (manual) {
                throw exception(CERTIFICATE_ALREADY_ISSUED);
            }
            return null;
        }

        // 2. 查询模板；没有绑定或模板不存在时，使用内置的默认模板，不写库
        LmsCertificateTemplateDO template = templateBound ? certificateTemplateService.getCertificateTemplate(templateId) : null;
        if (template == null) {
            template = buildDefaultTemplate();
        }

        // 3. 插入证书，写入颁发时的模板与部门
        AdminUserRespDTO user = adminUserApi.getUser(certificate.getUserId());
        if (user != null && user.getDeptId() != null) {
            certificate.setDeptId(user.getDeptId());
        }
        LocalDateTime now = LocalDateTime.now();
        int validDaysValue = ObjUtil.defaultIfNull(validDays, 0);
        LocalDateTime expireTime = validDaysValue > 0 ? now.plusDays(validDaysValue) : null;
        certificate.setTemplateSnapshot(BeanUtils.toBean(template, LmsCertificateDO.TemplateSnapshot.class))
                .setVerifyCode(generateVerifyCode()).setRevoked(false).setIssueTime(now).setExpireTime(expireTime);
        certificateMapper.insert(certificate);
        return certificate.getId();
    }

    /**
     * 构建内置的默认模板，不写库
     *
     * @return 默认模板
     */
    private static LmsCertificateTemplateDO buildDefaultTemplate() {
        return new LmsCertificateTemplateDO().setTitle("培训结业证书").setIssuerName("企业培训中心")
                .setContent("{userName} 已完成“{courseName}”的全部学习内容，考核合格，准予结业。");
    }

    /**
     * 生成验真码
     *
     * @return 验真码，由大写字母与数字组成
     */
    private static String generateVerifyCode() {
        return IdUtil.simpleUUID().substring(0, LmsCertificateDO.VERIFY_CODE_LENGTH).toUpperCase(Locale.ROOT);
    }

    @VisibleForTesting
    void validateCertificateExists(Long id) {
        LmsCertificateDO certificate = certificateMapper.selectById(id);
        if (certificate == null) {
            throw exception(CERTIFICATE_NOT_EXISTS);
        }
    }

    @Override
    public void revokeCertificate(LmsCertificateRevokeReqVO revokeReqVO, Long userId) {
        // 1. 校验存在
        validateCertificateExists(revokeReqVO.getId());

        // 2. 撤销证书；已撤销的不重复撤销
        LmsCertificateDO updateObj = new LmsCertificateDO().setRevoked(true).setRevokeTime(LocalDateTime.now())
                .setRevokeUserId(userId).setRevokeReason(revokeReqVO.getReason());
        int updateCount = certificateMapper.updateByIdAndRevoked(revokeReqVO.getId(), false, updateObj);
        if (updateCount == 0) {
            throw exception(CERTIFICATE_REVOKED);
        }
    }

    @Override
    public void restoreCertificate(Long id) {
        // 1. 校验存在
        validateCertificateExists(id);

        // 2. 恢复证书，并清空撤销信息
        int updateCount = certificateMapper.updateRestoredByIdAndRevoked(id);
        if (updateCount == 0) {
            throw exception(CERTIFICATE_NOT_REVOKED);
        }
    }

    @Override
    public PageResult<LmsCertificateDO> getCertificatePage(LmsCertificatePageReqVO pageReqVO) {
        // 1. 按持证人昵称，查询用户编号
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getUserName())) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(pageReqVO.getUserName());
            if (CollUtil.isEmpty(users)) {
                return PageResult.empty();
            }
            userIds = convertSet(users, AdminUserRespDTO::getId);
        }

        // 2. 查询证书分页
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiringTime = now.plusDays(LmsCertificateDO.EXPIRING_DAYS);
        return certificateMapper.selectPage(pageReqVO, userIds, now, expiringTime);
    }

    @Override
    public PageResult<LmsCertificateDO> getMyCertificatePage(PageParam pageParam, Long userId) {
        return certificateMapper.selectPageByUserId(pageParam, userId);
    }

    @Override
    @TenantIgnore // 公开验真没有租户上下文，按全局唯一的验真码查询
    public LmsCertificateDO getCertificateByVerifyCode(String verifyCode) {
        LmsCertificateDO certificate = StrUtil.isBlank(verifyCode) ? null : certificateMapper.selectByVerifyCode(verifyCode);
        if (certificate == null) {
            throw exception(CERTIFICATE_NOT_EXISTS);
        }
        return certificate;
    }

    @Override
    public LmsCertificateDO getCourseCertificateByEnrollmentId(Long enrollmentId) {
        return certificateMapper.selectBySourceTypeAndSourceId(LmsCertificateSourceTypeEnum.COURSE.getType(), enrollmentId);
    }

    @Override
    public Long getValidCertificateCountByUserId(Long userId) {
        return certificateMapper.selectValidCountByUserId(userId, LocalDateTime.now());
    }

}
