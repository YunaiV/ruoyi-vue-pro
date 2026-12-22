package cn.iocoder.yudao.module.hrm.controller.admin.home.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - HRM 首页日历事项 Response VO")
@Data
public class HrmHomeCalendarItemRespVO {

    @Schema(description = "员工个人备忘编号", example = "1024")
    private Long personalNoteId;

    @Schema(description = "事项类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "事项类型名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "备忘")
    private String typeName;

    @Schema(description = "事项内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道 入职周年")
    private String content;

    @Schema(description = "关联业务编号", example = "1024")
    private Long typeId;

    @Schema(description = "事项日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-09-07")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate date;

    @Schema(description = "事项时间")
    private LocalDateTime eventTime;

}
