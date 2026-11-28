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

    /**
     * 按「编号 + 原水位线 + 原正文」更新正文与水位线：记录已删除、水位线或正文已变化时不更新
     *
     * @param old           读取时的记忆，使用其编号、水位线、正文作为更新条件
     * @param content       新的正文
     * @param lastMessageId 新的水位线
     * @return 影响行数
     */
    default int updateContentAndLastMessageIdIfUnchanged(AiAgentMemoryDO old, String content, Long lastMessageId) {
        LambdaQueryWrapperX<AiAgentMemoryDO> wrapper = new LambdaQueryWrapperX<AiAgentMemoryDO>()
                .eq(AiAgentMemoryDO::getId, old.getId())
                .eq(AiAgentMemoryDO::getLastMessageId, old.getLastMessageId());
        // 正文为空时，eq(null) 不成立，需使用 IS NULL
        if (old.getContent() == null) {
            wrapper.isNull(AiAgentMemoryDO::getContent);
        } else {
            wrapper.eq(AiAgentMemoryDO::getContent, old.getContent());
        }
        return update(new AiAgentMemoryDO().setContent(content).setLastMessageId(lastMessageId), wrapper);
    }

}
