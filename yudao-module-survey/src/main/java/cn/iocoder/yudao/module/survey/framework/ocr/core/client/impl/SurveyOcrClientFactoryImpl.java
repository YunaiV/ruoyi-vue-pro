package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClientFactory;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 问卷 OCR 客户端工厂实现类
 *
 * @author 芋道源码
 */
public class SurveyOcrClientFactoryImpl implements SurveyOcrClientFactory {

    /**
     * 建立连接的最长时间，单位：毫秒
     */
    private static final int MAX_CONNECT_TIMEOUT = 10000;

    /**
     * 客户端 Map；客户端无状态或自行保证线程安全，可以共用
     */
    private final Map<SurveyOcrClientEnum, SurveyOcrClient> clients = new ConcurrentHashMap<>();

    private final SurveyOcrProperties ocrProperties;
    private final RestTemplate restTemplate;

    public SurveyOcrClientFactoryImpl(SurveyOcrProperties ocrProperties) {
        this.ocrProperties = ocrProperties;
        int timeout = ocrProperties.getTimeoutSeconds() * 1000;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.min(timeout, MAX_CONNECT_TIMEOUT));
        requestFactory.setReadTimeout(timeout);
        this.restTemplate = new RestTemplate(requestFactory);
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
                return new BaiduSurveyOcrClient(restTemplate, ocrProperties.getBaidu());
            case ALIYUN:
                return new AliyunSurveyOcrClient(restTemplate, ocrProperties.getAliyun());
            case TENCENT:
                return new TencentSurveyOcrClient(restTemplate, ocrProperties.getTencent());
            case VOLCENGINE:
                return new VolcEngineSurveyOcrClient(restTemplate, ocrProperties.getVolcengine());
            case DEEPSEEK:
                return new DeepSeekSurveyOcrClient(restTemplate, ocrProperties.getDeepseek());
            case NOT_PROVIDE:
            default:
                return new NoProvideSurveyOcrClient();
        }
    }

}
