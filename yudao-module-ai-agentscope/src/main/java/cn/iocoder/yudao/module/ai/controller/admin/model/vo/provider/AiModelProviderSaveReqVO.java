package cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.Map;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "管理后台 - AI 模型供应商新增/修改 Request VO")
@Data
public class AiModelProviderSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "23538")
    private Long id;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "文心一言")
    @NotEmpty(message = "名称不能为空")
    @Size(max = 255, message = "名称不能超过 255 个字符")
    private String name;

    @Schema(description = "密钥", requiredMode = Schema.RequiredMode.REQUIRED, example = "ABC")
    @NotEmpty(message = "密钥不能为空")
    @Size(max = 1024, message = "密钥不能超过 1024 个字符")
    private String apiKey;

    @Schema(description = "平台，参见 AiPlatformEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "OPENAI")
    @NotEmpty(message = "平台不能为空")
    @InEnum(AiPlatformEnum.class)
    private String platform;

    @Schema(description = "自定义 API 地址", example = "https://aip.baidubce.com")
    @Size(max = 1024, message = "API 地址不能超过 1024 个字符")
    private String url;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "请求头")
    private Map<String, String> headers;

    @Schema(description = "备注", example = "生产环境")
    @Size(max = 512, message = "备注不能超过 512 个字符")
    private String remark;

    @Schema(description = "头像", example = "https://www.iocoder.cn/1.png")
    @Size(max = 512, message = "头像不能超过 512 个字符")
    private String avatar;

}