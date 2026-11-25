package cn.iocoder.yudao.module.report.framework.ajreport.config;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.web.AjTenantScopeInterceptor;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * AJ-Report 的配置类
 *
 * 默认生效（AJ-Report 没有功能开关）：
 * 1. 启动检查：宿主开启多租户时必须配置 allowed-tenant-id（分享令牌密钥由 {@link AjReportProperties} 的校验注解在绑定时检查）
 * 2. 注册数据范围拦截器 {@link AjTenantScopeInterceptor}
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AjReportProperties.class)
public class AjReportConfiguration implements WebMvcConfigurer {

    @Resource
    private AjReportProperties properties;
    @Resource
    private WebProperties webProperties;

    @Value("${yudao.tenant.enable:true}")
    private boolean tenantEnabled;

    @PostConstruct
    public void validate() {
        validate(properties, tenantEnabled);
    }

    // TODO @AI：spring validator 是不是就可以了？CANCEL：不够。allowed-tenant-id 是否必填取决于另一个配置 yudao.tenant.enable，
    // 注解表达不了，保留启动时的这一处检查，报错直接指出缺的配置项；token-secret 已改为属性类上的校验注解
    /**
     * 启动检查必填的配置，缺少时启动失败
     *
     * allowed-tenant-id 是否必填取决于另一个配置 yudao.tenant.enable，属性类上的校验注解表达不了，所以在这里检查；
     * 其他取值的校验在 {@link AjReportProperties} 的校验注解上
     *
     * @param properties    AJ 报表配置
     * @param tenantEnabled 宿主是否开启多租户
     */
    static void validate(AjReportProperties properties, boolean tenantEnabled) {
        // 开启多租户时，必须指定唯一允许使用 AJ 报表的租户
        if (tenantEnabled && properties.getAllowedTenantId() == null) {
            throw new IllegalStateException(StrUtil.format("宿主开启了多租户："
                    + "AJ 报表的原表没有租户列，必须配置 {}.allowed-tenant-id，指定唯一允许使用 AJ 报表的租户编号", AjReportProperties.PREFIX));
        }
    }

    // TODO @芋艿：租户相关，需要考虑下；
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AjTenantScopeInterceptor(properties, tenantEnabled))
                .addPathPatterns(webProperties.getAdminApi().getPrefix() + "/report/aj/**");
    }

}
