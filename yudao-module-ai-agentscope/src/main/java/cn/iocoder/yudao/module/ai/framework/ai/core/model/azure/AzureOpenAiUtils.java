package cn.iocoder.yudao.module.ai.framework.ai.core.model.azure;

import cn.hutool.core.util.StrUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 微软 Azure OpenAI 的地址与鉴权规则：对话模型、向量模型共用 endpoint 与部署名的校验、api-key 请求 Header
 *
 * 1. v1 接口地址：路径以 /openai/v1 结尾，部署名放在请求体的 model，不带 api-version
 * 2. 根地址：请求发到 {根地址}/openai/deployments/{部署名}/...?api-version=...
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class AzureOpenAiUtils {

    /**
     * 密钥的请求 Header，不使用 Authorization
     */
    public static final String API_KEY_HEADER = "api-key";
    /**
     * 对话模型部署路径的接口版本，v1 接口地址不带：2024-10-21 不支持 o1、o3-mini 等推理模型的参数，使用支持推理模型的预览版
     */
    public static final String CHAT_API_VERSION = "2025-04-01-preview";
    /**
     * 向量模型部署路径的接口版本，v1 接口地址不带
     */
    public static final String EMBEDDING_API_VERSION = "2024-10-21";
    /**
     * 部署路径的前缀，后接部署名
     */
    public static final String DEPLOYMENTS_PATH = "/openai/deployments/";

    private static final String V1_PATH = "/openai/v1";
    private static final String OPENAI_PATH = "/openai";

    /**
     * 校验并获得 endpoint：必须带主机，不带查询参数；去掉首尾空白与末尾的斜杠
     *
     * endpoint 为空时直接拒绝：原生客户端会回落到 OpenAI 官方地址，api-key 会被发往其它服务
     *
     * @param endpoint Azure 的 endpoint：根地址，或以 /openai/v1 结尾的 v1 接口地址
     * @return endpoint
     */
    public static String buildEndpoint(String endpoint) {
        if (StrUtil.isBlank(endpoint)) {
            throw new IllegalArgumentException("Azure OpenAI 的 endpoint 不能为空，例如 https://{资源名}.openai.azure.com");
        }
        String result = StrUtil.removeSuffix(endpoint.trim(), "/");
        try {
            URI uri = new URI(result);
            if (StrUtil.isBlank(uri.getHost()) || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw new IllegalArgumentException("Azure OpenAI 的 endpoint 必须是不带查询参数的地址，例如 https://{资源名}.openai.azure.com");
            }
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Azure OpenAI 的 endpoint 格式不正确，例如 https://{资源名}.openai.azure.com");
        }
        return result;
    }

    /**
     * 是否为 v1 接口地址：只看路径，主机名为 openai 的 http://openai/v1 不算
     *
     * @param endpoint 已校验的 endpoint，见 {@link #buildEndpoint(String)}
     */
    public static boolean isV1Endpoint(String endpoint) {
        return StrUtil.endWithIgnoreCase(URI.create(endpoint).getRawPath(), V1_PATH);
    }

    /**
     * 获得根地址：路径以 /openai 结尾时去掉，例如 https://{资源名}.openai.azure.com；只看路径，不裁主机名
     *
     * @param endpoint 已校验、且不是 v1 的 endpoint，见 {@link #buildEndpoint(String)}
     */
    public static String buildRootUrl(String endpoint) {
        // 已校验的 endpoint 不带查询参数、片段与末尾斜杠，以路径结尾
        if (!StrUtil.endWithIgnoreCase(URI.create(endpoint).getRawPath(), OPENAI_PATH)) {
            return endpoint;
        }
        return endpoint.substring(0, endpoint.length() - OPENAI_PATH.length());
    }

    /**
     * 校验并获得部署名：去掉首尾空白
     *
     * 部署名会放在接口路径里：不能为空，不能是「.」「..」（编码后不变，会被当成相对路径），不能带「/」（会多出路径段）
     *
     * @param deployment 部署名，即模型配置或请求的型号
     * @return 部署名
     */
    public static String buildDeploymentName(String deployment) {
        String name = StrUtil.trim(deployment);
        if (StrUtil.isEmpty(name)) {
            throw new IllegalArgumentException("Azure OpenAI 的部署名不能为空");
        }
        if (".".equals(name) || "..".equals(name) || name.contains("/")) {
            throw new IllegalArgumentException(StrUtil.format("Azure OpenAI 的部署名({})不正确", name));
        }
        return name;
    }

    /**
     * 部署名按路径段编码，空格编码为 %20
     *
     * 只用于原样发送地址的 HTTP 客户端；会自行编码路径的客户端直接传 {@link #buildDeploymentName(String)} 的结果，避免重复编码
     *
     * @param deployment 已校验的部署名
     * @return 编码后的路径段
     */
    public static String encodeDeploymentName(String deployment) {
        try {
            return URLEncoder.encode(deployment, StandardCharsets.UTF_8.name()).replace("+", "%20");
        } catch (UnsupportedEncodingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * 构建请求 Header：供应商的 Header 加上 api-key；同名（忽略大小写）的 api-key 以密钥为准，只发一个
     *
     * @param apiKey  API KEY，为空时不发送 api-key，由供应商的 Header 鉴权
     * @param headers 供应商的请求 Header，可为空
     * @return 请求 Header
     */
    public static Map<String, String> buildHeaders(String apiKey, Map<String, String> headers) {
        Map<String, String> result = headers != null ? new LinkedHashMap<>(headers) : new LinkedHashMap<>();
        if (StrUtil.isNotBlank(apiKey)) {
            result.keySet().removeIf(API_KEY_HEADER::equalsIgnoreCase);
            result.put(API_KEY_HEADER, apiKey);
        }
        return result;
    }

}
