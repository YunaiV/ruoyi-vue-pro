package cn.iocoder.yudao.module.im.controller.admin.manager.channel.vo.material;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.im.enums.channel.ImChannelMaterialTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - IM 频道素材分页 Request VO")
@Data
public class ImChannelMaterialPageReqVO extends PageParam {

    @Schema(description = "频道编号", example = "1")
    private Long channelId;

    @Schema(description = "内容类型，参见 ImChannelMaterialTypeEnum 枚举", example = "1")
    @InEnum(ImChannelMaterialTypeEnum.class)
    private Integer type;

    @Schema(description = "标题", example = "活动")
    private String title;

    @Schema(description = "创建时间", example = "[2026-04-01 00:00:00, 2026-04-30 23:59:59]")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
