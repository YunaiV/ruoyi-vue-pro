package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSONArray;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_CREATION_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TIMEOUT_SECONDS;

/**
 * AI 工作流创作类节点（文字识别、语音识别、语音合成、生成视频、生成音乐、思维导图）的公共方法
 *
 * @author 芋道源码
 */
final class AiWorkflowCreationNodeUtils {

    private AiWorkflowCreationNodeUtils() {
    }

    /**
     * 获得创作记录的用户：运行的触发用户，没有时为 0，与生图节点一致
     */
    static Long getUserId(AiWorkflowNodeContext context) {
        return ObjUtil.defaultIfNull(context.getUserId(), 0L);
    }

    /**
     * 获得输入中的编号（模型等）：不是数字时为 null，交给请求校验
     */
    static Long getLong(Map<String, Object> inputs, String key) {
        Object value = inputs.get(key);
        return value instanceof Number ? ((Number) value).longValue() : null;
    }

    /**
     * 获得节点超时秒数：未配置时为默认值，并限制在 [1, 上限]
     */
    static int getTimeoutSeconds(AiWorkflowRunGraph.Node node, int defaultSeconds, int maxSeconds) {
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS), defaultSeconds);
        return Math.max(1, Math.min(timeoutSeconds, maxSeconds));
    }

    /**
     * 按 VO 上的校验注解校验请求，不通过时节点失败（业务异常，不重试）
     *
     * @param validator 校验器
     * @param reqVO     创作页的请求 VO
     * @param name      节点名称，用于错误信息
     */
    static void validateRequest(Validator validator, Object reqVO, String name) {
        try {
            ValidationUtils.validate(validator, reqVO);
        } catch (ConstraintViolationException ex) {
            String message = ex.getConstraintViolations().stream().map(ConstraintViolation::getMessage)
                    .sorted().collect(Collectors.joining("；"));
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), name + "参数不正确：" + message);
        }
    }

    /**
     * 校验文件地址为 http(s)：与创作页同一条下载、提交链路，这里只拦截其它协议与引用取到的非地址内容。
     * 只校验格式、协议与主机非空，不限制主机（不做白名单）
     *
     * @param url       文件地址
     * @param fieldName 字段名称，用于错误信息
     * @param name      节点名称，用于错误信息
     */
    static void validateHttpUrl(String url, String fieldName, String name) {
        if (!StrUtil.startWithIgnoreCase(url, "http://") && !StrUtil.startWithIgnoreCase(url, "https://")) {
            throw exception(WORKFLOW_CREATION_FAIL, name, fieldName + "必须以 http:// 或 https:// 开头");
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException ex) {
            throw exception(WORKFLOW_CREATION_FAIL, name, fieldName + "格式不正确");
        }
        if (StrUtil.isBlank(uri.getHost())) {
            throw exception(WORKFLOW_CREATION_FAIL, name, fieldName + "缺少主机");
        }
    }

    /**
     * 渲染地址列表：每项为地址或引用，引用取到数组时展开，去掉空白项
     *
     * @param value 配置的地址列表；不是数组时为空
     * @param state 运行状态
     * @param urls  渲染后的地址，追加到这里
     */
    static void renderUrls(Object value, Map<String, Object> state, List<String> urls) {
        if (!(value instanceof JSONArray)) {
            return;
        }
        for (Object url : (JSONArray) value) {
            Object result = url instanceof String ? AiWorkflowGraphParser.evaluate((String) url, state) : null;
            if (result instanceof List) {
                for (Object item : (List<?>) result) {
                    addUrl(urls, item);
                }
            } else {
                addUrl(urls, result);
            }
        }
    }

    /**
     * 追加一个地址：格式化为文本并去掉两端空白，空白时跳过
     */
    private static void addUrl(List<String> urls, Object value) {
        String url = StrUtil.trim(AiWorkflowGraphParser.formatValue(value));
        if (StrUtil.isNotEmpty(url)) {
            urls.add(url);
        }
    }

    /**
     * 等待一个查询间隔：超时、停止时节点线程被中断
     *
     * @param interval 查询间隔
     * @param message  被中断时的说明，应包含创作记录编号，便于追查
     * @throws IllegalStateException 等待中被中断
     */
    static void sleep(Duration interval, String message) {
        try {
            Thread.sleep(interval.toMillis());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(message);
        }
    }

}
