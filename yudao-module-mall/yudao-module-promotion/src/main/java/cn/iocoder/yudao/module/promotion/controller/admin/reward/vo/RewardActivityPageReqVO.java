package cn.iocoder.yudao.module.promotion.controller.admin.reward.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 满减送活动分页 Request VO")
@Data
public class RewardActivityPageReqVO extends PageParam {

    @Schema(description = "活动标题", example = "满啦满啦")
    private String name;

    @Schema(description = "活动状态，参见 CommonStatusEnum 枚举", example = "1")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
