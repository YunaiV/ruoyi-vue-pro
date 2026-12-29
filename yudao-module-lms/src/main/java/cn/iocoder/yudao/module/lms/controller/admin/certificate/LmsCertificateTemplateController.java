package cn.iocoder.yudao.module.lms.controller.admin.certificate;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - LMS 证书模板")
@RestController
@RequestMapping("/lms/certificate-template")
@Validated
public class LmsCertificateTemplateController {

    @Resource
    private LmsCertificateTemplateService certificateTemplateService;

    @PostMapping("/create")
    @Operation(summary = "新增证书模板")
    @PreAuthorize("@ss.hasPermission('lms:certificate-template:create')")
    public CommonResult<Long> createCertificateTemplate(@Valid @RequestBody LmsCertificateTemplateSaveReqVO createReqVO) {
        return success(certificateTemplateService.createCertificateTemplate(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新证书模板")
    @PreAuthorize("@ss.hasPermission('lms:certificate-template:update')")
    public CommonResult<Boolean> updateCertificateTemplate(@Valid @RequestBody LmsCertificateTemplateSaveReqVO updateReqVO) {
        certificateTemplateService.updateCertificateTemplate(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除证书模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:certificate-template:delete')")
    public CommonResult<Boolean> deleteCertificateTemplate(@RequestParam("id") Long id) {
        certificateTemplateService.deleteCertificateTemplate(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询证书模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:certificate-template:query')")
    public CommonResult<LmsCertificateTemplateRespVO> getCertificateTemplate(@RequestParam("id") Long id) {
        LmsCertificateTemplateDO template = certificateTemplateService.getCertificateTemplate(id);
        return success(BeanUtils.toBean(template, LmsCertificateTemplateRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "查询证书模板列表")
    @PreAuthorize("@ss.hasPermission('lms:certificate-template:query')")
    public CommonResult<List<LmsCertificateTemplateRespVO>> getCertificateTemplateList(@Valid LmsCertificateTemplateListReqVO listReqVO) {
        List<LmsCertificateTemplateDO> list = certificateTemplateService.getCertificateTemplateList(listReqVO);
        return success(BeanUtils.toBean(list, LmsCertificateTemplateRespVO.class));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询证书模板精简列表", description = "主要用于前端下拉")
    public CommonResult<List<LmsCertificateTemplateRespVO>> getSimpleCertificateTemplateList() {
        LmsCertificateTemplateListReqVO listReqVO = new LmsCertificateTemplateListReqVO();
        List<LmsCertificateTemplateDO> list = certificateTemplateService.getCertificateTemplateList(listReqVO);
        return success(convertList(list, template -> new LmsCertificateTemplateRespVO()
                .setId(template.getId()).setName(template.getName())));
    }

}
