package cn.iocoder.yudao.module.lms.controller.admin.cert;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertTemplateDO;
import cn.iocoder.yudao.module.lms.service.cert.LmsCertTemplateService;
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

@Tag(name = "管理后台 - LMS 证书模板")
@RestController
@RequestMapping("/lms/cert-template")
@Validated
public class LmsCertTemplateController {

    @Resource
    private LmsCertTemplateService certTemplateService;

    @PostMapping("/create")
    @Operation(summary = "创建证书模板")
    @PreAuthorize("@ss.hasPermission('lms:cert-template:create')")
    public CommonResult<Long> createCertTemplate(@Valid @RequestBody LmsCertTemplateSaveReqVO createReqVO) {
        return success(certTemplateService.createCertTemplate(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新证书模板")
    @PreAuthorize("@ss.hasPermission('lms:cert-template:update')")
    public CommonResult<Boolean> updateCertTemplate(@Valid @RequestBody LmsCertTemplateSaveReqVO updateReqVO) {
        certTemplateService.updateCertTemplate(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除证书模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:cert-template:delete')")
    public CommonResult<Boolean> deleteCertTemplate(@RequestParam("id") Long id) {
        certTemplateService.deleteCertTemplate(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得证书模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:cert-template:query')")
    public CommonResult<LmsCertTemplateRespVO> getCertTemplate(@RequestParam("id") Long id) {
        LmsCertTemplateDO template = certTemplateService.getCertTemplate(id);
        return success(BeanUtils.toBean(template, LmsCertTemplateRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "获得证书模板列表")
    @PreAuthorize("@ss.hasPermission('lms:cert-template:query')")
    public CommonResult<List<LmsCertTemplateRespVO>> getCertTemplateList(@Valid LmsCertTemplateListReqVO listReqVO) {
        List<LmsCertTemplateDO> list = certTemplateService.getCertTemplateList(listReqVO);
        return success(BeanUtils.toBean(list, LmsCertTemplateRespVO.class));
    }

}
