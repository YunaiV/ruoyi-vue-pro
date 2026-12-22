package cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - AJ 数据源类型的连接表单 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSourceTypeRespVO {

    @Schema(description = "数据源类型，参见 AjDataSourceTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "mysql")
    private String type;

    @Schema(description = "连接表单的字段", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Field> fields;

    @Schema(description = "连接表单的字段")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Field {

        @Schema(description = "在连接配置 JSON 里的键", requiredMode = Schema.RequiredMode.REQUIRED, example = "jdbcUrl")
        private String name;

        @Schema(description = "显示名", requiredMode = Schema.RequiredMode.REQUIRED, example = "连接串")
        private String label;

        @Schema(description = "是否必填", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean required;

        @Schema(description = "输入提示", example = "jdbc:mysql://127.0.0.1:3306/demo")
        private String placeholder;

        @Schema(description = "输入框类型：text、password、textarea", requiredMode = Schema.RequiredMode.REQUIRED, example = "textarea")
        private String inputType;

        @Schema(description = "默认值", example = "jdbc:mysql://127.0.0.1:3306/demo")
        private String defaultValue;

    }

}
