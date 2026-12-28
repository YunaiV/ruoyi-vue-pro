package cn.iocoder.yudao.module.exam.framework.pdf.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 证书配置
 *
 * @author 芋道源码
 */
@ConfigurationProperties(prefix = "yudao.exam.certificate")
@Validated
@Data
public class ExamCertificateProperties {

    /**
     * 证书的中文字体文件，支持 TrueType 轮廓的 .ttf、.ttc；默认为空
     *
     * 为空时，依次使用 classpath 的 exam/certificate/font.ttf、系统的文泉驿微米黑或华文黑体，见 ExamPdfFontLoader
     */
    private String pdfFontPath;

}
