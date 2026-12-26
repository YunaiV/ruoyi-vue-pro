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
     * 单问卷每日公开上传总容量上限，单位 MB
     */
    @NotNull(message = "单问卷每日公开上传总容量上限不能为空")
    @Min(value = 1, message = "单问卷每日公开上传总容量上限不能小于 1 MB")
    private Integer dailyUploadMbPerSurvey = 500;

    /**
     * 公开提交每分钟单 IP 限流次数
     */
    @NotNull(message = "公开提交限流次数不能为空")
    @Min(value = 1, message = "公开提交限流次数不能小于 1")
    @Max(value = 200, message = "公开提交限流次数不能大于 200")
    private Integer publicSubmitRateLimit = 20;

    /**
     * 公开查询每分钟单 IP 限流次数
     */
    @NotNull(message = "公开查询限流次数不能为空")
    @Min(value = 1, message = "公开查询限流次数不能小于 1")
    @Max(value = 100, message = "公开查询限流次数不能大于 100")
    private Integer publicQueryRateLimit = 10;

    /**
     * 单租户每日邮件发送上限
     */
    @NotNull(message = "单租户每日邮件发送上限不能为空")
    @Min(value = 0, message = "单租户每日邮件发送上限不能小于 0")
    private Integer mailDailyLimitPerTenant = 5000;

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
