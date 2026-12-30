package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 考前体检 Response VO")
@Data
public class ExamPrePublishCheckRespVO {

    @Schema(description = "是否可以发布；没有阻断级的检查项时为 true", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean passable;

    @Schema(description = "检查项列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> items;

    @Schema(description = "检查项")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {

        @Schema(description = "标识，参见 ExamPrePublishCheckItemEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer code;

        @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "关联试卷")
        private String name;

        @Schema(description = "级别，参见 ExamPrePublishCheckLevelEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer level;

        @Schema(description = "说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "试卷已发布，共 20 道题")
        private String message;

    }

}
