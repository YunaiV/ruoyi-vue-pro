package cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.creation.music.AiMusicGenerateModeEnum;
import cn.iocoder.yudao.module.ai.enums.creation.music.AiMusicStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI 音乐分页 Request VO")
@Data
public class AiMusicPageReqVO extends PageParam {

    @Schema(description = "用户编号", example = "12212")
    private Long userId;

    @Schema(description = "音乐名称，模糊匹配", example = "夏夜晚风")
    private String title;

    @Schema(description = "音乐状态，参见 AiMusicStatusEnum 枚举", example = "40")
    @InEnum(AiMusicStatusEnum.class)
    private Integer status;

    @Schema(description = "生成模式，参见 AiMusicGenerateModeEnum 枚举", example = "1")
    @InEnum(AiMusicGenerateModeEnum.class)
    private Integer generateMode;

    @Schema(description = "是否公开", example = "true")
    private Boolean publicStatus;

    @Schema(description = "关键词，模糊匹配歌曲描述或歌词", example = "晚风")
    private String keyword;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
