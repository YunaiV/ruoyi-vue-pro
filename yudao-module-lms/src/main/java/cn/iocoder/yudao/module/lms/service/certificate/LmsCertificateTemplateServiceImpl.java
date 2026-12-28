package cn.iocoder.yudao.module.lms.service.certificate;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.mysql.certificate.LmsCertificateTemplateMapper;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 证书模板 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsCertificateTemplateServiceImpl implements LmsCertificateTemplateService {

    @Resource
    private LmsCertificateTemplateMapper certificateTemplateMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseService courseService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanService planService;

    @Override
    public Long createCertificateTemplate(LmsCertificateTemplateSaveReqVO createReqVO) {
        LmsCertificateTemplateDO template = BeanUtils.toBean(createReqVO, LmsCertificateTemplateDO.class);
        template.setId(null);
        certificateTemplateMapper.insert(template);
        return template.getId();
    }

    @Override
    public void updateCertificateTemplate(LmsCertificateTemplateSaveReqVO updateReqVO) {
        // 1. 校验存在
        validateCertificateTemplateExists(updateReqVO.getId());

        // 2. 更新模板
        LmsCertificateTemplateDO updateObj = BeanUtils.toBean(updateReqVO, LmsCertificateTemplateDO.class);
        certificateTemplateMapper.updateForSave(updateObj);
    }

    @Override
    public void deleteCertificateTemplate(Long id) {
        // 1.1 校验存在
        validateCertificateTemplateExists(id);
        // 1.2 校验没有被课程、培训计划使用
        if (courseService.getCourseCountByCertificateTemplateId(id) > 0) {
            throw exception(CERTIFICATE_TEMPLATE_USED_BY_COURSE);
        }
        if (planService.getPlanCountByCertificateTemplateId(id) > 0) {
            throw exception(CERTIFICATE_TEMPLATE_USED_BY_PLAN);
        }

        // 2. 删除模板
        certificateTemplateMapper.deleteById(id);
    }

    @Override
    public void validateCertificateTemplate(Long id) {
        if (id == null || id <= 0) {
            return;
        }
        validateCertificateTemplateExists(id);
    }

    @VisibleForTesting
    void validateCertificateTemplateExists(Long id) {
        if (id == null || certificateTemplateMapper.selectById(id) == null) {
            throw exception(CERTIFICATE_TEMPLATE_NOT_EXISTS);
        }
    }

    @Override
    public LmsCertificateTemplateDO getCertificateTemplate(Long id) {
        return certificateTemplateMapper.selectById(id);
    }

    @Override
    public List<LmsCertificateTemplateDO> getCertificateTemplateList(LmsCertificateTemplateListReqVO listReqVO) {
        return certificateTemplateMapper.selectList(listReqVO);
    }

}
