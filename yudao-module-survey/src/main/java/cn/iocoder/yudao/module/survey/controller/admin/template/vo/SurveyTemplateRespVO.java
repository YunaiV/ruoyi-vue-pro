package cn.iocoder.yudao.module.survey.controller.admin.template.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 问卷模板 Response VO")
@Data
public class SurveyTemplateRespVO {

    @Schema(description = "模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "类型，参见 SurveyTemplateTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "分类，参见 survey_template_category 字典", requiredMode = Schema.RequiredMode.REQUIRED, example = "general")
    private String category;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户满意度调查")
    private String name;

    @Schema(description = "简介", example = "了解客户对产品与服务的评价")
    private String description;

    @Schema(description = "封面地址", example = "https://www.iocoder.cn/cover.png")
    private String coverUrl;

    @Schema(description = "标签")
    private List<String> tags;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "题目数量，主题皮肤为 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Integer questionCount;

    @Schema(description = "外观，常用题组为空")
    private SurveyStyleConfig style;

    @Schema(description = "内容，仅详情返回；结构由类型决定")
    private Map<String, Object> content;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
