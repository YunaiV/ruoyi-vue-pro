package cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AJ 报表 Response VO")
@Data
public class AjReportRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "报表名称", example = "销售大屏")
    private String name;

    @Schema(description = "报表编码", example = "sales_screen")
    private String code;

    @Schema(description = "分组", example = "销售")
    private String groupName;

    @Schema(description = "报表类型，参见 AjReportTypeEnum 枚举", example = "screen")
    private String type;

    @Schema(description = "缩略图，宿主文件服务返回的完整地址", example = "https://www.iocoder.cn/xx.png")
    private String picUrl;

    @Schema(description = "报表描述", example = "销售数据大屏")
    private String description;

    @Schema(description = "报表作者", example = "admin")
    private String author;

    @Schema(description = "下载次数", example = "0")
    private Long downloadCount;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer status;

    @Schema(description = "关联的数据集编码；打印模板至多 1 个", example = "[\"order_list\"]")
    private List<String> setCodes;

    @Schema(description = "版本号，修改时带回", example = "0")
    private Integer version;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    @Schema(description = "可见范围，参见 AjReportViewScopeEnum 枚举；只在详情返回，列表、按编码获取时为空", example = "0")
    private Integer viewScope;

    @Schema(description = "指定可见的用户编号；只在详情返回", example = "[1, 100]")
    private List<Long> viewUserIds;

    @Schema(description = "指定可见的角色编号；只在详情返回", example = "[2]")
    private List<Long> viewRoleIds;

}
