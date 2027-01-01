package cn.iocoder.yudao.module.ai.framework.ai.config;

import cn.iocoder.yudao.module.ai.framework.ai.core.token.AiTokenCountEstimator;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelFactory;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelFactoryImpl;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.baidu.AiBaiduWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.bocha.AiBoChaWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.brave.AiBraveWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.deepseek.AiDeepSeekWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.keenable.AiKeenableWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.parallel.AiParallelWebSearchClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 芋道 AI 自动配置
 *
 * 对话模型不在这里按 yaml 创建：供应商、密钥与型号都来自模型管理（数据库），由 {@link AiModelFactory} 按需创建并缓存
 *
 * @author fansili
 */
@Configuration
@EnableConfigurationProperties(YudaoAiProperties.class)
@Slf4j
public class AiAutoConfiguration {

    @Bean
    public AiModelFactory aiModelFactory(YudaoAiProperties yudaoAiProperties) {
        return new AiModelFactoryImpl(yudaoAiProperties.getKnowledge().getVectorStore());
    }

    // ========== 各种 AI Client 创建 ==========

    @Bean
    @ConditionalOnProperty(value = "yudao.ai.midjourney.image.enable", havingValue = "true")
    public MidjourneyApi midjourneyApi(YudaoAiProperties yudaoAiProperties) {
        YudaoAiProperties.MidjourneyImage config = yudaoAiProperties.getMidjourney().getImage();
        return new MidjourneyApi(config.getBaseUrl(), config.getApiKey(), config.getNotifyUrl());
    }

    // ========== Web Search 相关 ==========

    @Bean
    @ConditionalOnProperty(value = "yudao.ai.web-search.enable", havingValue = "true")
    public AiWebSearchClient webSearchClient(YudaoAiProperties yudaoAiProperties) {
        YudaoAiProperties.WebSearch properties = yudaoAiProperties.getWebSearch();
        switch (properties.getPlatform()) {
            case BOCHA:
                return new AiBoChaWebSearchClient(properties.getApiKey());
            case BAIDU:
                return new AiBaiduWebSearchClient(properties.getApiKey());
            case PARALLEL:
                return new AiParallelWebSearchClient();
            case KEENABLE:
                return new AiKeenableWebSearchClient(properties.getApiKey());
            case BRAVE:
                return new AiBraveWebSearchClient(properties.getApiKey());
            default:
                return new AiDeepSeekWebSearchClient(properties.getApiKey());
        }
    }

    // ========== RAG 相关 ==========

    @Bean
    public AiTokenCountEstimator tokenCountEstimator() {
        return new AiTokenCountEstimator();
    }

}
