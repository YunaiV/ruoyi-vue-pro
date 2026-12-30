package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "管理后台 - 司机端任务分页 Request VO")
@Data
public class DriverPortalTaskPageReqVO extends PageParam {

    @Schema(description = "页签：1待发车、2运输中、3已完成", example = "2")
    @Min(value = 1, message = "页签不正确")
    @Max(value = 3, message = "页签不正确")
    private Integer tab;

}
