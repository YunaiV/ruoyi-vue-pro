package cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 学分流水 Response VO")
@Data
public class LmsCreditRecordRespVO {

    @Schema(description = "流水编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    private String nickname;

    @Schema(description = "部门编号", example = "1")
    private Long deptId;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "流水类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer bizType;

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "学分，冲正为负", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.5")
    private BigDecimal credit;

    @Schema(description = "归属年度", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026")
    private Integer creditYear;

    @Schema(description = "获得时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime gainTime;

    @Schema(description = "说明", example = "外部培训")
    private String remark;

    @Schema(description = "是否已冲正", example = "false")
    private Boolean revoked;

}
