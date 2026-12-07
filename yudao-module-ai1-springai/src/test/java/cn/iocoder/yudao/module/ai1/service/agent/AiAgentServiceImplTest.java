package cn.iocoder.yudao.module.ai1.service.agent;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentDraftGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentDraftRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.agent.AiAgentMapper;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiAgentServiceImpl} 的单元测试：重点覆盖 Agent 可见性（公开、私有、管理员）与归属规则
 *
 * @author 芋道源码
 */
@Import(AiAgentServiceImpl.class)
public class AiAgentServiceImplTest extends BaseDbUnitTest {

    private static final Long OWNER_ID = 100L;
    private static final Long OTHER_ID = 200L;
    private static final Long MANAGER_ID = 1L;

    @Resource
    private AiAgentServiceImpl agentService;

    @Resource
    private AiAgentMapper agentMapper;

    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiSkillService skillService;
    @MockitoBean
    private AiMcpService mcpService;
    @MockitoBean
    private AiKnowledgeService knowledgeService;
    @MockitoBean
    private AiRequestLogService requestLogService;
    @MockitoBean
    private PermissionCommonApi permissionApi;
    @MockitoBean
    private AiSandboxConfigService sandboxConfigService;

    // ========== 可见性 ==========

    @Test
    public void testValidateAgentUsable_public() {
        AiAgentDO agent = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        // 任意用户可用，无需管理员权限
        assertEquals(agent.getId(), agentService.validateAgentUsable(agent.getId(), OTHER_ID).getId());
        verifyNoInteractions(permissionApi);
    }

    @Test
    public void testValidateAgentUsable_privateOwner() {
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertEquals(agent.getId(), agentService.validateAgentUsable(agent.getId(), OWNER_ID).getId());
    }

    @Test
    public void testValidateAgentUsable_privateOther() {
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertServiceException(() -> agentService.validateAgentUsable(agent.getId(), OTHER_ID),
                AGENT_NOT_ACCESSIBLE, agent.getName());
    }

    @Test
    public void testValidateAgentUsable_privateOthersForManager() {
        // 他人创建、未公开的 Agent：其他普通用户不可用，Agent 管理员可用（按 ai1:agent:update 权限）
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        mockManager(MANAGER_ID);

        assertEquals(agent.getId(), agentService.validateAgentUsable(agent.getId(), MANAGER_ID).getId());
        assertServiceException(() -> agentService.validateAgentUsable(agent.getId(), OTHER_ID),
                AGENT_NOT_ACCESSIBLE, agent.getName());
    }

    @Test
    public void testValidateAgentUsable_disableEvenForManager() {
        AiAgentDO agent = insertAgent(MANAGER_ID, true, CommonStatusEnum.DISABLE.getStatus());
        mockManager(MANAGER_ID);
        assertServiceException(() -> agentService.validateAgentUsable(agent.getId(), MANAGER_ID),
                AGENT_DISABLE, agent.getName());
    }

    @Test
    public void testValidateAgentUsable_notExists() {
        assertServiceException(() -> agentService.validateAgentUsable(-1L, OWNER_ID), AGENT_NOT_EXISTS);
    }

    @Test
    public void testIsAgentVisible() {
        AiAgentDO privateAgent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        mockManager(MANAGER_ID);

        assertFalse(agentService.isAgentVisible(null, OWNER_ID));
        assertTrue(agentService.isAgentVisible(privateAgent, OWNER_ID));
        assertTrue(agentService.isAgentVisible(privateAgent, MANAGER_ID));
        assertFalse(agentService.isAgentVisible(privateAgent, OTHER_ID));
        // 未登录（userId 为空）不拥有任何 Agent，看不到私有 Agent
        assertFalse(agentService.isAgentVisible(privateAgent, null));
    }

