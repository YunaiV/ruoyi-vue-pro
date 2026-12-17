package cn.iocoder.yudao.module.ai1.dal.mysql.model;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import javax.annotation.Nullable;
import java.util.List;

/**
 * AI 模型 Mapper
 *
 * @author fansili
 */
@Mapper
public interface AiModelMapper extends BaseMapperX<AiModelDO> {

    default AiModelDO selectFirstByStatus(Integer type, Integer status) {
        return selectFirstOne(new LambdaQueryWrapperX<AiModelDO>()
                .eq(AiModelDO::getType, type)
                .eq(AiModelDO::getStatus, status)
                .orderByAsc(AiModelDO::getSort));
    }

    default PageResult<AiModelDO> selectPage(AiModelPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiModelDO>()
                .likeIfPresent(AiModelDO::getName, reqVO.getName())
                .eqIfPresent(AiModelDO::getModel, reqVO.getModel())
                .eqIfPresent(AiModelDO::getPlatform, reqVO.getPlatform())
                .eqIfPresent(AiModelDO::getProviderId, reqVO.getProviderId())
                .eqIfPresent(AiModelDO::getType, reqVO.getType())
                .orderByAsc(AiModelDO::getSort).orderByAsc(AiModelDO::getId));
    }

    default List<AiModelDO> selectListByStatusAndType(Integer status, @Nullable Integer type,
                                                      @Nullable String platform) {
        return selectList(new LambdaQueryWrapperX<AiModelDO>()
                .eq(AiModelDO::getStatus, status)
                .eqIfPresent(AiModelDO::getType, type)
                .eqIfPresent(AiModelDO::getPlatform, platform)
                .orderByAsc(AiModelDO::getSort));
    }

    default void updateForSave(AiModelDO model) {
        update(model, new LambdaUpdateWrapper<AiModelDO>().eq(AiModelDO::getId, model.getId())
                .set(model.getDescription() == null, AiModelDO::getDescription, null, JDBC_TYPE_VARCHAR)
                .set(model.getIconUrl() == null, AiModelDO::getIconUrl, null, JDBC_TYPE_VARCHAR)
                .set(model.getTemperature() == null, AiModelDO::getTemperature, null, JDBC_TYPE_DOUBLE)
                .set(model.getTopP() == null, AiModelDO::getTopP, null, JDBC_TYPE_DOUBLE)
                .set(model.getTopK() == null, AiModelDO::getTopK, null, JDBC_TYPE_INTEGER)
                .set(model.getMaxOutputTokens() == null, AiModelDO::getMaxOutputTokens, null, JDBC_TYPE_INTEGER)
                .set(model.getContextTokens() == null, AiModelDO::getContextTokens, null, JDBC_TYPE_INTEGER)
                .set(model.getInputModalities() == null, AiModelDO::getInputModalities, null, JDBC_TYPE_VARCHAR)
                .set(model.getReasoningConfig() == null, AiModelDO::getReasoningConfig, null, JDBC_TYPE_VARCHAR));
    }

    default Long selectCountByProviderId(Long providerId) {
        return selectCount(AiModelDO::getProviderId, providerId);
    }

    default AiModelDO selectFirstByProviderIdAndTypeAndStatus(Long providerId, Integer type, Integer status) {
        return selectFirstOne(new LambdaQueryWrapperX<AiModelDO>()
                .eq(AiModelDO::getProviderId, providerId)
                .eq(AiModelDO::getType, type)
                .eq(AiModelDO::getStatus, status)
                .orderByAsc(AiModelDO::getSort).orderByAsc(AiModelDO::getId));
    }

    default List<AiModelDO> selectListByProviderId(Long providerId) {
        return selectList(AiModelDO::getProviderId, providerId);
    }

    default int updateListByProviderId(Long providerId, AiModelDO updateObj) {
        return update(updateObj, new LambdaQueryWrapperX<AiModelDO>().eq(AiModelDO::getProviderId, providerId));
    }

}
