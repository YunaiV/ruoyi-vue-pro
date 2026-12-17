package cn.iocoder.yudao.module.ai1.tool.knowledge;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.AiKnowledgeSearchService;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeSearchToolProvider} 的单元测试：注册条件、knowledge_ids 范围校验、top_k 上限、每条回复 3 次、
 * 按分段去重与引用编号、结果结构、结果截断、失败与未命中、运行时重新授权
 *
 * @author 芋道源码
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class AiKnowledgeSearchToolProviderTest {

    private static final Long USER_ID = 100L;

    @InjectMocks
    private AiKnowledgeSearchToolProvider provider;

    @Mock
    private AiKnowledgeService knowledgeService;
    @Mock
    private AiKnowledgeSearchService searchService;
    @Mock
    private YudaoAiProperties aiProperties;

    private final List<AiToolContext.ChunkRef> collected = new ArrayList<>();
    private AiKnowledgeDO kb1;
    private AiKnowledgeDO kb2;
    private AiAgentDO agent;
    private AiToolContext context;

    @BeforeEach
    public void setUp() {
        YudaoAiProperties.Session session = new YudaoAiProperties.Session();
        session.getTool().setKnowledgeSearchMaxCalls(3);
        when(aiProperties.getSession()).thenReturn(session);

        kb1 = new AiKnowledgeDO().setId(1L).setName("产品手册").setDescription("产品使用说明").setStatus(0);
        kb2 = new AiKnowledgeDO().setId(2L).setName("运维手册").setStatus(0);
        agent = AiAgentDO.builder().userId(USER_ID).knowledgeEnabled(true).knowledgeBaseIds(ImmutableList.of(1L, 2L)).build();
        context = buildContext(agent);
        when(knowledgeService.getUsableKnowledgeList(anyCollection(), eq(USER_ID))).thenReturn(ImmutableList.of(kb1, kb2));
        when(searchService.resolveSearchConfig(any(), any())).thenReturn(new AiKnowledgeDO.SearchConfig().setTopK(5));
    }

    private AiToolContext buildContext(AiAgentDO agent) {
        return AiToolContext.builder().userId(USER_ID).agent(agent).refCollector(new AiToolContext.RefCollector() {
            @Override
            public void addChunks(List<AiToolContext.ChunkRef> chunks) {
                collected.addAll(chunks);
            }

            @Override
            public void addWebPages(List<cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse.WebPage> pages) {
            }
        }).build();
    }

    private static AiKnowledgeChunkSearchRespVO.Item item(Long chunkId, Long knowledgeId, String content, double score) {
        return new AiKnowledgeChunkSearchRespVO.Item().setChunkId(chunkId).setKnowledgeId(knowledgeId).setDocumentId(9L)
                .setDocumentName("手册.pdf").setContent(content).setScore(score)
                .setNeighborBefore(new ArrayList<>()).setNeighborAfter(new ArrayList<>());
    }

    private void mockSearch(Long knowledgeId, AiKnowledgeChunkSearchRespVO.Item... items) {
        AiKnowledgeChunkSearchRespVO resp = new AiKnowledgeChunkSearchRespVO().setList(ImmutableList.copyOf(items));
        when(searchService.searchKnowledgeChunk(argThatKnowledge(knowledgeId))).thenReturn(resp);
    }

    private static AiKnowledgeChunkSearchReqBO argThatKnowledge(Long knowledgeId) {
        return org.mockito.ArgumentMatchers.argThat(req -> req != null && knowledgeId.equals(req.getKnowledgeId()));
    }

    private ToolCallback register() {
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);
        assertEquals(1, callbacks.size());
        return callbacks.get(0);
    }

    // ========== 注册 ==========

    @Test
    public void testRegister_requiresKnowledgeEnabledAndBound() {
        agent.setKnowledgeEnabled(false);
        assertTrue(provider.getToolCallbacks(context).isEmpty());

        agent.setKnowledgeEnabled(true).setKnowledgeBaseIds(ImmutableList.of());
        assertTrue(provider.getToolCallbacks(context).isEmpty());

        agent.setKnowledgeBaseIds(null);
        assertTrue(provider.getToolCallbacks(context).isEmpty());
        verifyNoInteractions(searchService);
    }

    @Test
    public void testRegister_notRegisteredWhenIntersectionEmpty() {
        // 绑定的库都已停用、下架或不可读：交集为空，不注册
        when(knowledgeService.getUsableKnowledgeList(anyCollection(), eq(USER_ID))).thenReturn(ImmutableList.of());
        assertTrue(provider.getToolCallbacks(context).isEmpty());
    }

    @Test
    public void testRegister_catalogInDescription() {
        ToolCallback callback = register();
        String description = callback.getToolDefinition().description();
        assertTrue(description.contains("1：产品手册（产品使用说明）"));
        assertTrue(description.contains("2：运维手册"));
        assertTrue(description.contains("3 次"));
        assertEquals("knowledge_search", callback.getToolDefinition().name());
        assertEquals("检索知识库", context.getToolTitles().get("knowledge_search"));
        assertTrue(callback.getToolDefinition().inputSchema().contains("knowledge_ids"));
        assertTrue(callback.getToolDefinition().inputSchema().contains("top_k"));
        // 授权按会话用户计算
        verify(knowledgeService, atLeastOnce()).getUsableKnowledgeList(eq(ImmutableList.of(1L, 2L)), eq(USER_ID));
    }

    // ========== 参数与范围 ==========

    @Test
    public void testCall_queryRequired() {
        ToolCallback callback = register();
        assertEquals("参数 query 不能为空", callback.call("{}"));
        assertEquals("参数 query 不能为空", callback.call("{\"query\":\"  \"}"));
        verify(searchService, never()).searchKnowledgeChunk(any());
    }

    @Test
    public void testCall_knowledgeIdsOutOfScopeRejectedExplicitly() {
        ToolCallback callback = register();

        String result = callback.call("{\"query\":\"问题\",\"knowledge_ids\":[1, 99]}");

        assertTrue(result.contains("99"), result);
        assertTrue(result.contains("不在可检索的范围内"));
        assertTrue(result.contains("1：产品手册")); // 告诉模型可用的库
        verify(searchService, never()).searchKnowledgeChunk(any()); // 不静默忽略，也不检索
    }

    @Test
    public void testCall_knowledgeIdsNarrowsScope() {
        mockSearch(2L, item(21L, 2L, "运维内容", 0.9));
        ToolCallback callback = register();

        String result = callback.call("{\"query\":\"问题\",\"knowledge_ids\":[2]}");

        assertTrue(result.contains("运维内容"));
        verify(searchService, times(1)).searchKnowledgeChunk(any());
        ArgumentCaptor<AiKnowledgeChunkSearchReqBO> captor = ArgumentCaptor.forClass(AiKnowledgeChunkSearchReqBO.class);
        verify(searchService).searchKnowledgeChunk(captor.capture());
        assertEquals(2L, captor.getValue().getKnowledgeId());
    }

    @Test
    public void testCall_defaultSearchesAllAuthorizedKnowledge() {
        mockSearch(1L, item(11L, 1L, "产品内容", 0.8));
        mockSearch(2L, item(21L, 2L, "运维内容", 0.9));
        ToolCallback callback = register();

        String result = callback.call("{\"query\":\"问题\"}");

        assertTrue(result.contains("产品内容") && result.contains("运维内容"));
        verify(searchService, times(2)).searchKnowledgeChunk(any());
        // 按分数合并：运维内容(0.9) 排在前面，引用编号连续
        assertTrue(result.indexOf("运维内容") < result.indexOf("产品内容"));
        assertTrue(result.startsWith(AiKnowledgeSearchToolProvider.RESULT_NOTICE + "\n\n来源：\n- [1] 手册.pdf（运维手册）\n"), result);
        assertTrue(result.contains("- [2] 手册.pdf（产品手册）\n"), result);
        assertEquals(2, collected.size());
    }

    @Test
    public void testCall_topKCappedByKnowledgeConfig() {
        when(searchService.resolveSearchConfig(eq(kb1), any())).thenReturn(new AiKnowledgeDO.SearchConfig().setTopK(3));
        when(searchService.resolveSearchConfig(eq(kb2), any())).thenReturn(new AiKnowledgeDO.SearchConfig().setTopK(10));
        mockSearch(1L, item(11L, 1L, "甲", 0.8));
        mockSearch(2L, item(21L, 2L, "乙", 0.7));
        ToolCallback callback = register();

        callback.call("{\"query\":\"问题\",\"top_k\":5}");

        ArgumentCaptor<AiKnowledgeChunkSearchReqBO> captor = ArgumentCaptor.forClass(AiKnowledgeChunkSearchReqBO.class);
        verify(searchService, times(2)).searchKnowledgeChunk(captor.capture());
        // 不超过库配置：库 1 配置 3 → 3；库 2 配置 10，请求 5 → 5
        assertEquals(3, captor.getAllValues().stream().filter(r -> r.getKnowledgeId() == 1L).findFirst().get().getSearchConfig().getTopK());
        assertEquals(5, captor.getAllValues().stream().filter(r -> r.getKnowledgeId() == 2L).findFirst().get().getSearchConfig().getTopK());
    }

    @Test
    public void testCall_topKDefaultsToKnowledgeConfigAndInvalidRejected() {
        mockSearch(1L, item(11L, 1L, "甲", 0.8));
        mockSearch(2L, item(21L, 2L, "乙", 0.8));
        ToolCallback callback = register();

        assertEquals("参数 top_k 必须是正整数", callback.call("{\"query\":\"问题\",\"top_k\":0}"));
        assertEquals("参数 top_k 必须是正整数", callback.call("{\"query\":\"问题\",\"top_k\":\"abc\"}"));
        callback.call("{\"query\":\"问题\"}");

        ArgumentCaptor<AiKnowledgeChunkSearchReqBO> captor = ArgumentCaptor.forClass(AiKnowledgeChunkSearchReqBO.class);
        verify(searchService, times(2)).searchKnowledgeChunk(captor.capture());
        assertEquals(5, captor.getAllValues().get(0).getSearchConfig().getTopK());
    }

    // ========== 次数上限 ==========

    @Test
    public void testCall_maxThreeCallsPerReply() {
        mockSearch(1L, item(11L, 1L, "甲", 0.8));
        mockSearch(2L, item(21L, 2L, "乙", 0.8));
        ToolCallback callback = register();

        for (int i = 0; i < 3; i++) {
            assertFalse(callback.call("{\"query\":\"问题" + i + "\"}").contains("已达上限"));
        }
        String fourth = callback.call("{\"query\":\"问题 4\"}");

        assertTrue(fourth.contains("已达上限（3 次）"));
        verify(searchService, times(6)).searchKnowledgeChunk(any()); // 前 3 次各检索 2 个库，第 4 次不检索
    }

    // ========== 去重与引用 ==========

    @Test
    public void testCall_dedupByChunkAcrossCalls() {
        mockSearch(1L, item(11L, 1L, "甲内容", 0.9), item(12L, 1L, "乙内容", 0.8));
        ToolCallback callback = register();
        callback.call("{\"query\":\"第一次\",\"knowledge_ids\":[1]}");
        assertEquals(2, collected.size());

        // 第二次命中一个旧分段、一个新分段
        mockSearch(1L, item(11L, 1L, "甲内容", 0.9), item(13L, 1L, "丙内容", 0.7));
        String second = callback.call("{\"query\":\"第二次\",\"knowledge_ids\":[1]}");

        // 再次命中已返回过的分段：只返回编号和“已提供”，不重复内容
        assertTrue(second.contains("- [1] 已提供"), second);
        assertFalse(second.contains("甲内容"));
        // 新分段编号连续（接着 2）
        assertTrue(second.contains("- [3] 手册.pdf（产品手册）\n"), second);
        assertTrue(second.contains("丙内容"));
        // 引用只登记新分段
        assertEquals(3, collected.size());
        assertEquals(13L, collected.get(2).getId());
        assertEquals("手册.pdf", collected.get(2).getDocumentName());
    }

    @Test
    public void testCall_dedupStateIsPerReply() {
        mockSearch(1L, item(11L, 1L, "甲内容", 0.9));
        // 每条回复重新注册，去重状态与引用编号重新开始
        String first = register().call("{\"query\":\"问题\",\"knowledge_ids\":[1]}");
        String again = provider.getToolCallbacks(buildContext(agent)).get(0).call("{\"query\":\"问题\",\"knowledge_ids\":[1]}");
        assertTrue(first.contains("- [1] 手册.pdf（产品手册）\n"), first);
        assertTrue(again.contains("- [1] 手册.pdf（产品手册）\n"), again);
        assertTrue(again.contains("甲内容"));
    }

    @Test
    public void testCall_neighborContextIncludedInText() {
        AiKnowledgeChunkSearchRespVO.Item item = item(11L, 1L, "命中", 0.9);
        item.getNeighborBefore().add(new AiKnowledgeChunkSearchRespVO.Neighbor().setChunkId(10L).setSort(1).setContent("前文"));
        item.getNeighborAfter().add(new AiKnowledgeChunkSearchRespVO.Neighbor().setChunkId(12L).setSort(3).setContent("后文"));
        mockSearch(1L, item);

        String result = register().call("{\"query\":\"问题\",\"knowledge_ids\":[1]}");

        assertTrue(result.indexOf("前文") < result.indexOf("命中") && result.indexOf("命中") < result.indexOf("后文"));
        assertEquals("命中", collected.get(0).getContent()); // 引用记命中分段，不含扩展内容
    }

    @Test
    public void testCall_documentNameKeptAsIs() {
        mockSearch(1L, item(11L, 1L, "内容", 0.9).setDocumentName("a\"<b>.pdf"));

        String result = register().call("{\"query\":\"问题\",\"knowledge_ids\":[\"1\"]}");

        // 结果是纯文本，文档名原样返回，不需要转义；字符串形式的编号同样可用
        assertTrue(result.contains("- [1] a\"<b>.pdf（产品手册）\n"), result);
        assertEquals("a\"<b>.pdf", collected.get(0).getDocumentName()); // 引用登记保留原始名称
    }

    // ========== 截断 ==========

    @Test
    public void testCall_truncatesLongResultsWithNotice() {
        List<AiKnowledgeChunkSearchRespVO.Item> items = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            items.add(item(100L + i, 1L, StrUtil.repeat(("内容" + i), 400), 0.9 - i * 0.01)); // 每条约 2400 字
        }
        mockSearch(1L, items.toArray(new AiKnowledgeChunkSearchRespVO.Item[0]));

        String result = register().call("{\"query\":\"问题\",\"knowledge_ids\":[1]}");

        assertTrue(result.contains("结果过长已截断"), result);
        assertTrue(result.contains("另有"));
        assertTrue(collected.size() < 5); // 只登记实际返回的
        assertTrue(result.length() <= AiKnowledgeSearchToolProvider.RESULT_MAX_CHARS + 1000);
    }

    @Test
    public void testCall_singleHugeChunkTruncated() {
        mockSearch(1L, item(11L, 1L, StrUtil.repeat("字", 20000), 0.9));
        String result = register().call("{\"query\":\"问题\",\"knowledge_ids\":[1]}");
        assertTrue(result.contains("内容过长已截断"));
        assertTrue(result.length() < 7000);
    }

    // ========== 失败与未命中 ==========

    @Test
    public void testCall_noHitReturnsExplicitText() {
        mockSearch(1L);
        mockSearch(2L);
        String result = register().call("{\"query\":\"问题\"}");
        assertTrue(result.startsWith("未命中"));
        assertTrue(collected.isEmpty());
    }

    @Test
    public void testCall_oneKnowledgeFailsOthersContinue() {
        mockSearch(1L, item(11L, 1L, "产品内容", 0.8));
        when(searchService.searchKnowledgeChunk(argThatKnowledge(2L))).thenThrow(new IllegalStateException("向量库连接失败"));

        String result = register().call("{\"query\":\"问题\"}");

        assertTrue(result.contains("产品内容"));
        assertTrue(result.contains("知识库「运维手册」检索失败，已跳过"));
    }

    @Test
    public void testCall_allKnowledgeFail() {
        when(searchService.searchKnowledgeChunk(any())).thenThrow(new IllegalStateException("down"));
        String result = register().call("{\"query\":\"问题\"}");
        assertTrue(result.startsWith("知识库检索失败："));
        assertTrue(result.contains("不要编造"));
    }

    // ========== 运行时授权 ==========

    @Test
    public void testCall_reauthorizedAtCallTime() {
        mockSearch(1L, item(11L, 1L, "产品内容", 0.8));
        mockSearch(2L, item(21L, 2L, "运维内容", 0.8));
        ToolCallback callback = register();

        // 注册后，库 2 被停用 / 下架：调用时重新计算范围，即时生效
        when(knowledgeService.getUsableKnowledgeList(anyCollection(), eq(USER_ID))).thenReturn(ImmutableList.of(kb1));
        String result = callback.call("{\"query\":\"问题\"}");
        assertTrue(result.contains("产品内容"));
        assertFalse(result.contains("运维内容"));
        assertTrue(callback.call("{\"query\":\"问题\",\"knowledge_ids\":[2]}").contains("不在可检索的范围内"));

        // 全部失去授权
        when(knowledgeService.getUsableKnowledgeList(anyCollection(), eq(USER_ID))).thenReturn(ImmutableList.of());
        assertTrue(callback.call("{\"query\":\"问题\"}").contains("当前没有可检索的知识库"));
    }

    @Test
    public void testSystemPrompt() {
        assertNull(provider.getSystemPrompt(context, ImmutableList.of()));
        assertTrue(provider.getSystemPrompt(context, provider.getToolCallbacks(context)).contains("knowledge_search"));
    }

}
