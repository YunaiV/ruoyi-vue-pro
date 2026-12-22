package cn.iocoder.yudao.module.mes.controller.admin.qc.template.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.qc.MesQcTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 质检方案分页 Request VO")
@Data
public class MesQcTemplatePageReqVO extends PageParam {

    @Schema(description = "方案编号", example = "QCT001")
    private String code;

    @Schema(description = "方案名称", example = "出货检验")
    private String name;

    @Schema(description = "检测种类，参见 MesQcTypeEnum 枚举", example = "1")
    @InEnum(MesQcTypeEnum.class)
    private Integer type;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
