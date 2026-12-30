package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 毛利分析分页 Request VO")
@Data
public class TmsProfitPageReqVO extends PageParam {

    @Schema(description = "统计维度：order、trip、customer", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "order")
    @NotBlank(message = "统计维度：order、trip、customer不能为空")
    @Pattern(regexp = "order|trip|customer", message = "统计维度只能是 order、trip、customer")
    private String dimension;

    @Schema(description = "单号或货主名称", example = "TO202612240001")
    private String keyword;

    @Schema(description = "创建时间")
    @Size(min = 2, max = 2, message = "创建时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
