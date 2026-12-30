package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试中心的开始刷题 Response VO")
@Data
public class ExamPortalPracticeStartRespVO {

    @Schema(description = "刷题分组 UUID", requiredMode = Schema.RequiredMode.REQUIRED, example = "b2f1")
    private String groupUuid;

    @Schema(description = "题库名称；练习全部错题、全部收藏的试题时为空", example = "安全知识题库")
    private String bankName;

    @Schema(description = "试题编号列表，按练习顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1,2,3")
    private List<Long> questionIds;

    @Schema(description = "开始的位置，从 0 开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer startIndex;

}
