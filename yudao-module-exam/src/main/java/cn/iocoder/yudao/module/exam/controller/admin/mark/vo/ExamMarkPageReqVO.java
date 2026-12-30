package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkClaimScopeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 阅卷答卷分页 Request VO")
@Data
public class ExamMarkPageReqVO extends PageParam {

    @Schema(description = "考试编号", example = "1024")
    private Long examinationId;

    @Schema(description = "阅卷状态，参见 ExamAnswerMarkStatusEnum 枚举", example = "1")
    @InEnum(ExamAnswerMarkStatusEnum.class)
    private Integer markStatus;

    @Schema(description = "领卷范围，参见 ExamMarkClaimScopeEnum 枚举；为空表示全部", example = "1")
    @InEnum(ExamMarkClaimScopeEnum.class)
    private Integer claimScope;

    @Schema(description = "交卷时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "交卷时间必须包含开始与结束时间")
    private LocalDateTime[] submitTime;

}
