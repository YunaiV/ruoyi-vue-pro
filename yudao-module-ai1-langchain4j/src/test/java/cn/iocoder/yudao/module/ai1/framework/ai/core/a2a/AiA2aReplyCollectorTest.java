package cn.iocoder.yudao.module.ai1.framework.ai.core.a2a;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_A2A_CALL_FAIL;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiA2aReplyCollector} 的单元测试
 *
 * @author 芋道源码
 */
public class AiA2aReplyCollectorTest {

    private final List<String> deltas = new ArrayList<>();
    private final AiA2aReplyCollector collector = new AiA2aReplyCollector(deltas::add);

    @Test
    public void testStream_artifactChunks() {
        // 流式：任务 → 执行中 → 产物分块 → 完成
        collector.onTask("task-1", "submitted", null, null);
        collector.onStatusUpdate("working", null);
        collector.onArtifactUpdate("你好，");
        collector.onArtifactUpdate("世界");
        assertFalse(collector.isFinished());
        collector.onStatusUpdate("completed", "完成了");

        assertTrue(collector.isFinished());
        assertEquals("task-1", collector.getTaskId());
        // 已有产物时，完成的状态消息不再重复下发
        assertEquals(ImmutableList.of("你好，", "世界"), deltas);
        assertEquals("你好，世界", collector.getReply());
    }

    @Test
    public void testStream_workingStatusMessageAndCompletedWithoutArtifact() {
        // 执行中的状态消息按进度下发
        collector.onTask("task-1", "working", "处理中…", null);
        assertEquals(ImmutableList.of("处理中…"), deltas);
        assertFalse(collector.isFinished());

        // 没有任何内容时，完成的状态消息就是回复
        AiA2aReplyCollector empty = new AiA2aReplyCollector(deltas::add);
        empty.onStatusUpdate("completed", "直接完成");
        assertTrue(empty.isFinished());
        assertEquals("直接完成", empty.getReply());
    }

    @Test
    public void testTask_nonStream() {
        // 非流式：一次返回带终态与全部产物的任务
        collector.onTask("task-1", "completed", null, "完整的回复");
        assertTrue(collector.isFinished());
        assertEquals(ImmutableList.of("完整的回复"), deltas);
    }

    @Test
    public void testTask_onlyAppendMissingArtifact() {
        // 任务快照里的产物：已经下发过的部分不重复
        collector.onArtifactUpdate("前半段");
        collector.onTask("task-1", "completed", null, "前半段后半段");
        assertEquals(ImmutableList.of("前半段", "后半段"), deltas);
        assertEquals("前半段后半段", collector.getReply());
    }

    @Test
    public void testMessage() {
        // 远端不建任务，直接回复
        collector.onMessage("直接回复");
        assertTrue(collector.isFinished());
        assertNull(collector.getTaskId());
        assertEquals("直接回复", collector.getReply());
    }

    @Test
    public void testInputRequired() {
        // 等待输入：追问接在已有内容之后，本次调用结束
        collector.onTask("task-1", "submitted", null, null);
        collector.onArtifactUpdate("已查到订单");
        collector.onStatusUpdate("input-required", "请补充手机号");
        assertTrue(collector.isFinished());
        assertEquals("已查到订单\n\n请补充手机号", collector.getReply());

        AiA2aReplyCollector authRequired = new AiA2aReplyCollector(deltas::add);
        authRequired.onStatusUpdate("auth-required", "请先登录");
        assertTrue(authRequired.isFinished());
        assertEquals("请先登录", authRequired.getReply());
    }

    @Test
    public void testFailed() {
        // 失败的终态：带状态消息时用它，否则给出状态
        assertServiceException(() -> collector.onStatusUpdate("failed", "远端执行失败"), AGENT_A2A_CALL_FAIL, "远端执行失败");
        assertServiceException(() -> collector.onStatusUpdate("canceled", null), AGENT_A2A_CALL_FAIL, "远端任务状态为 canceled");
        assertServiceException(() -> collector.onTask("task-1", "rejected", " ", null),
                AGENT_A2A_CALL_FAIL, "远端任务状态为 rejected");
        assertFalse(collector.isFinished());
    }

    @Test
    public void testMissingState() {
        // 调用，并断言异常：状态更新缺状态
        assertServiceException(() -> collector.onStatusUpdate(null, "不该下发的状态消息"),
                AGENT_A2A_CALL_FAIL, "远端任务缺少状态");
        // 调用，并断言异常：任务快照缺状态，产物也不下发
        assertServiceException(() -> collector.onTask("task-1", null, "不该下发的状态消息", "不该下发的产物"),
                AGENT_A2A_CALL_FAIL, "远端任务缺少状态");
        // 断言：没有下发任何正文，本次调用未结束
        assertTrue(deltas.isEmpty());
        assertEquals("", collector.getReply());
        assertFalse(collector.isFinished());
    }

