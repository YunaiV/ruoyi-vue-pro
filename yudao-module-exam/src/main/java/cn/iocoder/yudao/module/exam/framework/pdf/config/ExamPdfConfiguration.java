package cn.iocoder.yudao.module.exam.framework.pdf.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 证书 PDF 的 Configuration
 *
 * @author 芋道源码
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ExamCertificateProperties.class)
public class ExamPdfConfiguration {
}
