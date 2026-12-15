package cn.iocoder.yudao.module.ai1.service.tool;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.tool.vo.AiToolSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.tool.vo.AiToolTestReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.tool.vo.AiToolTestRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.tool.AiToolMapper;
import cn.iocoder.yudao.module.ai1.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai1.enums.tool.AiToolScriptLangEnum;
import cn.iocoder.yudao.module.ai1.enums.tool.AiToolTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.tool.custom.AiCurrentTimeToolFunction;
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
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link AiToolServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import({AiToolServiceImpl.class, AiToolScriptExecutor.class, AiCurrentTimeToolFunction.class, YudaoAiProperties.class})
public class AiToolServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final Long OTHER_ID = 200L;

    private static final String JS_CODE = "function main(input) { return { sum: input.a + input.b } }";
    private static final String JAVA_CODE = """
            import java.util.Map;
            public class SumTool {
                public Object execute(Map<String, Object> args) {
                    return "sum=" + (((Number) args.get("a")).intValue() + ((Number) args.get("b")).intValue());
                }
            }
            """;

    @Resource
    private AiToolServiceImpl toolService;

    @Resource
    private AiToolMapper toolMapper;
    @Resource
    private YudaoAiProperties aiProperties;

    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;

    @BeforeEach
    public void setUp() {
        aiProperties.getCustomTool().setJavaEnabled(false);
    }

    @Test
    public void testCreateToolMy_javascript() {
        // 调用
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE), USER_ID);
        // 断言：归属当前用户、默认不公开；自定义工具不保存 Bean 名称
        AiToolDO tool = toolMapper.selectById(id);
        assertEquals(USER_ID, tool.getUserId());
        assertFalse(tool.getPublicStatus());
        assertEquals("1.0.0", tool.getVersion());
        assertNull(tool.getBeanName());
        assertEquals(JS_CODE, tool.getScriptCode());
    }

    @Test
    public void testCreateToolMy_codeDuplicate() {
        toolService.createToolMy(buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE), USER_ID);
        // 调用，并断言：标识在租户内唯一
        assertServiceException(() -> toolService.createToolMy(
                buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE), OTHER_ID), TOOL_CODE_DUPLICATE, "js_sum");
    }

    @Test
    public void testCreateToolMy_schemaInvalid() {
        AiToolSaveReqVO reqVO = buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE).setInputSchema("[1]");
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), TOOL_SCHEMA_INVALID, "入参 JSON Schema");
    }

    @Test
    public void testCreateToolMy_javaDisabledOrForbidden() {
        AiToolSaveReqVO reqVO = buildSaveReqVO("java_sum", AiToolScriptLangEnum.JAVA, JAVA_CODE);
        // 平台未开启
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), TOOL_JAVA_DISABLED);
        // 平台开启、没有权限
        aiProperties.getCustomTool().setJavaEnabled(true);
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), TOOL_JAVA_FORBIDDEN);
    }

    @Test
    public void testCreateToolMy_javaCompileFail() {
        aiProperties.getCustomTool().setJavaEnabled(true);
        when(securityFrameworkService.hasPermission(AiPermissionConstants.TOOL_JAVA)).thenReturn(true);
        AiToolSaveReqVO reqVO = buildSaveReqVO("java_sum", AiToolScriptLangEnum.JAVA, "public class Broken {");
        // 调用，并断言：保存时编译，语法错误拒绝保存
        assertEquals(TOOL_SCRIPT_COMPILE_FAIL.getCode(),
                assertThrows(ServiceException.class,
                        () -> toolService.createToolMy(reqVO, USER_ID)).getCode());
    }

    @Test
    public void testCreateToolMy_builtinBeanNotExists() {
        AiToolSaveReqVO reqVO = buildSaveReqVO("time", null, null).setToolType(AiToolTypeEnum.BUILTIN.getType())
                .setBeanName("notExistsBean");
        assertServiceException(() -> toolService.createToolMy(reqVO, USER_ID), TOOL_BEAN_NOT_EXISTS, "notExistsBean");
    }

    @Test
    public void testUpdateToolMy_switchTypeClearsScript() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE), USER_ID);
        // 调用：改为内置工具
        AiToolSaveReqVO reqVO = buildSaveReqVO("js_sum", null, null).setToolType(AiToolTypeEnum.BUILTIN.getType())
                .setBeanName("currentTimeToolFunction");
        reqVO.setId(id);
        toolService.updateToolMy(reqVO, USER_ID);
        // 断言：脚本字段置空
        AiToolDO tool = toolMapper.selectById(id);
        assertEquals("currentTimeToolFunction", tool.getBeanName());
        assertNull(tool.getScriptLang());
        assertNull(tool.getScriptCode());
        // 非所有者不能更新
        assertServiceException(() -> toolService.updateToolMy(reqVO, OTHER_ID), TOOL_NOT_OWNER);
    }

    @Test
    public void testDeleteToolMy_usedByAgent() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE), USER_ID);
        when(agentService.getAgentCountByToolIds(any())).thenReturn(1L);
        assertServiceException(() -> toolService.deleteToolMy(id, USER_ID), TOOL_USED_BY_AGENT);
        // 未被使用时可删除
        when(agentService.getAgentCountByToolIds(any())).thenReturn(0L);
        toolService.deleteToolMy(id, USER_ID);
        assertNull(toolMapper.selectById(id));
    }

    @Test
    public void testTestToolMy_javascript() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE), USER_ID);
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
    public void testExecuteTool_java() {
        aiProperties.getCustomTool().setJavaEnabled(true);
        AiToolDO tool = new AiToolDO().setCode("java_sum").setToolType(AiToolTypeEnum.CUSTOM.getType())
                .setScriptLang(AiToolScriptLangEnum.JAVA.getLang()).setScriptCode(JAVA_CODE);
        // 调用，并断言：Groovy 加载 Java 源码，调用 execute(Map)
        assertEquals("sum=3", toolService.executeTool(tool, "{\"a\":1,\"b\":2}"));
        // 平台关闭后，已保存的 JAVA 脚本也不再执行
        aiProperties.getCustomTool().setJavaEnabled(false);
        assertServiceException(() -> toolService.executeTool(tool, "{\"a\":1,\"b\":2}"), TOOL_JAVA_DISABLED);
    }

    @Test
    public void testExecuteTool_builtin() {
        AiToolDO tool = new AiToolDO().setCode("time").setToolType(AiToolTypeEnum.BUILTIN.getType())
                .setBeanName("currentTimeToolFunction");
        // 调用
        String result = toolService.executeTool(tool, "{\"timezone\":\"Asia/Shanghai\"}");
        // 断言
        assertEquals("Asia/Shanghai", JsonUtils.parseObject(result, Map.class).get("timezone"));
    }

    @Test
    public void testUpdateToolPublicStatus_andUsable() {
        Long id = toolService.createToolMy(buildSaveReqVO("js_sum", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE), USER_ID);
        Long disabledId = toolService.createToolMy(buildSaveReqVO("js_off", AiToolScriptLangEnum.JAVASCRIPT, JS_CODE)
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

    private static AiToolSaveReqVO buildSaveReqVO(String code, AiToolScriptLangEnum lang, String scriptCode) {
        return new AiToolSaveReqVO().setCode(code).setName("求和").setDescription("计算两个数的和")
                .setToolType(AiToolTypeEnum.CUSTOM.getType()).setScriptLang(lang != null ? lang.getLang() : null)
                .setScriptCode(scriptCode).setNeedConfirm(false).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

}
