package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiExecSpec} 的单元测试
 *
 * @author 芋道源码
 */
public class AiExecSpecTest {

    @Test
    public void testConstructor() {
        // 准备参数
        Map<String, String> env = new HashMap<>();
        env.put("A", "1");

        // 调用
        AiExecSpec spec = new AiExecSpec("ls", 5_000, env);
        env.put("B", "2");
        // 断言：环境变量是只读副本，不随入参变化
        assertEquals("ls", spec.command());
        assertEquals(5_000, spec.timeoutMillis());
        assertEquals(Collections.singletonMap("A", "1"), spec.env());
        assertThrows(UnsupportedOperationException.class, () -> spec.env().put("C", "3"));
    }

    @Test
    public void testConstructor_default() {
        // 调用：超时小于等于 0 时取默认值，超过上限时取上限；环境变量为空时为空映射
        AiExecSpec defaultSpec = new AiExecSpec("ls", 0, null);
        AiExecSpec maxSpec = new AiExecSpec("ls", AiExecSpec.MAX_TIMEOUT_MILLIS + 1, null);
        // 断言
        assertEquals(AiExecSpec.DEFAULT_TIMEOUT_MILLIS, defaultSpec.timeoutMillis());
        assertTrue(defaultSpec.env().isEmpty());
        assertEquals(AiExecSpec.MAX_TIMEOUT_MILLIS, maxSpec.timeoutMillis());
        assertEquals(defaultSpec, AiExecSpec.of("ls"));
    }

    @Test
    public void testConstructor_blankCommand() {
        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> new AiExecSpec(" ", 1_000, null));
    }

}
