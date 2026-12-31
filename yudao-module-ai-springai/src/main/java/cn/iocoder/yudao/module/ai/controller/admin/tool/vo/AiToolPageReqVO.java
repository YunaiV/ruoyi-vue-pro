package cn.iocoder.yudao.module.ai.controller.admin.tool.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.common.AiScriptTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 工具分页 Request VO")
@Data
public class AiToolPageReqVO extends PageParam {

    @Schema(description = "名称，模糊匹配", example = "天气")
    private String name;

    @Schema(description = "分类", example = "查询")
    private String category;

    @Schema(description = "工具类型，参见 AiScriptTypeEnum 枚举", example = "3")
    @InEnum(AiScriptTypeEnum.class)
    private Integer type;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "是否公开", example = "true")
    private Boolean publicStatus;

    @Schema(description = "创建用户编号", hidden = true)
    private Long userId;

}
