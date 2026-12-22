package cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - AI 模型供应商 Response VO")
@Data
public class AiModelProviderRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "23538")
    private Long id;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "文心一言")
    private String name;

    @Schema(description = "密钥：脱敏值；完整的 ${ENV} 占位符原样返回", requiredMode = Schema.RequiredMode.REQUIRED, example = "sk-******abcd")
    private String apiKey;

    @Schema(description = "平台，参见 AiPlatformEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "OPENAI")
    private String platform;

    @Schema(description = "自定义 API 地址", example = "https://aip.baidubce.com")
    private String url;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "请求头")
    private Map<String, String> headers;

    @Schema(description = "备注", example = "生产环境")
    private String remark;

    @Schema(description = "头像", example = "https://www.iocoder.cn/1.png")
    private String avatar;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}