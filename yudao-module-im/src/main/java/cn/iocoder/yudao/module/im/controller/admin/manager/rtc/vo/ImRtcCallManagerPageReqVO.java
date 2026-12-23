package cn.iocoder.yudao.module.im.controller.admin.manager.rtc.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.im.enums.ImConversationTypeEnum;
import cn.iocoder.yudao.module.im.enums.rtc.ImRtcCallEndReasonEnum;
import cn.iocoder.yudao.module.im.enums.rtc.ImRtcCallMediaTypeEnum;
import cn.iocoder.yudao.module.im.enums.rtc.ImRtcCallStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - IM 通话记录分页 Request VO")
@Data
public class ImRtcCallManagerPageReqVO extends PageParam {

    @Schema(description = "发起人用户编号", example = "1024")
    private Long inviterUserId;

    @Schema(description = "会话类型，参见 ImConversationTypeEnum 枚举", example = "1")
    @InEnum(ImConversationTypeEnum.class)
    private Integer conversationType;

    @Schema(description = "媒体类型，参见 ImRtcCallMediaTypeEnum 枚举", example = "1")
    @InEnum(ImRtcCallMediaTypeEnum.class)
    private Integer mediaType;

    @Schema(description = "通话状态，参见 ImRtcCallStatusEnum 枚举", example = "10")
    @InEnum(ImRtcCallStatusEnum.class)
    private Integer status;

    @Schema(description = "结束原因，参见 ImRtcCallEndReasonEnum 枚举", example = "1")
    @InEnum(ImRtcCallEndReasonEnum.class)
    private Integer endReason;

    @Schema(description = "发起时间", example = "[2026-04-01 00:00:00, 2026-04-30 23:59:59]")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "发起时间范围格式不正确")
    private LocalDateTime[] startTime;

}
