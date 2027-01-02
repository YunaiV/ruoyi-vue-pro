package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 问卷外部接口选项拉取 Request VO")
@Data
public class SurveyHttpOptionFetchReqVO {

    @Schema(description = "接口地址，仅支持公网 http 或 https 地址", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://www.iocoder.cn/options")
    @NotBlank(message = "接口地址不能为空")
    @Size(max = 500, message = "接口地址长度不能超过 500")
    private String url;

    @Schema(description = "选项数组在响应中的路径，以 . 分隔；为空时响应本身就是数组", example = "data.list")
    @Size(max = 200, message = "数据路径长度不能超过 200")
    private String dataPath;

    @Schema(description = "选项文案的字段名，为空时使用 label", example = "label")
    @Size(max = 64, message = "文案字段长度不能超过 64")
    private String labelField;

    @Schema(description = "选项值的字段名，为空时使用 value", example = "value")
    @Size(max = 64, message = "值字段长度不能超过 64")
    private String valueField;

    @Schema(description = "下级选项数组的字段名，仅级联题传入；为空时只读取一层", example = "children")
    @Size(max = 64, message = "下级字段长度不能超过 64")
    private String childrenField;

    @Schema(description = "自定义请求头，最多 10 个", example = "{\"X-Api-Key\": \"yudao\"}")
    @Size(max = 10, message = "请求头不能超过 10 个")
    private Map<String, String> headers;

}