    @Test
    public void testGetUsableAgentList_user() {
        AiAgentDO publicAgent = insertAgent(OTHER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        AiAgentDO ownAgent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        insertAgent(OTHER_ID, false, CommonStatusEnum.ENABLE.getStatus()); // 他人私有
        insertAgent(MANAGER_ID, false, CommonStatusEnum.ENABLE.getStatus()); // 管理员私有
        insertAgent(OWNER_ID, true, CommonStatusEnum.DISABLE.getStatus()); // 停用

        List<AiAgentDO> list = agentService.getUsableAgentList(OWNER_ID);
        assertEquals(Set.of(publicAgent.getId(), ownAgent.getId()), convertSet(list, AiAgentDO::getId));
    }

    @Test
    public void testGetUsableAgentList_manager() {
        AiAgentDO publicAgent = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        AiAgentDO otherAgent = insertAgent(OTHER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        AiAgentDO ownerAgent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        insertAgent(OTHER_ID, true, CommonStatusEnum.DISABLE.getStatus()); // 停用
        mockManager(MANAGER_ID);

        // 用户侧列表不因 ai1:agent:update 返回他人的私有 Agent；控制台走分页查询
        List<AiAgentDO> list = agentService.getUsableAgentList(MANAGER_ID);
        assertEquals(Set.of(publicAgent.getId()), convertSet(list, AiAgentDO::getId));
        assertFalse(convertSet(list, AiAgentDO::getId).contains(otherAgent.getId()));
        assertFalse(convertSet(list, AiAgentDO::getId).contains(ownerAgent.getId()));
    }

    @Test
    public void testGetAgentSimpleList() {
        // 超过 100 条、含他人私有、关闭的 Agent
        List<AiAgentDO> batch = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            batch.add(new AiAgentDO().setName("批量-" + i).setCategory(0).setSort(0).setUserId(OTHER_ID)
                    .setPublicStatus(false).setStatus(CommonStatusEnum.ENABLE.getStatus())
                    .setProviderId(10L).setModelId(20L).setSystemPrompt("你是助手")
                    .setSkillEnabled(false).setMcpEnabled(false).setKnowledgeEnabled(false)
                    .setWebSearchEnabled(false).setMemoryEnabled(false));
        }
        agentMapper.insertBatch(batch);
        AiAgentDO disabled = insertAgent(OWNER_ID, false, CommonStatusEnum.DISABLE.getStatus());

        // 状态为空：全部返回，不分页；按 sort 升序、id 降序；只查询编号、名称
        List<AiAgentDO> all = agentService.getAgentSimpleList(null);
        assertEquals(102, all.size());
        assertEquals(disabled.getId(), all.get(0).getId());
        assertNotNull(all.get(0).getName());
        assertNull(all.get(0).getSystemPrompt());
        // 按状态过滤
        List<AiAgentDO> enabled = agentService.getAgentSimpleList(CommonStatusEnum.ENABLE.getStatus());
        assertEquals(101, enabled.size());
        assertFalse(convertSet(enabled, AiAgentDO::getId).contains(disabled.getId()));
    }

    // ========== 创建、修改、删除 ==========

    @Test
    public void testCreateAgentMy_ownerAndPrivate() {
        // 创建的 Agent 强制为不公开、启用
        Long id = agentService.createAgentMy(buildSaveReqVO(), OWNER_ID);
        AiAgentDO agent = agentMapper.selectById(id);
        assertEquals(OWNER_ID, agent.getUserId());
        assertFalse(agent.getPublicStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), agent.getStatus());
        assertNull(agent.getCode()); // 普通 Agent 不设置内置标识
    }

    @Test
    public void testCreateAgentMy_maxTokensLimitedByModel() {
        // 最大 Token 数不能超过默认模型的输出上限；等于上限可以保存
        when(modelService.validateChatModel(10L, 20L)).thenReturn(new AiModelDO().setId(20L).setMaxOutputTokens(4096));
        AiAgentSaveReqVO reqVO = buildSaveReqVO();
        reqVO.setMaxTokens(4097);
        assertServiceException(() -> agentService.createAgentMy(reqVO, OWNER_ID), AGENT_MAX_TOKENS_EXCEED, 4096);

        reqVO.setMaxTokens(4096);
        assertEquals(Integer.valueOf(4096), agentMapper.selectById(agentService.createAgentMy(reqVO, OWNER_ID)).getMaxTokens());

        // 历史数据里模型的上限是 0：按没有配置处理，不拦截 Agent 的保存
        when(modelService.validateChatModel(10L, 20L)).thenReturn(new AiModelDO().setId(20L).setMaxOutputTokens(0));
        reqVO.setMaxTokens(8000);
        assertEquals(Integer.valueOf(8000), agentMapper.selectById(agentService.createAgentMy(reqVO, OWNER_ID)).getMaxTokens());
    }

