package cn.iocoder.yudao.module.report.framework.ajreport.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * AJ-Report 的配置类
 *
 * 默认生效（AJ-Report 没有功能开关）。AJ 各表都有 tenant_id，由宿主的租户插件按当前租户隔离（分享继承 TenantBaseDO 以读取归属，其余继承 BaseDO）；
 * 宿主关闭多租户前，须先用 aj-report-tenant-single-space-precheck.sql 确认没有租户数据，应用运行时不再检查
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AjReportProperties.class)
public class AjReportConfiguration {
}
