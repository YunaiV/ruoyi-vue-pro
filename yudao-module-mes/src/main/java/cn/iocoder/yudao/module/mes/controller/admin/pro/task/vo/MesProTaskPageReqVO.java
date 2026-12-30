package cn.iocoder.yudao.module.mes.controller.admin.pro.task.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProTaskStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 生产任务分页 Request VO")
@Data
public class MesProTaskPageReqVO extends PageParam {

    @Schema(description = "任务编码", example = "PT202503150001")
    private String code;

    @Schema(description = "任务名称", example = "注塑任务")
    private String name;

    @Schema(description = "生产工单编号", example = "1")
    private Long workOrderId;

    @Schema(description = "工艺路线编号", example = "1")
    private Long routeId;

    @Schema(description = "工序编号", example = "1")
    private Long processId;

    @Schema(description = "工作站编号", example = "1")
    private Long workstationId;

    @Schema(description = "任务状态，参见 MesProTaskStatusEnum 枚举", example = "0")
    @InEnum(MesProTaskStatusEnum.class)
    private Integer status;

    @Schema(description = "任务状态列表（IN 查询）", example = "[0, 1, 2]")
    private List<Integer> statuses;

    @Schema(description = "是否质检（关联工艺路线工序）", example = "true")
    private Boolean checkFlag;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
