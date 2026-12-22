package cn.iocoder.yudao.module.ai.service.tool;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai.dal.mysql.tool.AiToolMapper;
import cn.iocoder.yudao.module.ai.enums.common.AiScriptTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.script.groovy.AiGroovyScriptExecutor;
import cn.iocoder.yudao.module.ai.framework.ai.core.script.AiScriptExecutor;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.tool.custom.AiCurrentTimeToolFunction;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link AiToolServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import({AiToolServiceImpl.class, AiScriptExecutor.class, AiGroovyScriptExecutor.class,
        AiCurrentTimeToolFunction.class, YudaoAiProperties.class})
public class AiToolServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final Long OTHER_ID = 200L;

    private static final String JS_CODE = "function main(input) { return { sum: input.a + input.b } }";
    private static final String GROOVY_CODE = "import java.util.Map;\n"
            + "public class SumTool {\n"
            + "    public Object execute(Map<String, Object> args) {\n"
            + "        return \"sum=\" + (((Number) args.get(\"a\")).intValue() + ((Number) args.get(\"b\")).intValue());\n"
            + "    }\n"
            + "}\n";

    @Resource
    private AiToolServiceImpl toolService;

    @Resource
    private AiToolMapper toolMapper;
    @Resource
    private YudaoAiProperties aiProperties;

    @MockitoBean
    private AiAgentService agentService;

    @BeforeEach
    public void setUp() {
        aiProperties.getCustomTool().setGroovyEnabled(false);
        aiProperties.getCustomTool().setJavascriptEnabled(true);
    }

    @Test
    public void testCreateToolMy_javascript() {
        // 调用
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE), USER_ID);
        // 断言：归属当前用户、默认不公开；自定义工具不保存 Bean 名称
        AiToolDO tool = toolMapper.selectById(id);
        assertEquals(USER_ID, tool.getUserId());
        assertFalse(tool.getPublicStatus());
        assertEquals("1.0.0", tool.getVersion());
        assertEquals(AiScriptTypeEnum.JAVASCRIPT.getType(), tool.getType());
        assertNull(tool.getBeanName());
        assertEquals(JS_CODE, tool.getScriptCode());
    }

    @Test
    public void testCreateToolMy_javascriptDisabled() {
        // 准备参数：平台关闭 JavaScript 脚本
        aiProperties.getCustomTool().setJavascriptEnabled(false);
        AiToolSaveReqVO reqVO = buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE);

        // 调用，并断言异常：拒绝保存
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), SCRIPT_JAVASCRIPT_DISABLED);
    }

    @Test
    public void testCreateToolMy_codeDuplicate() {
        toolService.createToolMy(buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE), USER_ID);
        // 调用，并断言异常：标识在租户内唯一
        assertServiceException(() -> toolService.createToolMy(
                buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE), OTHER_ID), TOOL_CODE_DUPLICATE, "js_sum");
    }

    @Test
    public void testCreateToolMy_schemaInvalid() {
        AiToolSaveReqVO reqVO = buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE).setInputSchema("[1]");
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), TOOL_SCHEMA_INVALID, "入参 JSON Schema");
    }

    @Test
    public void testCreateToolMy_groovy() {
        AiToolSaveReqVO reqVO = buildSaveReqVO("groovy_sum", AiScriptTypeEnum.GROOVY, GROOVY_CODE);
        // 平台未开启
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), SCRIPT_GROOVY_DISABLED);
        // 平台开启后即可保存，不需要额外的脚本权限
        aiProperties.getCustomTool().setGroovyEnabled(true);
        Long id = toolService.createToolMy(reqVO, USER_ID);
        assertEquals(AiScriptTypeEnum.GROOVY.getType(), toolMapper.selectById(id).getType());
    }

    @Test
    public void testCreateToolMy_groovyCompileFail() {
        aiProperties.getCustomTool().setGroovyEnabled(true);
        AiToolSaveReqVO reqVO = buildSaveReqVO("groovy_sum", AiScriptTypeEnum.GROOVY, "public class Broken {");
        // 调用，并断言：保存时编译，语法错误拒绝保存
        assertEquals(SCRIPT_COMPILE_FAIL.getCode(),
                assertThrows(ServiceException.class,
                        () -> toolService.createToolMy(reqVO, USER_ID)).getCode());
    }

    @Test
    public void testCreateToolMy_typeNotSupported() {
        AiToolSaveReqVO reqVO = buildSaveReqVO("unknown", null, JS_CODE).setType(99);
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), SCRIPT_TYPE_NOT_SUPPORTED, 99);
    }

    @Test
    public void testCreateToolMy_builtinBeanNotExists() {
        AiToolSaveReqVO reqVO = buildSaveReqVO("time", AiScriptTypeEnum.BEAN, null).setBeanName("notExistsBean");
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), TOOL_BEAN_NOT_EXISTS, "notExistsBean");
    }

    @Test
    public void testUpdateToolMy_switchTypeClearsScript() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE), USER_ID);
        // 调用：改为内置工具
        AiToolSaveReqVO reqVO = buildSaveReqVO("js_sum", AiScriptTypeEnum.BEAN, null)
                .setBeanName("currentTimeToolFunction");
        reqVO.setId(id);
        toolService.updateToolMy(reqVO, USER_ID);
        // 断言：脚本字段置空
        AiToolDO tool = toolMapper.selectById(id);
        assertEquals(AiScriptTypeEnum.BEAN.getType(), tool.getType());
        assertEquals("currentTimeToolFunction", tool.getBeanName());
        assertNull(tool.getScriptCode());
        // 非所有者不能更新
        assertServiceException(() -> toolService.updateToolMy(reqVO, OTHER_ID), TOOL_NOT_OWNER);
    }

    @Test
    public void testDeleteToolMy_usedByAgent() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE), USER_ID);
        when(agentService.getAgentCountByToolIds(any())).thenReturn(1L);
        assertServiceException(() -> toolService.deleteToolMy(id, USER_ID), TOOL_USED_BY_AGENT);
        // 未被使用时可删除
        when(agentService.getAgentCountByToolIds(any())).thenReturn(0L);
        toolService.deleteToolMy(id, USER_ID);
        assertNull(toolMapper.selectById(id));
    }

    @Test
    public void testTestToolMy_javascript() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE), USER_ID);
        // 调用
        AiToolTestReqVO reqVO = new AiToolTestReqVO();
        reqVO.setId(id);
        reqVO.setArguments("{\"a\":1,\"b\":2}");
        AiToolTestRespVO respVO = toolService.testToolMy(reqVO, USER_ID);
        // 断言
        assertTrue(respVO.getSuccess());
        assertEquals(3, ((Number) JsonUtils.parseObject(respVO.getResult(), Map.class).get("sum")).intValue());
        // 入参不是 JSON 对象：返回失败，不抛出
        reqVO.setArguments("[1]");
        assertFalse(toolService.testToolMy(reqVO, USER_ID).getSuccess());
    }

    @Test
    public void testExecuteTool_groovy() {
        aiProperties.getCustomTool().setGroovyEnabled(true);
        AiToolDO tool = new AiToolDO().setCode("groovy_sum").setType(AiScriptTypeEnum.GROOVY.getType())
                .setScriptCode(GROOVY_CODE);
        // 调用，并断言：Groovy 加载源码，调用 execute(Map)
        assertEquals("sum=3", toolService.executeTool(tool, "{\"a\":1,\"b\":2}"));
        // 平台关闭后，已保存的 Groovy 脚本也不再执行
        aiProperties.getCustomTool().setGroovyEnabled(false);

        // 调用，并断言异常
        assertServiceException(() -> toolService.executeTool(tool, "{\"a\":1,\"b\":2}"), SCRIPT_GROOVY_DISABLED);
    }

    @Test
    public void testExecuteTool_typeNotSupported() {
        AiToolDO tool = new AiToolDO().setCode("unknown").setType(99).setScriptCode(JS_CODE);
        assertServiceException(() -> toolService.executeTool(tool, "{}"), SCRIPT_TYPE_NOT_SUPPORTED, 99);
    }

    @Test
    public void testExecuteTool_builtin() {
        AiToolDO tool = new AiToolDO().setCode("time").setType(AiScriptTypeEnum.BEAN.getType())
                .setBeanName("currentTimeToolFunction");
        // 调用
        String result = toolService.executeTool(tool, "{\"timezone\":\"Asia/Shanghai\"}");
        // 断言
        assertEquals("Asia/Shanghai", JsonUtils.parseObject(result, Map.class).get("timezone"));
    }

    @Test
    public void testUpdateToolPublicStatus_andUsable() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiScriptTypeEnum.JAVASCRIPT, JS_CODE), USER_ID);
        Long disabledId = toolService.createToolMy(buildSaveReqVO("js_off", AiScriptTypeEnum.JAVASCRIPT, JS_CODE)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()), USER_ID);
        // 停用的工具不能公开
        assertServiceException(() -> toolService.updateToolPublicStatus(disabledId, true), TOOL_PUBLIC_CONDITION_NOT_MET);
        // 未公开：只有所有者可用
        toolService.validateToolListUsable(Collections.singletonList(id), USER_ID);
        assertServiceException(() -> toolService.validateToolListUsable(Collections.singletonList(id), OTHER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "工具", "求和");
        // 公开后：其他用户可用，Agent 运行时按会话用户过滤
        toolService.updateToolPublicStatus(id, true);
        toolService.validateToolListPublic(Collections.singletonList(id));
        AiAgentDO agent = new AiAgentDO().setToolIds(Arrays.asList(id, disabledId));
        List<AiToolDO> list = toolService.getUsableToolList(agent, OTHER_ID);
        assertEquals(1, list.size());
        assertEquals(id, list.get(0).getId());
    }

    private static AiToolSaveReqVO buildSaveReqVO(String code, AiScriptTypeEnum type, String scriptCode) {
        return new AiToolSaveReqVO().setCode(code).setName("求和").setDescription("计算两个数的和")
                .setType(type != null ? type.getType() : null)
                .setScriptCode(scriptCode).setNeedConfirm(false).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

}
