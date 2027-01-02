package cn.iocoder.yudao.module.survey.framework.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 问卷模块配置
 *
 * @author 芋道源码
 */
@Component
@ConfigurationProperties(prefix = "yudao.survey")
@Validated
@Data
public class SurveyProperties {

    /**
     * 单文件最大上传大小，单位 MB
     */
    @NotNull(message = "单文件最大上传大小不能为空")
    @Min(value = 1, message = "单文件最大上传大小不能小于 1 MB")
    @Max(value = 50, message = "单文件最大上传大小不能大于 50 MB")
    private Integer maxUploadMb = 10;
    /**
     * 单个问卷累计上传附件的最大大小，单位 MB
     */
    @NotNull(message = "单个问卷的附件总大小不能为空")
    @Min(value = 1, message = "单个问卷的附件总大小不能小于 1 MB")
    private Integer maxSurveyUploadMb = 1024;

    /**
     * 单次导出的最大答卷数
     */
    @NotNull(message = "单次导出的最大答卷数不能为空")
    @Min(value = 1, message = "单次导出的最大答卷数不能小于 1")
    private Integer maxExportAnswerCount = 50000;
    /**
     * 单次打包导出的最大附件数
     */
    @NotNull(message = "单次导出的最大附件数不能为空")
    @Min(value = 1, message = "单次导出的最大附件数不能小于 1")
    private Integer maxExportAttachmentCount = 500;
    /**
     * 单次打包导出的附件总大小上限，单位 MB
     */
    @NotNull(message = "单次导出的附件总大小不能为空")
    @Min(value = 1, message = "单次导出的附件总大小不能小于 1 MB")
    private Integer maxExportAttachmentTotalMb = 500;

    /**
     * Webhook 是否允许推送到私网地址，仅用于企业内网部署；回环、链路本地（含云主机元数据）等地址始终禁止
     */
    @NotNull(message = "Webhook 是否允许推送到私网地址不能为空")
    private Boolean webhookAllowPrivateAddress = false;

    /**
     * AI 生题配置
     */
    @Valid
    @NotNull(message = "AI 生题配置不能为空")
    private Ai ai = new Ai();

    /**
     * AI 生题配置
     */
    @Data
    public static class Ai {

        /**
         * 是否启用
         */
        @NotNull(message = "是否启用 AI 生题不能为空")
        private Boolean enabled = false;

        /**
         * OpenAI 兼容接口地址，需包含 /v1
         */
        @NotBlank(message = "AI 接口地址不能为空")
        private String baseUrl = "https://api.openai.com/v1";

        /**
         * 模型名称
         */
        private String model;

        /**
         * API Key
         */
        @ToString.Exclude // 避免打印日志时，泄露 API Key
        private String apiKey;

    }

}
