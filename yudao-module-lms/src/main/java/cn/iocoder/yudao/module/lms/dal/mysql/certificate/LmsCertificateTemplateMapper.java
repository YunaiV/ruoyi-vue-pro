package cn.iocoder.yudao.module.lms.dal.mysql.certificate;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template.LmsCertificateTemplateListReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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
        update(new LmsCertificateTemplateDO().setName(updateObj.getName()).setTitle(updateObj.getTitle())
                .setContent(updateObj.getContent()).setIssuerName(updateObj.getIssuerName()), new LambdaUpdateWrapper<LmsCertificateTemplateDO>()
                .eq(LmsCertificateTemplateDO::getId, updateObj.getId())
                .set(LmsCertificateTemplateDO::getBackgroundUrl, updateObj.getBackgroundUrl())
                .set(LmsCertificateTemplateDO::getLogoUrl, updateObj.getLogoUrl())
                .set(LmsCertificateTemplateDO::getSealUrl, updateObj.getSealUrl())
                .set(LmsCertificateTemplateDO::getSignatureUrl, updateObj.getSignatureUrl())
                .set(LmsCertificateTemplateDO::getSignerName, updateObj.getSignerName()));
    }

}
