package cn.iocoder.yudao.module.exam.dal.mysql.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplatePageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateTemplateDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 证书模板 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamCertificateTemplateMapper extends BaseMapperX<ExamCertificateTemplateDO> {

    default ExamCertificateTemplateDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ExamCertificateTemplateDO::getId, id);
    }

    default PageResult<ExamCertificateTemplateDO> selectPage(ExamCertificateTemplatePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamCertificateTemplateDO>()
                .likeIfPresent(ExamCertificateTemplateDO::getName, reqVO.getName())
                .eqIfPresent(ExamCertificateTemplateDO::getStatus, reqVO.getStatus())
                .orderByDesc(ExamCertificateTemplateDO::getId));
    }

    default List<ExamCertificateTemplateDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<ExamCertificateTemplateDO>()
                .eqIfPresent(ExamCertificateTemplateDO::getStatus, status)
                .orderByDesc(ExamCertificateTemplateDO::getId));
    }

}
