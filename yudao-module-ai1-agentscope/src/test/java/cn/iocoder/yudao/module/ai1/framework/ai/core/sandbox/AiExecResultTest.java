package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link AiExecResult} 的单元测试
 *
 * @author 芋道源码
 */
public class AiExecResultTest {

    @Test
    public void testFactory() {
        // 调用
        AiExecResult completed = AiExecResult.completed(3, null, "err");
        AiExecResult timedOut = AiExecResult.timedOut("out", null);
        AiExecResult launchFailed = AiExecResult.launchFailed("启动失败");
        // 断言：没有正常结束时退出码为 -1，输出为空时为空字符串
        assertEquals(AiExecResult.Status.COMPLETED, completed.status());
        assertEquals(3, completed.exitCode());
        assertEquals("", completed.stdout());
        assertEquals("err", completed.stderr());
        assertEquals(AiExecResult.Status.TIMED_OUT, timedOut.status());
        assertEquals(-1, timedOut.exitCode());
        assertEquals("out", timedOut.stdout());
        assertEquals("", timedOut.stderr());
        assertEquals(AiExecResult.Status.LAUNCH_FAILED, launchFailed.status());
        assertEquals(-1, launchFailed.exitCode());
        assertEquals("", launchFailed.stdout());
        assertEquals("启动失败", launchFailed.stderr());
    }

}
