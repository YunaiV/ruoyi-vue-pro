package cn.iocoder.yudao.module.ai.dal.mysql.memory;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 长期记忆 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiAgentMemoryMapper extends BaseMapperX<AiAgentMemoryDO> {

    default PageResult<AiAgentMemoryDO> selectPage(AiAgentMemoryPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiAgentMemoryDO>()
                .eqIfPresent(AiAgentMemoryDO::getAgentId, reqVO.getAgentId())
                .eqIfPresent(AiAgentMemoryDO::getUserId, reqVO.getUserId())
                .orderByDesc(AiAgentMemoryDO::getId));
    }

    default AiAgentMemoryDO selectByAgentIdAndUserId(Long agentId, Long userId) {
        return selectFirstOne(AiAgentMemoryDO::getAgentId, agentId, AiAgentMemoryDO::getUserId, userId);
    }

}
