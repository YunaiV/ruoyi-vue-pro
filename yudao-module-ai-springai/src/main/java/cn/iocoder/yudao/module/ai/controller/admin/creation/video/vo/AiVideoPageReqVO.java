package cn.iocoder.yudao.module.ai.controller.admin.creation.video.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.creation.video.AiVideoStatusEnum;
import cn.iocoder.yudao.module.ai.enums.creation.video.AiVideoTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 视频分页 Request VO")
@Data
public class AiVideoPageReqVO extends PageParam {

    @Schema(description = "用户编号", example = "1")
    private Long userId;

    @Schema(description = "创作类型，参见 AiVideoTypeEnum 枚举", example = "1")
    @InEnum(AiVideoTypeEnum.class)
    private Integer type;

    @Schema(description = "平台，参见 AiPlatformEnum 枚举", example = "MINIMAX")
    @InEnum(AiPlatformEnum.class)
    private String platform;

    @Schema(description = "状态，参见 AiVideoStatusEnum 枚举", example = "40")
    @InEnum(AiVideoStatusEnum.class)
    private Integer status;

    @Schema(description = "是否公开", example = "true")
    private Boolean publicStatus;

    @Schema(description = "提示词，模糊匹配", example = "橘猫")
    private String prompt;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
