package cn.iocoder.yudao.module.ai.controller.admin.creation.write.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.creation.write.AiWriteTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI 写作分页 Request VO")
@Data
public class AiWritePageReqVO extends PageParam {

    @Schema(description = "用户编号", example = "28404")
    private Long userId;

    @Schema(description = "写作类型，参见 AiWriteTypeEnum 枚举", example = "1")
    @InEnum(AiWriteTypeEnum.class)
    private Integer type;

    @Schema(description = "平台，参见 AiPlatformEnum 枚举", example = "ALIBABA")
    @InEnum(AiPlatformEnum.class)
    private String platform;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}