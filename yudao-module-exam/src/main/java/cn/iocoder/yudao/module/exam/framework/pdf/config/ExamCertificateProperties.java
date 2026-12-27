package cn.iocoder.yudao.module.exam.framework.pdf.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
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
     * 证书的中文字体文件，支持 TrueType 轮廓的 .ttf、.ttc；为空时，使用系统的中文字体
     */
    private String pdfFontPath;

    /**
     * 单次打包下载的最大证书数量
     */
    @NotNull(message = "单次打包下载的最大证书数量不能为空")
    @Min(value = 1, message = "单次打包下载的最大证书数量不能小于 1")
    @Max(value = 1000, message = "单次打包下载的最大证书数量不能大于 1000")
    private Integer zipMaxCount = 200;

}
