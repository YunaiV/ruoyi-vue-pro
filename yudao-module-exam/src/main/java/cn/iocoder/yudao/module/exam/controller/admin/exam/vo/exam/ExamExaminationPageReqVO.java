package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationDisplayStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 考试场次分页 Request VO")
@Data
public class ExamExaminationPageReqVO extends PageParam {

    @Schema(description = "考试名称", example = "安全生产考核")
    private String name;

    @Schema(description = "分类编号，包含它的全部下级", example = "1024")
    private Long categoryId;

    @Schema(description = "试卷编号", example = "1024")
    private Long paperId;

    @Schema(description = "展示状态，参见 ExamExaminationDisplayStatusEnum 枚举", example = "3")
    @InEnum(ExamExaminationDisplayStatusEnum.class)
    private Integer displayStatus;

    @Schema(description = "开考时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "开考时间必须包含开始和结束")
    private LocalDateTime[] startTime;

}
