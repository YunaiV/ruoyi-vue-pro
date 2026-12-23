package cn.iocoder.yudao.module.im.controller.admin.manager.message.vo.channel;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - IM 频道消息分页 Request VO")
@Data
public class ImChannelMessagePageReqVO extends PageParam {

    @Schema(description = "频道编号", example = "1")
    private Long channelId;

    @Schema(description = "素材编号", example = "1024")
    private Long materialId;

    @Schema(description = "发送时间", example = "[2026-04-01 00:00:00, 2026-04-30 23:59:59]")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "发送时间范围格式不正确")
    private LocalDateTime[] sendTime;

}
