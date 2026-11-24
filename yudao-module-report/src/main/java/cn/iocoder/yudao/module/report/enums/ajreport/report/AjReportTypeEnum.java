package cn.iocoder.yudao.module.report.enums.ajreport.report;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ-Report 报表类型，取值与源 ReportTypeEnum 一致
 *
 * 保持字符串取值，不改成 int：report_screen、report_excel 是 report_aj_report.type 列的值，同时出现在报表接口、
 * 匿名分享接口返回的 reportType，以及前端大屏、Excel 列表的筛选、分享权限分组和分享页的展示分支中，
 * 与 AJ-Report 原版一致；改成 int 需要前后端各加一层映射，也会改变已验收的接口取值
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjReportTypeEnum implements ArrayValuable<String> {

    // TODO @AI：简化成 screen、excel 把，字符串；更合理点对把？
    /**
     * 大屏报表
     */
    SCREEN("report_screen", "大屏报表"),
    /**
     * Excel 报表
     */
    EXCEL("report_excel", "excel报表");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AjReportTypeEnum::getType).toArray(String[]::new);

    private final String type;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static AjReportTypeEnum of(String type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

}
