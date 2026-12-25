package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO.Param;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO.Transform;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ 数据集测试预览 Request VO")
@Data
public class AjDataSetTestReqVO {

    @Schema(description = "数据集编号；修改已有数据集时传入，没有脚本权限的用户在脚本未改动时也能测试预览", example = "1024")
    private Long id;

    @Schema(description = "数据源编码；http 类型不需要", example = "mysql_ajreport")
    @Size(max = 100, message = "数据源编码长度不能超过 100")
    private String sourceCode;

    @Schema(description = "查询内容：sql 类型为查询 SQL；http 类型为请求信息 JSON", example = "select id, nickname from system_users")
    @Size(max = AjDataSetSaveReqVO.QUERY_MAX_LENGTH, message = "查询内容长度不能超过 " + AjDataSetSaveReqVO.QUERY_MAX_LENGTH)
    private String query;

    @Schema(description = "数据集类型，参见 AjDataSetTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "sql")
    @NotBlank(message = "数据集类型不能为空")
    @InEnum(value = AjDataSetTypeEnum.class, message = "数据集类型必须是 {value}")
    private String type;

    @Schema(description = "查询参数，参数值取示例值 sampleValue；带校验规则时需要脚本权限")
    @Valid
    @Size(max = 200, message = "查询参数不能超过 200 个")
    private List<@NotNull(message = "查询参数不能为空") Param> params;

    @Schema(description = "数据转换；含 js、javaBean 脚本时需要脚本权限")
    @Valid
    @Size(max = 50, message = "数据转换不能超过 50 个")
    private List<@NotNull(message = "数据转换不能为空") Transform> transforms;

}
