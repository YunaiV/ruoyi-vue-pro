package cn.iocoder.yudao.module.lms.service.cert;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertTemplateDO;
import cn.iocoder.yudao.module.lms.dal.mysql.cert.LmsCertTemplateMapper;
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
public class LmsCertTemplateServiceImpl implements LmsCertTemplateService {

    @Resource
    private LmsCertTemplateMapper certTemplateMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseService courseService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanService planService;

    @Override
    public Long createCertTemplate(LmsCertTemplateSaveReqVO createReqVO) {
        LmsCertTemplateDO template = buildCertTemplate(createReqVO);
        certTemplateMapper.insert(template.setId(null));
        return template.getId();
    }

    @Override
    public void updateCertTemplate(LmsCertTemplateSaveReqVO updateReqVO) {
        // 1. 校验存在
        validateCertTemplateExists(updateReqVO.getId());

        // 2. 更新模板
        LmsCertTemplateDO updateObj = buildCertTemplate(updateReqVO);
        certTemplateMapper.updateForSave(updateObj);
    }

    // TODO @AI：非必要情况下，StrUtil.emptyToNull( 不要加；agents md 加下；类似这里，感觉没啥必要呀；
    private static LmsCertTemplateDO buildCertTemplate(LmsCertTemplateSaveReqVO reqVO) {
        return BeanUtils.toBean(reqVO, LmsCertTemplateDO.class).setBackgroundUrl(StrUtil.emptyToNull(reqVO.getBackgroundUrl()))
                .setLogoUrl(StrUtil.emptyToNull(reqVO.getLogoUrl())).setSealUrl(StrUtil.emptyToNull(reqVO.getSealUrl()))
                .setSignatureUrl(StrUtil.emptyToNull(reqVO.getSignatureUrl())).setSignerName(StrUtil.emptyToNull(reqVO.getSignerName()));
    }

    @Override
    public void deleteCertTemplate(Long id) {
        // 1.1 校验存在
        validateCertTemplateExists(id);
        // 1.2 校验没有被课程、培训计划使用
        if (courseService.getCourseCountByCertificateTemplateId(id) > 0) {
            throw exception(CERT_TEMPLATE_USED_BY_COURSE);
        }
        if (planService.getPlanCountByCertificateTemplateId(id) > 0) {
            throw exception(CERT_TEMPLATE_USED_BY_PLAN);
        }

        // 2. 删除模板
        certTemplateMapper.deleteById(id);
    }

    @Override
    public void validateCertTemplate(Long id) {
        if (id == null || id <= 0) {
            return;
        }
        validateCertTemplateExists(id);
    }

    @VisibleForTesting
    void validateCertTemplateExists(Long id) {
        if (id == null || certTemplateMapper.selectById(id) == null) {
            throw exception(CERT_TEMPLATE_NOT_EXISTS);
        }
    }

    @Override
    public LmsCertTemplateDO getCertTemplate(Long id) {
        return certTemplateMapper.selectById(id);
    }

    @Override
    public List<LmsCertTemplateDO> getCertTemplateList(LmsCertTemplateListReqVO listReqVO) {
        return certTemplateMapper.selectList(listReqVO);
    }

}
