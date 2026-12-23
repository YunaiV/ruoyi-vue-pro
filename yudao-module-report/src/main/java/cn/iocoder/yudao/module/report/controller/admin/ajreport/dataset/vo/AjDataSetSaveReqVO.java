package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformStageEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformTypeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
     * sample_result 是 mediumtext 列（16777215 字节）：原 text 列放不下第一行带长文本字段的结果样例，上游跟进 I426AV。
     * 按 UTF-16 字符计，每字符最多 3 字节，写满约 768KB，远在列容量内
     */
    public static final int SAMPLE_RESULT_MAX_LENGTH = 262144;
    /**
     * query 是 text 列（65535 字节，按每字符最多 3 字节计；原 varchar(2048) 放不下多表关联、CTE 的报表 SQL，上游跟进 UP-07）
     */
    public static final int QUERY_MAX_LENGTH = 21845;
    /**
     * 结果缓存时长的上限，单位：秒（1 天）；实际生效时长另受 yudao.report.ajreport.cache.max-ttl-seconds 限制
     */
    public static final int CACHE_TIME_MAX = 86400;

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

    @Schema(description = "数据集类型，参见 AjDataSetTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "sql")
    @NotBlank(message = "数据集类型不能为空")
    @InEnum(value = AjDataSetTypeEnum.class, message = "数据集类型必须是 {value}")
    private String type;

    @Schema(description = "数据源编码；http 类型不需要", example = "mysql_ajreport")
    @Size(max = 100, message = "数据源编码长度不能超过 100")
    private String sourceCode;

    @Schema(description = "查询内容：sql 类型为查询 SQL；http 类型为请求信息 JSON（apiUrl、method、header、body）", example = "select id, nickname from system_users")
    @Size(max = QUERY_MAX_LENGTH, message = "查询内容长度不能超过 " + QUERY_MAX_LENGTH)
    private String query;

    @Schema(description = "结果样例，JSON 数组；保存时只保留第一行", example = "[{\"id\":1,\"nickname\":\"芋道\"}]")
    @Size(max = SAMPLE_RESULT_MAX_LENGTH, message = "结果样例长度不能超过 " + SAMPLE_RESULT_MAX_LENGTH)
    private String sampleResult;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "结果缓存时长，单位：秒；0 或空表示不缓存", example = "60")
    @Min(value = 0, message = "结果缓存时长不能小于 0")
    @Max(value = CACHE_TIME_MAX, message = "结果缓存时长不能超过 " + CACHE_TIME_MAX + " 秒")
    private Integer cacheTime;

    @Schema(description = "版本号，修改时必填，取自详情", example = "1")
    private Integer version;

    @Schema(description = "查询参数列表；保存时按编号比对：带回原编号的修改，没有编号的新增，未提交的逻辑删除")
    @Valid
    @Size(max = 200, message = "查询参数不能超过 200 个")
    private List<@NotNull(message = "查询参数不能为空") Param> params;

    @Schema(description = "数据转换列表；保存时按编号比对，同查询参数；顺序号按提交顺序从 1 起")
    @Valid
    @Size(max = 50, message = "数据转换不能超过 50 个")
    private List<@NotNull(message = "数据转换不能为空") Transform> transforms;

    /**
     * 查询参数项，对应 AJ-Report 的 DataSetParamDto（字段名映射见数据集导入导出）
     */
    @Schema(description = "管理后台 - AJ 数据集查询参数")
    @Data
    public static class Param {

        @Schema(description = "编号；修改时带回详情里的编号，新增的参数为空", example = "1024")
        private Long id;

        @Schema(description = "参数名，对应 SQL 里的 ${参数名}", requiredMode = Schema.RequiredMode.REQUIRED, example = "orderNo")
        @NotBlank(message = "参数名不能为空")
        @Size(max = 50, message = "参数名长度不能超过 50")
        private String name;

        @Schema(description = "参数描述", example = "订单号")
        @Size(max = 100, message = "参数描述长度不能超过 100")
        private String description;

        @Schema(description = "参数类型", example = "string")
        @Size(max = 255, message = "参数类型长度不能超过 255")
        private String type;

        @Schema(description = "示例值，预览取数和设计器的默认参数值", example = "10001")
        @Size(max = 1080, message = "示例值长度不能超过 1080")
        private String sampleValue;

        @Schema(description = "是否必填；为空时按必填处理", example = "true")
        private Boolean required;

        @Schema(description = "校验脚本（JS），返回 true 表示通过，也可以返回转换后的参数值；非空时需要脚本权限",
                example = "function verification(data) { return true; }")
        @Size(max = 2048, message = "校验脚本长度不能超过 2048")
        private String validationScript;

        @Schema(description = "排序；保存时按提交顺序从 1 重新编号", example = "1")
        private Integer sort;

    }

    /**
     * 数据转换项，对应 AJ-Report 的 DataSetTransformDto（字段名映射见数据集导入导出）
     */
    @Schema(description = "管理后台 - AJ 数据集数据转换")
    @Data
    public static class Transform {

        @Schema(description = "编号；修改时带回详情里的编号，新增的转换为空", example = "1024")
        private Long id;

        @Schema(description = "转换类型，参见 AjDataSetTransformTypeEnum 枚举：js、javaBean（Groovy）、dict（字典翻译）", requiredMode = Schema.RequiredMode.REQUIRED, example = "dict")
        @NotBlank(message = "转换类型不能为空")
        @InEnum(value = AjDataSetTransformTypeEnum.class, message = "转换类型必须是 {value}")
        private String type;

        @Schema(description = "转换脚本：js、javaBean 类型为脚本，非空时需要脚本权限；dict 类型为 {字段: {键: 显示值}} 的 JSON",
                example = "{\"status\": {\"0\": \"待支付\", \"10\": \"已支付\"}}")
        @Size(max = 10800, message = "转换脚本长度不能超过 10800")
        private String transformScript;

        @Schema(description = "执行阶段，参见 AjDataSetTransformStageEnum 枚举：before（前置处理，只支持 js、javaBean）、after（后置转换）；为空按后置",
                example = "after")
        @InEnum(value = AjDataSetTransformStageEnum.class, message = "执行阶段必须是 {value}")
        private String stage;

        @Schema(description = "排序；保存时按提交顺序从 1 重新编号", example = "1")
        private Integer sort;

        /**
         * 空白的执行阶段按未指定（null）处理，即后置；非空白的取值由 @InEnum 校验
         */
        public Transform setStage(String stage) {
            this.stage = StrUtil.isBlank(stage) ? null : stage;
            return this;
        }

    }

}
