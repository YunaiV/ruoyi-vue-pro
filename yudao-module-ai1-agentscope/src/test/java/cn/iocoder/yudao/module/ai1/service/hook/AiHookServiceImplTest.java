package cn.iocoder.yudao.module.ai1.service.hook;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.hook.AiHookDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.hook.AiHookMapper;
import cn.iocoder.yudao.module.ai1.enums.common.AiScriptTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.script.groovy.AiGroovyScriptExecutor;
import cn.iocoder.yudao.module.ai1.framework.ai.core.script.AiScriptExecutor;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai1.hook.builtin.AiLogAgentHook;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link AiHookServiceImpl} 的单元测试：覆盖内置 Hook 的同步、自定义 Hook 的保存约束、删除约束与 Hook 链的构建
 *
 * @author 芋道源码
 */
@Import({AiHookServiceImpl.class, AiScriptExecutor.class, AiGroovyScriptExecutor.class, AiLogAgentHook.class,
        YudaoAiProperties.class})
public class AiHookServiceImplTest extends BaseDbUnitTest {

    private static final String HOOK_CODE = "import cn.iocoder.yudao.module.ai1.hook.AiAgentHook;\n"
            + "import cn.iocoder.yudao.module.ai1.hook.AiHookContext;\n"
            + "public class DemoHook implements AiAgentHook {\n"
            + "    @Override\n"
            + "    public void beforeModel(AiHookContext context) {\n"
            + "        context.setSystemPrompt(context.getSystemPrompt() + \"|请用中文回答\");\n"
            + "    }\n"
            + "    @Override\n"
            + "    public void beforeTool(AiHookContext context) {\n"
            + "        if (\"delete_file\".equals(context.getToolName())) {\n"
            + "            context.reject(\"不允许删除\");\n"
            + "        }\n"
            + "    }\n"
            + "    @Override\n"
            + "    public void afterTool(AiHookContext context) {\n"
            + "        context.setToolResult(context.getToolResult() + \"（已审计）\");\n"
            + "    }\n"
            + "}\n";
    private static final String SLOW_HOOK_CODE = "import cn.iocoder.yudao.module.ai1.hook.AiAgentHook;\n"
            + "import cn.iocoder.yudao.module.ai1.hook.AiHookContext;\n"
            + "public class SlowHook implements AiAgentHook {\n"
            + "    @Override\n"
            + "    public void beforeModel(AiHookContext context) {\n"
            + "        Thread.sleep(10000);\n"
            + "        context.setSystemPrompt(\"超时之后的改写\");\n"
            + "    }\n"
            + "}\n";
    private static final String NOT_HOOK_CODE = "public class NotHook {\n"
            + "    public Object execute(java.util.Map<String, Object> args) {\n"
            + "        return \"ok\";\n"
            + "    }\n"
            + "}\n";

    @Resource
    private AiHookServiceImpl hookService;

    @Resource
    private AiHookMapper hookMapper;
    @Resource
    private YudaoAiProperties aiProperties;

    @MockitoBean
    private AiAgentService agentService;

    @BeforeEach
    public void setUp() {
        // 默认：平台开启 Groovy 脚本
        aiProperties.getCustomTool().setGroovyEnabled(true);
        aiProperties.getCustomTool().setTimeoutSeconds(30);
        when(agentService.getAgentCountByHookIds(any())).thenReturn(0L);
    }

    // ========== 内置 Hook ==========

