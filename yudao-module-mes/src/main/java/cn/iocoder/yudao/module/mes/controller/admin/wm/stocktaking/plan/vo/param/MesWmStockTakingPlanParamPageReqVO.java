package cn.iocoder.yudao.module.mes.controller.admin.wm.stocktaking.plan.vo.param;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - MES 盘点方案参数分页 Request VO")
@Data
public class MesWmStockTakingPlanParamPageReqVO extends PageParam {

    @Schema(description = "方案 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "方案 ID 不能为空")
    private Long planId;

}
