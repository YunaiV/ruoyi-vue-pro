package cn.iocoder.yudao.module.ai1.service.memory;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.memory.AiAgentMemoryDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AI 长期记忆 Service 接口
 *
 * @author 芋道源码
 */
public interface AiAgentMemoryService {

    // ========== 管理后台 ==========

    /**
     * 更新长期记忆正文
     *
     * @param updateReqVO 更新信息
     */
    void updateMemory(@Valid AiAgentMemoryUpdateReqVO updateReqVO);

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
    void deleteMemoryList(List<Long> ids);

    /**
     * 查询长期记忆
     *
     * @param id 编号
     * @return 长期记忆
     */
    AiAgentMemoryDO getMemory(Long id);

    /**
     * 查询长期记忆分页
     *
     * @param pageReqVO 分页查询
     * @return 长期记忆分页
     */
    PageResult<AiAgentMemoryDO> getMemoryPage(AiAgentMemoryPageReqVO pageReqVO);

    // ========== 我的 ==========

    /**
     * 查询【我的】长期记忆
     *
     * @param userId  用户编号
     * @param agentId Agent 编号
     * @return 长期记忆；不存在时返回空
     */
    AiAgentMemoryDO getMemoryMy(Long userId, Long agentId);

    /**
     * 更新【我的】长期记忆；不存在时新增，之后的归档基于该正文继续合并
     *
     * @param userId      用户编号
     * @param updateReqVO 更新信息
     */
    void updateMemoryMy(Long userId, @Valid AiAgentMemoryUpdateMyReqVO updateReqVO);

    /**
     * 清空【我的】长期记忆：正文置空，并把水位线推进到当前最新的已完成消息，此前的对话不会再被归档
     *
     * @param userId  用户编号
     * @param agentId Agent 编号
     */
    void clearMemoryMy(Long userId, Long agentId);

    // ========== 内部：对话注入使用 ==========

    /**
     * 查询用户在 Agent 下的长期记忆
     *
     * @param agentId Agent 编号
     * @param userId  用户编号
     * @return 长期记忆
     */
    AiAgentMemoryDO getMemoryByAgentIdAndUserId(Long agentId, Long userId);

    // ========== 归档 ==========

    /**
     * 归档当前租户下全部开启记忆的 Agent，由 AiMemoryArchiveJob 按租户调用
     *
     * 其他节点归档中时直接跳过，返回 0
     *
     * @return 归档成功的用户数
     */
    int archiveMemory();

}
