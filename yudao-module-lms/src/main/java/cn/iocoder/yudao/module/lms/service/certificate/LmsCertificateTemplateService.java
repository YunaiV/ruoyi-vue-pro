package cn.iocoder.yudao.module.lms.service.certificate;

import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;

import java.util.List;

/**
 * LMS 证书模板 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCertificateTemplateService {

    /**
     * 新增证书模板
     *
     * @param createReqVO 创建信息
     * @return 模板编号
     */
    Long createCertificateTemplate(LmsCertificateTemplateSaveReqVO createReqVO);

    /**
     * 更新证书模板，不影响已颁发的证书
     *
     * @param updateReqVO 更新信息
     */
    void updateCertificateTemplate(LmsCertificateTemplateSaveReqVO updateReqVO);

    /**
     * 删除证书模板；已被课程或培训计划使用时不允许删除
     *
     * @param id 模板编号
     */
    void deleteCertificateTemplate(Long id);

    /**
     * 校验证书模板存在；未设置模板时不校验
     *
     * @param id 模板编号，为空或 0 时表示未设置
     */
    void validateCertificateTemplate(Long id);

    /**
     * 查询证书模板
     *
     * @param id 模板编号
     * @return 证书模板
     */
    LmsCertificateTemplateDO getCertificateTemplate(Long id);

    /**
     * 查询证书模板列表
     *
     * @param listReqVO 查询条件
     * @return 证书模板列表
     */
    List<LmsCertificateTemplateDO> getCertificateTemplateList(LmsCertificateTemplateListReqVO listReqVO);

}
