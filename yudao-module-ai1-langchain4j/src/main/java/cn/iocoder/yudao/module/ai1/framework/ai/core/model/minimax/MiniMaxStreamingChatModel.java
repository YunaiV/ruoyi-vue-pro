package cn.iocoder.yudao.module.ai1.framework.ai.core.model.minimax;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;

import java.net.URI;

/**
 * MiniMax 的对话模型：OpenAI 兼容协议，委托给 LangChain4j 的 OpenAiStreamingChatModel；工具调用的续调用回传思考内容（reasoning_content）
 *
 * @author 芋道源码
 */
public class MiniMaxStreamingChatModel extends OpenAiCompatibleStreamingChatModel {

    /**
     * 默认地址，请求路径为该地址 + /chat/completions
     */
    public static final String BASE_URL = "https://api.minimaxi.com/v1";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "MiniMax-M3.1-Flash";

    /**
     * @param apiKey API 密钥
     * @param url    供应商填写的地址，为空时使用默认地址
     */
    public MiniMaxStreamingChatModel(String apiKey, String url) {
        super(buildBaseUrl(url), apiKey, true, MODEL_DEFAULT);
    }

    /**
     * 获得接口地址：请求路径为该地址 + /chat/completions
     *
     * 1. 为空时使用默认地址
     * 2. 只有域名（如 https://api.minimax.io）时补上 /v1，与 AgentScope 制品一致
     * 3. 带路径（如 /v1、网关前缀）时按填写的使用，只去掉末尾斜杠
     *
     * @param url 供应商填写的地址
     * @return 接口地址
     */
    static String buildBaseUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return BASE_URL;
        }
        String baseUrl = StrUtil.removeSuffix(url.trim(), "/");
        try {
            String path = URI.create(baseUrl).getPath();
            return StrUtil.isEmpty(path) ? baseUrl + "/v1" : baseUrl;
        } catch (IllegalArgumentException e) {
            return baseUrl;
        }
    }

}
