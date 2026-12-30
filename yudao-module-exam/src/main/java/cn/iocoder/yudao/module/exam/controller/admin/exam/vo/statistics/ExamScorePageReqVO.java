package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 考试成绩分页 Request VO")
@Data
public class ExamScorePageReqVO extends PageParam {

    @Schema(description = "考试编号；为空时查询全部考试", example = "1024")
    private Long examinationId;

    @Schema(description = "部门编号，包含下级部门", example = "100")
    private Long deptId;

    @Schema(description = "考生姓名或账号", example = "芋道")
    private String userKeyword;

    @Schema(description = "考核结果，参见 ExamPassStatusEnum 枚举", example = "1")
    @InEnum(ExamPassStatusEnum.class)
    private Integer passStatus;

    @Schema(description = "有效答卷的交卷时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "交卷时间必须包含开始与结束时间")
    private LocalDateTime[] submitTime;

}
