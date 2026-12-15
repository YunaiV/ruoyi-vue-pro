package cn.iocoder.yudao.module.ai1.service.agent;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentDraftGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentDraftRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.enums.AiPermissionConstants;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI Agent Service 接口
 *
 * @author 芋道源码
 */
public interface AiAgentService {

    // ========== 管理后台 ==========

    /**
     * 删除 Agent，保留已有会话、消息与长期记忆
     *
     * @param id 编号
     */
    void deleteAgent(Long id);

    /**
     * 修改 Agent 状态
     *
     * @param id     编号
     * @param status 状态
     */
    void updateAgentStatus(Long id, Integer status);

    /**
     * 上架、下架 Agent 市场
     *
     * @param id           编号
     * @param publicStatus 是否公开
     */
    void updateAgentPublicStatus(Long id, Boolean publicStatus);

    // ========== 我的 ==========

    /**
     * 创建【我的】Agent
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createAgentMy(@Valid AiAgentSaveReqVO createReqVO, Long userId);

    /**
     * 更新【我的】Agent
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateAgentMy(@Valid AiAgentSaveReqVO updateReqVO, Long userId);

    /**
     * 删除【我的】Agent
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteAgentMy(Long id, Long userId);

    /**
     * 根据描述生成 Agent 草稿：同步调用模型，整份解析校验后一次返回；只返回草稿，不保存
     *
     * @param reqVO 生成请求
     * @param userId 用户编号，用于记录模型请求日志
     * @return 草稿
     */
    AiAgentDraftRespVO generateAgentDraft(@Valid AiAgentDraftGenerateReqVO reqVO, Long userId);

    // ========== 查询 ==========

    /**
     * 获得 Agent
     *
     * @param id 编号
     * @return Agent
     */
    AiAgentDO getAgent(Long id);

    /**
     * 校验 Agent 存在
     *
     * @param id 编号
     * @return Agent
     */
    AiAgentDO validateAgentExists(Long id);

    /**
     * 校验 Agent 可被用户使用（会话、记忆、运行时）：启用，且已公开、属于该用户，或该用户拥有 {@link AiPermissionConstants#AGENT_UPDATE} 权限
     *
     * 租户隔离由多租户插件保证，此处只判断租户内的可见性
     *
     * @param id     编号
     * @param userId 用户编号
     * @return Agent
     */
    AiAgentDO validateAgentUsable(Long id, Long userId);

    /**
     * 判断 Agent 对用户是否可见（不校验启用状态）：已公开、属于该用户，或该用户拥有 {@link AiPermissionConstants#AGENT_UPDATE} 权限
     *
     * @param agent  Agent
     * @param userId 用户编号
     * @return 是否可见
     */
    boolean isAgentVisible(AiAgentDO agent, Long userId);

    /**
     * 获得 Agent 分页
     *
     * @param pageReqVO 分页查询
     * @return Agent 分页
     */
    PageResult<AiAgentDO> getAgentPage(AiAgentPageReqVO pageReqVO);

    /**
     * 获得 Agent 精简列表（控制台筛选使用）：同租户全部 Agent，含私有、关闭的；只包含编号、名称、头像
     *
     * @param status 状态，为空时不过滤
     * @return Agent 列表
     */
    List<AiAgentDO> getAgentSimpleList(Integer status);

    /**
     * 获得用户可用的 Agent 列表：启用，且已公开或属于该用户（面向用户侧，不因控制台权限返回他人的私有 Agent）
     *
     * @param userId 用户编号
     * @return Agent 列表
     */
    List<AiAgentDO> getUsableAgentList(Long userId);

    /**
     * 获得 Agent 列表
     *
     * @param ids 编号集合
     * @return Agent 列表
     */
    List<AiAgentDO> getAgentList(Collection<Long> ids);

    /**
     * 获得 Agent Map
     *
     * @param ids 编号集合
     * @return Agent Map，key 为编号
     */
    default Map<Long, AiAgentDO> getAgentMap(Collection<Long> ids) {
        return convertMap(getAgentList(ids), AiAgentDO::getId);
    }

