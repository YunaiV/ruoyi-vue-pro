package cn.iocoder.yudao.module.mes.controller.admin.md.workstation.vo.workshop;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 车间分页 Request VO")
@Data
public class MesMdWorkshopPageReqVO extends PageParam {

    @Schema(description = "车间编码", example = "WS001")
    private String code;

    @Schema(description = "车间名称", example = "一号车间")
    private String name;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
