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
 * 1. 启动检查：宿主开启多租户时必须配置 allowed-tenant-id；分享令牌密钥必须配置且长度不小于 32
 * 2. 注册数据范围拦截器 {@link AjTenantScopeInterceptor}
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AjReportProperties.class)
public class AjReportConfiguration implements WebMvcConfigurer {

    // TODO @AI：这个需要么？CANCEL：需要，保留。分享访问令牌用 HS256 签名，密钥太短可以离线暴力破解后伪造任意分享的令牌；
    // 32 个字符对应 HS256 建议的 256 位密钥长度
    /**
     * 分享令牌密钥的最小长度
     */
    // TODO @AI：是不是放到 validator 里？properties 的；
    static final int TOKEN_SECRET_MIN_LENGTH = 32;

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
    // 注解表达不了；token-secret 改成 @Validated + 注解后，所有启用了 AjReportProperties 的上下文（含只测取数、Excel 的单测）都要配密钥。
    // 保留启动时的这一处检查，报错直接指出缺的配置项
    /**
     * 启动检查必填的配置，缺少时启动失败
     *
     * @param properties    AJ 报表配置
     * @param tenantEnabled 宿主是否开启多租户
     */
    static void validate(AjReportProperties properties, boolean tenantEnabled) {
        // 1. 开启多租户时，必须指定唯一允许使用 AJ 报表的租户
        String prefix = AjReportProperties.PREFIX;
        if (tenantEnabled && properties.getAllowedTenantId() == null) {
            throw new IllegalStateException(StrUtil.format("宿主开启了多租户："
                    + "AJ 报表的原表没有租户列，必须配置 {}.allowed-tenant-id，指定唯一允许使用 AJ 报表的租户编号", prefix));
        }
        // 2. 分享令牌的签名密钥：必填且足够长
        String tokenSecret = properties.getShare().getTokenSecret();
        if (StrUtil.isBlank(tokenSecret) || tokenSecret.length() < TOKEN_SECRET_MIN_LENGTH) {
            throw new IllegalStateException(StrUtil.format("AJ 报表"
                    + "必须配置 {}.share.token-secret（分享访问令牌的签名密钥），长度不小于 {}", prefix, TOKEN_SECRET_MIN_LENGTH));
        }
    }

    // TODO @芋艿：租户相关，需要考虑下；
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AjTenantScopeInterceptor(properties, tenantEnabled))
                .addPathPatterns(webProperties.getAdminApi().getPrefix() + "/report/aj/**");
    }

}
