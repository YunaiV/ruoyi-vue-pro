package cn.iocoder.yudao.module.lms.dal.mysql.certificate;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateListReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * LMS 证书模板 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCertificateTemplateMapper extends BaseMapperX<LmsCertificateTemplateDO> {

    default List<LmsCertificateTemplateDO> selectList(LmsCertificateTemplateListReqVO reqVO) {
        return selectList(new LambdaQueryWrapperX<LmsCertificateTemplateDO>()
                .likeIfPresent(LmsCertificateTemplateDO::getName, reqVO.getName())
                .orderByDesc(LmsCertificateTemplateDO::getId));
    }

    default void updateForSave(LmsCertificateTemplateDO updateObj) {
        update(updateObj, new LambdaUpdateWrapperX<LmsCertificateTemplateDO>()
                .setNullIfAbsent(updateObj, LmsCertificateTemplateDO::getBackgroundUrl, LmsCertificateTemplateDO::getLogoUrl,
                        LmsCertificateTemplateDO::getSealUrl, LmsCertificateTemplateDO::getSignatureUrl,
                        LmsCertificateTemplateDO::getSignerName)
                .eq(LmsCertificateTemplateDO::getId, updateObj.getId()));
    }

}
