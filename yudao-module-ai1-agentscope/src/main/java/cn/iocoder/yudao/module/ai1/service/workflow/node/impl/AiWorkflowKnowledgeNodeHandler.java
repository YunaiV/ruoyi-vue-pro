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
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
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
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「知识检索」节点处理器：复用知识库召回测试的同一检索链路
 *
 * 配置：knowledgeId、query、topK、similarityThreshold、retrievalMode、timeoutSeconds、maxRetries；
 * 输入快照：渲染后的检索内容与检索参数；
 * 输出 {"text": 命中分段以空行拼接, "chunks": [{chunkId, documentId, documentName, content, score}], "degraded": 是否降级}；
 * 没有命中时节点成功，text 为空串、chunks 为空数组
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowKnowledgeNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 默认超时秒数：未配置 timeoutSeconds 时使用
     */
    private static final int DEFAULT_TIMEOUT_SECONDS = 30;

    @Resource
    private AiKnowledgeSearchService knowledgeSearchService;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.KNOWLEDGE;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_KNOWLEDGE_ID, config.getLong(CONFIG_KNOWLEDGE_ID));
        inputs.put(CONFIG_QUERY, AiWorkflowGraphParser.render(config.getString(CONFIG_QUERY), context.getState()));
        inputs.put(CONFIG_TOP_K, config.getInteger(CONFIG_TOP_K));
        inputs.put(CONFIG_SIMILARITY_THRESHOLD, config.getDouble(CONFIG_SIMILARITY_THRESHOLD));
        inputs.put(CONFIG_RETRIEVAL_MODE, StrUtil.emptyToNull(config.getString(CONFIG_RETRIEVAL_MODE)));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        String query = (String) inputs.get(CONFIG_QUERY);
        if (StrUtil.isBlank(query)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "检索内容渲染后为空");
        }
        // 1. 检索：本次参数为空的字段回落到知识库配置
        AiKnowledgeDO.SearchConfig searchConfig = new AiKnowledgeDO.SearchConfig()
                .setTopK((Integer) inputs.get(CONFIG_TOP_K))
                .setSimilarityThreshold((Double) inputs.get(CONFIG_SIMILARITY_THRESHOLD));
        AiKnowledgeChunkSearchRespVO resp = knowledgeSearchService.searchKnowledgeChunk(new AiKnowledgeChunkSearchReqBO()
                .setKnowledgeId((Long) inputs.get(CONFIG_KNOWLEDGE_ID)).setContent(query)
                .setSearchConfig(searchConfig).setRetrievalMode((String) inputs.get(CONFIG_RETRIEVAL_MODE)));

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
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_TEXT, chunks.stream().map(chunk -> StrUtil.nullToEmpty((String) chunk.get("content")))
                .collect(Collectors.joining("\n\n")));
        outputs.put(OUTPUT_CHUNKS, chunks);
        outputs.put(OUTPUT_DEGRADED, Boolean.TRUE.equals(resp.getDegraded()));
        return AiWorkflowNodeResult.of(outputs);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一，避免绕过校验的配置放大超时
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS), DEFAULT_TIMEOUT_SECONDS);
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.KNOWLEDGE_MAX_TIMEOUT_SECONDS);
    }

    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        int maxRetries = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_MAX_RETRIES), 0);
        return Math.min(Math.max(maxRetries, 0), AiWorkflowRunGraphValidator.MAX_RETRIES);
    }

}
