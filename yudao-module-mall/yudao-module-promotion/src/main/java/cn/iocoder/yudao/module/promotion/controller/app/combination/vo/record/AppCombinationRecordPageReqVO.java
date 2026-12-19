package cn.iocoder.yudao.module.promotion.controller.app.combination.vo.record;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.promotion.enums.combination.CombinationRecordStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "用户 App - 拼团记录分页 Request VO")
@Data
public class AppCombinationRecordPageReqVO extends PageParam {

    @Schema(description = "拼团状态，参见 CombinationRecordStatusEnum 枚举", example = "1")
    @InEnum(value = CombinationRecordStatusEnum.class, message = "拼团状态必须是 {value}")
    private Integer status;

}
