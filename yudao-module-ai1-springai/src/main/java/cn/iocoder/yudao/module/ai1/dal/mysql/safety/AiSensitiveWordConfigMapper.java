package cn.iocoder.yudao.module.ai1.dal.mysql.safety;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.safety.vo.AiSensitiveWordConfigPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.safety.AiSensitiveWordConfigDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 敏感词配置 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSensitiveWordConfigMapper extends BaseMapperX<AiSensitiveWordConfigDO> {

    default PageResult<AiSensitiveWordConfigDO> selectPage(AiSensitiveWordConfigPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiSensitiveWordConfigDO>()
                .likeIfPresent(AiSensitiveWordConfigDO::getName, reqVO.getName())
                .eqIfPresent(AiSensitiveWordConfigDO::getCategory, reqVO.getCategory())
                .eqIfPresent(AiSensitiveWordConfigDO::getStatus, reqVO.getStatus())
                .orderByDesc(AiSensitiveWordConfigDO::getId));
    }

    default AiSensitiveWordConfigDO selectByName(String name) {
        return selectOne(AiSensitiveWordConfigDO::getName, name);
    }

    default List<AiSensitiveWordConfigDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiSensitiveWordConfigDO>()
                .eq(AiSensitiveWordConfigDO::getStatus, status)
                .orderByDesc(AiSensitiveWordConfigDO::getId));
    }

    /**
     * 查询全部分类：只取分类一列，由调用方去重
     */
    // TODO @AI：通过字典噢；
    default List<AiSensitiveWordConfigDO> selectCategoryList() {
        return selectList(new LambdaQueryWrapperX<AiSensitiveWordConfigDO>()
                .select(AiSensitiveWordConfigDO::getCategory)
                .orderByAsc(AiSensitiveWordConfigDO::getId));
    }

    default void updateForSave(AiSensitiveWordConfigDO config) {
        update(config, new LambdaUpdateWrapper<AiSensitiveWordConfigDO>().eq(AiSensitiveWordConfigDO::getId, config.getId())
                .set(config.getDescription() == null, AiSensitiveWordConfigDO::getDescription, null));
    }

}
