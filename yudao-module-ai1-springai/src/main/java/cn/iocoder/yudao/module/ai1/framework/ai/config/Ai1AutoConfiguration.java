package cn.iocoder.yudao.module.ai1.framework.ai.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 芋道 AI1 自动配置
 *
 * 这里只负责注册 {@link YudaoAi1Properties}
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(YudaoAi1Properties.class)
public class Ai1AutoConfiguration {
}
