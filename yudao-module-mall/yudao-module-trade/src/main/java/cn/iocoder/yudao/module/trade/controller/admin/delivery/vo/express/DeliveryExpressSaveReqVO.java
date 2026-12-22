package cn.iocoder.yudao.module.trade.controller.admin.delivery.vo.express;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 快递公司创建/修改 Request VO")
@Data
public class DeliveryExpressSaveReqVO {

    @Schema(description = "编号，更新时必填，新增时忽略", example = "6592")
    private Long id;

    @Schema(description = "快递公司编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "SF")
    @NotNull(message = "快递公司编码不能为空")
    private String code;

    @Schema(description = "快递公司名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "李四")
    @NotNull(message = "快递公司名称不能为空")
    private String name;

    @Schema(description = "快递公司logo", example = "https://www.iocoder.cn/xx.png")
    private String logo;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "排序不能为空")
    private Integer sort;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
