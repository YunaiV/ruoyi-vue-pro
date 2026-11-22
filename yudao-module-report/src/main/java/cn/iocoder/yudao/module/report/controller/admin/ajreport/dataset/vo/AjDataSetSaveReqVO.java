package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 数据集新增/修改 Request VO")
@Data
public class AjDataSetSaveReqVO {

    /**
     * sample_result 是 text 列（65535 字节，按每字符最多 3 字节计）
     */
    public static final int SAMPLE_RESULT_MAX_LENGTH = 21845;

    @Schema(description = "编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "数据集编码，未删除的数据集中唯一，创建后不可修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "order_list")
    @NotBlank(message = "数据集编码不能为空")
    @Size(max = 50, message = "数据集编码长度不能超过 50")
    private String code;

    @Schema(description = "数据集名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单列表")
    @NotBlank(message = "数据集名称不能为空")
    @Size(max = 100, message = "数据集名称长度不能超过 100")
    private String name;

    @Schema(description = "数据集描述", example = "按状态查询订单")
    @Size(max = 255, message = "数据集描述长度不能超过 255")
    private String description;

    @Schema(description = "数据集类型，参见 AjDataSetTypeEnum：sql、http", requiredMode = Schema.RequiredMode.REQUIRED, example = "sql")
    @NotBlank(message = "数据集类型不能为空")
    @InEnum(value = AjDataSetTypeEnum.class, message = "数据集类型必须是 {value}")
    private String type;

    @Schema(description = "数据源编码；http 类型不需要", example = "mysql_ajreport")
    @Size(max = 50, message = "数据源编码长度不能超过 50")
    private String sourceCode;

    @Schema(description = "查询内容：sql 类型为查询 SQL；http 类型为请求信息 JSON（apiUrl、method、header、body）")
    @Size(max = 2048, message = "查询内容长度不能超过 2048")
    private String query;

    @Schema(description = "结果样例，JSON 数组；保存时只保留第一行")
    @Size(max = SAMPLE_RESULT_MAX_LENGTH, message = "结果样例长度不能超过 " + SAMPLE_RESULT_MAX_LENGTH)
    private String sampleResult;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "版本号，修改时必填，取自详情", example = "1")
    private Integer version;

    @Schema(description = "查询参数列表；保存时整组替换：原有参数逻辑删除后再插入")
    @Valid
    @Size(max = 200, message = "查询参数不能超过 200 个")
    private List<AjDataSetParamVO> params;

    @Schema(description = "数据转换列表；保存时整组替换：原有转换逻辑删除后再插入，顺序号按提交顺序从 1 起")
    @Valid
    @Size(max = 50, message = "数据转换不能超过 50 个")
    private List<AjDataSetTransformVO> transforms;

}
