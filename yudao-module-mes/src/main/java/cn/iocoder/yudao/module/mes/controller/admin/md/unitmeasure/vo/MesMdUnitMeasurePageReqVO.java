package cn.iocoder.yudao.module.mes.controller.admin.md.unitmeasure.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 计量单位分页 Request VO")
@Data
public class MesMdUnitMeasurePageReqVO extends PageParam {

    @Schema(description = "单位编码", example = "KG")
    private String code;

    @Schema(description = "单位名称", example = "公斤")
    private String name;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
