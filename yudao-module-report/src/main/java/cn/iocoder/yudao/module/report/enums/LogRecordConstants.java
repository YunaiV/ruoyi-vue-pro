package cn.iocoder.yudao.module.report.enums;

/**
 * 报表模块的操作日志常量
 *
 * 注意：操作日志内容不要出现数据源的连接配置（含口令、请求头）
 *
 * @author 芋道源码
 */
public interface LogRecordConstants {

    // ======================= AJ_DATA_SOURCE 数据源 =======================

    String AJ_DATA_SOURCE_TYPE = "AJ 数据源";
    String AJ_DATA_SOURCE_CREATE_SUB_TYPE = "创建数据源";
    String AJ_DATA_SOURCE_CREATE_SUCCESS = "创建了数据源【{{#dataSource.name}}】（{{#dataSource.code}}）";
    String AJ_DATA_SOURCE_UPDATE_SUB_TYPE = "更新数据源";
    String AJ_DATA_SOURCE_UPDATE_SUCCESS = "更新了数据源【{{#dataSource.name}}】（{{#dataSource.code}}）";
    String AJ_DATA_SOURCE_DELETE_SUB_TYPE = "删除数据源";
    String AJ_DATA_SOURCE_DELETE_SUCCESS = "删除了数据源【{{#dataSource.name}}】（{{#dataSource.code}}）";

    // ======================= AJ_DATA_SET 数据集 =======================

    String AJ_DATA_SET_TYPE = "AJ 数据集";
    String AJ_DATA_SET_CREATE_SUB_TYPE = "创建数据集";
    String AJ_DATA_SET_CREATE_SUCCESS = "创建了数据集【{{#dataSet.name}}】（{{#dataSet.code}}）";
    String AJ_DATA_SET_UPDATE_SUB_TYPE = "更新数据集";
    String AJ_DATA_SET_UPDATE_SUCCESS = "更新了数据集【{{#dataSet.name}}】（{{#dataSet.code}}）";
    String AJ_DATA_SET_DELETE_SUB_TYPE = "删除数据集";
    String AJ_DATA_SET_DELETE_SUCCESS = "删除了数据集【{{#dataSet.name}}】（{{#dataSet.code}}）";
    String AJ_DATA_SET_COPY_SUB_TYPE = "复制数据集";
    String AJ_DATA_SET_COPY_SUCCESS = "复制数据集【{{#sourceDataSet.name}}】（{{#sourceDataSet.code}}）为【{{#dataSet.name}}】（{{#dataSet.code}}）";

    // ======================= AJ_REPORT 报表目录 =======================

    String AJ_REPORT_TYPE = "AJ 报表";
    String AJ_REPORT_CREATE_SUB_TYPE = "创建报表";
    String AJ_REPORT_CREATE_SUCCESS = "创建了报表【{{#report.name}}】（{{#report.code}}）";
    String AJ_REPORT_UPDATE_SUB_TYPE = "更新报表";
    String AJ_REPORT_UPDATE_SUCCESS = "更新了报表【{{#report.name}}】（{{#report.code}}）";
    String AJ_REPORT_DELETE_SUB_TYPE = "删除报表";
    String AJ_REPORT_DELETE_SUCCESS = "删除了报表【{{#report.name}}】（{{#report.code}}）";
    String AJ_REPORT_COPY_SUB_TYPE = "复制报表";
    String AJ_REPORT_COPY_SUCCESS = "复制了报表（{{#sourceReportCode}}）为【{{#report.name}}】（{{#report.code}}）";

    // ======================= AJ_DASHBOARD 大屏 =======================

    String AJ_DASHBOARD_TYPE = "AJ 大屏";
    String AJ_DASHBOARD_SAVE_SUB_TYPE = "保存大屏设计";
    String AJ_DASHBOARD_SAVE_SUCCESS = "保存了大屏（{{#objectVO.reportCode}}）的设计";
    String AJ_DASHBOARD_EXPORT_SUB_TYPE = "导出大屏";
    String AJ_DASHBOARD_EXPORT_SUCCESS = "导出了大屏（{{#reportCode}}）";
    String AJ_DASHBOARD_IMPORT_SUB_TYPE = "导入大屏";
    String AJ_DASHBOARD_IMPORT_SUCCESS = "导入了大屏（{{#reportCode}}）";

    // ======================= AJ_EXCEL Excel 报表 =======================

    String AJ_EXCEL_TYPE = "AJ Excel 报表";
    String AJ_EXCEL_SAVE_SUB_TYPE = "保存 Excel 报表";
    String AJ_EXCEL_SAVE_SUCCESS = "保存了 Excel 报表【{{#reqVO.reportCode}}】";
    String AJ_EXCEL_EXPORT_SUB_TYPE = "导出 Excel 报表";
    String AJ_EXCEL_EXPORT_SUCCESS = "导出了 Excel 报表【{{#reqVO.reportCode}}】，导出类型 {{#reqVO.exportType}}";

    // ======================= AJ_WORD Word 报表 =======================

    String AJ_WORD_TYPE = "AJ Word 报表";
    String AJ_WORD_SAVE_SUB_TYPE = "保存 Word 报表";
    String AJ_WORD_SAVE_SUCCESS = "保存了 Word 报表【{{#reqVO.reportCode}}】";
    String AJ_WORD_EXPORT_SUB_TYPE = "导出 Word 报表";
    String AJ_WORD_EXPORT_SUCCESS = "导出了 Word 报表【{{#reqVO.reportCode}}】";
    String AJ_WORD_PRINT_SUB_TYPE = "打印 Word 报表";
    String AJ_WORD_PRINT_SUCCESS = "打印了 Word 报表【{{#reqVO.reportCode}}】";

    // ======================= AJ_PDF PDF 报表 =======================

    String AJ_PDF_TYPE = "AJ PDF 报表";
    String AJ_PDF_SAVE_SUB_TYPE = "保存 PDF 报表";
    String AJ_PDF_SAVE_SUCCESS = "保存了 PDF 报表【{{#reqVO.reportCode}}】";
    String AJ_PDF_EXPORT_SUB_TYPE = "导出 PDF 报表";
    String AJ_PDF_EXPORT_SUCCESS = "导出了 PDF 报表【{{#reqVO.reportCode}}】";

    // ======================= AJ_SHARE 分享 =======================

    String AJ_SHARE_TYPE = "AJ 报表分享";
    String AJ_SHARE_CREATE_SUB_TYPE = "创建分享";
    String AJ_SHARE_CREATE_SUCCESS = "分享了报表【{{#share.reportName}}】（{{#share.reportCode}}），分享编码 {{#share.code}}";
    String AJ_SHARE_DELAY_SUB_TYPE = "分享延期";
    String AJ_SHARE_DELAY_SUCCESS = "延期了报表（{{#share.reportCode}}）的分享 {{#share.code}}";
    String AJ_SHARE_DELETE_SUB_TYPE = "删除分享";
    String AJ_SHARE_DELETE_SUCCESS = "删除了报表（{{#share.reportCode}}）的分享 {{#share.code}}";

}
