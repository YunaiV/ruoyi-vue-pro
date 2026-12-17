package cn.iocoder.yudao.module.ai1.framework.ai.core.model.gemini;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;

/**
 * 谷歌 Gemini 的对话模型：OpenAI 兼容协议，委托给 LangChain4j 的 OpenAiStreamingChatModel；工具调用的续调用不回传思考内容
 *
 * 使用 Google AI Studio 的 OpenAI 兼容方案，请求路径为地址 + /chat/completions
 *
 * @see <a href="https://ai.google.dev/gemini-api/docs/openai">OpenAI compatibility</a>
 *
 * @author 芋道源码
 */
public class GeminiStreamingChatModel extends OpenAiCompatibleStreamingChatModel {

    /**
     * 默认地址，请求路径为该地址 + /chat/completions
     */
    public static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/openai";
    /**
     * 默认型号：请求没有型号时（供应商连通测试）使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = "gemini-4-neon";

    /**
     * @param apiKey API 密钥
     * @param url    供应商填写的地址，为空时使用默认地址
     */
    public GeminiStreamingChatModel(String apiKey, String url) {
        super(StrUtil.removeSuffix(StrUtil.blankToDefault(url, BASE_URL), "/"), apiKey, false, MODEL_DEFAULT);
    }

}
