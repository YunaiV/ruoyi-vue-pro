package cn.iocoder.yudao.module.mes.controller.admin.qc.pendinginspect.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.qc.MesQcTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 待检任务分页 Request VO")
@Data
public class MesQcPendingInspectPageReqVO extends PageParam {

    @Schema(description = "来源单据编号", example = "AN2025001")
    private String sourceDocCode;

    @Schema(description = "检验类型，参见 MesQcTypeEnum 枚举", example = "1")
    @InEnum(MesQcTypeEnum.class)
    private Integer qcType;

    @Schema(description = "物料编号", example = "1024")
    private Long itemId;

}
