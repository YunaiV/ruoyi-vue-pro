package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AJ 数据集 Response VO")
@Data
public class AjDataSetRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "数据集编码", example = "order_list")
    private String code;

    @Schema(description = "数据集名称", example = "订单列表")
    private String name;

    @Schema(description = "数据集描述", example = "按状态查询订单")
    private String description;

    @Schema(description = "数据集类型，参见 AjDataSetTypeEnum 枚举", example = "sql")
    private String type;

    @Schema(description = "数据源编码", example = "mysql_ajreport")
    private String sourceCode;

    @Schema(description = "查询内容：sql 类型为查询 SQL，http 类型为请求信息 JSON", example = "select id, nickname from system_users")
    private String query;

    @Schema(description = "结果样例 JSON", example = "[{\"id\":1,\"nickname\":\"芋道\"}]")
    private String sampleResult;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    @Schema(description = "结果缓存时长，单位：秒；0 表示不缓存", example = "60")
    private Integer cacheTime;

    @Schema(description = "版本号，修改时带回", example = "1")
    private Integer version;

    @Schema(description = "查询参数列表，仅详情返回")
    private List<AjDataSetSaveReqVO.Param> params;

    @Schema(description = "数据转换列表，仅详情返回")
    private List<AjDataSetSaveReqVO.Transform> transforms;

}
