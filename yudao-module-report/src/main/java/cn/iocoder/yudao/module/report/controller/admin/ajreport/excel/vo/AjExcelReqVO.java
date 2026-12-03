package cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.excel.AjExcelExportTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 管理后台 - AJ Excel 报表保存、预览、导出 Request VO，基于 AJ-Report 的 ReportExcelDto（jsonStr 改名为 content）
 *
 * 不同接口只取用其中一部分字段，其余忽略：
 * 1. 保存：reportId、reportCode、setCodes、setParam、content、version
 * 2. 预览、导出：reportCode、setParam（数据集编码与工作簿以库里保存的为准）、exportType（仅导出）；源导出时提交的 rowDatas 不再接收，按未知字段忽略
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ Excel 报表保存、预览、导出 Request VO")
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AjExcelReqVO {

    @Schema(description = "报表编号，保存时使用：取自详情，报表删除后同编码重建时，旧设计器的保存被拒绝", example = "1024")
    private Long reportId;

    @Schema(description = "报表编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "excel_demo")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String reportCode;

    @Schema(description = "报表名称，仅作兼容，不使用", example = "销售报表")
    private String reportName;

    @Schema(description = "数据集编码，保存时使用", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;

    @Schema(description = "分组，仅作兼容，不使用")
    private String reportGroup;

    @Schema(description = "数据集查询参数 JSON，形如 {\"数据集编码\":{\"参数名\":\"值\"}}；保存时 ≤ 1024", example = "{\"set_a\":{\"year\":\"2024\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192") // 预览、导出时访问者可以改参数值；保存时另按列长度 1024 校验
    private String setParam;

    @Schema(description = "报表内容：Univer 工作簿快照的 JSON 串，保存时使用，UTF-8 编码后 ≤ 16777215 字节")
    private String content;

    @Schema(description = "版本号，保存时使用：首次保存为空，之后带回详情或上次保存返回的版本号", example = "0")
    private Integer version;

    @Schema(description = "报表类型，仅作兼容，不使用")
    private String reportType;

    @Schema(description = "数据总计，仅作兼容，不使用")
    private Long total;

    @Schema(description = "导出类型：excel、pdf、word，仅导出使用", example = "excel")
    @InEnum(value = AjExcelExportTypeEnum.class, message = "导出类型必须是 {value}")
    private String exportType;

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
