package cn.iocoder.yudao.module.ai1.dal.mysql.skill;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 技能 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSkillMapper extends BaseMapperX<AiSkillDO> {

    default PageResult<AiSkillDO> selectPage(AiSkillPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiSkillDO>()
                .likeIfPresent(AiSkillDO::getName, reqVO.getName())
                .eqIfPresent(AiSkillDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AiSkillDO::getPublicStatus, reqVO.getPublicStatus())
                .eqIfPresent(AiSkillDO::getUserId, reqVO.getUserId())
                .orderByDesc(AiSkillDO::getId));
    }

    default List<AiSkillDO> selectListByUserIdAndName(Long userId, String name) {
        return selectList(new LambdaQueryWrapperX<AiSkillDO>()
                .eq(AiSkillDO::getUserId, userId)
                .eq(AiSkillDO::getName, name)
                .orderByAsc(AiSkillDO::getId));
    }

    default List<AiSkillDO> selectListByStatusAndOwnerOrPublic(Integer status, Long userId) {
        return selectList(new LambdaQueryWrapperX<AiSkillDO>()
                .eq(AiSkillDO::getStatus, status)
                .eq(userId == null, AiSkillDO::getPublicStatus, true)
                .and(userId != null, w -> w.eq(AiSkillDO::getPublicStatus, true).or()
                        .eq(AiSkillDO::getUserId, userId))
                .orderByAsc(AiSkillDO::getId));
    }

}
