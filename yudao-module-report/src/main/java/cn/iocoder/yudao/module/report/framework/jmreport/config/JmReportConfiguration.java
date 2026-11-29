package cn.iocoder.yudao.module.report.framework.jmreport.config;

import cn.iocoder.yudao.framework.common.biz.system.oauth2.OAuth2TokenCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.config.SecurityProperties;
import cn.iocoder.yudao.module.report.framework.jmreport.core.service.JmOnlDragExternalServiceImpl;
import cn.iocoder.yudao.module.report.framework.jmreport.core.service.JmReportTokenServiceImpl;
import org.jeecg.modules.jmreport.api.JmReportTokenServiceI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 积木报表的配置类
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackages = "org.jeecg.modules.jmreport") // 扫描积木报表的包
public class JmReportConfiguration {

    @Bean
    public JmReportTokenServiceI jmReportTokenService(OAuth2TokenCommonApi oAuth2TokenApi,
                                                      PermissionCommonApi permissionApi,
                                                      SecurityProperties securityProperties) {
        return new JmReportTokenServiceImpl(oAuth2TokenApi, permissionApi, securityProperties);
    }

    /**
     * 积木仪表盘的外部数据服务（IOnlDragExternalService）：已注册，并用 @Primary 优先采用芋道的实现，
     * 需要对接字典、日志等数据时在 {@link JmOnlDragExternalServiceImpl} 中扩展
     */
    @Bean
    @Primary
    public JmOnlDragExternalServiceImpl jmOnlDragExternalService2() {
        return new JmOnlDragExternalServiceImpl();
    }

    /**
     * 积木内置 AI 依赖的 Spring AI 1.x 不可用时，把它的 AI 助手替换为未配置状态，避免启动失败
     */
    @Bean
    public static JmReportAiAssistantRegistryPostProcessor jmReportAiAssistantRegistryPostProcessor() {
        return new JmReportAiAssistantRegistryPostProcessor(
                JmReportAiAssistantRegistryPostProcessor.isJimuAiAvailable(JmReportConfiguration.class.getClassLoader()));
    }

}