    // ========== 资源引用 ==========

    /**
     * 获得开启且开启长期记忆的 Agent 列表，用于记忆归档
     *
     * @return Agent 列表
     */
    List<AiAgentDO> getAgentListByMemoryEnabled();

    /**
     * 获得使用指定模型作为默认模型的 Agent 数量
     *
     * @param modelIds 模型编号集合
     * @return Agent 数量；集合为空时为 0
     */
    Long getAgentCountByModelIds(Collection<Long> modelIds);

    /**
     * 获得引用指定技能的 Agent 数量
     *
     * @param skillIds 技能编号集合
     * @return Agent 数量；集合为空时为 0
     */
    Long getAgentCountBySkillIds(Collection<Long> skillIds);

    /**
     * 获得引用指定 MCP 的 Agent 数量
     *
     * @param mcpIds MCP 编号集合
     * @return Agent 数量；集合为空时为 0
     */
    Long getAgentCountByMcpIds(Collection<Long> mcpIds);

    /**
     * 获得引用指定技能的 Agent 列表
     *
     * @param skillIds 技能编号集合
     * @return Agent 列表；集合为空时为空列表
     */
    List<AiAgentDO> getAgentListBySkillIds(Collection<Long> skillIds);

    /**
     * 获得引用指定 MCP 的 Agent 列表
     *
     * @param mcpIds MCP 编号集合
     * @return Agent 列表；集合为空时为空列表
     */
    List<AiAgentDO> getAgentListByMcpIds(Collection<Long> mcpIds);

    /**
     * 获得引用指定工具的 Agent 数量
     *
     * @param toolIds 工具编号集合
     * @return Agent 数量；集合为空时为 0
     */
    Long getAgentCountByToolIds(Collection<Long> toolIds);

    /**
     * 获得引用指定工具的 Agent 列表
     *
     * @param toolIds 工具编号集合
     * @return Agent 列表；集合为空时为空列表
     */
    List<AiAgentDO> getAgentListByToolIds(Collection<Long> toolIds);

    /**
     * 获得引用指定工作流的 Agent 数量
     *
     * @param workflowIds 工作流编号集合
     * @return Agent 数量；集合为空时为 0
     */
    Long getAgentCountByWorkflowIds(Collection<Long> workflowIds);

    /**
     * 获得绑定指定沙箱配置的 Agent 数量
     *
     * @param sandboxConfigId 沙箱配置编号
     * @return Agent 数量
     */
    Long getAgentCountBySandboxConfigId(Long sandboxConfigId);

    /**
     * 获得选用指定敏感词配置的 Agent 数量
     *
     * @param sensitiveWordConfigId 敏感词配置编号
     * @return Agent 数量
     */
    Long getAgentCountBySensitiveWordConfigId(Long sensitiveWordConfigId);

    /**
     * 获得选用指定 Hook 的 Agent 数量
     *
     * @param hookIds Hook 编号集合
     * @return Agent 数量；集合为空时为 0
     */
    Long getAgentCountByHookIds(Collection<Long> hookIds);

    /**
     * 获得选用指定 Hook 的 Agent 列表
     *
     * @param hookIds Hook 编号集合
     * @return Agent 列表；集合为空时为空列表
     */
    List<AiAgentDO> getAgentListByHookIds(Collection<Long> hookIds);

    /**
     * 获得绑定指定沙箱配置的 Agent 列表
     *
     * @param sandboxConfigIds 沙箱配置编号集合
     * @return Agent 列表；集合为空时为空列表
     */
    List<AiAgentDO> getAgentListBySandboxConfigIds(Collection<Long> sandboxConfigIds);

    /**
     * 获得引用指定知识库的 Agent 列表
     *
     * @param knowledgeIds 知识库编号集合
     * @return Agent 列表；集合为空时为空列表
     */
    List<AiAgentDO> getAgentListByKnowledgeIds(Collection<Long> knowledgeIds);

}
