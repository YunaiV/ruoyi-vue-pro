package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.workflow.engine.AiWorkflowRunExecutor;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Spy;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowConfirmNodeHandler} 的单元测试：输入快照（提示渲染、截止时间）、表单值校验与规整、恢复后的输出
 *
 * @author 芋道源码
 */
public class AiWorkflowConfirmNodeHandlerTest extends BaseMockitoUnitTest {

    private static final JSONObject CONFIG = JSONObject.parseObject("{\"message\":\"审核：{{start.q}}\",\"fields\":["
            + "{\"name\":\"approved\",\"label\":\"是否通过\",\"type\":\"boolean\",\"required\":true},"
            + "{\"name\":\"score\",\"label\":\"分数\",\"type\":\"number\"},"
            + "{\"name\":\"level\",\"label\":\"等级\",\"type\":\"select\",\"options\":[\"高\",\"低\"]},"
            + "{\"name\":\"note\",\"type\":\"textarea\"}]}");

    @InjectMocks
    private AiWorkflowConfirmNodeHandler handler;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

    @Test
    public void testBuildInputs() {
        Map<String, Object> inputs = handler.buildInputs(context(CONFIG, state("start", map("q", "文章"))));
        assertEquals("审核：文章", inputs.get("message"));
        assertEquals(4, ((List<?>) inputs.get("fields")).size());
        // 未配置超时：取 yudao.ai.workflow.confirm.timeout-hours，默认 72 小时
        assertEquals(72, inputs.get("timeoutHours"));
        long expireTime = ((Number) inputs.get(AiWorkflowConfirmNodeHandler.INPUT_EXPIRE_TIME)).longValue();
        assertTrue(Math.abs(expireTime - System.currentTimeMillis() - 72 * 3600_000L) < 60_000L);
    }

    @Test
    public void testValidateValues_success() {
        // 文本转布尔、数字；未配置的字段丢弃；未填写的可选字段为 null
        Map<String, Object> result = AiWorkflowConfirmNodeHandler.validateValues(CONFIG,
                map("approved", "false", "score", "8.5", "level", "高", "other", "x"));
        assertEquals(Boolean.FALSE, result.get("approved"));
        assertEquals(new BigDecimal("8.5"), result.get("score"));
        assertEquals("高", result.get("level"));
        assertNull(result.get("note"));
        assertEquals(Arrays.asList("approved", "score", "level", "note"), Arrays.asList(result.keySet().toArray()));
    }

    @Test
    public void testValidateValues_invalid() {
        assertInvalid(map("score", 1), "是否通过不能为空");
        assertInvalid(map("approved", " "), "是否通过不能为空");
        assertInvalid(map("approved", "yes"), "是否通过必须是布尔值");
        assertInvalid(map("approved", true, "score", "abc"), "分数必须是数字");
        assertInvalid(map("approved", true, "level", "中"), "等级不是可选的值");
        assertInvalid(map("approved", true, "note", 1), "note必须是文本");
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 10001; i++) {
            text.append('a');
        }
        assertInvalid(map("approved", true, "note", text.toString()), "最长 10000 个字符");
    }

    @Test
    public void testExecute() {
        // 提交内容中的确认结果（提交确认时写入节点运行）即输出
        Map<String, Object> confirmOutputs = AiWorkflowConfirmNodeHandler.buildOutputs(map("approved", true), 9L);
        Map<String, Object> submission = map(AiWorkflowRunExecutor.CONFIRM_OUTPUTS, confirmOutputs);
        Map<String, Object> outputs = handler.execute(context(CONFIG, state(AiWorkflowRunGraph.STATE_CONFIRM_KEY, submission)),
                new HashMap<String, Object>()).getOutputs();
        assertEquals(Boolean.TRUE, outputs.get("approved"));
        assertEquals(9L, outputs.get("confirmUserId"));
        assertTrue(Math.abs(((Number) outputs.get("confirmTime")).longValue() - System.currentTimeMillis()) < 60_000L);
        // 没有提交内容
        ServiceException exception = assertThrows(ServiceException.class,
                () -> handler.execute(context(CONFIG, new HashMap<String, Object>()), new HashMap<String, Object>()));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertEquals("没有确认提交", exception.getMessage());
    }

    private static void assertInvalid(Map<String, Object> values, String messagePart) {
        ServiceException ex = assertThrows(ServiceException.class, () -> AiWorkflowConfirmNodeHandler.validateValues(CONFIG, values));
        assertTrue(ex.getMessage().contains(messagePart), ex.getMessage());
    }

    private static AiWorkflowNodeContext context(JSONObject config, Map<String, Object> state) {
        return new AiWorkflowNodeContext(1L, 1L, 1L, new AiWorkflowRunGraph.Node("confirm_1", "confirm", "确认", config), state);
    }

    private static Map<String, Object> state(String key, Object value) {
        Map<String, Object> state = new HashMap<>();
        state.put(key, value);
        return state;
    }

    private static Map<String, Object> map(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

}
