package cn.iocoder.yudao.module.ai1.service.memory;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.memory.AiAgentMemoryDO;
import jakarta.validation.Valid;

import java.util.List;

// TODO DONE @AI：是不是也要像别的 service 一样，有 === 分块噢 ？？？（已按「管理后台 / 我的 / 查询 / 内部」分块）
/**
 * AI 长期记忆 Service 接口
 *
 * @author 芋道源码
 */
public interface AiAgentMemoryService {

    // ========== 管理后台 ==========

    /**
     * 修改长期记忆正文
     *
     * @param updateReqVO 修改信息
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
    void deleteMemoryListByIds(List<Long> ids);

    /**
     * 获得长期记忆
     *
     * @param id 编号
     * @return 长期记忆
     */
    AiAgentMemoryDO getMemory(Long id);

    /**
     * 获得长期记忆分页
     *
     * @param pageReqVO 分页查询
     * @return 长期记忆分页
     */
    PageResult<AiAgentMemoryDO> getMemoryPage(AiAgentMemoryPageReqVO pageReqVO);

    // ========== 我的 ==========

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

    // ========== 内部：对话注入使用 ==========

    /**
     * 获得用户在 Agent 下的长期记忆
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
