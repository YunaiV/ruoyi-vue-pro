package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.AiKnowledgeSearchService;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;

// TODO @AI：同别的 workflow handler
/**
 * AI 工作流「知识检索」节点处理器：复用知识库召回测试的同一检索链路
 *
 * 输出 {"text": 命中分段以空行拼接, "chunks": [{chunkId, documentId, documentName, content, score}], "degraded": 是否降级}；
 * 没有命中时节点成功，text 为空串、chunks 为空数组
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowKnowledgeNodeHandler implements AiWorkflowNodeHandler {

    public static final String OUTPUT_TEXT_KEY = "text";
    public static final String OUTPUT_CHUNKS_KEY = "chunks";
    public static final String OUTPUT_DEGRADED_KEY = "degraded";

    private static final int DEFAULT_TIMEOUT_SECONDS = 30;

    @Resource
    private AiKnowledgeSearchService knowledgeSearchService;

    @Override
    public String getType() {
        return AiWorkflowNodeTypeEnum.KNOWLEDGE.getType();
    }

    @Override
    public Map<String, Object> buildInput(AiWorkflowNodeContext context) {
        JSONObject config = context.node().config();
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("knowledgeId", config.getLong("knowledgeId"));
        input.put("query", AiWorkflowGraphParser.render(config.getString("query"), context.state()));
        input.put("topK", config.getInteger("topK"));
        input.put("similarityThreshold", config.getDouble("similarityThreshold"));
        input.put("retrievalMode", StrUtil.emptyToNull(config.getString("retrievalMode")));
        return input;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
        String query = (String) input.get("query");
        if (StrUtil.isBlank(query)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "检索内容渲染后为空");
        }
        // 1. 检索：本次参数为空的字段回落到知识库配置
        AiKnowledgeDO.SearchConfig searchConfig = new AiKnowledgeDO.SearchConfig();
        searchConfig.setTopK((Integer) input.get("topK"));
        searchConfig.setSimilarityThreshold((Double) input.get("similarityThreshold"));
        AiKnowledgeChunkSearchRespVO resp = knowledgeSearchService.searchKnowledgeChunk(new AiKnowledgeChunkSearchReqBO()
                .setKnowledgeId((Long) input.get("knowledgeId")).setContent(query)
                .setSearchConfig(searchConfig).setRetrievalMode((String) input.get("retrievalMode")));

        // 2. 输出
        List<Map<String, Object>> chunks = new ArrayList<>();
        for (AiKnowledgeChunkSearchRespVO.Item item : CollUtil.emptyIfNull(resp.getList())) {
            Map<String, Object> chunk = new LinkedHashMap<>();
            chunk.put("chunkId", item.getChunkId());
            chunk.put("documentId", item.getDocumentId());
            chunk.put("documentName", item.getDocumentName());
            chunk.put("content", item.getContent());
            chunk.put("score", item.getScore());
            chunks.add(chunk);
        }
        Map<String, Object> output = new LinkedHashMap<>();
        output.put(OUTPUT_TEXT_KEY, chunks.stream().map(chunk -> StrUtil.nullToEmpty((String) chunk.get("content")))
                .collect(Collectors.joining("\n\n")));
        output.put(OUTPUT_CHUNKS_KEY, chunks);
        output.put(OUTPUT_DEGRADED_KEY, Boolean.TRUE.equals(resp.getDegraded()));
        return AiWorkflowNodeResult.of(output);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        return ObjUtil.defaultIfNull(node.config().getInteger("timeoutSeconds"), DEFAULT_TIMEOUT_SECONDS);
    }

    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return ObjUtil.defaultIfNull(node.config().getInteger("maxRetries"), 0);
    }

}
