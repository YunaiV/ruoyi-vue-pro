package cn.iocoder.yudao.module.im.controller.admin.manager.group.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.im.enums.group.ImGroupAddSourceEnum;
import cn.iocoder.yudao.module.im.enums.group.ImGroupRequestHandleResultEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - IM 加群申请分页 Request VO")
@Data
public class ImGroupRequestManagerPageReqVO extends PageParam {

    @Schema(description = "群编号", example = "1024")
    private Long groupId;

    @Schema(description = "申请人 / 被邀请人用户编号", example = "2048")
    private Long userId;

    @Schema(description = "邀请人用户编号", example = "31460")
    private Long inviterUserId;

    @Schema(description = "处理结果，参见 ImGroupRequestHandleResultEnum 枚举", example = "0")
    @InEnum(ImGroupRequestHandleResultEnum.class)
    private Integer handleResult;

    @Schema(description = "加入来源，参见 ImGroupAddSourceEnum 枚举", example = "1")
    @InEnum(ImGroupAddSourceEnum.class)
    private Integer addSource;

    @Schema(description = "创建时间", example = "[2026-04-01 00:00:00, 2026-04-30 23:59:59]")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
