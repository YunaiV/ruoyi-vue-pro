package cn.iocoder.yudao.module.exam.service.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateTemplateDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 证书模板 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamCertificateTemplateService {

    /**
     * 新增证书模板
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createCertificateTemplate(@Valid ExamCertificateTemplateSaveReqVO createReqVO);

    /**
     * 更新证书模板；不影响已颁发的证书
     *
     * @param updateReqVO 更新信息
     */
    void updateCertificateTemplate(@Valid ExamCertificateTemplateSaveReqVO updateReqVO);

    /**
     * 更新证书模板的状态；停用后，已关联的考试仍然可以颁发证书
     *
     * @param id 编号
     * @param status 状态
     */
    void updateCertificateTemplateStatus(Long id, Integer status);

    /**
     * 删除证书模板；已被考试使用时不能删除
     *
     * @param id 编号
     */
    void deleteCertificateTemplate(Long id);

    /**
     * 校验证书模板存在，且已启用
     *
     * @param id 编号
     */
    void validateCertificateTemplateEnable(Long id);

    /**
     * 查询证书模板
     *
     * @param id 编号
     * @return 证书模板
     */
    ExamCertificateTemplateDO getCertificateTemplate(Long id);

    /**
     * 查询证书模板分页
     *
     * @param pageReqVO 分页查询
     * @return 证书模板分页
     */
    PageResult<ExamCertificateTemplateDO> getCertificateTemplatePage(ExamCertificateTemplatePageReqVO pageReqVO);

    /**
     * 按状态查询证书模板列表；status 为空时返回全部
     *
     * @param status 状态，为空返回全部
     * @return 证书模板列表
     */
    List<ExamCertificateTemplateDO> getCertificateTemplateListByStatus(Integer status);

    /**
     * 查询证书模板列表
     *
     * @param ids 编号数组
     * @return 证书模板列表
     */
    List<ExamCertificateTemplateDO> getCertificateTemplateList(Collection<Long> ids);

    /**
     * 查询证书模板 Map
     *
     * @param ids 编号数组
     * @return 证书模板 Map
     */
    default Map<Long, ExamCertificateTemplateDO> getCertificateTemplateMap(Collection<Long> ids) {
        return convertMap(getCertificateTemplateList(ids), ExamCertificateTemplateDO::getId);
    }

}
