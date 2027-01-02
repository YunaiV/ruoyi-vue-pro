package cn.iocoder.yudao.module.survey.framework.ocr.config;

import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 问卷 OCR 识图填表配置
 *
 * @author 芋道源码
 */
@ConfigurationProperties(prefix = "yudao.survey.ocr")
@Validated
@Data
public class SurveyOcrProperties {

    /**
     * 当前使用的客户端；未配置时，填写页不展示识图按钮
     */
    @NotNull(message = "OCR 客户端不能为空")
    private SurveyOcrClientEnum client = SurveyOcrClientEnum.NOT_PROVIDE;

    /**
     * 调用服务商的超时时间，单位：秒
     */
    @NotNull(message = "OCR 超时时间不能为空")
    @Min(value = 1, message = "OCR 超时时间不能小于 1 秒")
    @Max(value = 120, message = "OCR 超时时间不能大于 120 秒")
    private Integer timeoutSeconds = 20;
    /**
     * 单张图片的最大大小，单位：MB
     */
    @NotNull(message = "OCR 图片最大大小不能为空")
    @Min(value = 1, message = "OCR 图片最大大小不能小于 1 MB")
    @Max(value = 10, message = "OCR 图片最大大小不能大于 10 MB")
    private Integer maxImageMb = 5;
    /**
     * 单个 IP 或单个用户，每分钟的最大识别次数
     */
    @NotNull(message = "OCR 每分钟最大识别次数不能为空")
    @Min(value = 1, message = "OCR 每分钟最大识别次数不能小于 1")
    @Max(value = 600, message = "OCR 每分钟最大识别次数不能大于 600")
    private Integer rateLimitPerMinute = 20;

    /**
     * 百度智能云配置
     */
    @Valid
    @NotNull(message = "百度智能云 OCR 配置不能为空")
    private BaiduConfig baidu = new BaiduConfig();
    /**
     * 阿里云市场配置
     */
    @Valid
    @NotNull(message = "阿里云市场 OCR 配置不能为空")
    private AliyunConfig aliyun = new AliyunConfig();
    /**
     * 腾讯云配置
     */
    @Valid
    @NotNull(message = "腾讯云 OCR 配置不能为空")
    private TencentConfig tencent = new TencentConfig();
    /**
     * 火山引擎配置
     */
    @Valid
    @NotNull(message = "火山引擎 OCR 配置不能为空")
    private VolcEngineConfig volcengine = new VolcEngineConfig();
    /**
     * DeepSeek 配置
     */
    @Valid
    @NotNull(message = "DeepSeek OCR 配置不能为空")
    private DeepSeekConfig deepseek = new DeepSeekConfig();

    /**
     * 百度智能云配置
     *
     * 支持两种鉴权：以 bce-v3/ 开头的新版 API Key，只需要 {@link #apiKey}；旧版应用需要同时配置 {@link #secretKey}
     */
    @Data
    public static class BaiduConfig {

        /**
         * 接口地址
         */
        @NotBlank(message = "百度智能云 OCR 接口地址不能为空")
        private String baseUrl = "https://aip.baidubce.com";
        /**
         * API Key
         */
        @ToString.Exclude // 避免打印日志时，泄露 API Key
        private String apiKey;
        /**
         * Secret Key
         */
        @ToString.Exclude // 避免打印日志时，泄露 Secret Key
        private String secretKey;

    }

    /**
     * 阿里云市场配置
     */
    @Data
    public static class AliyunConfig {

        /**
         * 云市场 AppCode
         */
        @ToString.Exclude // 避免打印日志时，泄露 AppCode
        private String appCode;
        /**
         * 通用文字识别地址
         */
        @NotBlank(message = "阿里云市场通用文字识别地址不能为空")
        private String generalTextUrl = "https://ocrapi-advanced.taobao.com/ocrservice/advanced";
        /**
         * 身份证识别地址
         */
        @NotBlank(message = "阿里云市场身份证识别地址不能为空")
        private String idCardUrl = "https://cardnumber.market.alicloudapi.com/rest/160601/ocr/ocr_idcard.json";
        /**
         * 营业执照识别地址
         */
        @NotBlank(message = "阿里云市场营业执照识别地址不能为空")
        private String businessLicenseUrl = "https://dm-58.data.aliyun.com/rest/160601/ocr/ocr_business_license.json";
        /**
         * 银行卡识别地址
         */
        @NotBlank(message = "阿里云市场银行卡识别地址不能为空")
        private String bankCardUrl = "https://yhk.market.alicloudapi.com/rest/160601/ocr/ocr_bank_card.json";

    }

    /**
     * 腾讯云配置
     */
    @Data
    public static class TencentConfig {

        /**
         * 接口域名
         */
        @NotBlank(message = "腾讯云 OCR 接口域名不能为空")
        private String endpoint = "ocr.tencentcloudapi.com";
        /**
         * 地域
         */
        @NotBlank(message = "腾讯云 OCR 地域不能为空")
        private String region = "ap-guangzhou";
        /**
         * Secret Id
         */
        private String secretId;
        /**
         * Secret Key
         */
        @ToString.Exclude // 避免打印日志时，泄露 Secret Key
        private String secretKey;

    }

    /**
     * 火山引擎配置
     */
    @Data
    public static class VolcEngineConfig {

        /**
         * 接口域名
         */
        @NotBlank(message = "火山引擎 OCR 接口域名不能为空")
        private String endpoint = "visual.volcengineapi.com";
        /**
         * 地域
         */
        @NotBlank(message = "火山引擎 OCR 地域不能为空")
        private String region = "cn-north-1";
        /**
         * Access Key Id
         */
        private String accessKeyId;
        /**
         * Secret Access Key
         */
        @ToString.Exclude // 避免打印日志时，泄露 Secret Access Key
        private String secretAccessKey;

    }

    /**
     * DeepSeek 配置
     */
    @Data
    public static class DeepSeekConfig {

        /**
         * 接口地址
         */
        @NotBlank(message = "DeepSeek OCR 接口地址不能为空")
        private String baseUrl = "https://api.deepseek.com";
        /**
         * API Key
         */
        @ToString.Exclude // 避免打印日志时，泄露 API Key
        private String apiKey;
        /**
         * 识别用途
         */
        @NotBlank(message = "DeepSeek OCR 识别用途不能为空")
        private String purpose = "text_recognition";

    }

}
