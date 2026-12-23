package cn.iocoder.yudao.module.mes.controller.admin.wm.miscissue.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmMiscIssueStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmMiscIssueTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 杂项出库单分页 Request VO")
@Data
public class MesWmMiscIssuePageReqVO extends PageParam {

    @Schema(description = "出库单编号", example = "MI20260302001")
    private String code;

    @Schema(description = "出库单名称", example = "库存调整出库")
    private String name;

    @Schema(description = "杂项类型，参见 MesWmMiscIssueTypeEnum 枚举", example = "1")
    @InEnum(MesWmMiscIssueTypeEnum.class)
    private Integer type;

    @Schema(description = "来源单据编号", example = "DOC20260302001")
    private String sourceDocCode;

    @Schema(description = "来源单据类型", example = "PURCHASE_ORDER")
    private String sourceDocType;

    @Schema(description = "状态，参见 MesWmMiscIssueStatusEnum 枚举", example = "0")
    @InEnum(MesWmMiscIssueStatusEnum.class)
    private Integer status;

    @Schema(description = "出库日期范围")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "出库日期范围格式不正确")
    private LocalDateTime[] issueDate;

}
