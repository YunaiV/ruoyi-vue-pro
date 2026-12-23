package cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.creation.image.AiImageModeEnum;
import cn.iocoder.yudao.module.ai.enums.creation.image.AiImageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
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
    @InEnum(AiPlatformEnum.class)
    private String platform;

    @Schema(description = "生成方式，参见 AiImageModeEnum 枚举", example = "20")
    @InEnum(AiImageModeEnum.class)
    private Integer mode;

    @Schema(description = "提示词", example = "长城")
    private String prompt;

    @Schema(description = "绘画状态，参见 AiImageStatusEnum 枚举", example = "20")
    @InEnum(AiImageStatusEnum.class)
    private Integer status;

    @Schema(description = "是否发布", example = "true")
    private Boolean publicStatus;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}