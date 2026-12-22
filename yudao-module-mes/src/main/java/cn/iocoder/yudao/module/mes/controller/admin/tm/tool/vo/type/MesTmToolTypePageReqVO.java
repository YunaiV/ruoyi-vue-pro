package cn.iocoder.yudao.module.mes.controller.admin.tm.tool.vo.type;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.tm.MesTmMaintenTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 工具类型分页 Request VO")
@Data
public class MesTmToolTypePageReqVO extends PageParam {

    @Schema(description = "类型编码", example = "TT-001")
    private String code;

    @Schema(description = "类型名称", example = "铣刀")
    private String name;

    @Schema(description = "保养维护类型，参见 MesTmMaintenTypeEnum 枚举", example = "1")
    @InEnum(MesTmMaintenTypeEnum.class)
    private Integer maintenType;

}
