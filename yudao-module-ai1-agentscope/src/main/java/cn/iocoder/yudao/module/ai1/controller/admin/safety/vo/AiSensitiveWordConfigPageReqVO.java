package cn.iocoder.yudao.module.ai1.controller.admin.safety.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 敏感词配置分页 Request VO")
@Data
public class AiSensitiveWordConfigPageReqVO extends PageParam {

    @Schema(description = "配置名称，模糊匹配", example = "商业机密保护")
    private String name;

    @Schema(description = "分类", example = "商业机密")
    private String category;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer status;

}
