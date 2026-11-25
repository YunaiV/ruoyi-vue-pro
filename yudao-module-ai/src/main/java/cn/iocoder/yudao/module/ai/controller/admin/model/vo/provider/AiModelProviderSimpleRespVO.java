package cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

// TODO @AI：精简的，直接原始对象去设置就好了；；；
/**
 * 管理后台 - AI 模型供应商精简 Response VO：只含展示字段，不含密钥、地址、请求头
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 模型供应商精简 Response VO")
@Data
public class AiModelProviderSimpleRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "23538")
    private Long id;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "文心一言")
    private String name;

    @Schema(description = "平台", requiredMode = Schema.RequiredMode.REQUIRED, example = "OpenAI")
    private String platform;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "头像", example = "https://www.iocoder.cn/1.png")
    private String avatar;

}
