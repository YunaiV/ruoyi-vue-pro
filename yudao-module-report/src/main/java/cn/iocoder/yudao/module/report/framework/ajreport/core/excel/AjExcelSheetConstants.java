package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

/**
 * 内部工作表模型（工作表数组，结构沿用源 AJ-Report 的工作簿 JSON）里的常用键，{@link AjExcelSheetExpander} 展开数据集、
 * {@link AjXlsExportUtil} 写 xlsx、{@link AjUniverSnapshotReader} 与 {@link AjUniverSnapshotWriter} 读写快照共用
 *
 * 只收录两边都要读写的结构键；字体、对齐、边框等样式键只在导出处使用一次，就近写在注释旁
 *
 * @author 芋道源码
 */
interface AjExcelSheetConstants {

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
     * 值对象：动态单元格的扩展方向，h 为横向（向右），其他为纵向（向下），芋道新增（上游跟进 UP-F05）
     */
    String KEY_EXPAND = "expand";
    /**
     * 扩展方向：横向
     */
    String EXPAND_HORIZONTAL = "h";
    /**
     * 值对象：动态单元格是否分组（相同的值只出一格），1 为是，芋道新增（上游跟进 UP-F05）
     */
    String KEY_GROUP = "group";
    /**
     * 值对象：动态单元格的隐藏行条件，如 {@code <0}、{@code =0}、{@code 空}，满足时隐藏展开出的这一行，芋道新增（上游跟进 UP-F05）
     */
    String KEY_HIDE_IF = "hideIf";
    /**
     * 工作表 config：隐藏的行，{行号: 0}
     */
    String KEY_ROW_HIDDEN = "rowhidden";
    /**
     * 值对象：单元格格式 {fa, t}；富文本单元格另带内联文本段 s
     */
    String KEY_CELL_TYPE = "ct";
    /**
     * 单元格格式：富文本的内联文本段数组，每段 {v, 字体样式}；富文本单元格可以没有 v.v
     */
    String KEY_INLINE_STRINGS = "s";
    /**
     * 工作表：插入的图片，{图片编号: {src, default: {left, top, width, height}, crop: {...}}}，位置、大小单位是像素
     */
    String KEY_IMAGES = "images";
    /**
     * 工作表：名称
     */
    String KEY_NAME = "name";
    /**
     * 工作表：公式计算链，每项 {r, c, index, ...} 是一个公式单元格的位置
     */
    String KEY_CALC_CHAIN = "calcChain";
    /**
     * 值对象：公式，如 =SUM(A1:A3)
     */
    String KEY_FORMULA = "f";
    /**
     * 工作表：Excel 报表的查看设置（芋道新增，Luckysheet 不认识、原样保留），只放在第一个带它的工作表上，作用于整个工作簿：
     * 1. params：查询参数的控件，{数据集编码: {参数名: {label 显示名, type 控件（text、number、date、datetime、select）,
     *    multiple 多选, dictType 字典类型, options 固定选项 [{label, value}]}}}；参数本身及默认值仍是 setParam（上游跟进 UP-F01）
     * 2. pageOrientation：打印、导出的纸张方向，portrait 或 landscape，纸张为 A4；没有时不写页面设置、PDF 为 A4 纵向（上游跟进 UP-F03）
     * 3. hideHeaders、hideBlank：查看器隐藏行号列标、收起有内容区域以外的空白（上游跟进 UP-F04），只影响查看器
     */
    String KEY_VIEW_CONFIG = "ajViewConfig";

    /**
     * 开关类字段（auto、工作表的 hide、status）的「是」，Luckysheet 存成字符串或数字 1
     */
    String FLAG_TRUE = "1";

}
