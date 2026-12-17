package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.net.FormUrlencoded;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.Method;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「HTTP 请求」节点处理器：用 Hutool 的 HttpRequest 调用一次外部 HTTP 接口
 *
 * 配置：method、url、params、headers、bodyType、body / form、timeoutSeconds、maxRetries（只有 GET 重试）；
 * 输入快照（字段名同配置）：最终的方法、地址（含查询参数）、请求头、请求体类型、请求体；输出 {"statusCode", "contentType", "body"}，不输出其它响应头。
 *
 * 1. 不跟随重定向：3xx 作为普通响应输出，不输出 Location
 * 2. 不使用 Hutool 的全局 Cookie：避免不同运行之间共享 Cookie
 * 3. HTTPS 使用 JDK 默认的证书与主机名校验：Hutool 默认信任任意证书
 * 4. 连接、读取超时取节点超时
 * 5. 响应体限制大小：超过 yudao.ai1.workflow.http.max-response-bytes 时失败，不整体读入内存
 *
 * Hutool 基于 HttpURLConnection，JDK 17 下不能可靠发送 PATCH，因此请求方法不含 PATCH，见 {@link AiWorkflowGraphParser#HTTP_METHODS}
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowHttpNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 默认超时秒数：未配置 timeoutSeconds 时使用
     */
    private static final int DEFAULT_TIMEOUT_SECONDS = 10;

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.HTTP;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> state = context.getState();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_METHOD, config.getString(CONFIG_METHOD));
        // 1. 地址：渲染后追加查询参数（名称、值按 UTF-8 编码）
        String url = AiWorkflowGraphParser.render(config.getString(CONFIG_URL), state).trim();
        String query = encodeNameValues(config.getJSONArray(CONFIG_PARAMS), state);
        if (StrUtil.isNotEmpty(query)) {
            int hashIndex = url.indexOf('#');
            String fragment = hashIndex >= 0 ? url.substring(hashIndex) : "";
            String base = hashIndex >= 0 ? url.substring(0, hashIndex) : url;
            url = base + (base.contains("?") ? "&" : "?") + query + fragment;
        }
        inputs.put(CONFIG_URL, url);
        // 2. 请求头
        Map<String, String> headers = new LinkedHashMap<>();
        if (config.getJSONArray(CONFIG_HEADERS) != null) {
            for (Object item : config.getJSONArray(CONFIG_HEADERS)) {
                if (item instanceof JSONObject) {
                    JSONObject itemObj = (JSONObject) item;
                    headers.put(itemObj.getString(CONFIG_NAME),
                            AiWorkflowGraphParser.render(itemObj.getString(CONFIG_VALUE), state));
                }
            }
        }
        inputs.put(CONFIG_HEADERS, headers);
        // 3. 请求体：json 的引用按 JSON 值替换，form 按表单编码，text 按文本替换
        String bodyType = StrUtil.blankToDefault(config.getString(CONFIG_BODY_TYPE), HTTP_BODY_TYPE_NONE);
        inputs.put(CONFIG_BODY_TYPE, bodyType);
        if (HTTP_BODY_TYPE_JSON.equals(bodyType)) {
            inputs.put(CONFIG_BODY, AiWorkflowGraphParser.renderJson(config.getString(CONFIG_BODY), state));
        } else if (HTTP_BODY_TYPE_FORM.equals(bodyType)) {
            inputs.put(CONFIG_BODY, encodeNameValues(config.getJSONArray(CONFIG_FORM), state));
        } else if (HTTP_BODY_TYPE_TEXT.equals(bodyType)) {
            inputs.put(CONFIG_BODY, AiWorkflowGraphParser.render(config.getString(CONFIG_BODY), state));
        }
        return inputs;
    }

    /**
     * 把 {name, value} 列表渲染并编码为 a=1&b=2：按表单编码（空格为 +），同 JDK 的 URLEncoder
     */
    private static String encodeNameValues(JSONArray items, Map<String, Object> state) {
        if (CollUtil.isEmpty(items)) {
            return "";
        }
        StringJoiner joiner = new StringJoiner("&");
        for (Object item : items) {
            if (item instanceof JSONObject) {
                JSONObject itemObj = (JSONObject) item;
                joiner.add(FormUrlencoded.ALL.encode(itemObj.getString(CONFIG_NAME), StandardCharsets.UTF_8) + "="
                        + FormUrlencoded.ALL.encode(AiWorkflowGraphParser.render(itemObj.getString(CONFIG_VALUE), state), StandardCharsets.UTF_8));
            }
        }
        return joiner.toString();
    }

    @Override
    @SuppressWarnings("unchecked")
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 构建请求
        String method = (String) inputs.get(CONFIG_METHOD);
        String url = (String) inputs.get(CONFIG_URL);
        Map<String, String> headers = (Map<String, String>) inputs.get(CONFIG_HEADERS);
        String bodyType = (String) inputs.get(CONFIG_BODY_TYPE);
        String body = (String) inputs.get(CONFIG_BODY);
        int timeoutMillis = getTimeoutSeconds(context.getNode()) * 1000;
        HttpRequest request = HttpRequest.of(url).method(Method.valueOf(method))
                .setFollowRedirects(false).disableCookie()
                .setHostnameVerifier(HttpsURLConnection.getDefaultHostnameVerifier())
                .setSSLSocketFactory((SSLSocketFactory) SSLSocketFactory.getDefault())
                .setConnectionTimeout(timeoutMillis).setReadTimeout(timeoutMillis);
        headers.forEach(request::header);
        if (HTTP_BODY_TYPE_JSON.equals(bodyType)) {
            if (!JSON.isValid(body)) {
                throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JSON 请求体渲染后不是合法的 JSON");
            }
            setDefaultContentType(request, headers, "application/json; charset=UTF-8");
        } else if (HTTP_BODY_TYPE_FORM.equals(bodyType)) {
            setDefaultContentType(request, headers, "application/x-www-form-urlencoded; charset=UTF-8");
        } else if (HTTP_BODY_TYPE_TEXT.equals(bodyType)) {
            setDefaultContentType(request, headers, "text/plain; charset=UTF-8");
        }
        if (body != null) {
            // 按字节设置，避免 Hutool 按内容推断并改写 Content-Type
            request.body(body.getBytes(StandardCharsets.UTF_8));
        }

        // 2. 发送：非 2xx 也作为正常输出，便于条件分支处理；异步模式下不预读响应体，由 readBody 限制大小读取
        Map<String, Object> outputs = new LinkedHashMap<>();
        try (HttpResponse response = request.executeAsync()) {
            String contentType = StrUtil.nullToEmpty(response.header("Content-Type"));
            outputs.put(OUTPUT_STATUS_CODE, response.getStatus());
            outputs.put(OUTPUT_CONTENT_TYPE, contentType);
            outputs.put(OUTPUT_BODY, parseBody(readBody(response, aiProperties.getWorkflow().getHttp().getMaxResponseBytes()), contentType));
        } catch (ServiceException ex) {
            // 响应体超过上限：配置问题，不重试
            throw ex;
        } catch (RuntimeException ex) {
            // 网络错误、超时：不是业务异常，GET 可按配置重试
            Throwable cause = ExceptionUtil.getRootCause(ex);
            throw new IllegalStateException("HTTP 请求失败：" + AiCommonUtils.getErrorMessage(cause), ex);
        }
        return AiWorkflowNodeResult.of(outputs);
    }

    /**
     * 读取响应体，超过上限时失败：先按 Content-Length 判断，再按实际读到的字节数判断（未声明长度、分块传输、解压后变大）
     *
     * @param response 响应，异步模式
     * @param maxBytes 响应体字节数上限
     * @return 响应体
     */
    private static byte[] readBody(HttpResponse response, int maxBytes) {
        if (response.contentLength() > maxBytes) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "HTTP 响应体超过 " + maxBytes + " 字节");
        }
        InputStream in = response.bodyStream();
        if (in == null) {
            return new byte[0];
        }
        // 多读一个字节，用于判断是否超过上限
        byte[] bytes = IoUtil.readBytes(in, maxBytes + 1);
        if (bytes == null) {
            return new byte[0];
        }
        if (bytes.length > maxBytes) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "HTTP 响应体超过 " + maxBytes + " 字节");
        }
        return bytes;
    }

    /**
     * 请求头中没有 Content-Type（不区分大小写）时，设置默认值
     */
    private static void setDefaultContentType(HttpRequest request, Map<String, String> headers, String contentType) {
        if (headers.keySet().stream().noneMatch("Content-Type"::equalsIgnoreCase)) {
            request.header("Content-Type", contentType);
        }
    }

    /**
     * 解析响应体：按 Content-Type 的 charset 解码（缺省 UTF-8）；JSON 类型并且能解析时为对象或数组，否则为文本
     */
    private static Object parseBody(byte[] bytes, String contentType) {
        Charset charset = StandardCharsets.UTF_8;
        String lowerContentType = contentType.toLowerCase(Locale.ROOT);
        int charsetIndex = lowerContentType.indexOf("charset=");
        if (charsetIndex >= 0) {
            String charsetName = contentType.substring(charsetIndex + "charset=".length()).split(";")[0].trim().replace("\"", "");
            try {
                charset = Charset.forName(charsetName);
            } catch (Exception ignored) {
                // 不认识的编码按 UTF-8
            }
        }
        String text = new String(bytes, charset);
        if (lowerContentType.contains("json") && StrUtil.isNotBlank(text)) {
            try {
                return JSON.parse(text);
            } catch (JSONException ignored) {
                // 声明为 JSON 但解析失败：按文本输出
            }
        }
        return text;
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一，避免绕过校验的配置放大超时
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS), DEFAULT_TIMEOUT_SECONDS);
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.HTTP_MAX_TIMEOUT_SECONDS);
    }

    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        // 只有 GET 重试：其它方法可能有副作用
        if (!"GET".equals(node.getConfig().getString(CONFIG_METHOD))) {
            return 0;
        }
        int maxRetries = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_MAX_RETRIES), 0);
        return Math.min(Math.max(maxRetries, 0), AiWorkflowRunGraphValidator.MAX_RETRIES);
    }

}
