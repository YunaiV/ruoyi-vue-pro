package cn.iocoder.yudao.module.ai.tool.skill;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.tool.ToolCallback;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSkillToolProvider} 的单元测试类
 *
 * 重点：Agent 未开启技能、会话用户没有可用技能时不提供 read_skill，也不追加技能清单
 *
 * @author 芋道源码
 */
public class AiSkillToolProviderTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Long AGENT_ID = 10L;
    private static final Long SKILL_ID = 1024L;

    @InjectMocks
    private AiSkillToolProvider skillToolProvider;

    @Mock
    private AiSkillService skillService;
    @Mock
    private AiSkillFileService skillFileService;

    @Test
    public void testGetToolCallbacks_skillDisabled() {
        // 准备参数：Agent 关闭了技能，但保留着绑定
        AiToolContext context = buildContext(false);

        // 调用
        List<ToolCallback> callbacks = skillToolProvider.getToolCallbacks(context);
        // 断言：不提供工具，也不查询技能
        assertTrue(callbacks.isEmpty());
        assertTrue(context.getToolTitles().isEmpty());
        verifyNoInteractions(skillService);
    }

    @Test
    public void testGetToolCallbacks_noUsableSkill() {
        // 准备参数
        AiToolContext context = buildContext(true);
        // mock 方法（绑定的技能对会话用户都不可用）
        when(skillService.getUsableSkillList(context.getAgent(), USER_ID)).thenReturn(Collections.emptyList());

        // 调用
        List<ToolCallback> callbacks = skillToolProvider.getToolCallbacks(context);
        // 断言
        assertTrue(callbacks.isEmpty());
        assertTrue(context.getToolTitles().isEmpty());
    }

    @Test
    public void testGetToolCallbacks_success() {
        // 准备参数
        AiToolContext context = buildContext(true);
        // mock 方法（会话用户可用的技能）
        when(skillService.getUsableSkillList(context.getAgent(), USER_ID))
                .thenReturn(Collections.singletonList(buildSkill()));

        // 调用
        List<ToolCallback> callbacks = skillToolProvider.getToolCallbacks(context);
        // 断言：只提供 read_skill，并登记展示标题
        assertEquals(1, callbacks.size());
        assertEquals(AiSkillToolCallback.NAME, callbacks.get(0).getToolDefinition().name());
        assertEquals(AiSkillToolCallback.TITLE, context.getToolTitles().get(AiSkillToolCallback.NAME));
    }

    @Test
    public void testGetToolCallbacks_sandbox() {
        // 准备参数：Agent 绑定了沙箱
        AiSandboxRuntimeBO sandbox = AiSandboxRuntimeBO.builder().readEnabled(true).build();
        AiToolContext context = AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).sandbox(sandbox)
                .agent(buildContext(true).getAgent()).build();

        // 调用：沙箱提供文件读取时，技能由沙箱的快照提供，不提供 read_skill，也不查询技能
        assertTrue(skillToolProvider.getToolCallbacks(context).isEmpty());
        verifyNoInteractions(skillService);

        // 调用：沙箱关闭了文件读取，没有快照，仍提供 read_skill
        sandbox.setReadEnabled(false);
        when(skillService.getUsableSkillList(context.getAgent(), USER_ID))
                .thenReturn(Collections.singletonList(buildSkill()));
        List<ToolCallback> callbacks = skillToolProvider.getToolCallbacks(context);
        // 断言
        assertEquals(1, callbacks.size());
        assertEquals(AiSkillToolCallback.NAME, callbacks.get(0).getToolDefinition().name());
    }

    @Test
    public void testGetSystemPrompt_noToolCallback() {
        // 准备参数
        AiToolContext context = buildContext(true);

        // 调用
        String prompt = skillToolProvider.getSystemPrompt(context, Collections.emptyList());
        // 断言：没有工具时不追加技能清单，也不查询技能
        assertNull(prompt);
        verifyNoInteractions(skillService, skillFileService);
    }

    @Test
    public void testGetSystemPrompt_success() {
        // 准备参数
        AiToolContext context = buildContext(true);
        // mock 方法（会话用户可用的技能）
        when(skillService.getUsableSkillList(context.getAgent(), USER_ID))
                .thenReturn(Collections.singletonList(buildSkill()));
        // mock 方法（SKILL.md 头信息里的模型说明）
        when(skillFileService.getSkillDescriptionMap(Collections.singletonList(SKILL_ID)))
                .thenReturn(Collections.singletonMap(SKILL_ID, "给模型看的说明"));

        // 调用
        String prompt = skillToolProvider.getSystemPrompt(context, skillToolProvider.getToolCallbacks(context));
        // 断言：清单使用头信息里的模型说明
        assertNotNull(prompt);
        assertTrue(prompt.contains("- order-skill：给模型看的说明\n"), prompt);
    }

    private static AiToolContext buildContext(boolean skillEnabled) {
        AiAgentDO agent = new AiAgentDO().setId(AGENT_ID).setSkillEnabled(skillEnabled)
                .setSkillIds(Collections.singletonList(SKILL_ID));
        return AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).agent(agent).build();
    }

    private static AiSkillDO buildSkill() {
        return new AiSkillDO().setId(SKILL_ID).setName("order-skill").setDescription("技能简介");
    }

}
