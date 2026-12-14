package cn.iocoder.yudao.module.ai1.dal.mysql.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.tool.vo.AiToolPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.tool.AiToolDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 工具 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiToolMapper extends BaseMapperX<AiToolDO> {

    default PageResult<AiToolDO> selectPage(AiToolPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiToolDO>()
                .likeIfPresent(AiToolDO::getName, reqVO.getName())
                .eqIfPresent(AiToolDO::getCategory, reqVO.getCategory())
                .eqIfPresent(AiToolDO::getToolType, reqVO.getToolType())
                .eqIfPresent(AiToolDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AiToolDO::getPublicStatus, reqVO.getPublicStatus())
                .eqIfPresent(AiToolDO::getUserId, reqVO.getUserId())
                .orderByDesc(AiToolDO::getId));
    }

    default AiToolDO selectByCode(String code) {
        return selectOne(AiToolDO::getCode, code);
    }

    default List<AiToolDO> selectListByStatusAndOwnerOrPublic(Integer status, Long userId) {
        return selectList(new LambdaQueryWrapperX<AiToolDO>()
                .eq(AiToolDO::getStatus, status)
                .and(w -> w.eq(AiToolDO::getPublicStatus, true).or()
                        .eq(userId != null, AiToolDO::getUserId, userId))
                .orderByAsc(AiToolDO::getId));
    }

    default void updateForSave(AiToolDO tool) {
        update(tool, new LambdaUpdateWrapper<AiToolDO>().eq(AiToolDO::getId, tool.getId())
                .set(tool.getCategory() == null, AiToolDO::getCategory, null)
                .set(tool.getInputSchema() == null, AiToolDO::getInputSchema, null)
                .set(tool.getOutputSchema() == null, AiToolDO::getOutputSchema, null)
                .set(tool.getBeanName() == null, AiToolDO::getBeanName, null)
                .set(tool.getScriptLang() == null, AiToolDO::getScriptLang, null)
                .set(tool.getScriptCode() == null, AiToolDO::getScriptCode, null));
    }

}
