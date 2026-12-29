package cn.iocoder.yudao.module.exam.service.certificate;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateTemplateDO;
import cn.iocoder.yudao.module.exam.dal.mysql.certificate.ExamCertificateTemplateMapper;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 证书模板 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamCertificateTemplateServiceImpl implements ExamCertificateTemplateService {

    @Resource
    private ExamCertificateTemplateMapper certificateTemplateMapper;

    @Resource
    private ExamExaminationService examService;

    @Override
    public Long createCertificateTemplate(ExamCertificateTemplateSaveReqVO createReqVO) {
        ExamCertificateTemplateDO template = BeanUtils.toBean(createReqVO, ExamCertificateTemplateDO.class);
        certificateTemplateMapper.insert(template.setId(null));
        return template.getId();
    }

    // TODO @AI：参数校验的注释漏了；agents md 记录下；
    // TODO @AI：StrUtil.nullToEmpty( 这种处理掉噢；
    @Override
    public void updateCertificateTemplate(ExamCertificateTemplateSaveReqVO updateReqVO) {
        validateCertificateTemplateExists(updateReqVO.getId());

        // 更新；印章允许清空
        ExamCertificateTemplateDO updateObj = BeanUtils.toBean(updateReqVO, ExamCertificateTemplateDO.class);
        certificateTemplateMapper.updateById(updateObj.setSealUrl(StrUtil.nullToEmpty(updateReqVO.getSealUrl()))
                .setRemark(StrUtil.nullToEmpty(updateReqVO.getRemark())));
    }

    // TODO @AI：参数校验的注释漏了；agents md 记录下；
    @Override
    public void updateCertificateTemplateStatus(Long id, Integer status) {
        validateCertificateTemplateExists(id);

        // 更新状态
        ExamCertificateTemplateDO updateObj = new ExamCertificateTemplateDO().setId(id).setStatus(status);
        certificateTemplateMapper.updateById(updateObj);
    }

    @Override
    public void deleteCertificateTemplate(Long id) {
        // 校验存在，且未被考试使用
        validateCertificateTemplateExists(id);
        Long examCount = examService.getExamCountByCertificateTemplateId(id);
        if (examCount > 0) {
            throw exception(CERTIFICATE_TEMPLATE_USED, examCount);
        }

        // 删除
        certificateTemplateMapper.deleteById(id);
    }

    @VisibleForTesting
    ExamCertificateTemplateDO validateCertificateTemplateExists(Long id) {
        ExamCertificateTemplateDO template = certificateTemplateMapper.selectById(id);
        if (template == null) {
            throw exception(CERTIFICATE_TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    @Override
    public void validateCertificateTemplateEnable(Long id) {
        ExamCertificateTemplateDO template = validateCertificateTemplateExists(id);
        if (CommonStatusEnum.isDisable(template.getStatus())) {
            throw exception(CERTIFICATE_TEMPLATE_DISABLED);
        }
    }

    @Override
    public ExamCertificateTemplateDO getCertificateTemplate(Long id) {
        return certificateTemplateMapper.selectById(id);
    }

    @Override
    public PageResult<ExamCertificateTemplateDO> getCertificateTemplatePage(
            ExamCertificateTemplatePageReqVO pageReqVO) {
        return certificateTemplateMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ExamCertificateTemplateDO> getCertificateTemplateListByStatus(Integer status) {
        return certificateTemplateMapper.selectListByStatus(status);
    }

    @Override
    public List<ExamCertificateTemplateDO> getCertificateTemplateList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return certificateTemplateMapper.selectByIds(ids);
    }

}
