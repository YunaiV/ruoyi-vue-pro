package cn.iocoder.yudao.module.ai.tool.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeSearchService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.knowledge.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.stereotype.Component;

import java.util.*;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 知识库检索工具提供者：Agent 开启知识库且存在可用的绑定知识库时，提供 knowledge_search
 *
 * 1. 没有前置检索：由模型按需调用，每条回复最多调用 {@link YudaoAiProperties.Session.Tool#getKnowledgeSearchMaxCalls()} 次
 * 2. 范围 = Agent 绑定 ∩ 已启用 ∩ 会话用户可读（本人或已公开），注册和每次调用时都按会话用户重新计算，不信任模型传来的编号
 * 3. 同一条回复内多次命中的分段按分段编号去重：再次命中只返回编号和“已提供”
 * 4. 命中的分段登记为结构化引用，前端在回复底部展示来源
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiKnowledgeSearchToolProvider implements AiToolProvider {

    /**
     * 工具名
     */
    public static final String NAME = "knowledge_search";
    /**
     * 工具标题
     */
    public static final String TITLE = "检索知识库";

    /**
     * 单次返回给模型的结果字数上限
     */
    static final int RESULT_MAX_CHARS = 6000;

    private static final String INPUT_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "query": { "type": "string", "description": "检索语句：用完整的自然语言描述需要查找的信息" },
                "knowledge_ids": { "type": "array", "items": { "type": "integer" },
                  "description": "可选：只检索这些知识库（编号见工具说明）；不传则检索全部可用知识库" },
                "top_k": { "type": "integer", "description": "可选：每个知识库返回的最大条数，不超过知识库自身的配置" }
              },
              "required": ["query"]
            }""";

    @Resource
    private AiKnowledgeService knowledgeService;
    @Resource
    private AiKnowledgeSearchService searchService;
    @Resource
    private YudaoAiProperties aiProperties;

    // TODO @AI：方法内注释；
    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        // 绑定、启用、会话用户可读三者的交集为空时，不注册这个工具
        List<AiKnowledgeDO> knowledges = getAuthorizedKnowledges(context);
        if (CollUtil.isEmpty(knowledges)) {
            return Collections.emptyList();
        }
        context.getToolTitles().put(NAME, TITLE);
        StringBuilder catalog = new StringBuilder();
        for (AiKnowledgeDO knowledge : knowledges) {
            catalog.append("\n- ").append(knowledge.getId()).append("：").append(knowledge.getName());
            if (StrUtil.isNotBlank(knowledge.getDescription())) {
                catalog.append("（").append(StrUtil.maxLength(knowledge.getDescription(), 100)).append("）");
            }
        }
        ToolDefinition definition = ToolDefinition.builder().name(NAME)
                .description("检索知识库中的相关分段。回答涉及这些知识库的内容时先调用本工具，可以换问法或用 knowledge_ids 缩小到某个库；"
                        + "不需要资料的问题不必检索。每条回复最多调用 "
                        + aiProperties.getSession().getTool().getKnowledgeSearchMaxCalls() + " 次。可用的知识库（编号：名称）：" + catalog)
                .inputSchema(INPUT_SCHEMA).build();
        return Collections.singletonList(new KnowledgeSearchToolCallback(definition, context));
    }

    @Override
    public String getSystemPrompt(AiToolContext context, List<ToolCallback> toolCallbacks) {
        if (CollUtil.isEmpty(toolCallbacks)) {
            return null;
        }
        // TODO @AI：枚举上去？
        return "## 知识库\n回答前如需参考知识库，请调用 knowledge_search 检索；检索结果中没有的信息不要编造。";
    }

    /**
     * 本次回复可检索的知识库：Agent 开启知识库并绑定 ∩ 启用 ∩ 会话用户可读（本人或已公开）；按绑定顺序
     */
    // TODO @AI：方法内注释；
    List<AiKnowledgeDO> getAuthorizedKnowledges(AiToolContext context) {
        AiAgentDO agent = context.getAgent();
        // TODO @AI：!Boolean.TRUE.equals(agent.getKnowledgeEnabled()) falseq 去判断；别这样判断噢；
        if (agent == null || !Boolean.TRUE.equals(agent.getKnowledgeEnabled()) || CollUtil.isEmpty(agent.getKnowledgeBaseIds())) {
            return Collections.emptyList();
        }
        // TODO @AI： knowledgeService.getUsableKnowledgeList(
        //                agent.getKnowledgeBaseIds(), context.getUserId())) 先查询出变量？
        List<AiKnowledgeDO> usable = runInTenant(context, () -> knowledgeService.getUsableKnowledgeList(
                agent.getKnowledgeBaseIds(), context.getUserId()));
        // TODO @AI：convertmap？
        Map<Long, AiKnowledgeDO> usableMap = new HashMap<>();
        usable.forEach(knowledge -> usableMap.put(knowledge.getId(), knowledge));
        // TODO @AI：result 有没 collectionUtils 去简化的？
        List<AiKnowledgeDO> result = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(agent.getKnowledgeBaseIds())) {
            AiKnowledgeDO knowledge = usableMap.get(id);
            if (knowledge != null) {
                result.add(knowledge);
            }
        }
        return result;
    }

    /**
     * 检索并登记引用
     *
     * @param context 工具上下文
     * @param state   同一条回复内的去重状态
     * @param args    模型传入的参数
     * @return 返回给模型的文本
     */
    // TODO @AI：看看 1.1 1.2 1.3 是不是在拆的更细？
    String search(AiToolContext context, SearchState state, Map<String, Object> args) {
        // 1.1 校验参数与调用次数
        String query = args != null ? MapUtil.getStr(args, "query") : null;
        if (StrUtil.isBlank(query)) {
            return "参数 query 不能为空";
        }
        int maxCalls = aiProperties.getSession().getTool().getKnowledgeSearchMaxCalls();
        if (context.incrementCallCount(NAME) > maxCalls) {
            return StrUtil.format("本条回复的知识库检索次数已达上限（{} 次），请基于已有检索结果回答", maxCalls);
        }
        // 1.2 范围校验：运行时按会话用户重新计算，越界的编号明确报错，不静默忽略
        // TODO @AI：authorized 按道理说，应该带上 Knowledges 呀；其他类似的 地方，也检查下；
        List<AiKnowledgeDO> authorized = getAuthorizedKnowledges(context);
        // TODO @AI：CollectionUtils isEmpty 判断噢；
        if (authorized.isEmpty()) {
            return "当前没有可检索的知识库（可能已被停用、下架或不再可读），请基于已有信息回答";
        }
        List<AiKnowledgeDO> targets = authorized;
        List<Long> requestedIds = parseLongList(args.get("knowledge_ids"));
        if (CollUtil.isNotEmpty(requestedIds)) {
            // TODO @AI：为什么不 convertSet 直接？
            Set<Long> authorizedIds = new HashSet<>(convertList(authorized, AiKnowledgeDO::getId));
            List<Long> illegal = convertList(requestedIds, id -> authorizedIds.contains(id) ? null : id);
            // TODO @AI：CollectionUtils isEmpty 判断噢；
            if (!illegal.isEmpty()) {
                return StrUtil.format("知识库编号 {} 不在可检索的范围内，可用的知识库：{}", illegal,
                        CollUtil.join(convertList(authorized, k -> k.getId() + "：" + k.getName()), "；"));
            }
            targets = convertList(authorized, k -> requestedIds.contains(k.getId()) ? k : null);
        }
        // TODO @AI：这里一个单独代码段的注释？
        Integer topK = parseInteger(args.get("top_k"));
        if (args.get("top_k") != null && (topK == null || topK <= 0)) {
            return "参数 top_k 必须是正整数";
        }

        // 2. 逐个知识库检索：某个库失败时跳过，并在结果里说明；top_k 不超过库配置
        List<AiKnowledgeChunkSearchRespVO.Item> items = new ArrayList<>();
        Map<Long, String> knowledgeNames = new HashMap<>();
        List<String> failures = new ArrayList<>();
        for (AiKnowledgeDO knowledge : targets) {
            knowledgeNames.put(knowledge.getId(), knowledge.getName());
            int configTopK = searchService.resolveSearchConfig(knowledge, null).getTopK();
            int effectiveTopK = topK != null ? Math.min(topK, configTopK) : configTopK;
            try {
                AiKnowledgeChunkSearchRespVO resp = runInTenant(context, () -> searchService.searchKnowledgeChunk(
                        new AiKnowledgeChunkSearchReqBO().setKnowledgeId(knowledge.getId()).setContent(query)
                                .setSearchConfig(new AiKnowledgeDO.SearchConfig().setTopK(effectiveTopK))));
                items.addAll(resp.getList());
            } catch (Exception ex) {
                log.warn("[search][知识库({}) 检索失败]", knowledge.getId(), ex);
                failures.add("知识库「" + knowledge.getName() + "」检索失败，已跳过");
            }
        }
        if (failures.size() == targets.size()) {
            return "知识库检索失败：" + CollUtil.join(failures, "；") + "。请基于已有信息回答，不要编造";
        }
        String failureNote = failures.isEmpty() ? "" : "\n（" + CollUtil.join(failures, "；") + "）";
        // TODO @AI：CollectionUtil empty 下噢；
        if (items.isEmpty()) {
            return "未命中：知识库中没有找到相关内容" + failureNote;
        }
        items.sort(Comparator.comparing(AiKnowledgeChunkSearchRespVO.Item::getScore,
                Comparator.nullsLast(Comparator.reverseOrder())));

        // 3. 按分段去重、编号连续、结果截断；新提供的分段登记为引用
        StringBuilder result = new StringBuilder();
        List<AiToolContext.ChunkRef> refs = new ArrayList<>();
        int returned = 0;
        int omitted = 0;
        for (AiKnowledgeChunkSearchRespVO.Item item : items) {
            Integer number = state.numbers.get(item.getChunkId());
            if (number != null) { // 再次命中：只返回编号和“已提供”
                result.append("<Reference id=\"").append(number).append("\" status=\"已提供\"/>\n\n");
                continue;
            }
            String text = buildReferenceText(item);
            if (returned > 0 && result.length() + text.length() > RESULT_MAX_CHARS) {
                omitted++;
                continue;
            }
            if (text.length() > RESULT_MAX_CHARS) {
                text = StrUtil.maxLength(text, RESULT_MAX_CHARS) + "……（内容过长已截断）";
            }
            number = ++state.nextNumber;
            state.numbers.put(item.getChunkId(), number);
            // TODO @AI：现在是不是不用 Reference？json 返回？更符合预期吧？？？其他 search 啥，都检查下；看看最佳实践；也看看 claude code、codex 或者 deepwiki 之类的返回；
            result.append("<Reference id=\"").append(number).append("\" knowledge=\"")
                    .append(StrUtil.nullToEmpty(knowledgeNames.get(item.getKnowledgeId()))).append("\" document=\"")
                    .append(StrUtil.nullToEmpty(item.getDocumentName())).append("\">").append(text).append("</Reference>\n\n");
            refs.add(new AiToolContext.ChunkRef(item.getChunkId(), item.getKnowledgeId(), item.getDocumentId(),
                    item.getDocumentName(), item.getContent(), item.getScore()));
            returned++;
        }
        if (context.getRefCollector() != null && !refs.isEmpty()) {
            context.getRefCollector().addChunks(refs);
        }
        if (omitted > 0) {
            result.append("（结果过长已截断：本次另有 ").append(omitted).append(" 条未显示，可缩小范围或换问法再检索）\n");
        }
        return result.toString().trim() + failureNote;
    }

    /**
     * 引用文本：命中分段，及其前后相邻上下文（邻近分段数 &gt; 0 时）
     */
    // TODO @AI：换个名字？
    private static String buildReferenceText(AiKnowledgeChunkSearchRespVO.Item item) {
        List<String> parts = new ArrayList<>();
        item.getNeighborBefore().forEach(neighbor -> parts.add(neighbor.getContent()));
        parts.add(item.getContent());
        item.getNeighborAfter().forEach(neighbor -> parts.add(neighbor.getContent()));
        return CollUtil.join(parts, "\n");
    }

    // TODO @AI：TenantUtils.execute( 已经封装了呀；
    private static <T> T runInTenant(AiToolContext context, java.util.concurrent.Callable<T> callable) {
        if (context.getTenantId() == null) {
            try {
                return callable.call();
            } catch (RuntimeException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }
        return TenantUtils.execute(context.getTenantId(), callable);
    }

    // TODO @AI：hutool 有没可以替代的方法噢；
    private static List<Long> parseLongList(Object value) {
        if (value == null) {
            return Collections.emptyList();
        }
        Collection<?> collection = value instanceof Collection<?> c ? c : Collections.singletonList(value);
        List<Long> result = new ArrayList<>();
        for (Object item : collection) {
            if (item != null && NumberUtil.isNumber(item.toString())) {
                result.add(NumberUtil.parseLong(item.toString().replaceAll("\\.0+$", "")));
            }
        }
        return result;
    }

    // TODO @AI：hutool 有没可以替代的方法噢；
    private static Integer parseInteger(Object value) {
        if (value == null || !NumberUtil.isNumber(value.toString())) {
            return null;
        }
        return NumberUtil.parseInt(value.toString().replaceAll("\\.0+$", ""));
    }

    /**
     * 同一条回复内的去重状态：分段编号 → 引用编号；引用编号连续递增
     */
    static class SearchState {

        // TODO @AI：变量注释
        final Map<Long, Integer> numbers = new HashMap<>();
        // TODO @AI：变量注释
        int nextNumber = 0;

    }

    /**
     * knowledge_search 工具回调：每条回复新建一个，状态不跨回复
     */
    // TODO @AI：lombok 简化？
    private class KnowledgeSearchToolCallback implements ToolCallback {

        // TODO @AI：变量注释
        private final ToolDefinition toolDefinition;
        // TODO @AI：变量注释
        private final AiToolContext context;
        // TODO @AI：变量注释
        private final SearchState state = new SearchState();

        KnowledgeSearchToolCallback(ToolDefinition toolDefinition, AiToolContext context) {
            this.toolDefinition = toolDefinition;
            this.context = context;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return toolDefinition;
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            return call(toolInput);
        }

        @Override
        public synchronized String call(String toolInput) {
            Map<String, Object> args = JsonUtils.parseMap(toolInput);
            return search(context, state, args);
        }

    }

}