    @Test
    public void testCreateAgentMy_keepDisabledCapabilityBinding() {
        // 能力关闭时保留绑定（HTML：关闭时保留已选绑定），新增的绑定仍须是本人或已公开的资源
        Long id = agentService.createAgentMy(buildSaveReqVO().setSkillEnabled(false).setSkillIds(List.of(1L, 2L))
                .setKnowledgeEnabled(false).setKnowledgeBaseIds(List.of(3L)), OWNER_ID);
        AiAgentDO agent = agentMapper.selectById(id);
        assertFalse(agent.getSkillEnabled());
        assertEquals(List.of(1L, 2L), agent.getSkillIds());
        assertEquals(List.of(3L), agent.getKnowledgeBaseIds());
        verify(skillService).validateSkillListUsable(eq(List.of(1L, 2L)), eq(OWNER_ID));
        verify(knowledgeService).validateKnowledgeListUsable(eq(List.of(3L)), eq(OWNER_ID));
    }

    @Test
    public void testCreateAgentMy_bindOthersPrivateResource() {
        // 别人的私有资源不可绑定：资源校验失败时整体拒绝保存
        doThrow(exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", 3L)).when(knowledgeService)
                .validateKnowledgeListUsable(any(), eq(OWNER_ID));
        assertServiceException(() -> agentService.createAgentMy(buildSaveReqVO().setKnowledgeEnabled(true)
                .setKnowledgeBaseIds(List.of(3L)), OWNER_ID), AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", 3L);
    }

    @Test
    public void testUpdateAgentMy_disableCapabilityKeepsBinding() {
        // 关闭能力后保存：绑定列表原样保留，已有绑定不再校验
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setMcpEnabled(true).setMcpIds(List.of(5L)));
        agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId()).setMcpEnabled(false).setMcpIds(List.of(5L)), OWNER_ID);

