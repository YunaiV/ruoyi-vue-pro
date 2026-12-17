package cn.iocoder.yudao.module.ai1.dal.mysql.model;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider.AiModelProviderPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelProviderDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI API 密钥 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiModelProviderMapper extends BaseMapperX<AiModelProviderDO> {

    default PageResult<AiModelProviderDO> selectPage(AiModelProviderPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiModelProviderDO>()
                .likeIfPresent(AiModelProviderDO::getName, reqVO.getName())
                .eqIfPresent(AiModelProviderDO::getPlatform, reqVO.getPlatform())
                .eqIfPresent(AiModelProviderDO::getStatus, reqVO.getStatus())
                .orderByDesc(AiModelProviderDO::getId));
    }

    default void updateForSave(AiModelProviderDO provider) {
        update(provider, new LambdaUpdateWrapper<AiModelProviderDO>().eq(AiModelProviderDO::getId, provider.getId())
                .set(provider.getUrl() == null, AiModelProviderDO::getUrl, null, JDBC_TYPE_VARCHAR)
                .set(provider.getHeaders() == null, AiModelProviderDO::getHeaders, null, JDBC_TYPE_VARCHAR)
                .set(provider.getRemark() == null, AiModelProviderDO::getRemark, null, JDBC_TYPE_VARCHAR)
                .set(provider.getAvatar() == null, AiModelProviderDO::getAvatar, null, JDBC_TYPE_VARCHAR));
    }

    default AiModelProviderDO selectFirstByPlatformAndStatus(String platform, Integer status) {
        return selectFirstOne(new LambdaQueryWrapperX<AiModelProviderDO>()
                .eq(AiModelProviderDO::getPlatform, platform)
                .eq(AiModelProviderDO::getStatus, status)
                .orderByAsc(AiModelProviderDO::getId));
    }

}