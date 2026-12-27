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
     * 因 Linux、macOS、Windows 的系统字体路径不同，默认不写死路径：为空或文件不存在时，由 ExamPdfFontLoader
     * 依次探测各操作系统的 TrueType 中文字体，使用第一个可用的：
     * 1. Linux：文泉驿微米黑（wqy-microhei.ttc）、文泉驿正黑（wqy-zenhei.ttc）
     * 2. macOS：STHeiti Light.ttc、Arial Unicode.ttf
     * 3. Windows：微软雅黑（msyh.ttc）、宋体（simsun.ttc）
     *
     * 服务器没有上述字体时，需要安装字体或配置本项
     */
    private String pdfFontPath;

}
