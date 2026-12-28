package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyViewTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 问卷分页 Request VO")
@Data
public class SurveyPageReqVO extends PageParam {

    /**
     * 分组编号 - 未分组
     */
    public static final Long GROUP_ID_UNGROUPED = 0L;

    @Schema(description = "视图类型，参见 SurveyViewTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "视图类型不能为空")
    @InEnum(SurveyViewTypeEnum.class)
    private Integer viewType;

    @Schema(description = "分组编号，为空表示全部，0 表示未分组", example = "1024")
    private Long groupId;

    @Schema(description = "问卷标题", example = "员工满意度")
    private String title;

    @Schema(description = "状态，参见 SurveyStatusEnum 枚举", example = "1")
    @InEnum(SurveyStatusEnum.class)
    private Integer status;

    @Schema(description = "标签", example = "人事")
    private String tag;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围必须包含开始时间和结束时间")
    private LocalDateTime[] createTime;

}
