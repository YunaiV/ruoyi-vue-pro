package cn.iocoder.yudao.module.lms.framework.lms.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * LMS 模块的 Configuration
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LmsProperties.class)
public class LmsConfiguration {
}
