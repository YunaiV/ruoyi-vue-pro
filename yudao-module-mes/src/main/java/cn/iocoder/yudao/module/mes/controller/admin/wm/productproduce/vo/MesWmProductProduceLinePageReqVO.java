package cn.iocoder.yudao.module.mes.controller.admin.wm.productproduce.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - MES 生产入库单行分页 Request VO")
@Data
public class MesWmProductProduceLinePageReqVO extends PageParam {

    @Schema(description = "报工单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "报工单编号不能为空")
    private Long feedbackId;

}
