package cn.iocoder.yudao.module.ai1.controller.admin.creation.image.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI 绘画分页 Request VO")
@Data
public class AiImagePageReqVO extends PageParam {

    @Schema(description = "用户编号", example = "28987")
    private Long userId;

    @Schema(description = "平台，参见 AiPlatformEnum 枚举", example = "OPENAI")
    private String platform;

    @Schema(description = "生成方式，参见 AiImageModeEnum 枚举", example = "20")
    private Integer mode;

    @Schema(description = "提示词", example = "长城")
    private String prompt;

    @Schema(description = "绘画状态，参见 AiImageStatusEnum 枚举", example = "20")
    private Integer status;

    @Schema(description = "是否发布", example = "true")
    private Boolean publicStatus;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}