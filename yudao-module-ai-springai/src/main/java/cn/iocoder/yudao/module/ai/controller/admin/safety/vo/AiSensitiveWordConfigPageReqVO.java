package cn.iocoder.yudao.module.ai.controller.admin.safety.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 敏感词配置分页 Request VO")
@Data
public class AiSensitiveWordConfigPageReqVO extends PageParam {

    @Schema(description = "配置名称，模糊匹配", example = "商业机密保护")
    private String name;

    @Schema(description = "分类，字典 ai_sensitive_word_category", example = "5")
    private Integer category;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
