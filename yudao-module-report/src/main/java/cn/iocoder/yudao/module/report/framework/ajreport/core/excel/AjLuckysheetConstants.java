package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

/**
 * Luckysheet 工作簿 JSON 里的常用键，{@link AjExcelSheetExpander} 展开数据集、{@link AjXlsExportUtil} 写 xlsx 共用
 *
 * 只收录两边都要读写的结构键；字体、对齐、边框等样式键只在导出处使用一次，就近写在注释旁
 *
 * @author 芋道源码
 */
interface AjLuckysheetConstants {

    /**
     * 工作表：单元格数组，每个元素是 {r, c, v}
     */
    String KEY_CELL_DATA = "celldata";
    /**
     * 工作表：二维单元格矩阵，与 celldata 重复，展开时丢弃
     */
    String KEY_DATA = "data";
    /**
     * 工作表：配置，含 merge、borderInfo、columnlen、rowlen
     */
    String KEY_CONFIG = "config";
    /**
     * 配置：合并单元格，键为 "行_列"，值同单元格的 mc
     */
    String KEY_MERGE = "merge";

    /**
     * 单元格：行号，从 0 开始
     */
    String KEY_ROW = "r";
    /**
     * 单元格：列号，从 0 开始
     */
    String KEY_COLUMN = "c";
    /**
     * 单元格的值对象；值对象里同名的 v 是原始值
     */
    String KEY_VALUE = "v";
    /**
     * 值对象：显示文本
     */
    String KEY_DISPLAY = "m";
    /**
     * 值对象：合并信息 {r, c, rs, cs}；只有合并区域左上角的单元格带 rs、cs
     */
    String KEY_MERGE_CELL = "mc";
    /**
     * 合并信息：合并的行数
     */
    String KEY_ROW_SPAN = "rs";
    /**
     * 合并信息：合并的列数
     */
    String KEY_COLUMN_SPAN = "cs";
    /**
     * 值对象：是否自动扩展，AJ-Report 设计器加的字段
     */
    String KEY_AUTO = "auto";
    /**
     * 值对象：单元格格式 {fa, t}；富文本单元格另带内联文本段 s
     */
    String KEY_CELL_TYPE = "ct";
    /**
     * 单元格格式：富文本的内联文本段数组，每段 {v, 字体样式}；富文本单元格可以没有 v.v
     */
    String KEY_INLINE_STRINGS = "s";

    /**
     * 开关类字段（auto、工作表的 hide、status）的「是」，Luckysheet 存成字符串或数字 1
     */
    String FLAG_TRUE = "1";

}
