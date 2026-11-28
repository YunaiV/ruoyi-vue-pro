package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dashboard.AjDashboardFitModeEnum;
import com.alibaba.fastjson.JSONObject;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AJ 大屏详情，对应 AJ-Report 的 ReportDashboardObjectDto")
@Data
public class AjDashboardObjectVO implements Serializable {

    @Schema(description = "报表编码", example = "sales_screen")
    @NotEmpty(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50 个字符")
    private String reportCode;

    @Schema(description = "大屏，含组件；保存接口必填")
    @NotNull(message = "大屏不能为空")
    @Valid
    private Dashboard dashboard;

    @Schema(description = "组件；保存接口必填，导入导出文件也用这里，详情接口为 null（组件在 dashboard.widgets）")
    @NotNull(message = "组件不能为空")
    @Valid
    private List<Widget> widgets;

    @Schema(name = "AjDashboardVO", description = "管理后台 - AJ 大屏，对应 AJ-Report 的 ReportDashboardDto")
    @Data
    public static class Dashboard implements Serializable {

        @Schema(description = "编号")
        private Long id;

        @Schema(description = "创建时间")
        private LocalDateTime createTime;

        @Schema(description = "更新时间")
        private LocalDateTime updateTime;

        @Schema(description = "版本号；设计器保存时必须带回详情里的版本号，首次保存为空；导入时忽略", example = "0")
        private Integer version;

        // ========== ReportDashboardDto ==========

        @Schema(description = "报表编码")
        private String reportCode;

        @Schema(description = "看板标题")
        @Size(max = 254, message = "看板标题长度不能超过 254 个字符")
        private String title;

        @Schema(description = "宽度，单位 px")
        private Integer width;

        @Schema(description = "高度，单位 px")
        private Integer height;

        @Schema(description = "背景色")
        @Size(max = 24, message = "背景色长度不能超过 24 个字符")
        private String backgroundColor;

        @Schema(description = "背景图片地址；导入导出文件里沿用 AJ-Report 的键名 backgroundImage")
        @Size(max = 254, message = "背景图片地址长度不能超过 254 个字符")
        private String backgroundImageUrl;

        @Schema(description = "辅助线")
        @Size(max = 4096, message = "辅助线长度不能超过 4096 个字符")
        private String presetLine;

        @Schema(description = "自动刷新间隔，单位：秒")
        private Integer refreshSeconds;

        // TODO @AI：使用 int 噢。按照项目的风格噢；
        @Schema(description = "适配方式：contain 等比居中、width 定宽滚动、height 定高滚动、fill 拉伸铺满；为空按 contain",
                example = "contain")
        @InEnum(value = AjDashboardFitModeEnum.class, message = "适配方式必须是 {value}")
        private String fitMode;

        @Schema(description = "组件")
        private List<Widget> widgets;

    }

    @Schema(name = "AjDashboardWidgetVO", description = "管理后台 - AJ 大屏组件，对应 AJ-Report 的 ReportDashboardWidgetDto")
    @Data
    public static class Widget implements Serializable {

        @Schema(description = "组件类型", example = "widget-barchart")
        @Size(max = 50, message = "组件类型长度不能超过 50 个字符")
        private String type;

        @Schema(description = "组件的值")
        private WidgetValue value;

        @Schema(description = "options 配置项")
        private JSONObject options;

    }

    @Schema(name = "AjDashboardWidgetValueVO", description = "管理后台 - AJ 大屏组件的值，对应 AJ-Report 的 ReportDashboardWidgetValueDto")
    @Data
    public static class WidgetValue implements Serializable {

        @Schema(description = "报表编码")
        private String reportCode;

        @Schema(description = "渲染属性")
        private JSONObject setup;

        @Schema(description = "数据属性")
        private JSONObject data;

        @Schema(description = "配置属性")
        private JSONObject collapse;

        @Schema(description = "大小位置属性")
        private JSONObject position;

        @Schema(description = "options")
        private String options;

    }

}
