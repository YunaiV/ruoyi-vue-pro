package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClientFactory;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 问卷 OCR 客户端工厂实现类
 *
 * @author 芋道源码
 */
public class SurveyOcrClientFactoryImpl implements SurveyOcrClientFactory {

    /**
     * 建立连接的最长时间
     */
    private static final Duration MAX_CONNECT_TIMEOUT = Duration.ofSeconds(10);

    /**
     * 客户端 Map；客户端无状态或自行保证线程安全，可以共用
     */
    private final Map<SurveyOcrClientEnum, SurveyOcrClient> clients = new ConcurrentHashMap<>();

    private final SurveyOcrProperties ocrProperties;
    private final RestClient restClient;

    public SurveyOcrClientFactoryImpl(SurveyOcrProperties ocrProperties) {
        this.ocrProperties = ocrProperties;
        Duration timeout = Duration.ofSeconds(ocrProperties.getTimeoutSeconds());
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout.compareTo(MAX_CONNECT_TIMEOUT) > 0 ? MAX_CONNECT_TIMEOUT : timeout);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Override
    public SurveyOcrClient getDefaultClient() {
        return getOrCreateClient(ocrProperties.getClient());
    }

    @Override
    public SurveyOcrClient getOrCreateClient(SurveyOcrClientEnum clientEnum) {
        return clients.computeIfAbsent(clientEnum, this::createClient);
    }

    private SurveyOcrClient createClient(SurveyOcrClientEnum clientEnum) {
        switch (clientEnum) {
            case MOCK:
                return new MockSurveyOcrClient();
            case BAIDU:
                return new BaiduSurveyOcrClient(restClient, ocrProperties.getBaidu());
            case ALIYUN:
                return new AliyunSurveyOcrClient(restClient, ocrProperties.getAliyun());
            case TENCENT:
                return new TencentSurveyOcrClient(restClient, ocrProperties.getTencent());
            case VOLCENGINE:
                return new VolcEngineSurveyOcrClient(restClient, ocrProperties.getVolcengine());
            case DEEPSEEK:
                return new DeepSeekSurveyOcrClient(restClient, ocrProperties.getDeepseek());
            case NOT_PROVIDE:
            default:
                return new NoProvideSurveyOcrClient();
        }
    }

}
