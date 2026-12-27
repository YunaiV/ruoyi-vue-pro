package cn.iocoder.yudao.module.lms.dal.mysql.cert;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.template.LmsCertTemplateListReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertTemplateDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * LMS 证书模板 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCertTemplateMapper extends BaseMapperX<LmsCertTemplateDO> {

    default List<LmsCertTemplateDO> selectList(LmsCertTemplateListReqVO reqVO) {
        return selectList(new LambdaQueryWrapperX<LmsCertTemplateDO>()
                .likeIfPresent(LmsCertTemplateDO::getName, reqVO.getName())
                .orderByDesc(LmsCertTemplateDO::getId));
    }

    /**
     * 更新证书模板；图片和签发人单独设置，支持清空
     *
     * @param updateObj 更新对象
     */
    // TODO @AI：我们一般叫 updateForSave；是不是 agents md 要继续噢；
    default void updateTemplateById(LmsCertTemplateDO updateObj) {
        update(new LmsCertTemplateDO().setName(updateObj.getName()).setTitle(updateObj.getTitle())
                .setContent(updateObj.getContent()).setIssuerName(updateObj.getIssuerName()), new LambdaUpdateWrapper<LmsCertTemplateDO>()
                .eq(LmsCertTemplateDO::getId, updateObj.getId())
                .set(LmsCertTemplateDO::getBackgroundUrl, updateObj.getBackgroundUrl())
                .set(LmsCertTemplateDO::getLogoUrl, updateObj.getLogoUrl())
                .set(LmsCertTemplateDO::getSealUrl, updateObj.getSealUrl())
                .set(LmsCertTemplateDO::getSignatureUrl, updateObj.getSignatureUrl())
                .set(LmsCertTemplateDO::getSignerName, updateObj.getSignerName()));
    }

}
