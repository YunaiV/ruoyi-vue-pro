package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学习中心统一检索 Request VO")
@Data
public class LmsPortalSearchReqVO {

    /**
     * 每类结果的默认返回数量
     */
    public static final int DEFAULT_LIMIT = 10;

    @Schema(description = "搜索关键词", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全")
    @NotBlank(message = "搜索关键词不能为空")
    @Size(max = 100, message = "搜索关键词不能超过 100 个字符")
    private String keyword;

    @Schema(description = "每类结果的返回数量，默认 10，最大 20", example = "10")
    @Min(value = 1, message = "返回数量不能小于 1")
    @Max(value = 20, message = "返回数量不能大于 20")
    private Integer limit = DEFAULT_LIMIT;

}
