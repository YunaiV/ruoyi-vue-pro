package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试成绩排名 Response VO")
@Data
public class ExamRankRespVO {

    @Schema(description = "参与排名总人数，只包含已出分、非违纪的考生", requiredMode = Schema.RequiredMode.REQUIRED, example = "25")
    private Integer totalCount;

    @Schema(description = "当前考生的名次；管理端查询或未上榜时为空", example = "1")
    private Integer myRank;

    @Schema(description = "当前考生的最终成绩；管理端查询或未上榜时为空", example = "92")
    private BigDecimal myScore;

    @Schema(description = "当前考生的有效答卷用时，单位：秒；管理端查询或未上榜时为空", example = "750")
    private Long myDurationSeconds;

    @Schema(description = "排名列表，按名次正序", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> list;

    @Schema(description = "成绩排名")
    @Data
    public static class Item {

        @Schema(description = "名次，从 1 开始；成绩与用时都相同时并列", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer rank;

        @Schema(description = "考生用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long userId;
        @Schema(description = "考生姓名", example = "芋道")
        private String nickname;
        @Schema(description = "考生部门名称", example = "研发部")
        private String deptName;

        @Schema(description = "最终成绩", requiredMode = Schema.RequiredMode.REQUIRED, example = "92")
        private BigDecimal score;

        @Schema(description = "考核结果，参见 ExamPassStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer passStatus;

        @Schema(description = "作答用时，单位：秒", example = "750")
        private Long durationSeconds;

        @Schema(description = "交卷时间")
        private LocalDateTime submitTime;

        @Schema(description = "是否为当前登录用户；管理端查询时为空", example = "true")
        private Boolean self;

    }

}
