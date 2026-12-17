package cn.iocoder.yudao.module.ai1.framework.ai.core.script;

import cn.hutool.core.thread.ThreadUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.enums.common.AiScriptTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.script.groovy.AiGroovyScriptExecutor;
import cn.iocoder.yudao.module.ai1.framework.ai.core.script.javascript.AiJavaScriptExecutor;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SCRIPT_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SCRIPT_JAVASCRIPT_DISABLED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SCRIPT_TYPE_NOT_SUPPORTED;

/**
 * AI 脚本执行器：自定义工具、自定义 Hook 的公共入口，按 {@link AiScriptTypeEnum} 分派
 *
 * 1. {@link AiScriptTypeEnum#GROOVY}：由 {@link AiGroovyScriptExecutor} 加载，调用实例的 execute(Map) 方法；在独立线程执行，超时后中断
 * 2. {@link AiScriptTypeEnum#JAVASCRIPT}：平台开启 javascript-enabled 后可用，由 {@link AiJavaScriptExecutor} 执行 main(input)，指令上限、栈深、返回值长度沿用 yudao.ai1.workflow.code
 * 3. {@link AiScriptTypeEnum#BEAN} 和未知类型：不是脚本，拒绝
 *
 * 超时时间取 yudao.ai1.custom-tool.timeout-seconds；不依赖具体的 AI 框架
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiScriptExecutor {

    /**
     * Groovy 脚本的入口方法名
     */
    // TODO @AI：这个有什么办法，去获取，而不是写死么？
    public static final String GROOVY_METHOD = "execute";

    /**
     * 执行线程池：脚本在独立线程执行，超时后中断
     */
    private final ExecutorService executor = Executors.newCachedThreadPool(
            ThreadUtil.newNamedThreadFactory("ai1-script-", true));

    @Resource
    private AiGroovyScriptExecutor groovyScriptExecutor;

    @Resource
    private YudaoAiProperties aiProperties;

    @PreDestroy
    public void destroy() {
        executor.shutdownNow();
    }

    /**
     * 校验脚本：Groovy 校验平台已开启并编译一次；JavaScript 在执行时校验；其它类型拒绝
     *
     * @param type 脚本类型
     * @param code 脚本代码
     */
    public void validate(Integer type, String code) {
        if (AiScriptTypeEnum.isGroovy(type)) {
            groovyScriptExecutor.compile(code);
            return;
        }
        if (!AiScriptTypeEnum.isJavaScript(type)) {
            throw exception(SCRIPT_TYPE_NOT_SUPPORTED, type);
        }
        validateJavaScriptEnabled();
    }

    /**
     * 执行脚本
     *
     * @param type      脚本类型
     * @param code      脚本代码
     * @param arguments 入参
     * @return 结果文本
     */
    public String execute(Integer type, String code, Map<String, Object> arguments) {
        long timeoutMillis = getTimeoutMillis();
        // 1. Groovy：调用 execute(Map)
        if (AiScriptTypeEnum.isGroovy(type)) {
            Object instance = groovyScriptExecutor.newInstance(code);
            return toResultText(invoke(() -> InvokerHelper.invokeMethod(instance, GROOVY_METHOD, new Object[]{arguments}),
                    timeoutMillis));
        }
        // 2. JavaScript：Rhino 解释执行，返回 main 返回值的 JSON 文本
        if (AiScriptTypeEnum.isJavaScript(type)) {
            validateJavaScriptEnabled();
            YudaoAiProperties.Workflow.Code limits = aiProperties.getWorkflow().getCode();
            return AiJavaScriptExecutor.execute(code, JsonUtils.toJsonString(arguments), timeoutMillis,
                    limits.getMaxInstructions(), limits.getMaxStackDepth(), limits.getMaxResultLength());
        }
        throw exception(SCRIPT_TYPE_NOT_SUPPORTED, type);
    }

    /**
     * 校验平台已开启 JavaScript 脚本
     */
    private void validateJavaScriptEnabled() {
        if (!aiProperties.getCustomTool().getJavascriptEnabled()) {
            throw exception(SCRIPT_JAVASCRIPT_DISABLED);
        }
    }

    /**
     * 获得单次脚本执行的超时时间
     *
     * @return 超时时间，单位：毫秒
     */
    public long getTimeoutMillis() {
        return aiProperties.getCustomTool().getTimeoutSeconds() * 1000L;
    }

    /**
     * 在独立线程执行：带上当前租户，超时后中断
     *
     * @param callable      调用
     * @param timeoutMillis 超时时间，单位：毫秒
     * @return 返回值
     */
    public <T> T invoke(Callable<T> callable, long timeoutMillis) {
        Long tenantId = TenantContextHolder.getTenantId();
        Future<T> future = executor.submit(() -> tenantId != null
                ? TenantUtils.execute(tenantId, callable) : callable.call());
        try {
            return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw exception(SCRIPT_EXECUTE_FAIL, "脚本执行超时");
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw exception(SCRIPT_EXECUTE_FAIL, "脚本执行被中断");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof ServiceException) {
                throw (ServiceException) cause;
            }
            log.warn("[invoke][脚本执行失败]", cause);
            throw exception(SCRIPT_EXECUTE_FAIL, StrUtil.maxLength(
                    AiCommonUtils.getErrorMessage(cause), 500));
        }
    }

    /**
     * 转换结果文本：字符串原样返回，其它对象序列化为 JSON
     *
     * @param result 结果
     * @return 结果文本
     */
    public static String toResultText(Object result) {
        if (result == null) {
            return "";
        }
        return result instanceof CharSequence ? result.toString() : JsonUtils.toJsonString(result);
    }

}
