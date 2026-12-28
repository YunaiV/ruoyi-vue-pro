package cn.iocoder.yudao.module.exam.controller.admin.certificate;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateRevokeReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.framework.system.ExamSystemAdapter;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - 证书")
@RestController
@RequestMapping("/exam/certificate")
@Validated
public class ExamCertificateController {

    @Resource
    private ExamCertificateService certificateService;
    @Resource
    private ExamCandidateService candidateService;

    @Resource
    private ExamSystemAdapter systemAdapter;

    @GetMapping("/page")
    @Operation(summary = "查询证书分页")
    @PreAuthorize("@ss.hasPermission('exam:certificate:query')")
    public CommonResult<PageResult<ExamCertificateRespVO>> getCertificatePage(
            @Valid ExamCertificatePageReqVO pageReqVO) {
        PageResult<ExamCertificateDO> pageResult = certificateService.getCertificatePage(pageReqVO);
        return success(new PageResult<>(buildCertificateList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出证书 Excel")
    @PreAuthorize("@ss.hasPermission('exam:certificate:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportCertificateExcel(@Valid ExamCertificatePageReqVO pageReqVO,
                                       HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ExamCertificateDO> list = certificateService.getCertificatePage(pageReqVO).getList();
        ExcelUtils.write(response, "证书记录.xls", "数据", ExamCertificateRespVO.class, buildCertificateList(list));
    }

    @GetMapping("/get")
    @Operation(summary = "查询证书")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:certificate:query')")
    public CommonResult<ExamCertificateRespVO> getCertificate(@RequestParam("id") Long id) {
        ExamCertificateDO certificate = certificateService.getCertificate(id);
        if (certificate == null) {
            return success(null);
        }
        // TODO @AI：是不是抽成方法噢。agents md 里加下；
        return success(buildCertificateList(Collections.singletonList(certificate)).get(0));
    }

    @GetMapping("/get-by-certificate-no")
    @Operation(summary = "核验证书", description = "需要完整的证书编号；不存在时返回空")
    @Parameter(name = "certificateNo", description = "证书编号", required = true, example = "SAFE20261224000001")
    @PreAuthorize("@ss.hasPermission('exam:certificate:verify')")
    public CommonResult<ExamCertificateRespVO> getCertificateByCertificateNo(
            @RequestParam("certificateNo") String certificateNo) {
        ExamCertificateDO certificate = certificateService.getCertificateByCertificateNo(certificateNo.trim());
        if (certificate == null) {
            return success(null);
        }
        // TODO @AI：是不是抽成方法噢。agents md 里加下；
        return success(buildCertificateList(Collections.singletonList(certificate)).get(0));
    }

    @GetMapping("/pending-user-page")
    @Operation(summary = "查询已及格、未持证的考生分页")
    @PreAuthorize("@ss.hasPermission('exam:certificate:issue')")
    public CommonResult<PageResult<ExamCertificatePendingUserRespVO>> getPendingUserPage(
            @Valid ExamCertificatePendingUserPageReqVO pageReqVO) {
        PageResult<ExamCandidateDO> pageResult = certificateService.getPendingUserPage(pageReqVO);
        Map<Long, AdminUserRespDTO> userMap = systemAdapter.getUserMap(
                convertSet(pageResult.getList(), ExamCandidateDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = systemAdapter.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        return success(BeanUtils.toBean(pageResult, ExamCertificatePendingUserRespVO.class, candidate ->
                MapUtils.findAndThen(userMap, candidate.getUserId(), user -> {
                    candidate.setNickname(user.getNickname());
                    MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> candidate.setDeptName(dept.getName()));
                })));
    }

    @PostMapping("/issue")
    @Operation(summary = "手动颁发证书")
    @PreAuthorize("@ss.hasPermission('exam:certificate:issue')")
    public CommonResult<ExamCertificateIssueRespVO> issueCertificateList(
            @Valid @RequestBody ExamCertificateIssueReqVO issueReqVO) {
        return success(certificateService.issueCertificateList(issueReqVO));
    }

    @PutMapping("/revoke")
    @Operation(summary = "吊销证书")
    @PreAuthorize("@ss.hasPermission('exam:certificate:revoke')")
    public CommonResult<Boolean> revokeCertificate(@Valid @RequestBody ExamCertificateRevokeReqVO revokeReqVO) {
        certificateService.revokeCertificate(revokeReqVO);
        return success(true);
    }

    @PutMapping("/reissue")
    @Operation(summary = "补发证书", description = "只支持已吊销的证书，编号不变")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:certificate:issue')")
    public CommonResult<Boolean> reissueCertificate(@RequestParam("id") Long id) {
        certificateService.reissueCertificate(id);
        return success(true);
    }

    @GetMapping("/download-pdf")
    @Operation(summary = "下载证书 PDF")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:certificate:download')")
    public void downloadCertificatePdf(@RequestParam("id") Long id,
                                       HttpServletResponse response) throws IOException {
        certificateService.downloadCertificatePdf(id, response);
    }

    @GetMapping("/download-zip")
    @Operation(summary = "打包下载证书 PDF", description = "只包含生效的证书")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @Parameter(name = "deptId", description = "部门编号，包含下级部门", example = "100")
    @PreAuthorize("@ss.hasPermission('exam:certificate:download')")
    @ApiAccessLog(operateType = EXPORT)
    public void downloadCertificateZip(@RequestParam("examinationId") Long examinationId,
                                       @RequestParam(value = "deptId", required = false) Long deptId,
                                       HttpServletResponse response) throws IOException {
        certificateService.downloadCertificateZip(examinationId, deptId, response);
    }

    // TODO @AI：是不是要风格符噢？

    private List<ExamCertificateRespVO> buildCertificateList(List<ExamCertificateDO> list) {
        Map<Long, DeptRespDTO> deptMap = systemAdapter.getDeptMap(convertSet(list, ExamCertificateDO::getDeptId));
        return BeanUtils.toBean(list, ExamCertificateRespVO.class, certificate ->
                MapUtils.findAndThen(deptMap, certificate.getDeptId(),
                        dept -> certificate.setDeptName(dept.getName())));
    }

}
