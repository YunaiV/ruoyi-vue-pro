package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo;

import com.alibaba.fastjson.JSONObject;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 大屏详情，对应 AJ-Report 的 ReportDashboardObjectDto")
@Data
public class AjDashboardObjectVO implements Serializable {

    @Schema(description = "报表编码", example = "sales_screen")
    private String reportCode;

    @Schema(description = "大屏，含组件")
    private Dashboard dashboard;

    @Schema(description = "组件；保存接口必填，导入导出文件也用这里，详情接口为 null（组件在 dashboard.widgets）")
    private List<Widget> widgets;

    @Schema(name = "AjDashboardVO", description = "管理后台 - AJ 大屏，对应 AJ-Report 的 ReportDashboardDto")
    @Data
    public static class Dashboard implements Serializable {

        @Schema(description = "编号")
        private Long id;

        @Schema(description = "创建时间")
        private Date createTime;

        @Schema(description = "更新时间")
        private Date updateTime;

        @Schema(description = "版本号；设计器保存时必须带回详情里的版本号，首次保存为空；导入时忽略", example = "0")
        private Integer version;

        // ========== ReportDashboardDto ==========

        @Schema(description = "报表编码")
        private String reportCode;

        @Schema(description = "看板标题")
        private String title;

        @Schema(description = "宽度，单位 px")
        private Integer width;

        @Schema(description = "高度，单位 px")
        private Integer height;

        @Schema(description = "背景色")
        private String backgroundColor;

        @Schema(description = "背景图片地址；导入导出文件里沿用 AJ-Report 的键名 backgroundImage")
        private String backgroundImageUrl;

        @Schema(description = "辅助线")
        private String presetLine;

        @Schema(description = "自动刷新间隔，单位：秒")
        private Integer refreshSeconds;

        @Schema(description = "组件")
        private List<Widget> widgets;

    }

    @Schema(name = "AjDashboardWidgetVO", description = "管理后台 - AJ 大屏组件，对应 AJ-Report 的 ReportDashboardWidgetDto")
    @Data
    public static class Widget implements Serializable {

        @Schema(description = "组件类型", example = "widget-barchart")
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
