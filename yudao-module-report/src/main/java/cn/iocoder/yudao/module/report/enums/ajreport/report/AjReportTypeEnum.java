package cn.iocoder.yudao.module.report.enums.ajreport.report;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * AJ-Report 报表类型
 *
 * 取值是简化后的字符串 screen、excel、word、pdf、print（源 ReportTypeEnum 为 report_screen、report_excel）：它是 report_aj_report.type 列的值，
 * 也是报表接口、匿名分享接口返回的 reportType，前端大屏、Excel、Word、PDF 列表的筛选、分享权限分组和分享页的展示分支，
 * 以及宿主字典 report_aj_report_type 的取值；已有数据按 sql 迁移语句一次性转换
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjReportTypeEnum implements ArrayValuable<String> {

    /**
     * 大屏报表
     */
    SCREEN("screen", "大屏报表"),
    /**
     * Excel 报表
     */
    EXCEL("excel", "excel报表"),
    /**
     * Word 报表
     */
    WORD("word", "word报表"),
    /**
     * PDF 报表（套打）
     */
    PDF("pdf", "pdf报表"),
    /**
     * 打印模板
     */
    PRINT("print", "打印模板");

    /**
     * 文档域的类型：Excel、Word、PDF
     */
    public static final List<String> DOCUMENT_TYPES = Collections.unmodifiableList(Arrays.asList(EXCEL.type, WORD.type, PDF.type));
    /**
     * 大屏域的类型
     */
    public static final List<String> SCREEN_TYPES = Collections.singletonList(SCREEN.type);
    /**
     * 打印域的类型
     */
    public static final List<String> PRINT_TYPES = Collections.singletonList(PRINT.type);
    /**
     * 全部类型值
     */
    public static final String[] ARRAYS = Arrays.stream(values()).map(AjReportTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static AjReportTypeEnum of(String type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

}
