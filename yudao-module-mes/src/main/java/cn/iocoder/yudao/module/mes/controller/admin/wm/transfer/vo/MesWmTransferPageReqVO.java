package cn.iocoder.yudao.module.mes.controller.admin.wm.transfer.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransferStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransferTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - MES 转移单分页 Request VO")
@Data
public class MesWmTransferPageReqVO extends PageParam {

    @Schema(description = "转移单编号", example = "TR2026020001")
    private String code;

    @Schema(description = "转移单名称", example = "钢板转移单")
    private String name;

    @Schema(description = "转移单类型，参见 MesWmTransferTypeEnum 枚举", example = "1")
    @InEnum(MesWmTransferTypeEnum.class)
    private Integer type;

    @Schema(description = "单据状态，参见 MesWmTransferStatusEnum 枚举", example = "0")
    @InEnum(MesWmTransferStatusEnum.class)
    private Integer status;

}
