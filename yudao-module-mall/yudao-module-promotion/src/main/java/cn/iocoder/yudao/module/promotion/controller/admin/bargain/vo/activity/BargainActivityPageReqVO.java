package cn.iocoder.yudao.module.promotion.controller.admin.bargain.vo.activity;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 砍价活动分页 Request VO")
@Data
public class BargainActivityPageReqVO extends PageParam {

    @Schema(description = "砍价名称", example = "赵六")
    private String name;

    @Schema(description = "活动状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
