package cn.iocoder.yudao.module.promotion.controller.admin.diy.vo.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 装修模板 Response VO")
@Data
public class DiyTemplateRespVO {

    @Schema(description = "装修模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "31209")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "默认主题")
    private String name;

    @Schema(description = "备注", example = "默认主题")
    private String remark;

    @Schema(description = "预览图", example = "[https://www.iocoder.cn/1.jpg]")
    private List<String> previewPicUrls;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "是否使用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean used;

    @Schema(description = "使用时间")
    private LocalDateTime usedTime;

}
