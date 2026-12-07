package cn.iocoder.yudao.module.mes.controller.admin.wm.stocktaking.task.vo.line;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 盘点任务行分页 Request VO")
@Data
public class MesWmStockTakingTaskLinePageReqVO extends PageParam {

    @Schema(description = "盘点任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long taskId;

}
