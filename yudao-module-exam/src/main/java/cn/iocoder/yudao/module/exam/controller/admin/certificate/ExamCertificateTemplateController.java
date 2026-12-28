package cn.iocoder.yudao.module.exam.controller.admin.certificate;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplateRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplateUpdateStatusReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateTemplateDO;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - 证书模板")
@RestController
@RequestMapping("/exam/certificate-template")
@Validated
public class ExamCertificateTemplateController {

    @Resource
    private ExamCertificateTemplateService certificateTemplateService;

    @PostMapping("/create")
    @Operation(summary = "新增证书模板")
    @PreAuthorize("@ss.hasPermission('exam:certificate-template:create')")
    public CommonResult<Long> createCertificateTemplate(
            @Valid @RequestBody ExamCertificateTemplateSaveReqVO createReqVO) {
        return success(certificateTemplateService.createCertificateTemplate(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新证书模板")
    @PreAuthorize("@ss.hasPermission('exam:certificate-template:update')")
    public CommonResult<Boolean> updateCertificateTemplate(
            @Valid @RequestBody ExamCertificateTemplateSaveReqVO updateReqVO) {
        certificateTemplateService.updateCertificateTemplate(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新证书模板的状态")
    @PreAuthorize("@ss.hasPermission('exam:certificate-template:update')")
    public CommonResult<Boolean> updateCertificateTemplateStatus(
            @Valid @RequestBody ExamCertificateTemplateUpdateStatusReqVO reqVO) {
        certificateTemplateService.updateCertificateTemplateStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除证书模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:certificate-template:delete')")
    public CommonResult<Boolean> deleteCertificateTemplate(@RequestParam("id") Long id) {
        certificateTemplateService.deleteCertificateTemplate(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询证书模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:certificate-template:query')")
    public CommonResult<ExamCertificateTemplateRespVO> getCertificateTemplate(@RequestParam("id") Long id) {
        ExamCertificateTemplateDO template = certificateTemplateService.getCertificateTemplate(id);
        return success(BeanUtils.toBean(template, ExamCertificateTemplateRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "查询证书模板分页")
    @PreAuthorize("@ss.hasPermission('exam:certificate-template:query')")
    public CommonResult<PageResult<ExamCertificateTemplateRespVO>> getCertificateTemplatePage(
            @Valid ExamCertificateTemplatePageReqVO pageReqVO) {
        PageResult<ExamCertificateTemplateDO> pageResult =
                certificateTemplateService.getCertificateTemplatePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ExamCertificateTemplateRespVO.class));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询证书模板精简列表", description = "主要用于前端下拉，默认返回全部状态以便历史回显")
    public CommonResult<List<ExamCertificateTemplateRespVO>> getSimpleCertificateTemplateList() {
        return success(convertList(certificateTemplateService.getCertificateTemplateList(null),
                template -> new ExamCertificateTemplateRespVO().setId(template.getId()).setName(template.getName())
                        .setStatus(template.getStatus()).setValidDays(template.getValidDays())
                        .setBackgroundKey(template.getBackgroundKey())));
    }

    @PostMapping("/preview-pdf")
    @Operation(summary = "预览证书 PDF", description = "使用示例数据渲染，不需要先保存模板")
    @PreAuthorize("@ss.hasPermission('exam:certificate-template:query')")
    public void previewCertificateTemplatePdf(@Valid @RequestBody ExamCertificateTemplateSaveReqVO previewReqVO,
                                              HttpServletResponse response) throws IOException {
        byte[] content = certificateTemplateService.previewCertificateTemplatePdf(previewReqVO);
        ServletUtils.writeAttachment(response, "证书预览.pdf", MediaType.APPLICATION_PDF_VALUE, content);
    }

}
