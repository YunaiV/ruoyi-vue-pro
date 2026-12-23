package cn.iocoder.yudao.module.im.controller.admin.manager.friend.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.im.enums.friend.ImFriendAddSourceEnum;
import cn.iocoder.yudao.module.im.enums.friend.ImFriendRequestHandleResultEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - IM 好友申请分页 Request VO")
@Data
public class ImFriendRequestManagerPageReqVO extends PageParam {

    @Schema(description = "发起方用户编号", example = "1024")
    private Long fromUserId;

    @Schema(description = "接收方用户编号", example = "2048")
    private Long toUserId;

    @Schema(description = "处理结果，参见 ImFriendRequestHandleResultEnum 枚举", example = "0")
    @InEnum(ImFriendRequestHandleResultEnum.class)
    private Integer handleResult;

    @Schema(description = "添加来源，参见 ImFriendAddSourceEnum 枚举", example = "1")
    @InEnum(ImFriendAddSourceEnum.class)
    private Integer addSource;

    @Schema(description = "创建时间", example = "[2026-04-01 00:00:00, 2026-04-30 23:59:59]")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
