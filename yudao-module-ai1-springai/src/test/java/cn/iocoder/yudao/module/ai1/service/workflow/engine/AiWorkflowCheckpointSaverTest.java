package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowRunMapper;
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
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
 * {@link AiWorkflowCheckpointSaver} 的单元测试：真实 LangGraph4j 图在中断点挂起时写库，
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
        for (String id : List.of("a", "b", "c")) {
            graph.addNode(id, AsyncNodeAction.node_async(state -> {
                executed.add(id);
                return Map.of(id, Map.of("text", id.toUpperCase(), "seen", state.data().keySet().size()));
            }));
        }
        graph.addEdge(StateGraph.START, "a").addEdge("a", "b").addEdge("b", "c").addEdge("c", StateGraph.END);
        return graph.compile(CompileConfig.builder().checkpointSaver(saver).interruptBefore("b").build());
    }

    @Test
    public void testInterruptPersistAndResume() throws Exception {
        AiWorkflowRunMapper mapper = mock(AiWorkflowRunMapper.class);

        // 1. 执行到 b 之前挂起：写入库中的检查点
        List<String> executed = new ArrayList<>();
        AiWorkflowCheckpointSaver saver = new AiWorkflowCheckpointSaver(1L, mapper, null);
        for (NodeOutput<AgentState> ignored : compile(saver, executed).stream(GraphInput.args(Map.of("__params__", Map.of("q", "x"))), CONFIG)) {
            // 逐步推进
        }
        assertEquals(List.of("a"), executed);
        assertEquals(1, saver.list(CONFIG).size()); // 内存只保留最新一个
        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(mapper).updateCheckpointById(eq(1L), jsonCaptor.capture());
        String json = jsonCaptor.getValue();
        Checkpoint persisted = AiWorkflowCheckpointSaver.decode(json);
        assertEquals("b", persisted.getNextNodeId());
        assertEquals(Map.of("text", "A", "seen", 1), persisted.getState().get("a"));
        assertEquals(Map.of("q", "x"), persisted.getState().get("__params__"));

        // 2. 换实例：用库中的检查点构造新 Saver，从 b 恢复，b、c 执行；结束释放时清空库中检查点
        List<String> resumed = new ArrayList<>();
        AiWorkflowCheckpointSaver newSaver = new AiWorkflowCheckpointSaver(1L, mapper, json);
        AgentState lastState = null;
        for (NodeOutput<AgentState> output : compile(newSaver, resumed).stream(GraphInput.resume(Map.of()), CONFIG)) {
            lastState = output.state();
        }
        assertEquals(List.of("b", "c"), resumed);
        assertEquals(Map.of("text", "A", "seen", 1), lastState.data().get("a"));
        assertEquals("C", ((Map<?, ?>) lastState.data().get("c")).get("text"));
        newSaver.release(CONFIG);
        verify(mapper).updateCheckpointById(eq(1L), isNull());
        assertTrue(newSaver.list(CONFIG).isEmpty());
    }

    @Test
    public void testReleaseWithoutPersist() throws Exception {
        // 没有挂起过：结束时不写库
        AiWorkflowRunMapper mapper = mock(AiWorkflowRunMapper.class);
        AiWorkflowCheckpointSaver saver = new AiWorkflowCheckpointSaver(1L, mapper, null);
        StateGraph<AgentState> graph = new StateGraph<>(AgentState::new);
        graph.addNode("a", AsyncNodeAction.node_async(state -> Map.of("a", "A")));
        graph.addEdge(StateGraph.START, "a").addEdge("a", StateGraph.END);
        for (NodeOutput<AgentState> ignored : graph.compile(CompileConfig.builder().checkpointSaver(saver).build())
                .stream(GraphInput.args(Map.of()), CONFIG)) {
            // 逐步推进
        }
        // 正常结束时官方已 release，内存清空；执行器在失败、停止时再显式 release 一次也无副作用
        assertTrue(saver.list(CONFIG).isEmpty());
        saver.release(CONFIG);
        verify(mapper, never()).updateCheckpointById(anyLong(), anyString());
        verify(mapper, times(0)).updateCheckpointById(anyLong(), isNull());
        assertFalse(saver.tag(CONFIG, null).isPresent());
    }

    @Test
    public void testEncodeTooLarge() {
        Checkpoint checkpoint = Checkpoint.builder().nodeId("a").nextNodeId("b")
                .state(Map.of("a", "x".repeat(AiWorkflowCheckpointSaver.CHECKPOINT_MAX_BYTES))).build();
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> AiWorkflowCheckpointSaver.encode(checkpoint));
        assertTrue(ex.getMessage().contains("超过 8 MB"));
        // 正常大小可往返
        Checkpoint small = Checkpoint.builder().nodeId("a").nextNodeId("b").state(Map.of("a", Map.of("n", 1))).build();
        Checkpoint decoded = AiWorkflowCheckpointSaver.decode(AiWorkflowCheckpointSaver.encode(small));
        assertEquals(small.getId(), decoded.getId());
        assertEquals(small.getState(), decoded.getState());
        assertNull(decoded.getState().get("none"));
    }

}
