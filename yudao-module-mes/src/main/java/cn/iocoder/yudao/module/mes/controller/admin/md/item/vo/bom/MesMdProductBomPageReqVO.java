package cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.bom;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - MES 产品BOM分页 Request VO")
@Data
public class MesMdProductBomPageReqVO extends PageParam {

    @Schema(description = "物料产品ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "物料产品ID不能为空")
    private Long itemId;

    @Schema(description = "是否启用，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
