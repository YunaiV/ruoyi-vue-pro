package cn.iocoder.yudao.module.mes.controller.admin.dv.repair.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.dv.MesDvRepairResultEnum;
import cn.iocoder.yudao.module.mes.enums.dv.MesDvRepairStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 维修工单分页 Request VO")
@Data
public class MesDvRepairPageReqVO extends PageParam {

    @Schema(description = "维修工单编码", example = "REP2024001")
    private String code;

    @Schema(description = "维修工单名称", example = "注塑机维修")
    private String name;

    @Schema(description = "设备编号", example = "1")
    private Long machineryId;

    @Schema(description = "维修结果，参见 MesDvRepairResultEnum 枚举", example = "1")
    @InEnum(MesDvRepairResultEnum.class)
    private Integer result;

    @Schema(description = "状态，参见 MesDvRepairStatusEnum 枚举", example = "0")
    @InEnum(MesDvRepairStatusEnum.class)
    private Integer status;

    @Schema(description = "报修日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "报修日期范围格式不正确")
    private LocalDateTime[] requireDate;

}
