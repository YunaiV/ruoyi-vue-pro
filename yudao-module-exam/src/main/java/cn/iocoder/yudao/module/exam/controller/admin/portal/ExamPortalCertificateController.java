package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 考试中心 - 我的证书")
@RestController
@RequestMapping("/exam/portal/certificate")
@Validated
public class ExamPortalCertificateController {

    @Resource
    private ExamCertificateService certificateService;

    @GetMapping("/list")
    @Operation(summary = "查询我的证书列表")
    @PreAuthorize("@ss.hasPermission('exam:portal-certificate:query')")
    public CommonResult<List<ExamCertificateRespVO>> getMyCertificateList() {
        List<ExamCertificateDO> list = certificateService.getCertificateListByUserId(getLoginUserId());
        return success(BeanUtils.toBean(list, ExamCertificateRespVO.class));
    }

    @GetMapping("/download-pdf")
    @Operation(summary = "下载我的证书 PDF", description = "已吊销的证书不能下载")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-certificate:query')")
    public void downloadMyCertificatePdf(@RequestParam("id") Long id,
                                         HttpServletResponse response) throws IOException {
        certificateService.downloadUserCertificatePdf(id, getLoginUserId(), response);
    }

}
