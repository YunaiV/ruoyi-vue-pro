package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.NodeOutput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.bsc.langgraph4j.checkpoint.Checkpoint;
import org.bsc.langgraph4j.state.AgentState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link AiWorkflowCheckpointSaver} 的单元测试：真实 LangGraph4j 图在中断点挂起时记录检查点（不单独写库），
 * 用库中的检查点构造新 Saver（模拟换实例）后恢复执行，结束时清空；内存只保留最新一个
 *
 * @author 芋道源码
 */
public class AiWorkflowCheckpointSaverTest {

    private static final RunnableConfig CONFIG = RunnableConfig.builder().threadId("wf-run-1").build();

    /**
     * a → b → c，在 b 之前中断
     */
    private static CompiledGraph<AgentState> compile(AiWorkflowCheckpointSaver saver, List<String> executed) throws Exception {
        StateGraph<AgentState> graph = new StateGraph<>(AgentState::new);
        for (String id : ImmutableList.of("a", "b", "c")) {
            graph.addNode(id, AsyncNodeAction.node_async(state -> {
                executed.add(id);
                return ImmutableMap.of(id, ImmutableMap.of("text", id.toUpperCase(), "seen", state.data().keySet().size()));
            }));
        }
        graph.addEdge(StateGraph.START, "a").addEdge("a", "b").addEdge("b", "c").addEdge("c", StateGraph.END);
        return graph.compile(CompileConfig.builder().checkpointSaver(saver).interruptBefore("b").build());
    }

    @Test
    public void testInterruptPersistAndResume() throws Exception {
        AiWorkflowRunService workflowRunService = mock(AiWorkflowRunService.class);

        // 1. 执行到 b 之前挂起：只记录检查点，不单独写库（由执行器在改为等待确认的同一事务中写入）
        List<String> executed = new ArrayList<>();
        AiWorkflowCheckpointSaver saver = new AiWorkflowCheckpointSaver(1L, workflowRunService, null);
        for (NodeOutput<AgentState> ignored : compile(saver, executed).stream(GraphInput.args(ImmutableMap.of("__params__", ImmutableMap.of("q", "x"))), CONFIG)) {
            // 逐步推进
        }
        assertEquals(ImmutableList.of("a"), executed);
        assertEquals(1, saver.list(CONFIG).size()); // 内存只保留最新一个
        verify(workflowRunService, never()).updateWorkflowRunCheckpoint(anyLong(), anyString());
        String json = AiWorkflowCheckpointSaver.encode(saver.getInterruptedCheckpoint());
        Checkpoint persisted = AiWorkflowCheckpointSaver.decode(json);
        assertEquals("b", persisted.getNextNodeId());
        assertEquals(ImmutableMap.of("text", "A", "seen", 1), persisted.getState().get("a"));
        assertEquals(ImmutableMap.of("q", "x"), persisted.getState().get("__params__"));

        // 2. 换实例：用库中的检查点构造新 Saver，从 b 恢复，b、c 执行；结束释放时清空库中检查点
        List<String> resumed = new ArrayList<>();
        AiWorkflowCheckpointSaver newSaver = new AiWorkflowCheckpointSaver(1L, workflowRunService, json);
        AgentState lastState = null;
        for (NodeOutput<AgentState> output : compile(newSaver, resumed).stream(GraphInput.resume(ImmutableMap.of()), CONFIG)) {
            lastState = output.state();
        }
        assertEquals(ImmutableList.of("b", "c"), resumed);
        assertEquals(ImmutableMap.of("text", "A", "seen", 1), lastState.data().get("a"));
        assertEquals("C", ((Map<?, ?>) lastState.data().get("c")).get("text"));
        newSaver.release(CONFIG);
        verify(workflowRunService).updateWorkflowRunCheckpoint(eq(1L), isNull());
        assertTrue(newSaver.list(CONFIG).isEmpty());
    }

    @Test
    public void testReleaseWithoutPersist() throws Exception {
        // 没有挂起过：结束时不写库
        AiWorkflowRunService workflowRunService = mock(AiWorkflowRunService.class);
        AiWorkflowCheckpointSaver saver = new AiWorkflowCheckpointSaver(1L, workflowRunService, null);
        StateGraph<AgentState> graph = new StateGraph<>(AgentState::new);
        graph.addNode("a", AsyncNodeAction.node_async(state -> ImmutableMap.of("a", "A")));
        graph.addEdge(StateGraph.START, "a").addEdge("a", StateGraph.END);
        for (NodeOutput<AgentState> ignored : graph.compile(CompileConfig.builder().checkpointSaver(saver).build())
                .stream(GraphInput.args(ImmutableMap.of()), CONFIG)) {
            // 逐步推进
        }
        // 正常结束时官方已 release，内存清空；执行器在失败、停止时再显式 release 一次也无副作用
        assertTrue(saver.list(CONFIG).isEmpty());
        saver.release(CONFIG);
        verify(workflowRunService, never()).updateWorkflowRunCheckpoint(anyLong(), anyString());
        verify(workflowRunService, times(0)).updateWorkflowRunCheckpoint(anyLong(), isNull());
        assertFalse(saver.tag(CONFIG, null).isPresent());
    }

    @Test
    public void testEncodeAndDecode() {
        // 编码后可往返；不限制大小
        Checkpoint small = Checkpoint.builder().nodeId("a").nextNodeId("b").state(ImmutableMap.of("a", ImmutableMap.of("n", 1))).build();
        Checkpoint decoded = AiWorkflowCheckpointSaver.decode(AiWorkflowCheckpointSaver.encode(small));
        assertEquals(small.getId(), decoded.getId());
        assertEquals(small.getState(), decoded.getState());
        assertNull(decoded.getState().get("none"));
    }

}
