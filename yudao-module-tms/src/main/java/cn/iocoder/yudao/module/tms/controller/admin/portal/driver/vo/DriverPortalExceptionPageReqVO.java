package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 司机端异常分页 Request VO")
@Data
public class DriverPortalExceptionPageReqVO extends PageParam {

    @Schema(description = "进度：0处理中、1已处理", example = "0")
    private Integer progress;

}
