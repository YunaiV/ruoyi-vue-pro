package cn.iocoder.yudao.module.member.controller.admin.level.vo.experience;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.member.enums.MemberExperienceBizTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 会员经验记录分页 Request VO")
@Data
public class MemberExperienceRecordPageReqVO extends PageParam {

    @Schema(description = "用户编号", example = "3638")
    private Long userId;

    @Schema(description = "业务编号", example = "12164")
    private String bizId;

    @Schema(description = "业务类型，参见 MemberExperienceBizTypeEnum 枚举", example = "1")
    @InEnum(MemberExperienceBizTypeEnum.class)
    private Integer bizType;

    @Schema(description = "标题", example = "增加经验")
    private String title;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