        AiAgentDO dbAgent = agentMapper.selectById(agent.getId());
        assertFalse(dbAgent.getMcpEnabled());
        assertEquals(List.of(5L), dbAgent.getMcpIds());
        verify(mcpService).validateMcpListUsable(eq(Collections.emptyList()), eq(OWNER_ID));
    }

    @Test
    public void testUpdateAgentMy_publicNewBindingMustBePublic() {
        // 公开 Agent 编辑：新增的绑定只允许公开资源，旧引用按原资格保留
        AiAgentDO agent = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setSkillEnabled(true).setSkillIds(List.of(1L)));
        doThrow(exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", 2L)).when(skillService)
                .validateSkillListPublic(eq(List.of(2L)));

        assertServiceException(() -> agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId())
                .setSkillEnabled(true).setSkillIds(List.of(1L, 2L)), OWNER_ID), AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", 2L);
        // 旧引用 1 不再按仅公开校验
        verify(skillService, never()).validateSkillListPublic(eq(List.of(1L)));
    }

    @Test
    public void testUpdateAgentMy_publicCapabilityEnabledRevalidatesUnchangedBinding() {
        // 公开 Agent：能力关闭期间保留的旧绑定，false -> true 时即使绑定 ID 未变，也要重新校验全部绑定都是公开资源
        AiAgentDO agent = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setSkillEnabled(false).setSkillIds(List.of(1L))
                .setMcpEnabled(false).setMcpIds(List.of(2L)).setKnowledgeEnabled(false).setKnowledgeBaseIds(List.of(3L)));
        doThrow(exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", 3L)).when(knowledgeService)
                .validateKnowledgeListPublic(eq(List.of(3L)));

        assertServiceException(() -> agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId())
                .setSkillEnabled(true).setSkillIds(List.of(1L)).setMcpEnabled(true).setMcpIds(List.of(2L))
                .setKnowledgeEnabled(true).setKnowledgeBaseIds(List.of(3L)), OWNER_ID), AGENT_RESOURCE_NOT_ACCESSIBLE, "知识库", 3L);
        // 三类绑定都按「仅公开」重新校验
        verify(skillService).validateSkillListPublic(eq(List.of(1L)));
        verify(mcpService).validateMcpListPublic(eq(List.of(2L)));
        verify(knowledgeService).validateKnowledgeListPublic(eq(List.of(3L)));
        // 校验失败：不保存
        assertFalse(agentMapper.selectById(agent.getId()).getKnowledgeEnabled());
    }

    @Test
    public void testUpdateAgentMy_publicCapabilityAlreadyEnabledOnlyChecksNewBinding() {
        // 能力本来就开启：不重复校验未变的旧绑定
        AiAgentDO agent = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setSkillEnabled(true).setSkillIds(List.of(1L)));

        agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId()).setSkillEnabled(true).setSkillIds(List.of(1L)), OWNER_ID);
        verify(skillService, never()).validateSkillListPublic(any());
    }

    @Test
    public void testUpdateAgentPublicStatus_privateBindingRejected() {
        // 上架时绑定的资源必须是公开资源：所有者的私有资源不能随公开 Agent 暴露
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setSkillEnabled(true).setSkillIds(List.of(1L)));
        doThrow(exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", 1L)).when(skillService)
                .validateSkillListPublic(eq(List.of(1L)));

        assertServiceException(() -> agentService.updateAgentPublicStatus(agent.getId(), true),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", 1L);
        assertFalse(agentMapper.selectById(agent.getId()).getPublicStatus());
    }

    @Test
    public void testUpdateAgentPublicStatus_disabledCapabilityBindingNotChecked() {
        // 能力关闭的绑定不参与上架校验
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setSkillEnabled(false).setSkillIds(List.of(1L)));

        agentService.updateAgentPublicStatus(agent.getId(), true);
        assertTrue(agentMapper.selectById(agent.getId()).getPublicStatus());
        verify(skillService, never()).validateSkillListPublic(any());
    }

    @Test
    public void testCreateAgentMy_skillRequired() {
        assertServiceException(() -> agentService.createAgentMy(buildSaveReqVO().setSkillEnabled(true)
                .setSkillIds(Collections.emptyList()), OWNER_ID), AGENT_SKILL_REQUIRED);
    }

    @Test
    public void testCreateAgentMy_knowledgeRequired() {
        assertServiceException(() -> agentService.createAgentMy(buildSaveReqVO().setKnowledgeEnabled(true)
                .setKnowledgeBaseIds(Collections.emptyList()), OWNER_ID), AGENT_KNOWLEDGE_REQUIRED);
    }

    @Test
    public void testCreateAgentMy_knowledgeBound() {
        Long id = agentService.createAgentMy(buildSaveReqVO().setKnowledgeEnabled(true)
                .setKnowledgeBaseIds(List.of(3L, 4L)), OWNER_ID);
        AiAgentDO agent = agentMapper.selectById(id);
        assertTrue(agent.getKnowledgeEnabled());
        assertEquals(List.of(3L, 4L), agent.getKnowledgeBaseIds());
        verify(knowledgeService).validateKnowledgeListUsable(eq(List.of(3L, 4L)), eq(OWNER_ID));
    }

    @Test
    public void testCreateAgentMy_subAgent() {
        // 开启时至少选择一个
        assertServiceException(() -> agentService.createAgentMy(buildSaveReqVO().setSubAgentEnabled(true)
                .setSubAgentIds(Collections.emptyList()), OWNER_ID), AGENT_SUB_AGENT_REQUIRED);
        // 不能选择他人的私有 Agent
        AiAgentDO others = insertAgent(OTHER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertServiceException(() -> agentService.createAgentMy(buildSaveReqVO().setSubAgentEnabled(true)
                .setSubAgentIds(List.of(others.getId())), OWNER_ID), AGENT_NOT_ACCESSIBLE, others.getName());
        // 可以选择本人的 Agent
        AiAgentDO mine = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        Long id = agentService.createAgentMy(buildSaveReqVO().setSubAgentEnabled(true)
                .setSubAgentIds(List.of(mine.getId())), OWNER_ID);
        AiAgentDO agent = agentMapper.selectById(id);
        assertTrue(agent.getSubAgentEnabled());
        assertEquals(List.of(mine.getId()), agent.getSubAgentIds());
        // 可以选择自己：与选择其他 Agent 同样校验可用
        agentService.updateAgentMy(buildSaveReqVO().setId(id).setSubAgentEnabled(true)
                .setSubAgentIds(List.of(id, mine.getId())), OWNER_ID);
        assertEquals(List.of(id, mine.getId()), agentMapper.selectById(id).getSubAgentIds());
        // 自己已停用：与选择停用的其他 Agent 一致，开启子 Agent 时保存失败
        agentMapper.updateById(new AiAgentDO().setId(id).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertServiceException(() -> agentService.updateAgentMy(buildSaveReqVO().setId(id).setSubAgentEnabled(true)
                .setSubAgentIds(List.of(id)), OWNER_ID), AGENT_DISABLE, agentMapper.selectById(id).getName());
    }

    @Test
    public void testUpdateAgentMy_notOwner() {
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        // 管理员也不能通过"我的"接口修改他人 Agent，需走管理端接口
        mockManager(MANAGER_ID);
        assertServiceException(() -> agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId()), MANAGER_ID),
                AGENT_NOT_ACCESSIBLE, agent.getName());
    }

    @Test
    public void testUpdateAgentMy_publicStillEditable() {
        // 公开状态不影响本人修改，且修改后保持公开
        AiAgentDO agent = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId()).setName("新名称"), OWNER_ID);
        AiAgentDO dbAgent = agentMapper.selectById(agent.getId());
        assertEquals("新名称", dbAgent.getName());
        assertTrue(dbAgent.getPublicStatus());
    }

    @Test
    public void testUpdateAgentMy_keepOwnerAndPublicStatus() {
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setCode("default"));
        agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId()).setName("新名称"), OWNER_ID);
        AiAgentDO dbAgent = agentMapper.selectById(agent.getId());
        assertEquals("新名称", dbAgent.getName());
        assertEquals(OWNER_ID, dbAgent.getUserId());
        assertFalse(dbAgent.getPublicStatus());
        // 内置标识不随保存覆盖：改名后 code 不变
        assertEquals("default", dbAgent.getCode());
    }

    @Test
    public void testUpdateAgentPublicStatus_revalidateResources() {
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        AiAgentDO updateObj = new AiAgentDO().setId(agent.getId()).setMcpEnabled(true).setMcpIds(List.of(5L));
        updateObj.setCreator(String.valueOf(OWNER_ID));
        agentMapper.updateById(updateObj);

        agentService.updateAgentPublicStatus(agent.getId(), true);
        AiAgentDO dbAgent = agentMapper.selectById(agent.getId());
        assertTrue(dbAgent.getPublicStatus());
        // 管理员上架不改变归属与创建者
        assertEquals(OWNER_ID, dbAgent.getUserId());
        assertEquals(String.valueOf(OWNER_ID), dbAgent.getCreator());
        // 所有者校验传真实 userId；公开 Agent 的绑定只能是公开资源
        verify(mcpService).validateMcpListUsable(eq(List.of(5L)), eq(OWNER_ID));
        verify(mcpService).validateMcpListPublic(eq(List.of(5L)));
    }

    @Test
    public void testDeleteAgent_onlyAgent() {
        // 只删除 Agent：会话、消息、长期记忆不再级联删除（本服务不再依赖会话、记忆服务）
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        AiAgentDO other = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        agentService.deleteAgent(agent.getId());
        assertNull(agentMapper.selectById(agent.getId()));
        assertNotNull(agentMapper.selectById(other.getId()));
    }

    @Test
    public void testDeleteAgentMy_notOwner() {
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        assertServiceException(() -> agentService.deleteAgentMy(agent.getId(), OTHER_ID),
                AGENT_NOT_ACCESSIBLE, agent.getName());
        // 请求人为空不拥有任何 Agent
        assertServiceException(() -> agentService.deleteAgentMy(agent.getId(), null),
                AGENT_NOT_ACCESSIBLE, agent.getName());
        assertNotNull(agentMapper.selectById(agent.getId()));
    }

    // ========== 草稿生成 ==========

    @Test
    public void testGenerateAgentDraft_success() {
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        ChatModel chatModel = mockDraftModel(requestLog);
        // 整份输出为完整 JSON（含转义字符、花括号和数组），直接解析，不再剥离围栏、不截断
        ChatResponse response = chatResponse("{\"name\": \" 售后助手 \", \"description\": \"解答 \\\"退换货\\\" {问题}\","
                + " \"welcomeMessage\": \"你好\", \"presetQuestions\": [\"如何退货？\", \" \", \"运费谁出？\"],"
                + " \"systemPrompt\": \"你是售后客服\\n- 先确认订单号\"}");
        when(chatModel.call(any(Prompt.class))).thenReturn(response);

        AiAgentDraftRespVO draft = agentService.generateAgentDraft(new AiAgentDraftGenerateReqVO().setDescription("售后"), OWNER_ID);

        // 原样返回，由 Agent 表单编辑，保存时再由 AiAgentSaveReqVO 校验
        assertEquals(" 售后助手 ", draft.getName());
        assertEquals("解答 \"退换货\" {问题}", draft.getDescription());
        assertEquals("你好", draft.getWelcomeMessage());
        assertEquals(List.of("如何退货？", " ", "运费谁出？"), draft.getPresetQuestions());
        assertEquals("你是售后客服\n- 先确认订单号", draft.getSystemPrompt());
        // 只调用一次模型；用量由采集 Advisor 按第一轮填充，成功日志只记一次
        verify(chatModel, times(1)).call(any(Prompt.class));
        verify(requestLogService).setCreateReqDTO(same(requestLog), same(response), eq("round:1"));
        verify(requestLogService, times(1)).createRequestLogAsync(same(requestLog));
        assertEquals(AiRequestLogStatusEnum.SUCCESS.getStatus(), requestLog.getStatus());
        // 请求日志归属到调用者
        verify(requestLogService).buildCreateReqDTO(any(), eq(OWNER_ID), eq(AiRequestLogBizTypeEnum.AGENT_DRAFT),
                isNull(), any(AiModelDO.class));
        // 草稿不落库
        assertEquals(0, agentMapper.selectCount());
    }

    @Test
    public void testGenerateAgentDraft_invalidDraft() {
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        ChatModel chatModel = mockDraftModel(requestLog);
        ChatResponse response = chatResponse("{\"name\": \"只有名称\"}");
        when(chatModel.call(any(Prompt.class))).thenReturn(response);

        assertServiceException(() -> agentService.generateAgentDraft(new AiAgentDraftGenerateReqVO().setDescription("售后"), OWNER_ID),
                AGENT_DRAFT_GENERATE_FAIL, "模型返回的内容无法解析，请重试");
        // 用量照常填充，失败日志只记一次；草稿不落库
        verify(requestLogService).setCreateReqDTO(same(requestLog), same(response), eq("round:1"));
        verify(requestLogService, times(1)).createRequestLogAsync(same(requestLog));
        assertEquals(AiRequestLogStatusEnum.FAIL.getStatus(), requestLog.getStatus());
        assertEquals("模型返回的内容无法解析", requestLog.getErrorMessage());
        assertEquals(0, agentMapper.selectCount());
    }

    @Test
    public void testGenerateAgentDraft_notJson() {
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        ChatModel chatModel = mockDraftModel(requestLog);
        // 带代码块围栏的输出不是完整 JSON，直接解析失败
        ChatResponse response = chatResponse("```json\n{\"name\": \"售后助手\", \"systemPrompt\": \"你是售后客服\"}\n```");
        when(chatModel.call(any(Prompt.class))).thenReturn(response);

        assertServiceException(() -> agentService.generateAgentDraft(new AiAgentDraftGenerateReqVO().setDescription("售后"), OWNER_ID),
                AGENT_DRAFT_GENERATE_FAIL, "模型返回的内容无法解析，请重试");
        verify(requestLogService, times(1)).createRequestLogAsync(same(requestLog));
        assertEquals(AiRequestLogStatusEnum.FAIL.getStatus(), requestLog.getStatus());
        assertEquals(0, agentMapper.selectCount());
    }

    @Test
    public void testGenerateAgentDraft_modelError() {
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        ChatModel chatModel = mockDraftModel(requestLog);
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("provider boom"));

        // 返回用户可读的文案，不透出提供商的异常信息
        assertServiceException(() -> agentService.generateAgentDraft(new AiAgentDraftGenerateReqVO().setDescription("售后"), OWNER_ID),
                AGENT_DRAFT_GENERATE_FAIL, "模型调用失败，请稍后重试");
        verify(requestLogService, never()).setCreateReqDTO(any(), any(ChatResponse.class), any());
        verify(requestLogService, times(1)).createRequestLogAsync(same(requestLog));
        assertEquals(AiRequestLogStatusEnum.FAIL.getStatus(), requestLog.getStatus());
        assertEquals("provider boom", requestLog.getErrorMessage());
        assertEquals(0, agentMapper.selectCount());
    }

    @Test
    public void testGenerateAgentDraft_logTaskRejected() {
        // 请求日志任务被线程池拒绝：只记录错误，成功的草稿照常返回
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        ChatModel chatModel = mockDraftModel(requestLog);
        when(chatModel.call(any(Prompt.class))).thenReturn(chatResponse("{\"name\": \"售后助手\", \"systemPrompt\": \"你是售后客服\"}"));
        doThrow(new TaskRejectedException("rejected")).when(requestLogService).createRequestLogAsync(same(requestLog));

        AiAgentDraftRespVO draft = agentService.generateAgentDraft(new AiAgentDraftGenerateReqVO().setDescription("售后"), OWNER_ID);
        assertEquals("售后助手", draft.getName());
        verify(requestLogService, times(1)).createRequestLogAsync(same(requestLog));
    }

    @Test
    public void testGenerateAgentDraft_logTaskRejectedKeepsBusinessError() {
        // 请求日志任务被拒绝：失败场景仍抛出原业务异常，而不是 TaskRejectedException
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        ChatModel chatModel = mockDraftModel(requestLog);
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("provider boom"));
        doThrow(new TaskRejectedException("rejected")).when(requestLogService).createRequestLogAsync(same(requestLog));

        assertServiceException(() -> agentService.generateAgentDraft(new AiAgentDraftGenerateReqVO().setDescription("售后"), OWNER_ID),
                AGENT_DRAFT_GENERATE_FAIL, "模型调用失败，请稍后重试");
    }

    private ChatModel mockDraftModel(AiRequestLogCreateReqDTO requestLog) {
        AiModelDO model = new AiModelDO().setId(20L).setProviderId(10L).setModel("gpt").setPlatform(AiPlatformEnum.OPENAI.getPlatform());
        when(modelService.getRequiredDefaultModel(eq(AiModelTypeEnum.CHAT.getType()))).thenReturn(model);
        ChatModel chatModel = mock(ChatModel.class);
        when(modelService.getChatModel(eq(20L))).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(any(), eq(OWNER_ID), eq(AiRequestLogBizTypeEnum.AGENT_DRAFT), isNull(), same(model)))
                .thenReturn(requestLog);
        return chatModel;
    }

    private static ChatResponse chatResponse(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    // ========== 引用统计 ==========

    @Test
    public void testGetAgentCountBySkillIdsAndMcpIds() {
        // mock 数据：两个 Agent 分别引用不同的技能、MCP
        AiAgentDO first = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(first.getId()).setSkillIds(List.of(1L, 12L)).setMcpIds(List.of(5L)));
        AiAgentDO second = insertAgent(OWNER_ID, true, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(second.getId()).setSkillIds(List.of(2L)).setMcpIds(List.of(5L, 6L)));

        // 技能：按编号精确匹配，多个编号命中任意一个即计数
        assertEquals(1L, agentService.getAgentCountBySkillIds(Collections.singleton(12L)));
        assertEquals(2L, agentService.getAgentCountBySkillIds(List.of(1L, 2L)));
        assertEquals(0L, agentService.getAgentCountBySkillIds(Collections.singleton(120L))); // 不是前缀匹配
        assertEquals(0L, agentService.getAgentCountBySkillIds(Collections.emptyList()));
        // MCP
        assertEquals(2L, agentService.getAgentCountByMcpIds(Collections.singleton(5L)));
        assertEquals(1L, agentService.getAgentCountByMcpIds(Collections.singleton(6L)));
        assertEquals(0L, agentService.getAgentCountByMcpIds(Collections.singleton(7L)));
        assertEquals(0L, agentService.getAgentCountByMcpIds(Collections.emptyList()));
    }

    // ========== 工具方法 ==========

    @Test
    public void testCreateAgentMy_sandboxValidated() {
        // 绑定沙箱：须为编辑人可用的配置；不可用时不保存
        doThrow(exception(SANDBOX_CONFIG_NOT_USABLE, "开发沙箱")).when(sandboxConfigService)
                .validateSandboxConfigUsable(eq(9L), eq(OWNER_ID));
        assertServiceException(() -> agentService.createAgentMy(buildSaveReqVO().setSandboxConfigId(9L), OWNER_ID),
                SANDBOX_CONFIG_NOT_USABLE, "开发沙箱");

        Long id = agentService.createAgentMy(buildSaveReqVO().setSandboxConfigId(8L), OWNER_ID);
        assertEquals(8L, agentMapper.selectById(id).getSandboxConfigId());
        verify(sandboxConfigService).validateSandboxConfigUsable(eq(8L), eq(OWNER_ID));
    }

    @Test
    public void testUpdateAgentMy_sandboxRevalidatedAndCleared() {
        AiAgentDO agent = insertAgent(OWNER_ID, false, CommonStatusEnum.ENABLE.getStatus());
        agentMapper.updateById(new AiAgentDO().setId(agent.getId()).setSandboxConfigId(8L));

        // 调用：未改动的旧绑定同样校验；配置已停用（不可用）时不能保存，须清空或改选
        doThrow(exception(SANDBOX_CONFIG_NOT_USABLE, "开发沙箱")).when(sandboxConfigService)
                .validateSandboxConfigUsable(eq(8L), eq(OWNER_ID));
        assertServiceException(() -> agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId()).setSandboxConfigId(8L), OWNER_ID),
                SANDBOX_CONFIG_NOT_USABLE, "开发沙箱");
        assertEquals(8L, agentMapper.selectById(agent.getId()).getSandboxConfigId());
        // 调用：选择「无」时置空，不校验沙箱
        agentService.updateAgentMy(buildSaveReqVO().setId(agent.getId()).setSandboxConfigId(null), OWNER_ID);
        assertNull(agentMapper.selectById(agent.getId()).getSandboxConfigId());
        assertEquals(0L, agentService.getAgentCountBySandboxConfigId(8L));
    }

    private void mockManager(Long userId) {
        when(permissionApi.hasAnyPermissions(eq(userId), eq(AiPermissionConstants.AGENT_UPDATE))).thenReturn(true);
    }

    private AiAgentDO insertAgent(Long userId, boolean publicStatus, Integer status) {
        AiAgentDO agent = new AiAgentDO().setName("Agent-" + System.nanoTime()).setCategory(0).setSort(0)
                .setUserId(userId).setPublicStatus(publicStatus).setStatus(status)
                .setProviderId(10L).setModelId(20L).setSystemPrompt("你是助手")
                .setSkillEnabled(false).setMcpEnabled(false).setKnowledgeEnabled(false)
                .setWebSearchEnabled(false).setMemoryEnabled(false);
        agentMapper.insert(agent);
        return agent;
    }

    private static AiAgentSaveReqVO buildSaveReqVO() {
        AiAgentSaveReqVO reqVO = new AiAgentSaveReqVO();
        reqVO.setName("测试 Agent");
        reqVO.setProviderId(10L);
        reqVO.setModelId(20L);
        reqVO.setSystemPrompt("你是助手");
        reqVO.setCategory(0);
        return reqVO;
    }

}
