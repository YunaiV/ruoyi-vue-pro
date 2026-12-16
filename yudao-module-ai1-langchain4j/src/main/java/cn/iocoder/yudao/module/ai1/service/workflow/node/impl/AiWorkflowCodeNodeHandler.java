package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Script;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「JS 代码」节点处理器：在 Rhino 中执行 function main(input)，只做 JSON 数据转换
 *
 * 配置：inputs（{name, value}，值整串只是一个引用时保留原始类型）、code、timeoutSeconds；
 * 输入快照：各输入变量的值；输出：main 返回的对象（字段由脚本决定）。
 * 不重试；超时、指令上限、栈深、返回值长度见 yudao.ai1.workflow.code 配置
 *
 * Rhino 执行参照 IoT 脚本（ClassShutter、干净作用域、指令与时间预算）的做法，不依赖 IoT 模块：
 * 1. 专用 ContextFactory：解释模式、拒绝全部 Java 类、限制栈深（生成调试信息以关闭尾调用优化）；
 *    每执行 {@link #INSTRUCTION_THRESHOLD} 条指令（含正则回溯）检查一次预算与中断
 * 2. 每次执行新建封存的安全标准对象（initSafeStandardObjects，不含 Packages、java、JavaAdapter、getClass），
 *    脚本在以它为原型、没有父作用域的新作用域中执行，执行之间不保留任何状态
 * 3. 只传 JSON：输入用封存的 JSON.parse 转为 JS 对象，返回值用封存的 JSON.stringify 序列化，不向脚本暴露任何 Java 对象、宿主、文件、网络
 *
 * 与宿主同一个 JVM，不是安全沙箱：不限制内存，例如超大字符串、数组仍可能占用大量堆内存；
 * 单次内置原生函数（例如说 String.prototype.repeat、Array.prototype.join）在一次调用内的耗时、内存不经过指令观察器，只在调用前后计数
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowCodeNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 每执行这么多条解释器指令，回调一次 observeInstructionCount
     */
    static final int INSTRUCTION_THRESHOLD = 1000;
    /**
     * 入口函数名
     */
    static final String MAIN_FUNCTION = "main";

    private static final ScriptContextFactory FACTORY = new ScriptContextFactory();

    // TODO DONE @AI：这个可以放到 ai properties 里；另外，也检查下，还有什么其它的，适合也这么搞的；（默认超时、指令上限、栈深、返回值长度移到 yudao.ai1.workflow.code；
    //  Agent 的工具调用次数已在 yudao.ai1.session.tool；各节点的默认超时只是节点未填时的兜底，节点上可配置，未移）
    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.CODE;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        JSONArray items = context.getNode().getConfig().getJSONArray(CONFIG_INPUTS);
        if (items == null) {
            return inputs;
        }
        for (Object item : items) {
            if (item instanceof JSONObject) {
                JSONObject itemObj = (JSONObject) item;
                inputs.put(itemObj.getString(CONFIG_NAME),
                        AiWorkflowGraphParser.evaluate(itemObj.getString(CONFIG_VALUE), context.getState()));
            }
        }
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 执行：输入只以 JSON 文本传入
        String code = context.getNode().getConfig().getString(CONFIG_CODE);
        String result = runScript(code, JSON.toJSONString(inputs),
                getTimeoutSeconds(context.getNode()) * 1000L, aiProperties.getWorkflow().getCode());

        // 2. 输出：必须是对象
        Object output = JSON.parse(result);
        if (!(output instanceof JSONObject)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码的 main 必须返回对象，例如 return { result: ... }");
        }
        return AiWorkflowNodeResult.of((JSONObject) output);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一，脚本的时间预算也取这个值
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS),
                aiProperties.getWorkflow().getCode().getTimeoutSeconds());
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.CODE_MAX_TIMEOUT_SECONDS);
    }


    /**
     * 执行一次：执行脚本顶层（定义 main），再调用 main(input)
     *
     * @param code          脚本
     * @param inputJson     输入的 JSON 文本（对象）
     * @param timeoutMillis 时间预算（毫秒）
     * @param limits        指令上限、栈深、返回值长度
     * @return main 返回值序列化后的 JSON 文本
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 语法错误、运行错误、超出预算、返回值不合法
     */
    public static String runScript(String code, String inputJson, long timeoutMillis, YudaoAiProperties.Workflow.Code limits) {
        // 当前线程已有 Context 时，enterContext 会复用它（ClassShutter、指令观察器都不是本执行器的），因此直接拒绝
        if (Context.getCurrentContext() != null) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码不能在已有 Rhino Context 的线程中执行");
        }
        Budget budget = new Budget(System.nanoTime() + timeoutMillis * 1_000_000L, limits.getMaxInstructions());
        Context cx = FACTORY.enterContext();
        try {
            // 兜底：进入的必须是专用 ContextFactory 新建的 Context
            if (cx.getFactory() != FACTORY) {
                throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码的执行环境不正确");
            }
            // 超出时为 EvaluatorException「Exceeded maximum stack depth」
            cx.setMaximumInterpreterStackDepth(limits.getMaxStackDepth());
            // 先挂预算，之后的一切解释执行都计数
            cx.putThreadLocal(Budget.class, budget);
            // 1. 封存的标准对象，以及其中的 JSON.parse、JSON.stringify：宿主只用它们，脚本里的同名变量影响不到
            ScriptableObject sealedStandard = cx.initSafeStandardObjects(null, true);
            Scriptable json = (Scriptable) ScriptableObject.getProperty(sealedStandard, "JSON");
            Function jsonParse = (Function) ScriptableObject.getProperty(json, "parse");
            Function jsonStringify = (Function) ScriptableObject.getProperty(json, "stringify");
            // 2. 新的可写作用域：原型是封存的标准对象、没有父作用域
            Scriptable scope = cx.newObject(sealedStandard);
            scope.setPrototype(sealedStandard);
            scope.setParentScope(null);
            // 3. 执行脚本顶层，取 main
            Script script = cx.compileString(code, "code", 1, null);
            script.exec(cx, scope);
            Object main = ScriptableObject.getProperty(scope, MAIN_FUNCTION);
            if (!(main instanceof Function)) {
                throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码没有定义 function main(input)");
            }
            // 4. 调用 main(input)：输入由 JSON 文本转为 JS 原生对象
            Object input = jsonParse.call(cx, scope, json, new Object[]{inputJson});
            Object result = ((Function) main).call(cx, scope, scope, new Object[]{input});
            if (result == null || result instanceof Undefined) {
                throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码的 main 必须返回对象");
            }
            // 5. 返回值序列化：toJSON、getter 也在这里执行，同样受预算约束
            Object out = jsonStringify.call(cx, scope, json, new Object[]{result});
            if (!(out instanceof String)) {
                throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码的返回值不能序列化为 JSON");
            }
            String text = (String) out;
            if (text.length() > limits.getMaxResultLength()) {
                throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码的返回值超过 " + limits.getMaxResultLength() + " 字符");
            }
            return text;
        } catch (RhinoException ex) {
            // 语法错误、运行错误、throw、修改封存对象、超出栈深
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码执行失败（第 " + ex.lineNumber() + " 行）："
                    + StrUtil.maxLength(ex.details(), 200));
        } catch (BudgetExceededError ex) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码" + ex.getMessage());
        } catch (StackOverflowError ex) {
            // 兜底：经由内置函数（例如说 apply、sort 回调）的递归走 Java 栈，可能先于解释器栈深限制溢出
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码超过最大调用深度");
        } finally {
            cx.removeThreadLocal(Budget.class);
            Context.exit();
        }
    }

    /**
     * 专用的 Rhino ContextFactory：不使用 ContextFactory.getGlobal()，不影响进程内其它 Rhino 使用方
     */
    private static final class ScriptContextFactory extends ContextFactory {

        @Override
        @SuppressWarnings("deprecation")
        protected Context makeContext() {
            Context cx = super.makeContext();
            // 解释模式：指令观察器只在解释模式下生效
            cx.setOptimizationLevel(-1);
            cx.setLanguageVersion(Context.VERSION_ES6);
            cx.setInstructionObserverThreshold(INSTRUCTION_THRESHOLD);
            // 拒绝任何 Java 类
            cx.setClassShutter(className -> false);
            // 生成调试信息：关闭时解释器会把 return f() 编译为尾调用、复用栈帧，无限尾递归既不触发栈深限制、也不经过指令观察器
            cx.setGeneratingDebug(true);
            return cx;
        }

        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
            Budget budget = (Budget) cx.getThreadLocal(Budget.class);
            if (budget == null) {
                // 没有预算的 Context 不允许继续执行
                throw new BudgetExceededError("缺少执行预算");
            }
            budget.consume(instructionCount);
        }

    }

    /**
     * 一次执行的预算：只在本次执行的线程上使用，不需要同步
     */
    private static final class Budget {

        /**
         * 截止时间（System.nanoTime）
         */
        private final long deadlineNanos;
        /**
         * 指令上限
         */
        private final long maxInstructions;
        /**
         * 已执行的指令数
         */
        private long usedInstructions;

        Budget(long deadlineNanos, long maxInstructions) {
            this.deadlineNanos = deadlineNanos;
            this.maxInstructions = maxInstructions;
        }

        void consume(int count) {
            usedInstructions += count;
            if (usedInstructions >= maxInstructions) {
                throw new BudgetExceededError("超过指令上限（" + maxInstructions + " 条）");
            }
            if (System.nanoTime() >= deadlineNanos) {
                throw new BudgetExceededError("执行超时");
            }
            // 节点超时、运行停止时，执行器会中断节点线程
            if (Thread.currentThread().isInterrupted()) {
                throw new BudgetExceededError("已中断");
            }
        }

    }

    /**
     * 观察器抛出的宿主 Error：Rhino 原样向上抛，脚本的 catch、finally 拦不住；超限后每个检查点都会再抛
     */
    private static final class BudgetExceededError extends Error {

        BudgetExceededError(String message) {
            // 不收集栈：开销小
            super(message, null, false, false);
        }

    }

}
