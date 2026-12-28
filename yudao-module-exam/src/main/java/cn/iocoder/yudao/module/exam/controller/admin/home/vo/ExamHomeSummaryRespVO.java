package cn.iocoder.yudao.module.exam.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考试首页汇总 Response VO；没有权限的指标返回空")
@Data
public class ExamHomeSummaryRespVO {

    @Schema(description = "进行中的考试数", example = "3")
    private Integer ongoingExamCount;
    @Schema(description = "正在答题的答卷数", example = "42")
    private Long answeringCount;

    @Schema(description = "待阅卷的答卷数", example = "18")
    private Long markingCount;
    @Schema(description = "待阅卷是否统计全部；否则只统计本人负责的考试", example = "true")
    private Boolean markingQueryAll;

    @Schema(description = "启用题库中，启用的试题数", example = "386")
    private Long questionCount;
    @Schema(description = "启用的题库数", example = "4")
    private Integer bankCount;

    @Schema(description = "本月颁发的证书数，不包含已吊销", example = "126")
    private Long monthCertificateCount;
    @Schema(description = "30 天内到期的证书数", example = "5")
    private Long expiringCertificateCount;

}
