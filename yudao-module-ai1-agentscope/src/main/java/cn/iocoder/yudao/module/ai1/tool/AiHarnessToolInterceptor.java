package cn.iocoder.yudao.module.ai1.tool;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionMessagePartBuffer;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolResultState;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolBase;
import io.agentscope.core.tool.ToolCallInterceptor;
import io.agentscope.core.tool.ToolInvocation;
import reactor.core.publisher.Mono;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * HarnessAgent 的逐工具拦截器：挂在 Toolkit 配置上，每一次工具调用（同批也逐个）都经过这里，原生工具不能绕过平台闸门
 *
 * 1. 平台工具：已由 {@link AiToolCallbackRecorder} 或节点限额包装，直接放行，避免重复计数；只认调用方传入的平台工具名，且不是 ToolBase
 * 2. 登记的原生工具：经 {@link AiToolCallbackRecorder} 的同一套门控（停止、同批故障、轮数与次数上限、确认闸门、Hook、分块登记），
 *    执行前由 {@link AiHarnessNativeTool#beforeCall} 按会话用户复核；工具名、标题映射成平台现有的名称
 * 3. 其它工具一律拒绝执行：未登记的原生工具（ToolBase）正常情况下已被权限白名单拦下；框架自行注册、不是 ToolBase 的工具
 *    （如技能加载 load_skill_through_path）不受权限白名单约束，只能在这里拦下
 *
 * 结果：Hook 没有改写时原样返回原生工具的结果块（保留框架需要的元数据），改写时返回改写后的文本；
 * 原生工具返回失败、拒绝时按 {@link AiToolExecutionException} 处理：原因返回给模型，分块记为失败
 *
 * @author 芋道源码
 */
public class AiHarnessToolInterceptor implements ToolCallInterceptor {

    /**
     * 未登记的原生工具被拒绝时返回给模型的结果
     */
    static final String NOT_ALLOWED_RESULT = "该工具未开放，请改用其它工具或直接回答";

    /**
     * 平台工具名：本次装配、已包装的平台工具
     */
    private final Set<String> platformToolNames;
    /**
     * 原生工具名 → 登记信息
     */
    private final Map<String, AiHarnessNativeTool> nativeTools;
    private final AiSessionMessagePartBuffer buffer;
    private final AiToolContext context;
    private final int maxCallsPerReply;

    public AiHarnessToolInterceptor(List<AgentTool> platformTools, List<AiHarnessNativeTool> nativeTools,
                                    AiSessionMessagePartBuffer buffer, AiToolContext context, int maxCallsPerReply) {
        this.platformToolNames = new HashSet<>(convertList(platformTools, AgentTool::getName));
        this.nativeTools = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(nativeTools)) {
            nativeTools.forEach(tool -> this.nativeTools.put(tool.getName(), tool));
        }
        this.buffer = buffer;
        this.context = context;
        this.maxCallsPerReply = maxCallsPerReply;
    }

    @Override
    public Mono<ToolResultBlock> intercept(ToolInvocation invocation,
                                           Function<ToolInvocation, Mono<ToolResultBlock>> next) {
        AiHarnessNativeTool nativeTool = nativeTools.get(invocation.toolName());
        if (nativeTool == null) {
            // 1. 平台工具：放行；其它工具（未登记的原生工具、框架自行注册的工具）：拒绝
            if (platformToolNames.contains(invocation.toolName()) && !(invocation.tool() instanceof ToolBase)) {
                return next.apply(invocation);
            }
            return Mono.just(ToolResultBlock.text(NOT_ALLOWED_RESULT).withState(ToolResultState.DENIED));
        }
        // 2. 登记的原生工具：经平台闸门执行；没有分块缓冲（工作流节点）时只做平台复核
        if (buffer == null) {
            return Mono.fromCallable(() -> callNativeWithoutParts(invocation, next, nativeTool));
        }
        return Mono.fromCallable(() -> callNative(invocation, next, nativeTool));
    }

    /**
     * 没有分块缓冲时执行一次原生工具：工作流节点没有会话分块与确认，次数、停止等限制由 {@link AiHarnessNativeTool#beforeCall} 实现
     */
    private ToolResultBlock callNativeWithoutParts(ToolInvocation invocation,
                                                   Function<ToolInvocation, Mono<ToolResultBlock>> next,
                                                   AiHarnessNativeTool nativeTool) {
        try {
            nativeTool.beforeCall(invocation.input(), context);
        } catch (AiToolExecutionException e) {
            return ToolResultBlock.text(AiCommonUtils.getErrorMessage(e));
        }
        return next.apply(invocation).block();
    }

    /**
     * 经平台闸门执行一次原生工具
     */
    private ToolResultBlock callNative(ToolInvocation invocation, Function<ToolInvocation, Mono<ToolResultBlock>> next,
                                       AiHarnessNativeTool nativeTool) {
        AiToolCallbackRecorder recorder = new AiToolCallbackRecorder(invocation.tool(), buffer, context,
                maxCallsPerReply, nativeTool.getTitle(), nativeTool.getDisplayName());
        AtomicReference<ToolResultBlock> original = new AtomicReference<>();
        String text = recorder.call(JsonUtils.toJsonString(invocation.input()), toolInput -> {
            // 2.1 平台复核：入参是 Hook 改写后的，执行与复核使用同一份
            Map<String, Object> input = AiAskQuestionUtils.parseArguments(toolInput);
            nativeTool.beforeCall(input, context);
            // 2.2 执行原生工具
            ToolResultBlock result = next.apply(invocation.withInput(input)).block();
            String resultText = getText(result);
            if (result != null && (result.getState() == ToolResultState.ERROR
                    || result.getState() == ToolResultState.DENIED)) {
                throw new AiToolExecutionException(resultText);
            }
            original.set(result);
            return resultText;
        });
        // 3. Hook 没有改写结果时保留原结果块
        ToolResultBlock result = original.get();
        return result != null && text.equals(getText(result)) ? result : ToolResultBlock.text(text);
    }

    /**
     * 取结果块里的文本，没有时返回空串
     */
    static String getText(ToolResultBlock result) {
        if (result == null || CollUtil.isEmpty(result.getOutput())) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        result.getOutput().forEach(block -> {
            if (block instanceof TextBlock) {
                text.append(((TextBlock) block).getText());
            }
        });
        return text.toString();
    }

}
