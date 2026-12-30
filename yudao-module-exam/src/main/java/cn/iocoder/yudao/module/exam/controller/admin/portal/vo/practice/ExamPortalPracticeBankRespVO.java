package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "管理后台 - 考试中心的刷题题库 Response VO")
@Data
public class ExamPortalPracticeBankRespVO {

    @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "题库名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全知识题库")
    private String name;

    @Schema(description = "是否全员开放", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean allDept;

    @Schema(description = "启用的试题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "84")
    private Long questionCount;

    @Schema(description = "题型与试题数的映射", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<Integer, Long> typeCounts;

    @Schema(description = "启用的参考资料数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Long documentCount;

    @Schema(description = "练习过的试题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "56")
    private Long practicedCount;

    @Schema(description = "正确率，单位：%；没有刷题时为空", example = "84.2")
    private BigDecimal rightRate;

    @Schema(description = "错题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Long wrongCount;

    @Schema(description = "本人收藏的启用试题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long favoriteQuestionCount;

    @Schema(description = "是否已收藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean favorite;

    @Schema(description = "刷题人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "36")
    private Long practiceUserCount;

    @Schema(description = "收藏人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Long favoriteCount;

}
