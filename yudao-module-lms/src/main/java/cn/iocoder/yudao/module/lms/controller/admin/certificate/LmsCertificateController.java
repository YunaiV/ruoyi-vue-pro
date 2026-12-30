package cn.iocoder.yudao.module.lms.controller.admin.certificate;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ClientIpRateLimiterKeyResolver;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateBatchIssueRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateIssueReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateRevokeReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateVerifyRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.util.LmsCertificateUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 证书")
@RestController
@RequestMapping("/lms/certificate")
@Validated
public class LmsCertificateController {

    @Resource
    private LmsCertificateService certificateService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询证书分页")
    @PreAuthorize("@ss.hasPermission('lms:certificate:query')")
    public CommonResult<PageResult<LmsCertificateRespVO>> getCertificatePage(@Valid LmsCertificatePageReqVO pageReqVO) {
        PageResult<LmsCertificateDO> pageResult = certificateService.getCertificatePage(pageReqVO);
        return success(new PageResult<>(buildCertificateList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/issue")
    @Operation(summary = "补发证书")
    @PreAuthorize("@ss.hasPermission('lms:certificate:issue')")
    public CommonResult<Long> issueCertificate(@Valid @RequestBody LmsCertificateIssueReqVO issueReqVO) {
        return success(certificateService.issueCertificate(issueReqVO));
    }

    @PostMapping("/batch-issue-plan")
    @Operation(summary = "一键批量颁发计划结业证书")
    @Parameter(name = "planId", description = "培训计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:certificate:issue')")
    public CommonResult<LmsCertificateBatchIssueRespVO> batchIssuePlanCertificates(@RequestParam("planId") Long planId) {
        return success(certificateService.batchIssuePlanCertificates(planId));
    }

    @PutMapping("/revoke")
    @Operation(summary = "撤销证书")
    @PreAuthorize("@ss.hasPermission('lms:certificate:revoke')")
    public CommonResult<Boolean> revokeCertificate(@Valid @RequestBody LmsCertificateRevokeReqVO revokeReqVO) {
        certificateService.revokeCertificate(revokeReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/restore")
    @Operation(summary = "恢复证书")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:certificate:revoke')")
    public CommonResult<Boolean> restoreCertificate(@RequestParam("id") Long id) {
        certificateService.restoreCertificate(id);
        return success(true);
    }

    @GetMapping("/verify")
    @Operation(summary = "证书验真", description = "公开接口，只返回脱敏信息")
    @Parameter(name = "verifyCode", description = "验真码", required = true, example = "A1B2C3D4")
    @PermitAll
    @TenantIgnore
    @RateLimiter(time = 60, count = 30, keyResolver = ClientIpRateLimiterKeyResolver.class, message = "查询过于频繁，请稍后再试")
    public CommonResult<LmsCertificateVerifyRespVO> verifyCertificate(@RequestParam("verifyCode") @Size(max = 24, message = "验真码长度不能超过 24 个字符") String verifyCode) {
        LmsCertificateDO certificate = certificateService.getCertificateByVerifyCode(verifyCode);
        return success(buildVerifyCertificate(certificate));
    }

    // ========== VO 拼装 ==========

    private List<LmsCertificateRespVO> buildCertificateList(List<LmsCertificateDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询持证人、部门
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, LmsCertificateDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(list, LmsCertificateDO::getDeptId));

        // 2. 拼接数据
        return convertList(list, certificate -> {
            LmsCertificateRespVO respVO = BeanUtils.toBean(certificate, LmsCertificateRespVO.class)
                    .setStatus(LmsCertificateUtils.getStatus(certificate));
            MapUtils.findAndThen(userMap, certificate.getUserId(), user -> respVO.setUserName(user.getNickname()));
            MapUtils.findAndThen(deptMap, certificate.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            return respVO;
        });
    }

    private LmsCertificateVerifyRespVO buildVerifyCertificate(LmsCertificateDO certificate) {
        // 1. 查询持证人；公开接口没有租户上下文，使用证书的租户查询
        AdminUserRespDTO user = TenantUtils.execute(certificate.getTenantId(), () -> adminUserApi.getUser(certificate.getUserId()));

        // 2. 拼接数据，姓名脱敏
        return new LmsCertificateVerifyRespVO()
                .setStatus(LmsCertificateUtils.getStatus(certificate))
                .setUserName(DesensitizedUtil.chineseName(user == null ? "" : user.getNickname()))
                .setCertificateTitle(certificate.getTemplateSnapshot().getTitle())
                .setIssuerName(certificate.getTemplateSnapshot().getIssuerName())
                .setSourceTitle(StrUtil.blankToDefault(certificate.getCourseTitle(), certificate.getPlanTitle()))
                .setIssueTime(certificate.getIssueTime()).setExpireTime(certificate.getExpireTime());
    }

}