    @Test
    public void testGetHookPage_syncBuiltin() {
        // 调用：查询两次
        hookService.getHookPage(new AiHookPageReqVO());
        PageResult<AiHookDO> pageResult = hookService.getHookPage(new AiHookPageReqVO());
        // 断言：内置 Hook 只补一次，默认开启
        assertEquals(1, pageResult.getTotal());
        AiHookDO hook = pageResult.getList().get(0);
        assertEquals("AiLogAgentHook", hook.getName());
        assertEquals(AiScriptTypeEnum.BEAN.getType(), hook.getType());
        assertEquals(AiLogAgentHook.class.getName(), hook.getClassName());
        assertNotNull(hook.getDescription());
        assertNull(hook.getScriptCode());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), hook.getStatus());
    }

    @Test
    public void testGetEnabledHookList_keepBuiltinStatus() {
        // 准备参数：内置 Hook 同步后被停用
        AiHookDO builtin = hookService.getEnabledHookList().get(0);
        hookService.updateHookStatus(builtin.getId(), CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言：再次同步不会重新开启，也不会补出第二条
        assertTrue(hookService.getEnabledHookList().isEmpty());
        assertEquals(1, hookMapper.selectCount());
    }

    @Test
    public void testBuiltinHook_readOnly() {
        // 准备参数
        AiHookDO builtin = hookService.getEnabledHookList().get(0);

        // 调用，并断言：内置 Hook 不能修改、删除
        assertServiceException(() -> hookService.updateHook(buildReqVO().setId(builtin.getId())), HOOK_BUILTIN_READ_ONLY);
        assertServiceException(() -> hookService.deleteHook(builtin.getId()), HOOK_BUILTIN_READ_ONLY);
    }

    // ========== 自定义 Hook ==========

    @Test
    public void testCreateHook() {
        // 调用
        Long id = hookService.createHook(buildReqVO().setName(" 中文回答 ").setDescription("  "));
        // 断言：名称去除首尾空白，空说明按 null 保存，类型固定为 Groovy
        AiHookDO hook = hookMapper.selectById(id);
        assertEquals("中文回答", hook.getName());
        assertNull(hook.getDescription());
        assertEquals(AiScriptTypeEnum.GROOVY.getType(), hook.getType());
        assertNull(hook.getClassName());
        assertEquals(HOOK_CODE, hook.getScriptCode());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), hook.getStatus());
    }

    @Test
    public void testCreateHook_groovyDisabled() {
        // 平台没有开启 Groovy 脚本
        aiProperties.getCustomTool().setGroovyEnabled(false);
        assertServiceException(() -> hookService.createHook(buildReqVO()), SCRIPT_GROOVY_DISABLED);
        assertEquals(0, hookMapper.selectCount());
    }

    @Test
    public void testCreateHook_invalid() {
        // 名称重复
        hookService.createHook(buildReqVO());
        assertServiceException(() -> hookService.createHook(buildReqVO()), HOOK_NAME_DUPLICATE, "中文回答");
        // 脚本的类没有实现 AiAgentHook
        assertServiceException(() -> hookService.createHook(buildReqVO().setName("不是 Hook").setScriptCode(NOT_HOOK_CODE)),
                HOOK_SCRIPT_INVALID);
        // 脚本不能编译
        assertEquals(SCRIPT_COMPILE_FAIL.getCode(), assertThrows(
                ServiceException.class,
                () -> hookService.createHook(buildReqVO().setName("编译失败").setScriptCode("public class {"))).getCode());
        assertEquals(1, hookMapper.selectCount());
    }

    @Test
    public void testSaveHook_builtinName() {
        // 准备参数：内置 Hook 还没有同步进表
        Long id = hookService.createHook(buildReqVO());

        // 调用，并断言异常：新增、编辑都不能占用内置 Hook 的类简单名
        assertServiceException(() -> hookService.createHook(buildReqVO().setName("AiLogAgentHook")),
                HOOK_NAME_DUPLICATE, "AiLogAgentHook");
        assertServiceException(() -> hookService.updateHook(buildReqVO().setId(id).setName("AiLogAgentHook")),
                HOOK_NAME_DUPLICATE, "AiLogAgentHook");
        // 断言：没有新增，名称没有被改
        assertEquals(1, hookMapper.selectCount());
        assertEquals("中文回答", hookMapper.selectById(id).getName());
    }

    @Test
    public void testSaveReqVO_invalid() {
        // 断言：请求结构合法时通过
        ValidationUtils.validate(buildReqVO());
        // 断言：名称、脚本代码必填
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildReqVO().setName(" ")));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildReqVO().setScriptCode("")));
    }

    @Test
    public void testUpdateHook() {
        // 准备参数
        Long id = hookService.createHook(buildReqVO().setDescription("追加回答语言"));

        // 调用：清空说明、停用
        hookService.updateHook(buildReqVO().setId(id).setName("英文回答").setDescription(null)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 断言
        AiHookDO hook = hookMapper.selectById(id);
        assertEquals("英文回答", hook.getName());
        assertNull(hook.getDescription());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), hook.getStatus());
        // 断言：不存在
        assertServiceException(() -> hookService.updateHook(buildReqVO().setId(id + 100)), HOOK_NOT_EXISTS);
    }

    @Test
    public void testDeleteHook() {
        // 准备参数
        Long id = hookService.createHook(buildReqVO());

        // 调用，并断言：仍被 Agent 选用时禁止删除
        when(agentService.getAgentCountByHookIds(Collections.singleton(id))).thenReturn(1L);
        assertServiceException(() -> hookService.deleteHook(id), HOOK_USED_BY_AGENT);
        // 调用，并断言：没有 Agent 选用时可以删除
        when(agentService.getAgentCountByHookIds(Collections.singleton(id))).thenReturn(0L);
        hookService.deleteHook(id);
        assertNull(hookMapper.selectById(id));
    }

    @Test
    public void testDeleteHook_groovyDisabled() {
        // 准备参数：保存之后平台关闭 Groovy 脚本
        Long id = hookService.createHook(buildReqVO());
        aiProperties.getCustomTool().setGroovyEnabled(false);

        // 调用
        hookService.deleteHook(id);
        // 断言：删除不执行脚本，照常删除
        assertNull(hookMapper.selectById(id));
    }

    @Test
    public void testValidateHookListUsable() {
        // 准备参数
        Long enabledId = hookService.createHook(buildReqVO());
        Long disabledId = hookService.createHook(buildReqVO().setName("已停用").setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言
        hookService.validateHookListUsable(Collections.emptyList());
        hookService.validateHookListUsable(Collections.singletonList(enabledId));
        assertServiceException(() -> hookService.validateHookListUsable(Arrays.asList(enabledId, disabledId)),
                HOOK_NOT_USABLE, "已停用");
        assertServiceException(() -> hookService.validateHookListUsable(Collections.singletonList(disabledId + 100)),
                HOOK_NOT_USABLE, disabledId + 100);
    }

    // ========== 运行时 ==========

    @Test
    public void testBuildAgentHookChain_empty() {
        // 断言：没有选用、选用的都不可用时是空链
        assertTrue(hookService.buildAgentHookChain(new AiAgentDO().setId(1L), 2L, 3L, 4L).isEmpty());
        Long disabledId = hookService.createHook(buildReqVO().setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertTrue(hookService.buildAgentHookChain(new AiAgentDO().setId(1L)
                .setHookIds(Arrays.asList(disabledId, disabledId + 100)), 2L, 3L, 4L).isEmpty());
    }

    @Test
    public void testBuildAgentHookChain() {
        // 准备参数：自定义 Hook + 内置 Hook
        Long customId = hookService.createHook(buildReqVO());
        Long builtinId = hookService.getEnabledHookList().stream()
                .filter(hook -> AiScriptTypeEnum.isBean(hook.getType())).findFirst().get().getId();
        AiAgentDO agent = new AiAgentDO().setId(1L).setHookIds(Arrays.asList(customId, builtinId));

        // 调用
        AiAgentHookChain chain = hookService.buildAgentHookChain(agent, 2L, 3L, 4L);
        // 断言：模型执行前改写系统指令
        assertFalse(chain.isEmpty());
        assertEquals("系统指令|请用中文回答", chain.beforeModel("系统指令", "你好"));
        chain.afterModel("回复");
        // 断言：工具执行后改写结果
        assertEquals("结果（已审计）", chain.aroundTool("read_file", "{}", input -> "结果"));
        // 断言：工具执行前拒绝
        AtomicInteger calls = new AtomicInteger();
        assertEquals("工具调用被 Hook 拒绝：不允许删除", chain.aroundTool("delete_file", "{}", input -> {
            calls.incrementAndGet();
            return "结果";
        }));
        assertEquals(0, calls.get());
    }

    @Test
    public void testBuildAgentHookChain_groovyDisabled() {
        // 准备参数：保存之后平台关闭 Groovy 脚本
        Long customId = hookService.createHook(buildReqVO());
        aiProperties.getCustomTool().setGroovyEnabled(false);

        // 调用，并断言：自定义 Hook 加载失败被跳过
        assertTrue(hookService.buildAgentHookChain(new AiAgentDO().setId(1L)
                .setHookIds(Collections.singletonList(customId)), 2L, 3L, 4L).isEmpty());
    }

    @Test
    public void testBuildAgentHookChain_typeNotSupported() {
        // 准备参数：Hook 只支持 Bean、Groovy，其它类型的记录不加载
        AiHookDO hook = new AiHookDO().setName("JS Hook").setType(AiScriptTypeEnum.JAVASCRIPT.getType())
                .setScriptCode(HOOK_CODE).setStatus(CommonStatusEnum.ENABLE.getStatus());
        hookMapper.insert(hook);

        // 调用，并断言：未知类型被拒绝加载，跳过后为空链
        assertTrue(hookService.buildAgentHookChain(new AiAgentDO().setId(1L)
                .setHookIds(Collections.singletonList(hook.getId())), 2L, 3L, 4L).isEmpty());
    }

    @Test
    public void testBuildAgentHookChain_timeout() {
        // 准备参数：Hook 执行超过超时时间
        aiProperties.getCustomTool().setTimeoutSeconds(1);
        Long slowId = hookService.createHook(buildReqVO().setName("超时").setScriptCode(SLOW_HOOK_CODE));
        Long customId = hookService.createHook(buildReqVO());
        AiAgentDO agent = new AiAgentDO().setId(1L).setHookIds(ImmutableList.of(slowId, customId));

        // 调用，并断言：超时的 Hook 被跳过，之后的 Hook 照常执行
        assertEquals("系统指令|请用中文回答", hookService.buildAgentHookChain(agent, 2L, 3L, 4L).beforeModel("系统指令", "你好"));
    }

    private static AiHookSaveReqVO buildReqVO() {
        return new AiHookSaveReqVO().setName("中文回答").setDescription("要求模型用中文回答")
                .setScriptCode(HOOK_CODE).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

}
