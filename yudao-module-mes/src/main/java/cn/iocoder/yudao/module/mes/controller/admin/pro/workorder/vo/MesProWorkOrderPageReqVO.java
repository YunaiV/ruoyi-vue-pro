package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 生产工单分页 Request VO")
@Data
public class MesProWorkOrderPageReqVO extends PageParam {

    @Schema(description = "工单编码", example = "WO-001")
    private String code;

    @Schema(description = "工单名称", example = "生产工单-A")
    private String name;

    @Schema(description = "工单类型，参见 MesProWorkOrderTypeEnum 枚举", example = "1")
    @InEnum(MesProWorkOrderTypeEnum.class)
    private Integer type;

    @Schema(description = "来源单据编号", example = "SO-001")
    private String orderSourceCode;

    @Schema(description = "产品编号", example = "100")
    private Long productId;

    @Schema(description = "客户编号", example = "300")
    private Long clientId;

    @Schema(description = "工单状态，参见 MesProWorkOrderStatusEnum 枚举", example = "1")
    @InEnum(MesProWorkOrderStatusEnum.class)
    private Integer status;

    @Schema(description = "需求日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "需求日期范围格式不正确")
    private LocalDateTime[] requestDate;

}
