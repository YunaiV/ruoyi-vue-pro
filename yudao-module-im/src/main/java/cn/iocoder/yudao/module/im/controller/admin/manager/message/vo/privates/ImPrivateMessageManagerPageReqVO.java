package cn.iocoder.yudao.module.im.controller.admin.manager.message.vo.privates;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.im.enums.ImContentTypeEnum;
import cn.iocoder.yudao.module.im.enums.message.ImMessageStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - IM 私聊消息分页 Request VO")
@Data
public class ImPrivateMessageManagerPageReqVO extends PageParam {

    @Schema(description = "发送人编号", example = "1024")
    private Long senderId;

    @Schema(description = "接收人编号", example = "2048")
    private Long receiverId;

    @Schema(description = "消息类型，参见 ImContentTypeEnum 枚举", example = "101")
    @InEnum(ImContentTypeEnum.class)
    private Integer type;

    @Schema(description = "消息内容", example = "你好")
    private String content;

    @Schema(description = "消息状态，参见 ImMessageStatusEnum 枚举", example = "0")
    @InEnum(ImMessageStatusEnum.class)
    private Integer status;

    @Schema(description = "发送时间", example = "[2026-04-01 00:00:00, 2026-04-30 23:59:59]")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "发送时间范围格式不正确")
    private LocalDateTime[] sendTime;

}
