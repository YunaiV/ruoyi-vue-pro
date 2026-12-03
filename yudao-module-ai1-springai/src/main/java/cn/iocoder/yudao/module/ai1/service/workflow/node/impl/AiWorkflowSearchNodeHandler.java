package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchRequest;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_WEB_SEARCH_DISABLED;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「联网搜索」节点处理器：复用 Agent 联网搜索的同一个 {@link AiWebSearchClient}（全局配置 yudao.ai1.web-search.*）
 *
 * 配置：query、count、summary、timeoutSeconds、maxRetries；
 * 输入快照：{"query": 渲染后的搜索内容, "count": 结果条数, "summary": 是否返回摘要}；
 * 输出 {"total": 匹配的总数, "results": [{index, title, url, snippet, summary, siteName, icon}], "text": 带 [n] 编号的结果文本}
 *
 * 1. 未启用联网搜索时节点失败，不静默返回空结果
 * 2. 只用搜索，不读取网页正文；所有租户共用一份配置与额度，不写请求日志
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowSearchNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 联网搜索客户端：yudao.ai1.web-search.enable 为 true 时才有
     */
    @Autowired(required = false)
    private AiWebSearchClient webSearchClient;

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.SEARCH;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_QUERY, AiWorkflowGraphParser.render(config.getString(CONFIG_QUERY), context.getState()));
        inputs.put(CONFIG_COUNT, ObjUtil.defaultIfNull(config.getInteger(CONFIG_COUNT), aiProperties.getWorkflow().getSearch().getCount()));
        inputs.put(CONFIG_SUMMARY, Boolean.TRUE.equals(config.getBoolean(CONFIG_SUMMARY)));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 校验已启用、搜索内容不为空
        if (webSearchClient == null) {
            throw exception(WORKFLOW_WEB_SEARCH_DISABLED);
        }
        String query = (String) inputs.get(CONFIG_QUERY);
        if (StrUtil.isBlank(query)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "搜索内容渲染后为空");
        }
        // 2. 搜索
        AiWebSearchRequest request = new AiWebSearchRequest();
        request.setQuery(query);
        request.setCount((Integer) inputs.get(CONFIG_COUNT));
        request.setSummary((Boolean) inputs.get(CONFIG_SUMMARY));
        AiWebSearchResponse response = webSearchClient.search(request);
        // 3. 输出：结果按 1 开始编号，文本带 [n] 编号，便于大模型引用
        List<Map<String, Object>> results = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        List<AiWebSearchResponse.WebPage> pages = response != null ? CollUtil.emptyIfNull(response.getLists()) : Collections.emptyList();
        for (AiWebSearchResponse.WebPage page : pages) {
            int index = results.size() + 1;
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("index", index);
            result.put("title", page.getTitle());
            result.put("url", page.getUrl());
            result.put("snippet", page.getSnippet());
            result.put("summary", page.getSummary());
            result.put("siteName", page.getName());
            result.put("icon", page.getIcon());
            results.add(result);
            texts.add("[" + index + "] " + StrUtil.nullToEmpty(page.getTitle()) + "\n" + StrUtil.nullToEmpty(page.getUrl())
                    + "\n" + StrUtil.nullToEmpty(StrUtil.blankToDefault(page.getSummary(), page.getSnippet())));
        }
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_TOTAL, response != null && response.getTotal() != null ? response.getTotal() : (long) results.size());
        outputs.put(OUTPUT_RESULTS, results);
        outputs.put(OUTPUT_TEXT, CollUtil.join(texts, "\n\n"));
        return AiWorkflowNodeResult.of(outputs);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS),
                aiProperties.getWorkflow().getSearch().getTimeoutSeconds());
        return Math.max(1, Math.min(timeoutSeconds, AiWorkflowRunGraphValidator.SEARCH_MAX_TIMEOUT_SECONDS));
    }

    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        int maxRetries = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_MAX_RETRIES), 0);
        return Math.max(0, Math.min(maxRetries, AiWorkflowRunGraphValidator.MAX_RETRIES));
    }

}
