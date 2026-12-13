package cn.iocoder.yudao.module.ai1.service.agent;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentDraftGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentDraftRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.agent.AiAgentMapper;
import cn.iocoder.yudao.module.ai1.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.advisor.AiRequestLogAdvisor;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;

/**
 * AI Agent Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiAgentServiceImpl implements AiAgentService {

    /**
     * 草稿生成的系统指令
     */
    private static final String DRAFT_SYSTEM_PROMPT = "你是 Agent 配置助手。请根据用户对 Agent 的描述，生成一份 Agent 配置草稿。\n"
            + "只输出一个 JSON 对象，不要输出解释或代码块围栏，字段如下：\n"
            + "- name：名称，不超过 20 个字\n"
            + "- description：一句话描述，不超过 100 个字\n"
            + "- welcomeMessage：欢迎语，不超过 100 个字\n"
            + "- presetQuestions：预设问题数组，3 到 5 条，每条不超过 30 个字\n"
            + "- systemPrompt：系统指令，包含角色定位、能力边界、回答风格与注意事项，使用 Markdown，不超过 1500 个字";
    /**
     * 草稿生成的温度
     */
    private static final double DRAFT_TEMPERATURE = 0.7;
    /**
     * 草稿生成的最大 Token 数
     */
    private static final int DRAFT_MAX_TOKENS = 8192;

    @Resource
    private AiAgentMapper agentMapper;

    @Resource
    private AiModelService modelService;
    @Resource
    private AiSkillService skillService;
    @Resource
    private AiMcpService mcpService;
    @Resource
    private AiKnowledgeService knowledgeService;
    @Resource
    private AiRequestLogService requestLogService;
    @Resource
    private AiSandboxConfigService sandboxConfigService;

    @Resource
    private PermissionCommonApi permissionApi;

    // ========== 管理后台 ==========

    @Override
    public void deleteAgent(Long id) {
        // 1. 校验存在
        validateAgentExists(id);

        // 2. 只删除 Agent
        agentMapper.deleteById(id);
    }

    @Override
    public void updateAgentStatus(Long id, Integer status) {
        // 1. 校验存在
        validateAgentExists(id);

        // 2. 更新状态
        agentMapper.updateById(new AiAgentDO().setId(id).setStatus(status));
    }

    @Override
    public void updateAgentPublicStatus(Long id, Boolean publicStatus) {
        // 1. 校验存在；上架时重新校验绑定资源仍可用，且开启能力的绑定只能是已公开的资源（公开 Agent 不得绑定所有者的私有资源）
        AiAgentDO agent = validateAgentExists(id);
        if (Boolean.TRUE.equals(publicStatus)) {
            validateAgentResourceList(null, agent);
            validateAgentPublicResourceList(null, agent);
        }

        // 2. 更新
        agentMapper.updateById(new AiAgentDO().setId(id).setPublicStatus(publicStatus));
    }

    // ========== 我的 ==========

    @Override
    public Long createAgentMy(AiAgentSaveReqVO createReqVO, Long userId) {
        // 1. 构建并校验：属于当前用户，默认开启、不公开
        AiAgentDO agent = buildAgent(createReqVO).setId(null).setUserId(userId).setPublicStatus(false)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        validateAgentConfig(null, agent);

        // 2. 插入
        agentMapper.insert(agent);
        return agent.getId();
    }

    @Override
    public void updateAgentMy(AiAgentSaveReqVO updateReqVO, Long userId) {
        // 1. 构建并校验：归属沿用原 Agent，资源按所有者校验
        AiAgentDO existing = validateAgentEditable(updateReqVO.getId(), userId);
        AiAgentDO updateObj = buildAgent(updateReqVO).setUserId(existing.getUserId());
        validateAgentConfig(existing, updateObj);

        // 2. 更新：归属保持原值，公开状态、状态不允许修改；沙箱配置选择「无」时置空
        agentMapper.updateForSave(updateObj);
    }

    @Override
    public void deleteAgentMy(Long id, Long userId) {
        validateAgentEditable(id, userId);
        deleteAgent(id);
    }

    /**
     * 校验 Agent 存在，且由该用户创建；不是创建者时抛出不可访问
     */
    private AiAgentDO validateAgentEditable(Long id, Long userId) {
        AiAgentDO agent = validateAgentExists(id);
        if (userId == null || ObjUtil.notEqual(agent.getUserId(), userId)) {
            throw exception(AGENT_NOT_ACCESSIBLE, agent.getName());
        }
        return agent;
    }

    /**
     * 根据描述生成 Agent 草稿：同步调用模型一次，整份解析后返回；草稿不保存为 Agent，记录模型请求日志
     */
    @Override
    public AiAgentDraftRespVO generateAgentDraft(AiAgentDraftGenerateReqVO reqVO, Long userId) {
        // 1. 组装请求：指定模型时校验为启用的对话模型，否则使用默认对话模型
        AiModelDO model = reqVO.getModelId() != null ? modelService.validateChatModel(null, reqVO.getModelId())
                : modelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
        ChatModel chatModel = modelService.getChatModel(model.getId());
        Prompt prompt = buildDraftPrompt(model, reqVO.getDescription());
        AiRequestLogCreateReqDTO requestLog = requestLogService.buildCreateReqDTO(IdUtil.fastUUID(), userId,
                AiRequestLogBizTypeEnum.AGENT_DRAFT, null, model);

        // 2. 同步调用模型，由同一请求的采集 Advisor 记录用量；离开 try 时先关闭采集，再记录请求日志
        String content;
        try (AiRequestLogAdvisor requestLogAdvisor = new AiRequestLogAdvisor(requestLogService, requestLog)) {
            ChatResponse response = requestLogAdvisor.call(chatModel, prompt);
            content = AiChatUtils.getChatResponseContent(response);
        } catch (Exception ex) {
            log.warn("[generateAgentDraft][模型({}) 生成草稿失败]", model.getId(), ex);
            createDraftRequestLog(requestLog, AiRequestLogStatusEnum.FAIL, ex);
            throw exception(AGENT_DRAFT_GENERATE_FAIL, "模型调用失败，请稍后重试");
        }

        // 3. 解析应答并记录成功日志
        AiAgentDraftRespVO draft = parseDraft(content, requestLog);
        createDraftRequestLog(requestLog, AiRequestLogStatusEnum.SUCCESS, null);
        return draft;
    }

    /**
     * 构建草稿生成的提示词：系统指令 + 用户描述，温度与最大 Token 数固定
     */
    private static Prompt buildDraftPrompt(AiModelDO model, String description) {
        ChatOptions options = AiChatUtils.buildChatOptions(AiPlatformEnum.validatePlatform(model.getPlatform()),
                model.getModel(), DRAFT_TEMPERATURE, DRAFT_MAX_TOKENS);
        return new Prompt(List.of(new SystemMessage(DRAFT_SYSTEM_PROMPT), new UserMessage(description)), options);
    }

    /**
     * 解析模型返回的草稿：按完整 JSON 解析；解析失败或缺少名称、系统指令时，记录失败日志并抛出
     */
    private AiAgentDraftRespVO parseDraft(String content, AiRequestLogCreateReqDTO requestLog) {
        // 1. 解析完整 JSON：不再剥离代码块围栏、前后多余文字
        AiAgentDraftRespVO draft;
        try {
            draft = JsonUtils.parseObject(content, AiAgentDraftRespVO.class);
        } catch (Exception ex) {
            createDraftRequestLog(requestLog, AiRequestLogStatusEnum.FAIL, ex);
            throw exception(AGENT_DRAFT_GENERATE_FAIL, "模型返回的内容无法解析，请重试");
        }
        // 2. 校验必填字段
        if (draft == null || StrUtil.isBlank(draft.getName()) || StrUtil.isBlank(draft.getSystemPrompt())) {
            createDraftRequestLog(requestLog, AiRequestLogStatusEnum.FAIL, new IllegalStateException("模型返回的内容无法解析"));
            throw exception(AGENT_DRAFT_GENERATE_FAIL, "模型返回的内容无法解析，请重试");
        }
        return draft;
    }

    /**
     * 记录草稿生成的模型请求日志：填充状态与失败原因后异步写入，写入任务被拒绝时只记录日志
     */
    private void createDraftRequestLog(AiRequestLogCreateReqDTO requestLog, AiRequestLogStatusEnum status, Throwable error) {
        requestLog.setStatus(status.getStatus());
        if (error != null) {
            requestLog.setErrorMessage(StrUtil.blankToDefault(error.getMessage(), error.getClass().getName()));
        }
        // 异步写入：写入失败只在后台记录日志；线程池拒绝时在此记录，不影响草稿返回或原业务异常
        try {
            requestLogService.createRequestLogAsync(requestLog);
        } catch (TaskRejectedException ex) {
            log.error("[createDraftRequestLog][requestId({}) 请求日志任务被拒绝]", requestLog.getRequestId(), ex);
        }
    }

    // ========== 查询 ==========

    @Override
    public AiAgentDO getAgent(Long id) {
        return agentMapper.selectById(id);
    }

    @Override
    public AiAgentDO validateAgentExists(Long id) {
        AiAgentDO agent = agentMapper.selectById(id);
        if (agent == null) {
            throw exception(AGENT_NOT_EXISTS);
        }
        return agent;
    }

    @Override
    public AiAgentDO validateAgentUsable(Long id, Long userId) {
        AiAgentDO agent = validateAgentExists(id);
        if (CommonStatusEnum.isDisable(agent.getStatus())) {
            throw exception(AGENT_DISABLE, agent.getName());
        }
        if (!isAgentVisible(agent, userId)) {
            throw exception(AGENT_NOT_ACCESSIBLE, agent.getName());
        }
        return agent;
    }

    @Override
    public boolean isAgentVisible(AiAgentDO agent, Long userId) {
        if (agent == null) {
            return false;
        }
        if (Boolean.TRUE.equals(agent.getPublicStatus())
                || (userId != null && ObjUtil.equals(agent.getUserId(), userId))) {
            return true;
        }
        return hasAgentUpdatePermission(userId);
    }

    /**
     * 用户是否拥有 {@link AiPermissionConstants#AGENT_UPDATE} 权限：按传入的用户编号判断，会话运行时、归档等场景没有登录上下文
     */
    private boolean hasAgentUpdatePermission(Long userId) {
        return userId != null && permissionApi.hasAnyPermissions(userId, AiPermissionConstants.AGENT_UPDATE);
    }

    @Override
    public PageResult<AiAgentDO> getAgentPage(AiAgentPageReqVO pageReqVO) {
        return agentMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiAgentDO> getAgentSimpleList(Integer status) {
        return agentMapper.selectSimpleListByStatus(status);
    }

    @Override
    public List<AiAgentDO> getUsableAgentList(Long userId) {
        return agentMapper.selectListByStatusAndOwnerOrPublic(CommonStatusEnum.ENABLE.getStatus(), userId);
    }

    @Override
    public List<AiAgentDO> getAgentListByMemoryEnabled() {
        return agentMapper.selectListByStatusAndMemoryEnabled(CommonStatusEnum.ENABLE.getStatus(), true);
    }

    @Override
    public List<AiAgentDO> getAgentList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return agentMapper.selectByIds(ids);
    }

    // ========== 资源引用 ==========

    @Override
    public Long getAgentCountByModelIds(Collection<Long> modelIds) {
        if (CollUtil.isEmpty(modelIds)) {
            return 0L;
        }
        return agentMapper.selectCountByModelIds(modelIds);
    }

    @Override
    public Long getAgentCountBySkillIds(Collection<Long> skillIds) {
        if (CollUtil.isEmpty(skillIds)) {
            return 0L;
        }
        return agentMapper.selectCountBySkillIds(skillIds);
    }

    @Override
    public Long getAgentCountByMcpIds(Collection<Long> mcpIds) {
        if (CollUtil.isEmpty(mcpIds)) {
            return 0L;
        }
        return agentMapper.selectCountByMcpIds(mcpIds);
    }

    @Override
    public List<AiAgentDO> getAgentListBySkillIds(Collection<Long> skillIds) {
        return agentMapper.selectListBySkillIds(skillIds);
    }

    @Override
    public List<AiAgentDO> getAgentListByMcpIds(Collection<Long> mcpIds) {
        return agentMapper.selectListByMcpIds(mcpIds);
    }

    @Override
    public Long getAgentCountBySandboxConfigId(Long sandboxConfigId) {
        return agentMapper.selectCountBySandboxConfigId(sandboxConfigId);
    }

    @Override
    public List<AiAgentDO> getAgentListBySandboxConfigIds(Collection<Long> sandboxConfigIds) {
        if (CollUtil.isEmpty(sandboxConfigIds)) {
            return Collections.emptyList();
        }
        return agentMapper.selectListBySandboxConfigIds(sandboxConfigIds);
    }

    @Override
    public List<AiAgentDO> getAgentListByKnowledgeIds(Collection<Long> knowledgeIds) {
        return agentMapper.selectListByKnowledgeIds(knowledgeIds);
    }

    // ========== 校验与构建 ==========

    /**
     * 校验 Agent 配置：对话模型属于默认供应商；开启的能力至少选择一个资源，且资源可被 Agent 创建者使用
     *
     * @param existing 保存前的 Agent，创建时为 null
     * @param agent    待保存的 Agent，归属已赋值
     */
    private void validateAgentConfig(AiAgentDO existing, AiAgentDO agent) {
        // 1.1 校验默认模型：启用的对话模型，且属于默认供应商
        AiModelDO model = modelService.validateChatModel(agent.getProviderId(), agent.getModelId());
        // 1.2 最大 Token 数不能超过默认模型的输出上限；会话改选其它模型时，运行时再按实际模型收紧。
        // 历史数据里模型的上限可能为空或 0：按没有配置处理，不拦截
        if (agent.getMaxTokens() != null && model.getMaxOutputTokens() != null && model.getMaxOutputTokens() > 0
                && agent.getMaxTokens() > model.getMaxOutputTokens()) {
            throw exception(AGENT_MAX_TOKENS_EXCEED, model.getMaxOutputTokens());
        }
        // 2. 校验绑定的资源：开启的能力至少选择一个，且资源可被 Agent 创建者使用
        validateAgentResourceList(existing, agent);
        // 3. 已公开的 Agent 编辑时，新增的绑定只允许公开资源
        if (existing != null && Boolean.TRUE.equals(existing.getPublicStatus())) {
            validateAgentPublicResourceList(existing, agent);
        }
    }

    /**
     * 校验绑定的资源：开启的能力至少选择一个，且绑定的资源「属于 Agent 创建者或已公开」
     *
     * 能力关闭时保留绑定（不校验已有的、仅校验本次新增的），运行时再按开关与会话用户决定是否加载
     *
     * @param existing 保存前的 Agent，创建、上架时为 null
     * @param agent    待校验的 Agent，按其归属（创建者）校验资源
     */
    private void validateAgentResourceList(AiAgentDO existing, AiAgentDO agent) {
        Long userId = agent.getUserId();
        // 1. 校验技能
        validateBinding(agent.getSkillEnabled(), agent.getSkillIds(), existing != null ? existing.getSkillIds() : null, AGENT_SKILL_REQUIRED,
                ids -> skillService.validateSkillListUsable(ids, userId));
        // 2. 校验 MCP
        validateBinding(agent.getMcpEnabled(), agent.getMcpIds(), existing != null ? existing.getMcpIds() : null, AGENT_MCP_REQUIRED,
                ids -> mcpService.validateMcpListUsable(ids, userId));
        // 3. 校验知识库
        validateBinding(agent.getKnowledgeEnabled(), agent.getKnowledgeBaseIds(), existing != null ? existing.getKnowledgeBaseIds() : null,
                AGENT_KNOWLEDGE_REQUIRED, ids -> knowledgeService.validateKnowledgeListUsable(ids, userId));
        // 4. 校验子 Agent：可被 Agent 创建者使用，可以选择自己；嵌套（含自己委派自己）只在运行时按最大深度限制，保存时不裁剪
        validateBinding(agent.getSubAgentEnabled(), agent.getSubAgentIds(), existing != null ? existing.getSubAgentIds() : null,
                AGENT_SUB_AGENT_REQUIRED, ids -> ids.forEach(id -> validateAgentUsable(id, userId)));
        // 5. 校验沙箱配置：与其它资源一致，绑定的配置须已开启、已接入，且编辑人在可用用户内；不可用时须清空或改选后才能保存。
        // 会话执行时仍按会话的实际用户再校验
        if (agent.getSandboxConfigId() != null) {
            sandboxConfigService.validateSandboxConfigUsable(agent.getSandboxConfigId(), userId);
        }
    }

    /**
     * 校验单项能力的绑定：开启时至少选择一个，并校验全部绑定；关闭时只校验本次新增的绑定
     *
     * @param enabled      能力开关
     * @param ids          本次绑定的资源编号
     * @param oldIds       保存前绑定的资源编号，创建、上架时为 null
     * @param requiredCode 开启但未选择资源时的错误码
     * @param validator    资源可用性校验
     */
    private static void validateBinding(Boolean enabled, List<Long> ids, List<Long> oldIds, ErrorCode requiredCode,
                                        Consumer<Collection<Long>> validator) {
        // 1. 开启时至少选择一个
        boolean on = Boolean.TRUE.equals(enabled);
        if (on && CollUtil.isEmpty(ids)) {
            throw exception(requiredCode);
        }
        // 2. 校验可用：开启时校验全部，关闭时只校验新增的（排除旧列表中出现过的全部编号）
        validator.accept(on ? ids : CollUtil.subtractToList(ids, oldIds));
    }

    /**
     * 公开 Agent 的绑定只允许同租户已公开且启用的资源：上架时校验开启能力的全部绑定，公开期间编辑时只校验新增的绑定（旧引用按原资格保留）
     *
     * @param existing 保存前的 Agent，上架时为 null
     */
    private void validateAgentPublicResourceList(AiAgentDO existing, AiAgentDO agent) {
        // 1. 校验技能：只允许已公开且启用的技能
        validatePublicBinding(existing, agent.getSkillEnabled(), existing != null ? existing.getSkillEnabled() : null,
                agent.getSkillIds(), existing != null ? existing.getSkillIds() : null,
                skillService::validateSkillListPublic);
        // 2. 校验 MCP：只允许已公开且启用的 MCP
        validatePublicBinding(existing, agent.getMcpEnabled(), existing != null ? existing.getMcpEnabled() : null,
                agent.getMcpIds(), existing != null ? existing.getMcpIds() : null,
                mcpService::validateMcpListPublic);
        // 3. 校验知识库：只允许已公开且启用的知识库
        validatePublicBinding(existing, agent.getKnowledgeEnabled(), existing != null ? existing.getKnowledgeEnabled() : null,
                agent.getKnowledgeBaseIds(), existing != null ? existing.getKnowledgeBaseIds() : null,
                knowledgeService::validateKnowledgeListPublic);
    }

    /**
     * 能力开关由关闭变为开启时，即使绑定 ID 未变，也要重新校验全部绑定（关闭期间保留的旧绑定可能已不是公开资源）
     */
    private static void validatePublicBinding(AiAgentDO existing, Boolean enabled, Boolean oldEnabled,
                                              List<Long> ids, List<Long> oldIds,
                                              Consumer<Collection<Long>> validator) {
        // 1. 计算需要校验的绑定：上架时只校验开启的能力；由关闭变为开启时校验全部；其余只校验新增的
        boolean on = Boolean.TRUE.equals(enabled);
        Collection<Long> toValidate;
        if (existing == null) {
            toValidate = on ? ids : null;
        } else if (on && !Boolean.TRUE.equals(oldEnabled)) {
            toValidate = ids;
        } else {
            toValidate = CollUtil.subtractToList(ids, oldIds);
        }
        // 2. 只允许已公开且启用的资源
        if (CollUtil.isNotEmpty(toValidate)) {
            validator.accept(toValidate);
        }
    }

    /**
     * 构建 Agent：布尔开关为空时按关闭处理；能力关闭时保留已绑定的资源，运行时仅按开关决定是否加载
     */
    private static AiAgentDO buildAgent(AiAgentSaveReqVO reqVO) {
        return BeanUtils.toBean(reqVO, AiAgentDO.class, agent -> agent
                .setSkillEnabled(Boolean.TRUE.equals(reqVO.getSkillEnabled()))
                .setMcpEnabled(Boolean.TRUE.equals(reqVO.getMcpEnabled()))
                .setKnowledgeEnabled(Boolean.TRUE.equals(reqVO.getKnowledgeEnabled()))
                .setWebSearchEnabled(Boolean.TRUE.equals(reqVO.getWebSearchEnabled()))
                .setMemoryEnabled(Boolean.TRUE.equals(reqVO.getMemoryEnabled()))
                .setSubAgentEnabled(Boolean.TRUE.equals(reqVO.getSubAgentEnabled()))
                .setSubAgentIds(CollUtil.emptyIfNull(reqVO.getSubAgentIds()))
                .setSkillIds(CollUtil.emptyIfNull(reqVO.getSkillIds()))
                .setMcpIds(CollUtil.emptyIfNull(reqVO.getMcpIds()))
                .setKnowledgeBaseIds(CollUtil.emptyIfNull(reqVO.getKnowledgeBaseIds()))
                .setPresetQuestions(filterList(CollUtil.emptyIfNull(reqVO.getPresetQuestions()), StrUtil::isNotBlank))
                .setCategory(ObjUtil.defaultIfNull(reqVO.getCategory(), 0))
                .setSort(ObjUtil.defaultIfNull(reqVO.getSort(), 0)));
    }

}
