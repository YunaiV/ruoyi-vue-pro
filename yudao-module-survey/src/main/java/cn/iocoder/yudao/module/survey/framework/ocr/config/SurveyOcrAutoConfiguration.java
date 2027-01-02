package cn.iocoder.yudao.module.survey.framework.ocr.config;

import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClientFactory;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl.SurveyOcrClientFactoryImpl;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 问卷 OCR 识图填表的 Configuration
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SurveyOcrProperties.class)
public class SurveyOcrAutoConfiguration {

    @Bean
    public SurveyOcrClientFactory surveyOcrClientFactory(SurveyOcrProperties ocrProperties) {
        return new SurveyOcrClientFactoryImpl(ocrProperties);
    }

}
