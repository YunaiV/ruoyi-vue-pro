package cn.iocoder.yudao.module.lms.controller.admin.cert;

import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ClientIpRateLimiterKeyResolver;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificateIssueReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificatePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificateRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificateRevokeReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificateVerifyRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.service.cert.LmsCertificateService;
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

import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

// TODO @AI：链式调用，相关的都处理掉噢；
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
    @Operation(summary = "获得证书分页")
    @PreAuthorize("@ss.hasPermission('lms:certificate:query')")
    public CommonResult<PageResult<LmsCertificateRespVO>> getCertificatePage(@Valid LmsCertificatePageReqVO pageReqVO) {
        PageResult<LmsCertificateDO> pageResult = certificateService.getCertificatePage(pageReqVO);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(pageResult.getList(), LmsCertificateDO::getUserId));
        // TODO @AI：不用做这个数据忽略，有点过度了。getDeptMap 默认那都弄下；允许！
        Map<Long, DeptRespDTO> deptMap = DataPermissionUtils.executeIgnore(
                () -> deptApi.getDeptMap(convertSet(pageResult.getList(), LmsCertificateDO::getDeptId))); // 只用于展示部门名称
        return success(new PageResult<>(convertList(pageResult.getList(), certificate -> {
            LmsCertificateRespVO respVO = BeanUtils.toBean(certificate, LmsCertificateRespVO.class);
            respVO.setStatus(LmsCertificateService.getStatus(certificate));
            MapUtils.findAndThen(userMap, certificate.getUserId(), user -> respVO.setUserName(user.getNickname()));
            MapUtils.findAndThen(deptMap, certificate.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            return respVO;
        }), pageResult.getTotal()));
    }

    @PostMapping("/issue")
    @Operation(summary = "补发证书")
    @PreAuthorize("@ss.hasPermission('lms:certificate:issue')")
    public CommonResult<Long> issueCertificate(@Valid @RequestBody LmsCertificateIssueReqVO issueReqVO) {
        return success(certificateService.issueCertificate(issueReqVO));
    }

    @PutMapping("/revoke")
    @Operation(summary = "撤销证书")
    @PreAuthorize("@ss.hasPermission('lms:certificate:revoke')")
    public CommonResult<Boolean> revokeCertificate(@Valid @RequestBody LmsCertificateRevokeReqVO revokeReqVO) {
        certificateService.revokeCertificate(getLoginUserId(), revokeReqVO);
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
    public CommonResult<LmsCertificateVerifyRespVO> verifyCertificate(@RequestParam("verifyCode") @Size(max = 24) String verifyCode) {
        // 1. 查询证书；公开接口没有租户上下文，使用证书的租户查询持证人
        LmsCertificateDO certificate = certificateService.getCertificateByVerifyCode(verifyCode);
        AdminUserRespDTO user = TenantUtils.execute(certificate.getTenantId(), () -> adminUserApi.getUser(certificate.getUserId()));

        // 2. 拼接数据，姓名脱敏
        // TODO @AI：链式调用；
        LmsCertificateVerifyRespVO respVO = new LmsCertificateVerifyRespVO();
        respVO.setStatus(LmsCertificateService.getStatus(certificate));
        respVO.setUserName(DesensitizedUtil.chineseName(user == null ? "" : user.getNickname()));
        respVO.setCertificateTitle(certificate.getTemplateSnapshot().getTitle());
        respVO.setIssuerName(certificate.getTemplateSnapshot().getIssuerName());
        respVO.setSourceTitle(StrUtil.blankToDefault(certificate.getCourseTitle(), certificate.getPlanTitle()));
        respVO.setIssueTime(certificate.getIssueTime());
        respVO.setExpireTime(certificate.getExpireTime());
        return success(respVO);
    }

}
