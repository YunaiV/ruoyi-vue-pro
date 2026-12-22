package cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.creation.drama.AiDramaProjectStatusEnum;
import cn.iocoder.yudao.module.ai.enums.creation.drama.AiDramaStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 短剧【我的】项目分页 Request VO")
@Data
public class AiDramaProjectMyPageReqVO extends PageParam {

    @Schema(description = "项目名称，模糊匹配", example = "地铁")
    private String name;

    @Schema(description = "状态，参见 AiDramaProjectStatusEnum 枚举", example = "10")
    @InEnum(AiDramaProjectStatusEnum.class)
    private Integer status;

    @Schema(description = "成片状态，参见 AiDramaStatusEnum 枚举", example = "40")
    @InEnum(AiDramaStatusEnum.class)
    private Integer composeStatus;

    @Schema(description = "是否公开", example = "true")
    private Boolean publicStatus;

}
