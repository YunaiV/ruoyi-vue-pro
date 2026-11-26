package cn.iocoder.yudao.module.ai.dal.mysql.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * AI 会话 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSessionMapper extends BaseMapperX<AiSessionDO> {

    default PageResult<AiSessionDO> selectPage(AiSessionPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiSessionDO>()
                .eqIfPresent(AiSessionDO::getAgentId, reqVO.getAgentId())
                .likeIfPresent(AiSessionDO::getTitle, reqVO.getTitle())
                .eqIfPresent(AiSessionDO::getUserId, reqVO.getUserId())
                .betweenIfPresent(AiSessionDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(AiSessionDO::getId));
    }

    default List<AiSessionDO> selectListByUserId(Long userId, Long agentId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getUserId, userId)
                .eqIfPresent(AiSessionDO::getAgentId, agentId)
                .orderByDesc(AiSessionDO::getPinned)
                .orderByDesc(AiSessionDO::getPinnedTime)
                .orderByDesc(AiSessionDO::getUpdateTime)
                .orderByDesc(AiSessionDO::getId));
    }

    default List<Long> selectUserIdListByAgentId(Long agentId) {
        return convertList(selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getAgentId, agentId)
                .select(AiSessionDO::getUserId)
                .groupBy(AiSessionDO::getUserId)
                .orderByAsc(AiSessionDO::getUserId)), AiSessionDO::getUserId);
    }

    default List<AiSessionDO> selectListByAgentIdAndUserId(Long agentId, Long userId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getAgentId, agentId)
                .eq(AiSessionDO::getUserId, userId));
    }

    default void updateModelId(Long id, Long modelId) {
        update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .set(AiSessionDO::getModelId, modelId));
    }

}