    @Test
    public void testStream_workingStatusMessagesKeepIncrement() {
        // 调用：执行中的状态消息逐条下发，相同文本也不去重
        collector.onStatusUpdate("working", "处理中…");
        collector.onStatusUpdate("working", "处理中…");
        // 断言
        assertEquals(ImmutableList.of("处理中…", "处理中…"), deltas);
        assertEquals("处理中…处理中…", collector.getReply());
        assertFalse(collector.isFinished());
    }

    @Test
    public void testStream_workingThenCompletedStatusMessage() {
        // 调用：执行中的进度之后，完成的状态消息才是最终正文
        collector.onTask("task-1", "submitted", null, null);
        collector.onStatusUpdate("working", "正在查询库存…");
        collector.onStatusUpdate("completed", "库存充足，共 12 件");
        // 断言：进度保留，最终正文空一行后完整下发
        assertTrue(collector.isFinished());
        assertEquals(ImmutableList.of("正在查询库存…", "\n\n", "库存充足，共 12 件"), deltas);
        assertEquals("正在查询库存…\n\n库存充足，共 12 件", collector.getReply());
        assertDoesNotThrow(collector::validateFinished);
    }

    @Test
    public void testTask_workingThenCompletedArtifact() {
        // 调用：执行中的进度之后，收到带全部产物的完成任务
        collector.onStatusUpdate("working", "正在查询库存…");
        collector.onTask("task-1", "completed", null, "库存充足");
        // 断言：产物不和进度比对，完整下发
        assertTrue(collector.isFinished());
        assertEquals(ImmutableList.of("正在查询库存…", "\n\n", "库存充足"), deltas);
        assertEquals("正在查询库存…\n\n库存充足", collector.getReply());
    }

    @Test
    public void testStream_progressThenArtifactChunksKeepDedup() {
        // 调用：进度 → 产物分块 → 完成任务快照带全部产物与状态消息
        collector.onStatusUpdate("working", "正在查询库存…");
        collector.onArtifactUpdate("库存");
        collector.onArtifactUpdate("充足");
        collector.onTask("task-1", "completed", "完成了", "库存充足，共 12 件");
        // 断言：快照只补发还没下发的产物；已有产物时状态消息不再下发
        assertEquals(ImmutableList.of("正在查询库存…", "\n\n", "库存", "充足", "，共 12 件"), deltas);
        assertEquals("正在查询库存…\n\n库存充足，共 12 件", collector.getReply());
        assertTrue(collector.isFinished());
    }

    @Test
    public void testStream_completedStatusMessageNotRepeatProgress() {
        // 调用：远端把正文分段放在进度里，完成时再给出全文
        collector.onStatusUpdate("working", "库存");
        collector.onStatusUpdate("working", "充足");
        collector.onStatusUpdate("completed", "库存充足，共 12 件");
        // 断言：只补发进度之外的部分
        assertEquals(ImmutableList.of("库存", "充足", "，共 12 件"), deltas);
        assertEquals("库存充足，共 12 件", collector.getReply());

        // 调用：完成的状态消息与进度相同
        AiA2aReplyCollector same = new AiA2aReplyCollector(deltas::add);
        same.onStatusUpdate("working", "处理完成");
        same.onStatusUpdate("completed", "处理完成");
        // 断言：不重复下发
        assertTrue(same.isFinished());
        assertEquals("处理完成", same.getReply());
    }

    @Test
    public void testValidateFinished_notFinished() {
        // 准备参数：非流式返回执行中的任务，带进度和部分产物
        collector.onTask("task-1", "working", "处理中…", "部分产物");

        // 调用，并断言异常：未到终态不能当作完整回复
        assertServiceException(collector::validateFinished, AGENT_A2A_CALL_FAIL, "远端任务未完成，当前状态为 working");
        // 调用，并断言异常：事件流结束前没有收到任务
        AiA2aReplyCollector empty = new AiA2aReplyCollector(deltas::add);
        assertServiceException(empty::validateFinished, AGENT_A2A_CALL_FAIL, "远端回复未正常结束");
    }

    @Test
    public void testValidateFinished_finished() {
        // 准备参数：等待输入、直接回复都算本次调用结束
        collector.onTask("task-1", "submitted", null, null);
        collector.onStatusUpdate("input-required", "请补充手机号");
        AiA2aReplyCollector message = new AiA2aReplyCollector(deltas::add);
        message.onMessage("直接回复");

        // 调用，并断言
        assertDoesNotThrow(collector::validateFinished);
        assertDoesNotThrow(message::validateFinished);
    }

}
