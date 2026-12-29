package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate.LmsCertificateRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心我的证书")
@RestController
@RequestMapping("/lms/portal/certificate")
@Validated
public class LmsPortalCertificateController {

    @Resource
    private LmsCertificateService certificateService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "获得我的证书分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-certificate:query')")
    public CommonResult<PageResult<LmsCertificateRespVO>> getMyCertificatePage(@Valid PageParam pageParam) {
        PageResult<LmsCertificateDO> pageResult = certificateService.getMyCertificatePage(getLoginUserId(), pageParam);
        AdminUserRespDTO user = adminUserApi.getUser(getLoginUserId());
        // 只返回展示与打印所需的字段，不返回来源、部门、撤销原因等管理信息
        return success(new PageResult<>(convertList(pageResult.getList(), certificate -> new LmsCertificateRespVO()
                .setId(certificate.getId()).setUserName(user.getNickname())
                .setCourseTitle(certificate.getCourseTitle()).setPlanTitle(certificate.getPlanTitle())
                .setTemplateSnapshot(BeanUtils.toBean(certificate.getTemplateSnapshot(), LmsCertificateRespVO.TemplateSnapshot.class))
                .setVerifyCode(certificate.getVerifyCode())
                .setIssueTime(certificate.getIssueTime()).setExpireTime(certificate.getExpireTime())
                .setStatus(LmsCertificateService.getStatus(certificate))), pageResult.getTotal()));
    }

}
