package cn.iocoder.yudao.module.ai.service.memory;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import jakarta.validation.Valid;

import java.util.List;

// TODO @AI：是不是也要像别的 service 一样，有 === 分块噢 ？？？
/**
 * AI 长期记忆 Service 接口
 *
 * @author 芋道源码
 */
public interface AiAgentMemoryService {

    /**
     * 修改长期记忆正文
     *
     * @param updateReqVO 修改信息
     */
    void updateMemory(@Valid AiAgentMemoryUpdateReqVO updateReqVO);

    /**
     * 获得【我的】长期记忆
     *
     * @param userId  用户编号
     * @param agentId Agent 编号
     * @return 长期记忆；不存在时返回空
     */
    AiAgentMemoryDO getMemoryMy(Long userId, Long agentId);

    /**
     * 修改【我的】长期记忆；不存在时创建，之后的归档基于该正文继续合并
     *
     * @param userId      用户编号
     * @param updateReqVO 修改信息
     */
    void updateMemoryMy(Long userId, @Valid AiAgentMemoryUpdateMyReqVO updateReqVO);

    /**
     * 清空【我的】长期记忆：正文置空，并把水位线推进到当前最新消息，已有对话不会再被归档
     *
     * @param userId  用户编号
     * @param agentId Agent 编号
     */
    void clearMemoryMy(Long userId, Long agentId);

    /**
     * 删除长期记忆（逻辑删除）；之后的归档会根据历史消息生成新的记录
     *
     * @param id 编号
     */
    void deleteMemory(Long id);

    /**
     * 批量删除长期记忆
     *
     * @param ids 编号列表
     */
    void deleteMemoryListByIds(List<Long> ids);

    /**
     * 获得长期记忆
     *
     * @param id 编号
     * @return 长期记忆
     */
    AiAgentMemoryDO getMemory(Long id);

    /**
     * 获得用户在 Agent 下的长期记忆
     *
     * @param agentId Agent 编号
     * @param userId  用户编号
     * @return 长期记忆
     */
    AiAgentMemoryDO getMemoryByAgentIdAndUserId(Long agentId, Long userId);

    /**
     * 创建归档的长期记忆；写入前校验，Agent 已删除，或同一用户已有未删除的记忆时不创建
     *
     * @param memory 长期记忆
     * @return 是否创建成功
     */
    boolean createMemoryIfAgentExists(AiAgentMemoryDO memory);

    /**
     * 更新归档的长期记忆；写入前校验，读取后被人工修改或删除时不更新
     *
     * @param old           归档读取时的记忆
     * @param content       新的记忆正文
     * @param lastMessageId 新的水位线
     * @return 是否更新成功
     */
    boolean updateMemoryIfUnchanged(AiAgentMemoryDO old, String content, Long lastMessageId);

    /**
     * 获得长期记忆分页
     *
     * @param pageReqVO 分页查询
     * @return 长期记忆分页
     */
    PageResult<AiAgentMemoryDO> getMemoryPage(AiAgentMemoryPageReqVO pageReqVO);

}
