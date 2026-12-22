package cn.iocoder.yudao.module.hrm.controller.admin.performance.vo.assessment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - HRM 员工绩效考核流程记录 Response VO")
@Data
public class HrmPerformanceProcessRecordRespVO {

    @Schema(description = "标题", example = "2026 年 7 月工资表")
    private String title;

    @Schema(description = "内容", example = "已完成本季度自评")
    private String content;

    @Schema(description = "来源", example = "ACTION")
    private String source;

    @Schema(description = "绩效流程记录状态，参见 HrmPerformanceAssessmentStageStatusEnum 枚举", example = "1")
    private Integer status;

    @Schema(description = "操作人姓名", example = "芋道")
    private String operatorName;

    @Schema(description = "操作时间")
    private LocalDateTime operateTime;

    @Schema(description = "附件地址列表")
    private List<String> fileUrls;

}
