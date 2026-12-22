package cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ 数据报表保存设计 Request VO")
@Data
public class AjDocumentDesignReqVO {

    @Schema(description = "报表编号，取自设计详情：报表删除后同编码重建时，旧设计器的保存被拒绝", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1024")
    @NotNull(message = "报表编号不能为空")
    private Long reportId;

    @Schema(description = "报表编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "excel_demo")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String reportCode;

    @Schema(description = "数据集编码", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;

    @Schema(description = "数据集查询参数 JSON，形如 {\"数据集编码\":{\"参数名\":\"值\"}}", example = "{\"set_a\":{\"year\":\"2024\"}}")
    @Size(max = 1024, message = "查询参数长度不能超过 1024")
    private String setParam;

    @Schema(description = "设计内容：报表类型对应的 Univer 快照（Excel 工作簿、Word 文档、PDF）的 JSON 串，UTF-8 编码后 ≤ 16777215 字节",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"id\":\"w\",\"sheetOrder\":[\"a\"],\"styles\":{},"
                    + "\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},"
                    + "\"sheets\":{\"a\":{\"id\":\"a\",\"name\":\"A\","
                    + "\"cellData\":{\"0\":{\"0\":{\"v\":\"x\",\"t\":1},"
                    + "\"1\":{\"v\":\"y\",\"t\":1,\"s\":{\"vt\":2}}}}}}}")
    @NotBlank(message = "报表内容不能为空")
    private String content;

    @Schema(description = "版本号，必填：带回设计详情或上次保存返回的版本号（还没保存过内容的报表也返回版本号）", example = "0")
    private Integer version;

    @AssertTrue(message = "数据集编码不能为空白，首尾不能有空白字符（含全角空格），且不能包含逗号")
    @JsonIgnore
    public boolean isSetCodesValid() {
        return CollUtil.isEmpty(setCodes) || setCodes.stream().allMatch(code -> StrUtil.isNotBlank(code)
                && code.equals(StrUtil.trim(code)) && !code.contains(StrUtil.COMMA));
    }

    @AssertTrue(message = "数据集编码长度不能超过 255")
    @JsonIgnore
    public boolean isSetCodesLengthValid() {
        return setCodes == null || CollUtil.join(setCodes, StrUtil.COMMA).length() <= 255;
    }

}
