package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

/**
 * 单元格类型，移植自 AJ-Report 的 CellType
 *
 * @author 芋道源码
 */
// TODO @AI：结尾是不是使用 Enum DONE：改名 AjExcelCellTypeEnum，同项目枚举的命名；只在 AjExcelSheetExpander 内使用
public enum AjExcelCellTypeEnum {

    /**
     * 动态合并单元格
     */
    DYNAMIC_MERGE,
    /**
     * 动态单元格
     */
    DYNAMIC,
    /**
     * 静态单元格
     */
    STATIC,
    /**
     * 静态扩展单元格
     */
    STATIC_AUTO,
    /**
     * 静态合并单元格
     */
    STATIC_MERGE,
    /**
     * 静态合并扩展单元格
     */
    STATIC_MERGE_AUTO,
    /**
     * 空白单元格
     */
    BLANK

}
