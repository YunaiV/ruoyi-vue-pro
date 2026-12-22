package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.formula.FormulaParser;
import org.apache.poi.ss.formula.FormulaRenderer;
import org.apache.poi.ss.formula.FormulaType;
import org.apache.poi.ss.formula.ptg.AreaPtgBase;
import org.apache.poi.ss.formula.ptg.Ptg;
import org.apache.poi.ss.formula.ptg.Pxg;
import org.apache.poi.ss.formula.ptg.Pxg3D;
import org.apache.poi.ss.formula.ptg.RefPtgBase;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.apache.poi.xssf.usermodel.XSSFEvaluationWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_LAYOUT_UNSUPPORTED;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjExcelSheetConstants.*;

/**
 * Excel 报表的数据集展开器：把工作簿 JSON（Luckysheet 格式）里的 {@code #{数据集编码.字段}} 占位单元格，
 * 按数据集的数据行向下展开，并处理合并单元格与自动扩展（auto）。移植自 AJ-Report ReportExcelServiceImpl 的
 * analysisReportData、analysisSheetCellData、analysisCellData、handleDynamicCellObject、handleStaticCellObject 等方法
 *
 * 一个实例只用于一次展开（内部缓存本次取到的数据集）。算法与源保持一致：
 * 1. 只处理 celldata（二维的 data 丢弃）；config.merge 清空后由展开过程重建，原来没有 merge 时不加；空白单元格（v.v 为空）不输出，
 *    包括值为空串或空白、只有显示文本 m 或格式 ct、合并区域里被覆盖的格子（与源一致；无值但有样式等的单元格见差异 3）。
 *    「空白」同源 commons-lang3 StringUtils.isBlank：只认 Character.isWhitespace，NBSP 等不算空白
 * 2. 单元格按 celldata 里的顺序处理，同一列上已经向下扩展的行数累计在 colAddCntMap 里，后面的单元格整体下移
 * 3. 动态单元格：每行数据一个新单元格；有合并时每行占 rs 行，列的扩展行数记为 cnt + rs * 行数 - 1（同源）
 * 4. 静态扩展单元格（auto=1）：行数 = 右侧相邻单元格的扩展行数之和，大于 1 时变为向下合并的单元格
 * 5. 数据集为空（0 行）时，该动态单元格消失，下方单元格不下移
 *
 * 与源的差异（只在源会出错或存在越权风险的位置）：
 * 1. 占位符不合法（如 {@code #{abc}}）或数据集编码不被允许时，按静态单元格原样输出，不报错、不取数
 *    为什么不对齐？源在占位符不合法时抛 NPE，整张报表打不开；「不被允许」是匿名分享只取 set_codes 里登记过的数据集，对齐就会越权取数
 * 2. 缺少 config 时创建；缺少 config.merge 而展开出了合并单元格时创建 merge；缺少行号、列号的单元格丢弃
 *    为什么不对齐？源缺少 config、或缺少 merge 却有合并单元格时抛 NPE；非空白单元格缺少行号时抛 NPE，缺少列号时输出没有列号的单元格
 * 3. v.v 为空、但有样式（背景色、字体等）、富文本段（ct.s）、公式，或是合并区域起始格（mc 带 rs）的单元格，按静态单元格输出，
 *    位置随本列的扩展下移，合并信息照常登记；不参与自动扩展（auto 不生效）
 *    为什么不对齐？源把它们当空白丢弃：只设背景色的格子、只有富文本段的格子在预览和导出里消失，左上角为空的合并区域失去合并
 * 4. 合并区域里被覆盖、但仍带隐藏值的格子（mc 只有 r、c）：不登记到 config.merge，隐藏的占位符不取数、auto 不生效；
 *    只在起始格按静态合并原样输出、本格仍在区域内、两者下移的行数相同时，跟着起始格原样输出（mc 指向起始格的新位置），
 *    否则不输出，同没有值的被覆盖格（起始格是动态、自动扩展的，或两列扩展的行数不同，区域形状无法确定）
 *    为什么不对齐？源把它只有 r、c 的 mc 登记到 config.merge，覆盖起始格的合并定义（丢掉 rs、cs），合并区域失效；
 *    源按本格所在列下移，与起始格所在列扩展的行数不同时，隐藏值落在合并区域外，可能覆盖其他单元格
 * 5. 单元格只有一个占位符、字段值是数值时写成数值（v 为数字、ct.t 为 n、m 按格式显示），见 {@link #putNumber}
 *    为什么不对齐？源一律写成文本，预览、导出的公式对它求和为 0（上游跟进 UP-30）
 * 6. 展开后按各列扩展的行数改写公式引用（含跨工作表引用），见 {@link #shiftFormulas}
 *    为什么不对齐？源原样保留公式，引用仍指向模板里的位置，合计算到错误的区间（上游跟进 UP-30）
 * 7. 占位符按第一个点号切分数据集编码与字段，见 {@link #parseRef}
 *    为什么不对齐？源按全部点号切分，字段名带点号时取不到值（上游跟进 UP-05）
 * 8. 展开后超过工作表的行数 row 时，row 扩到实际占到的行数（含合并区域），见 {@link #expandRowCount}
 *    为什么不对齐？源不改 row，靠下的合并区域超出 Luckysheet 的表格范围，预览报错、整张表打不开（上游跟进 UP-27）
 * 9. 横向合并（cs > 1）的动态、自动扩展单元格扩展时，被它覆盖的右侧各列按同样的行数下移（含公式引用的改写）
 *    为什么不对齐？源只下移起始格所在的列，右侧各列下方的单元格（如下方第二个表格的表头）留在原位，
 *    落进展开出的合并区域里被遮住，同一行的表头错开（上游 I504ZB）
 * 10. 可选的「延迟生成」：导出 xlsx、PDF 时，不合并、不带公式的动态单元格不再逐行深拷贝出单元格，只在 celldata 的原位置放一个 {@link DeferredCells}，
 *    由调用方按需逐个生成（流式写出）或用 {@link #materialize} 原位展开，见 {@link #setDeferDynamicCells}；位置、扩展行数与不延迟时相同
 *    为什么不对齐？源逐格深拷贝 JSON，大表（数十万个单元格）展开的中间结果占用数百 MB 内存，导出 xlsx 时内存溢出（上游 I9AKF7）
 * 11. 动态单元格（不合并的）的扩展方式，单元格上的 expand、group、hideIf 设置（芋道新增，源没有这些字段，不设置时行为不变），见 {@link #handleGroupedCell}：
 *    1）横向扩展（expand=h）：每行数据一个单元格向右排列，同一模板行右侧的单元格整体右移，扩展出的列沿用模板列的列宽；
 *    2）分组（group=1）：相同的值只出一格，纵向向下或横向向右；同一模板行左侧有同一数据集的纵向分组、或同一模板列上方有横向分组的单元格，
 *       按分组汇总（数值求和，否则取第一个非空值），两者都有时即交叉表；交叉表向下扩展时，它覆盖的列在更下方的单元格同样下移；
 *    3）条件隐藏行（hideIf，如 <0、=0、空）：纵向展开出的某一行满足条件时写入 config.rowhidden，预览隐藏、导出 xlsx 为隐藏行、PDF 不输出。
 *    主从（主表字段一行、明细向下展开）用两个共享查询参数的数据集即可表达，不另加设置。
 *    4）横向扩展使同一模板行右侧的单元格右移时，合并区域整体随起始格右移（被覆盖的格子同起始格）；跨行的合并区域右移时，
 *       它跨到的下方各行在该列及右侧的单元格同样右移，不被移来的合并区域盖住，见 {@link ColumnShifts}；
 *       公式引用、计算链、config.borderInfo 按右移改写列号，见 {@link #mapColumn}、{@link #shiftBorders}；
 *       选区边框跨多个模板行且各行右移不同（不再是矩形）时不改写，保持模板原样。
 *    不支持、预览与导出明确报错（AJ_EXCEL_LAYOUT_UNSUPPORTED，不静默算错、吞值）：公式的区域引用跨多个模板行且各行右移不同，
 *       见 {@link #shiftFormulas} 的规则 5；跨行合并区域跨到的行，左侧自身的横向扩展伸进合并区域，见 {@link #prepareLayout}。
 *    限制：边框不随扩展延伸（同纵向）；合并的动态单元格只支持纵向扩展、不分组（设计器不允许保存这种设置）；
 *       交叉表只支持同一数据集的一个行分组、一个列分组
 *    为什么不对齐？源只支持纵向扩展，交叉表、横向排列、按条件隐藏行都做不了（上游 IDP517、IC1MSV、IIB434）
 * 12. 展开后改写工作表里插入的图表：数据区域按各列扩展的行数、横向扩展的右移改写（只有部分列扩展或各行右移不同时另记各单元格的有效位置），
 *    图表位于扩展单元格下方时随之下移，见 {@link AjExcelChartUtil#expandCharts}；chartData、标题行列由预览在公式重算后、xlsx 按计算后的工作簿得出（PDF 不画图表，不生成）
 *    为什么不对齐？源原样透传图表，数据区域仍是模板里的占位符行，图表显示占位符（空白），也不随表格下移（上游 IB74GZ）
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
public class AjExcelSheetExpander {

    /**
     * 数据集占位符 #{数据集编码.字段} 的开始标记
     */
    private static final String PLACEHOLDER_START = "#{";
    /**
     * 数据集占位符的结束标记
     */
    private static final String PLACEHOLDER_END = "}";
    /**
     * 纯数字文本：数值格式的单元格按数值写入，同导出 xlsx（AjXlsExportUtil#toNumber）
     */
    private static final Pattern NUMBER_TEXT = Pattern.compile("-?\\d+(\\.\\d+)?");
    /**
     * xlsx 的最大行下标（从 0 开始）：公式引用改写后不超过它
     */
    private static final int MAX_ROW_INDEX = 1_048_575;
    /**
     * xlsx 的最大列号（从 0 开始），公式改写后超出时不改写
     */
    private static final int MAX_COLUMN_INDEX = 16_383;
    /**
     * 工作表：行数，Luckysheet 按它建表格，见 {@link #expandRowCount}
     */
    private static final String KEY_SHEET_ROW = "row";
    /**
     * 工作表没有 row 时 Luckysheet 的默认行数（Store.defaultrowNum）
     */
    private static final int LUCKYSHEET_DEFAULT_ROW_COUNT = 84;
    /**
     * 工作表：列数，Luckysheet 按它建表格，见 {@link #expandColumnCount}
     */
    private static final String KEY_SHEET_COLUMN = "column";
    /**
     * 工作表没有 column 时 Luckysheet 的默认列数（Store.defaultcolumnNum）
     */
    private static final int LUCKYSHEET_DEFAULT_COLUMN_COUNT = 60;
    /**
     * 工作表 config：列宽，{列号: 像素}
     */
    private static final String KEY_COLUMN_LEN = "columnlen";
    /**
     * 隐藏行条件：比较运算符与比较值，见 {@link #matchesCondition}
     */
    private static final Pattern CONDITION = Pattern.compile("^(>=|<=|!=|<>|==|=|>|<)\\s*(.*)$");

    /**
     * 数据集服务，按数据集编码取数
     */
    private final AjDataSetService dataSetService;

    /**
     * 查询参数，形如 {数据集编码: {参数名: 值}}；为 null 表示没有传查询参数
     */
    private final JSONObject setParam;
    /**
     * 允许取数的数据集编码；为 null 表示不限制
     */
    private final Predicate<String> setCodeFilter;

    /**
     * 本次展开取到的数据集数据，key 为数据集编码
     */
    private final Map<String, PageResult<JSONObject>> setMap = new LinkedHashMap<>();
    /**
     * 当前工作表已按静态合并输出的起始格：key 为原位置 "r,c"，value 为输出后的 mc（行号已下移）；每个工作表开始时清空
     */
    private final Map<String, JSONObject> staticMergeStarts = new HashMap<>();
    /**
     * 各工作表每一列的扩展记录，改写公式引用用，见 {@link #shiftFormulas}：下标同工作表的顺序（不按名称：名称可能重复、
     * 为空，引用时大小写也可能不同），value 为「列号 -> (原行号 -> 扩展记录)」，只记扩展行数有变化的单元格；
     * 扩展记录为 {此单元格之前本列已扩展的行数, 之后, 模板里纵向占的行数（合并的 rs）, 展开后实际占到的最后一行}
     */
    private final List<Map<Integer, TreeMap<Integer, int[]>>> sheetRowShifts = new ArrayList<>();
    /**
     * 各工作表横向扩展造成的右移（见 {@link ColumnShifts}），下标同 {@link #sheetRowShifts}，改写公式引用的列号用
     */
    private final List<ColumnShifts> sheetColumnShifts = new ArrayList<>();
    /**
     * 扩展记录（见 {@link #sheetRowShifts}）的下标：此单元格之前本列已扩展的行数
     */
    private static final int SHIFT_BEFORE = 0;
    /**
     * 扩展记录的下标：此单元格展开之后本列已扩展的行数
     */
    private static final int SHIFT_AFTER = 1;
    /**
     * 扩展记录的下标：模板里纵向占的行数（合并的 rs）
     */
    static final int SHIFT_SPAN = 2;
    /**
     * 扩展记录的下标：展开后实际占到的最后一行
     */
    private static final int SHIFT_LAST_ROW = 3;
    /**
     * 数值单元格的显示文本，同导出 xlsx、PDF 的格式化（Locale.CHINA）
     */
    private final DataFormatter numberFormatter = new DataFormatter(Locale.CHINA);
    /**
     * 是否延迟生成不合并的动态单元格，见类注释的差异 10
     */
    private boolean deferDynamicCells;
    /**
     * 当前工作表的分组单元格（见类注释的差异 11）：纵向分组为「模板行号 -> (列号 -> 单元格)」，横向分组为「模板列号 -> (行号 -> 单元格)」
     */
    private final Map<Integer, TreeMap<Integer, JSONObject>> rowGroupCells = new HashMap<>();
    /**
     * 当前工作表的横向分组单元格：「模板列号 -> (行号 -> 单元格)」，见 {@link #rowGroupCells}
     */
    private final Map<Integer, TreeMap<Integer, JSONObject>> columnGroupCells = new HashMap<>();
    /**
     * 当前工作表横向占多列的模板单元格：「模板行号 -> (列号 -> 列数)」，同一模板行右侧的单元格按它右移
     */
    private final Map<Integer, TreeMap<Integer, Integer>> rowWidths = new HashMap<>();
    /**
     * 当前工作表跨行合并区域右移带动的下方各行：「模板行号 -> (起始列号 -> 右移列数)」，该列及右侧的单元格右移，见 {@link #prepareLayout}
     */
    private final Map<Integer, TreeMap<Integer, Integer>> rowExtraShifts = new HashMap<>();
    /**
     * 当前工作表的右移，即 {@link #rowWidths} 与 {@link #rowExtraShifts}
     */
    private final ColumnShifts columnShifts = new ColumnShifts(rowWidths, rowExtraShifts);
    /**
     * 当前工作表交叉表向下扩展后，被它覆盖的其他列待下移的行数：「模板列号 -> [模板行号, 行数, 最后一行]」，处理到更下方的单元格时生效
     */
    private final Map<Integer, List<int[]>> pendingShifts = new HashMap<>();
    /**
     * 分组单元格按值分好的数据行，key 为分组单元格（按对象）
     */
    private final Map<JSONObject, LinkedHashMap<String, List<JSONObject>>> groupCache = new IdentityHashMap<>();
    /**
     * 当前工作表的 config.rowhidden，条件隐藏行写入；每个工作表开始时设置
     */
    private JSONObject rowHidden;

    /**
     * 设置是否延迟生成不合并的动态单元格（见类注释的差异 10）：开启后 celldata 里会有 {@link DeferredCells}，
     * 只适合直接建工作簿的导出（xlsx、PDF，AjXlsExportUtil 建工作簿、流式写出时逐个生成），其他读取 celldata 的调用方要先调用
     * {@link #materialize}；预览不要开启（要把单元格 JSON 返回给前端）
     */
    public AjExcelSheetExpander setDeferDynamicCells(boolean deferDynamicCells) {
        this.deferDynamicCells = deferDynamicCells;
        return this;
    }

    /**
     * 展开全部工作表（原地修改），再按各列扩展的行数改写公式引用、图表
     *
     * @param sheets 工作簿 JSON 的工作表数组
     */
    public void expand(List<JSONObject> sheets) {
        if (sheets == null) {
            return;
        }
        sheetRowShifts.clear();
        sheetColumnShifts.clear();
        for (JSONObject sheet : sheets) {
            rowWidths.clear();
            rowExtraShifts.clear();
            sheetRowShifts.add(expandSheet(sheet));
            sheetColumnShifts.add(new ColumnShifts(new HashMap<>(rowWidths), new HashMap<>(rowExtraShifts)));
        }
        shiftFormulas(sheets);
        AjExcelChartUtil.expandCharts(sheets, sheetRowShifts, sheetColumnShifts);
        // 延迟生成时，DeferredCells 持有本展开器直到写出，但只用到自己的数据行（rows）：展开完成后清掉数据集与分组缓存，
        // 只被逐格展开用到的数据集结果不必留到写出（上游 I9AKF7）
        if (deferDynamicCells) {
            setMap.clear();
            groupCache.clear();
        }
    }

    // ========== 单个工作表 ==========

    /**
     * 展开一个工作表：按 celldata 的顺序逐个展开单元格，重建 celldata 与 config.merge
     *
     * @return 各列的扩展记录，见 {@link #sheetRowShifts}
     */
    @SuppressWarnings("unchecked")
    private Map<Integer, TreeMap<Integer, int[]>> expandSheet(JSONObject sheet) {
        Map<Integer, TreeMap<Integer, int[]>> rowShifts = new HashMap<>();
        // 1.1 取出 celldata 里的单元格
        if (!(sheet.get(KEY_CELL_DATA) instanceof List)) {
            return rowShifts;
        }
        List<JSONObject> cellData = new ArrayList<>();
        for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
            if (item instanceof JSONObject) {
                cellData.add((JSONObject) item);
            } else if (item instanceof Map) {
                cellData.add(new JSONObject((Map<String, Object>) item));
            }
        }
        // 1.2 位置 -> 单元格，方便按行列取右侧相邻的单元格
        Map<String, JSONObject> cellDataMap = new HashMap<>();
        for (JSONObject cell : cellData) {
            cellDataMap.put(cell.getString(KEY_ROW) + "," + cell.getString(KEY_COLUMN), cell);
        }

        // 2. 清除原有的数据：celldata 换成新数组；config 缺少时创建，已有的合并信息清空后由展开过程重建
        JSONArray output = new JSONArray();
        sheet.put(KEY_CELL_DATA, output);
        JSONObject config = sheet.getJSONObject(KEY_CONFIG);
        if (config == null) {
            config = new JSONObject();
            sheet.put(KEY_CONFIG, config);
        }
        JSONObject merge = config.getJSONObject(KEY_MERGE);
        boolean mergeMissing = merge == null;
        if (mergeMissing) {
            merge = new JSONObject();
        } else {
            merge.clear();
        }

        // 2.1 横向扩展、分组与交叉表、条件隐藏行的准备，见类注释的差异 11
        rowHidden = config.get(KEY_ROW_HIDDEN) instanceof JSONObject ? config.getJSONObject(KEY_ROW_HIDDEN) : new JSONObject();
        prepareLayout(cellData);

        // 3. 逐个展开单元格；缺少行号、列号的单元格丢弃；记下改变了本列扩展行数的单元格，改写公式引用用
        Map<Integer, Integer> colAddCntMap = new HashMap<>(); // 每一列已经动态扩展的行数
        staticMergeStarts.clear();
        for (JSONObject cellObj : cellData) {
            Integer r = cellObj.getInteger(KEY_ROW);
            Integer c = cellObj.getInteger(KEY_COLUMN);
            if (r == null || c == null) {
                continue;
            }
            applyPendingShifts(r, c, colAddCntMap, rowShifts);
            int before = colAddCntMap.getOrDefault(c, 0);
            int outputStart = output.size();
            // 同一模板行左侧有横向扩展时，本格输出后整体右移；合并信息先记在临时对象里，右移后再登记。
            // 合并区域里被覆盖的格子跟随起始格的位置（见 handleCoveredCell），不按本行右移
            int columnShift = isCoveredCell(cellObj) ? 0 : columnShift(r, c);
            JSONObject cellMerge = columnShift == 0 ? merge : new JSONObject();
            expandCell(cellObj, cellObj.toJSONString(), colAddCntMap, cellMerge, output, cellDataMap);
            if (columnShift != 0) {
                shiftColumns(output, outputStart, columnShift, cellMerge, merge);
            }
            int after = colAddCntMap.getOrDefault(c, 0);
            if (after != before) {
                // 展开后实际占到的最后一行：本次输出的单元格（含合并的 rs）最靠下的一行；合并缩短时不会小于第一行
                int lastRow = r + before;
                for (int i = outputStart; i < output.size(); i++) {
                    if (output.get(i) instanceof DeferredCells) {
                        lastRow = Math.max(lastRow, ((DeferredCells) output.get(i)).getLastRow());
                        continue;
                    }
                    JSONObject added = output.getJSONObject(i);
                    JSONObject mc = added.get(KEY_VALUE) instanceof Map ? added.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL) : null;
                    lastRow = Math.max(lastRow, added.getIntValue(KEY_ROW) + Math.max(getInt(mc, KEY_ROW_SPAN, 1), 1) - 1);
                }
                JSONObject templateValue = cellObj.get(KEY_VALUE) instanceof Map ? cellObj.getJSONObject(KEY_VALUE) : null;
                JSONObject templateMc = templateValue == null ? null : templateValue.getJSONObject(KEY_MERGE_CELL);
                int span = Math.max(getInt(templateMc, KEY_ROW_SPAN, 1), 1);
                rowShifts.computeIfAbsent(c, k -> new TreeMap<>()).put(r, new int[]{before, after, span, lastRow});
                // 横向合并（cs > 1）的扩展单元格：被它覆盖的右侧各列同样下移，见类注释的差异 9
                int columnSpan = Math.max(getInt(templateMc, KEY_COLUMN_SPAN, 1), 1);
                for (int coveredColumn = c + 1; coveredColumn < c + columnSpan; coveredColumn++) {
                    int coveredBefore = colAddCntMap.getOrDefault(coveredColumn, 0);
                    int coveredAfter = coveredBefore + after - before;
                    colAddCntMap.put(coveredColumn, coveredAfter);
                    rowShifts.computeIfAbsent(coveredColumn, k -> new TreeMap<>())
                            .put(r, new int[]{coveredBefore, coveredAfter, span, lastRow});
                }
                // 交叉表横向占多列、向下扩展时：它覆盖的其他列在更下方的单元格同样下移，见类注释的差异 11
                int width = rowWidths.containsKey(r) ? rowWidths.get(r).getOrDefault(c, 1) : 1;
                for (int coveredColumn = c + columnShift; coveredColumn < c + columnShift + width; coveredColumn++) {
                    if (coveredColumn != c) {
                        pendingShifts.computeIfAbsent(coveredColumn, k -> new ArrayList<>()).add(new int[]{r, after - before, lastRow});
                    }
                }
            }
        }
        // 4. 原来没有 config.merge：展开出了合并单元格才加上（源在这种情况下抛 NPE），否则保持没有，同源
        if (mergeMissing && !merge.isEmpty()) {
            config.put(KEY_MERGE, merge);
        }
        if (!rowHidden.isEmpty()) {
            config.put(KEY_ROW_HIDDEN, rowHidden);
        }
        shiftBorders(config);
        // 5. 工作表的行数、列数扩到展开后实际占到的行数、列数
        expandRowCount(sheet, output, merge);
        expandColumnCount(sheet, output, merge, config);
        return rowShifts;
    }

    /**
     * 工作表的行数 row 扩到展开后单元格、合并区域实际占到的行数（上游跟进 UP-27），预览与导出共用；
     * 原来的行数更大时保持不变（模板留出的空白行照常显示）；没有 row 时按 Luckysheet 默认的行数比较，不超过时不写入
     *
     * 与源的差异：源不改 row，展开后超过模板行数时，Luckysheet 只按 celldata 补到最后一个单元格所在的行，
     * 更靠下的合并区域（末行数据的纵向合并、尾部没有值的被覆盖格）在 mergeCalculation 里访问不存在的行而报错，整张表打不开
     */
    private static void expandRowCount(JSONObject sheet, JSONArray output, JSONObject merge) {
        // 1. 展开后占到的行数：单元格所在的行、合并区域的最后一行
        int usedRows = 0;
        for (int i = 0; i < output.size(); i++) {
            usedRows = Math.max(usedRows, output.get(i) instanceof DeferredCells
                    ? ((DeferredCells) output.get(i)).getLastRow() + 1 : output.getJSONObject(i).getIntValue(KEY_ROW) + 1);
        }
        for (Object item : merge.values()) {
            JSONObject mc = (JSONObject) item;
            usedRows = Math.max(usedRows, mc.getIntValue(KEY_ROW) + Math.max(getInt(mc, KEY_ROW_SPAN, 1), 1));
        }
        // 2. 超过原来的行数时才改
        if (usedRows > Convert.toInt(sheet.get(KEY_SHEET_ROW), LUCKYSHEET_DEFAULT_ROW_COUNT)) {
            sheet.put(KEY_SHEET_ROW, usedRows);
        }
    }

    /**
     * 横向扩展后（见类注释的差异 11）：工作表的列数 column 扩到实际占到的列数，同 {@link #expandRowCount}；
     * 横向扩展出的列没有列宽时，沿用模板单元格所在列的列宽
     */
    private void expandColumnCount(JSONObject sheet, JSONArray output, JSONObject merge, JSONObject config) {
        if (rowWidths.isEmpty()) {
            return;
        }
        // 1. 列数：单元格所在的列、合并区域的最后一列
        int usedColumns = 0;
        for (Object item : output) {
            usedColumns = Math.max(usedColumns, (item instanceof DeferredCells ? ((DeferredCells) item).getColumn()
                    : ((JSONObject) item).getIntValue(KEY_COLUMN)) + 1);
        }
        for (Object item : merge.values()) {
            JSONObject mc = (JSONObject) item;
            usedColumns = Math.max(usedColumns, mc.getIntValue(KEY_COLUMN) + Math.max(getInt(mc, KEY_COLUMN_SPAN, 1), 1));
        }
        if (usedColumns > Convert.toInt(sheet.get(KEY_SHEET_COLUMN), LUCKYSHEET_DEFAULT_COLUMN_COUNT)) {
            sheet.put(KEY_SHEET_COLUMN, usedColumns);
        }
        // 2. 列宽：横向扩展出的列（模板单元格右移后的位置之后）沿用模板列的列宽
        JSONObject columnLen = config.get(KEY_COLUMN_LEN) instanceof JSONObject ? config.getJSONObject(KEY_COLUMN_LEN) : null;
        if (columnLen == null) {
            return;
        }
        for (Map.Entry<Integer, TreeMap<Integer, Integer>> row : rowWidths.entrySet()) {
            for (Map.Entry<Integer, Integer> cell : row.getValue().entrySet()) {
                Object len = columnLen.get(String.valueOf(cell.getKey()));
                int start = cell.getKey() + columnShift(row.getKey(), cell.getKey());
                for (int col = start + 1; len != null && col < start + cell.getValue(); col++) {
                    columnLen.putIfAbsent(String.valueOf(col), len);
                }
            }
        }
    }

    /**
     * 展开一个单元格：按单元格类型分到动态、静态两种处理
     *
     * @param cellStr 单元格的 JSON 文本，用来深拷贝出新单元格
     */
    private void expandCell(JSONObject cellObj, String cellStr, Map<Integer, Integer> colAddCntMap, JSONObject merge,
                            JSONArray output, Map<String, JSONObject> cellDataMap) {
        int r = cellObj.getInteger(KEY_ROW);
        int c = cellObj.getInteger(KEY_COLUMN);
        // 此列已经动态增加的行数，默认 0 行
        int cnt = colAddCntMap.getOrDefault(c, 0);
        AjExcelCellTypeEnum cellType = getCellType(cellObj);
        // 合并区域里被覆盖、仍带隐藏值的格子：跟着起始格输出，见类注释的差异 4
        if (cellType == AjExcelCellTypeEnum.STATIC_MERGE && !isMergeStart(cellObj.getJSONObject(KEY_VALUE))) {
            handleCoveredCell(cellObj, cellStr, cnt, r, c, output);
            return;
        }
        switch (cellType) {
            case BLANK:
                // 空白单元格不处理
                break;
            case DYNAMIC_MERGE:
            case DYNAMIC:
                String text = cellObj.getJSONObject(KEY_VALUE).getString(KEY_VALUE);
                DataRef ref = parseRef(text);
                if (ref == null) {
                    // 占位符不合法或数据集不被允许：按静态单元格输出
                    AjExcelCellTypeEnum staticType = cellType == AjExcelCellTypeEnum.DYNAMIC_MERGE
                            ? AjExcelCellTypeEnum.STATIC_MERGE : AjExcelCellTypeEnum.STATIC;
                    handleStaticCell(cellStr, cnt, r, c, cellDataMap, merge, colAddCntMap, staticType, output);
                } else if (cellType == AjExcelCellTypeEnum.DYNAMIC
                        && handleGroupedCell(ref, text, cellStr, cellObj, cnt, r, c, colAddCntMap, output)) {
                    // 横向扩展、分组、按分组汇总的动态单元格已处理，见类注释的差异 11
                    break;
                } else {
                    handleDynamicCell(ref, text, cellStr, cnt, r, c, merge, colAddCntMap, output);
                }
                break;
            default:
                handleStaticCell(cellStr, cnt, r, c, cellDataMap, merge, colAddCntMap, cellType, output);
                break;
        }
    }

    // ========== 动态单元格 ==========

    /**
     * 展开动态单元格：数据集的每一行生成一个新单元格，向下排列；数据集为空时不输出
     *
     * @param ref  占位符引用的数据集与字段
     * @param text 单元格原文，可能是「前缀#{数据集.字段}后缀」
     */
    private void handleDynamicCell(DataRef ref, String text, String cellStr, int cnt, int r, int c, JSONObject merge,
                                   Map<Integer, Integer> colAddCntMap, JSONArray output) {
        // 1. 取数据集的数据行
        List<JSONObject> rows = getDataRows(ref.setCode);
        if (rows == null) {
            return;
        }

        // 2. 条件隐藏行：字段值满足条件时，隐藏展开出的这一行（合并时为这几行），见类注释的差异 11
        JSONObject templateValue = JSON.parseObject(cellStr).getJSONObject(KEY_VALUE);
        String hideIf = templateValue.getString(KEY_HIDE_IF);
        if (StrUtil.isNotBlank(hideIf)) {
            JSONObject templateMc = templateValue.getJSONObject(KEY_MERGE_CELL);
            int rs = Math.max(getInt(templateMc, KEY_ROW_SPAN, 1), 1);
            for (int j = 0; j < rows.size(); j++) {
                if (matchesCondition(hideIf, rows.get(j) == null ? null : rows.get(j).get(ref.fieldLabel))) {
                    hideRows(cnt + r + rs * j, rs);
                }
            }
        }

        // 3. 不合并、不带公式的单元格可延迟生成：原位置只放一个 DeferredCells，扩展行数照常记录，见类注释的差异 10
        String placeholder = ref.placeholder();
        if (deferDynamicCells && !rows.isEmpty() && isDeferrable(cellStr)) {
            output.add(new DeferredCells(this, ref, text, cellStr, cnt + r, c, rows));
            colAddCntMap.put(c, cnt + rows.size() - 1);
            return;
        }
        // 4. 每行数据一个新单元格：占位符替换成字段值，空值替换成空串；单元格只有占位符、字段值是数值时写成数值，见 putNumber
        for (int j = 0; j < rows.size(); j++) {
            JSONObject addCell = newDynamicCell(ref, text, placeholder, cellStr, rows.get(j), cnt + r + j, c);
            // 5. 记录此列扩展的行数
            JSONObject cellMc = addCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL);
            if (cellMc != null) {
                // 合并单元格：每行数据占 rs 行
                int rs = getInt(cellMc, KEY_ROW_SPAN, 1);
                cellMc.put(KEY_ROW, cnt + r + rs * j);
                cellMc.put(KEY_COLUMN, c);
                addCell.put(KEY_ROW, cnt + r + rs * j);
                merge.put(cellMc.getString(KEY_ROW) + "_" + cellMc.getString(KEY_COLUMN), cellMc);
                // 同源：此列扩展的总行数记为 cnt + rs * 行数 - 1
                colAddCntMap.put(c, cnt + rs * rows.size() - 1);
            } else {
                colAddCntMap.put(c, cnt + rows.size() - 1);
            }
            output.add(addCell);
        }
    }

    /**
     * 按一行数据生成动态单元格（深拷贝模板）：占位符替换成字段值，空值替换成空串；单元格只有占位符、字段值是数值时写成数值，见 {@link #putNumber}
     *
     * @param row    数据行
     * @param rowNum 新单元格的行号
     */
    private JSONObject newDynamicCell(DataRef ref, String text, String placeholder, String cellStr, JSONObject row,
                                      int rowNum, int c) {
        Object rawValue = row == null ? null : row.get(ref.fieldLabel);
        String fieldValue = row == null ? null : row.getString(ref.fieldLabel);
        if (isBlank(fieldValue)) {
            fieldValue = "";
        }
        String replace = text.replace(placeholder, fieldValue);
        // 转字符串再解析，实现深拷贝
        JSONObject addCell = JSON.parseObject(cellStr);
        addCell.put(KEY_ROW, rowNum);
        addCell.put(KEY_COLUMN, c);
        if (!text.equals(placeholder) || !putNumber(addCell.getJSONObject(KEY_VALUE), rawValue)) {
            addCell.getJSONObject(KEY_VALUE).put(KEY_VALUE, replace);
            addCell.getJSONObject(KEY_VALUE).put(KEY_DISPLAY, replace);
        }
        return addCell;
    }

    /**
     * 单元格模板能否延迟生成：不带合并信息 mc（合并要登记到 config.merge）、不带公式 f（展开后的公式要逐个改写引用，见 {@link #shiftFormulas}）
     */
    private static boolean isDeferrable(String cellStr) {
        JSONObject v = JSON.parseObject(cellStr).getJSONObject(KEY_VALUE);
        return v == null || (v.get(KEY_MERGE_CELL) == null && StrUtil.isEmpty(v.getString(KEY_FORMULA)));
    }

    /**
     * 把 celldata 里延迟生成的 {@link DeferredCells} 原位展开成单元格，结果与不延迟时相同
     *
     * @param sheets 用延迟生成展开过的工作表数组，就地修改
     */
    public static void materialize(List<JSONObject> sheets) {
        if (sheets == null) {
            return;
        }
        for (JSONObject sheet : sheets) {
            if (sheet == null || !(sheet.get(KEY_CELL_DATA) instanceof JSONArray)) {
                continue;
            }
            JSONArray cellData = sheet.getJSONArray(KEY_CELL_DATA);
            if (cellData.stream().noneMatch(item -> item instanceof DeferredCells)) {
                continue;
            }
            JSONArray output = new JSONArray(cellData.size());
            for (Object item : cellData) {
                if (item instanceof DeferredCells) {
                    DeferredCells deferred = (DeferredCells) item;
                    for (int i = 0; i < deferred.size(); i++) {
                        output.add(deferred.cell(i));
                    }
                } else {
                    output.add(item);
                }
            }
            sheet.put(KEY_CELL_DATA, output);
        }
    }

    /**
     * 统计 celldata 里延迟生成的单元格总数
     */
    public static long countDeferredCells(List<JSONObject> sheets) {
        long count = 0;
        if (sheets == null) {
            return count;
        }
        for (JSONObject sheet : sheets) {
            if (sheet != null && sheet.get(KEY_CELL_DATA) instanceof List) {
                for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
                    if (item instanceof DeferredCells) {
                        count += ((DeferredCells) item).size();
                    }
                }
            }
        }
        return count;
    }

    /**
     * 一个不合并的动态单元格按数据行向下展开出的一列单元格，延迟生成：第 i 个单元格在 (startRow + i, column)，
     * 内容与不延迟时逐行深拷贝出的单元格相同，见类注释的差异 10
     *
     * @author 芋道源码
     */
    public static final class DeferredCells {

        /**
         * 生成单元格的展开器（取数值格式化等设置）
         */
        private final AjExcelSheetExpander expander;
        /**
         * 占位符引用的数据集字段
         */
        private final DataRef ref;
        /**
         * 模板单元格的文本（含占位符）
         */
        private final String text;
        /**
         * 模板单元格的 JSON 文本，生成时深拷贝
         */
        private final String cellStr;
        /**
         * 第一个单元格所在的行
         */
        private final int startRow;
        /**
         * 所在的列；同一模板行左侧有横向扩展时整体右移，见 {@link #shiftColumn}
         */
        private int column;
        /**
         * 数据行，第 i 行生成第 i 个单元格
         */
        private final List<JSONObject> rows;

        private DeferredCells(AjExcelSheetExpander expander, DataRef ref, String text, String cellStr, int startRow,
                              int column, List<JSONObject> rows) {
            this.expander = expander;
            this.ref = ref;
            this.text = text;
            this.cellStr = cellStr;
            this.startRow = startRow;
            this.column = column;
            this.rows = rows;
        }

        public int getStartRow() {
            return startRow;
        }

        public int getLastRow() {
            return startRow + rows.size() - 1;
        }

        public int getColumn() {
            return column;
        }

        public int size() {
            return rows.size();
        }

        /**
         * 整体右移（同一模板行左侧有横向扩展时），见类注释的差异 11
         */
        private void shiftColumn(int shift) {
            column += shift;
        }

        /**
         * 生成第 index 个单元格（每次调用都是新的对象）
         */
        public JSONObject cell(int index) {
            return expander.newDynamicCell(ref, text, ref.placeholder(), cellStr, rows.get(index), startRow + index, column);
        }

    }

    /**
     * 把数值字段写成数值单元格（上游跟进 UP-30）：v 为数字，m 按单元格的格式 ct.fa 显示（同导出 xlsx、PDF），ct.t 改为 n。
     * 只处理两种值：数据集返回的数字（JDBC 的数值列等）；模板把单元格设成数值格式（ct.t 为 n）时的纯数字文本（同导出 xlsx）。
     * 其他文本（含 007 这样的前导零）、文本格式（ct.t 为 s）及日期等格式的单元格不处理；
     * xlsx 存不准的数保持文本、显示原值：去掉末尾的 0 后超过 15 位有效数字（如 10000000000000000001），
     * 以及 double 表示不了的极大、极小数（Infinity、下溢为 0）或转成 double 后值变了的数。
     * 超出 long 但 Excel 能准确表示的整数（如 DECIMAL(20) 的 ±10^19，只有 1 位有效数字）存成 double，可参与 SUM
     *
     * 与源的差异：源一律写成文本，类型沿用模板，预览的公式按文本计算（SUM 为 0），导出 xlsx 也是文本
     *
     * @param v        新单元格的值对象
     * @param rawValue 字段的原始值
     * @return 是否已写成数值；否则调用方按文本写入
     */
    private boolean putNumber(JSONObject v, Object rawValue) {
        // 1. 单元格格式：没有格式、常规或数值才写成数值
        JSONObject ct = v.get(KEY_CELL_TYPE) instanceof Map ? v.getJSONObject(KEY_CELL_TYPE) : null;
        String t = ct == null ? null : ct.getString("t");
        if (t != null && ObjectUtils.notEqualsAny(t, "g", "n", "u")) {
            return false;
        }
        // 2. 取数值：数字，或数值格式下的纯数字文本；最多 15 位有效数字，double 能准确表示（不溢出、不下溢、往返值不变）
        BigDecimal number = null;
        try {
            if (rawValue instanceof Number) {
                number = new BigDecimal(rawValue.toString());
            } else if ("n".equals(t) && rawValue instanceof String && NUMBER_TEXT.matcher(((String) rawValue).trim()).matches()) {
                number = new BigDecimal(((String) rawValue).trim());
            }
        } catch (NumberFormatException ex) { // NaN、Infinity
            return false;
        }
        if (number == null) {
            return false;
        }
        BigDecimal stripped = number.stripTrailingZeros();
        if (stripped.precision() > 15) {
            return false;
        }
        double value = number.doubleValue();
        if (Double.isInfinite(value) || BigDecimal.valueOf(value).compareTo(number) != 0) {
            return false;
        }
        // 3. 写入：整数在 long 范围内存成整数，超出 long 的存成 double（不溢出成负数）；显示文本按格式 ct.fa（没有或常规时同 Excel 的常规显示）
        String fa = ct == null ? null : ct.getString("fa");
        Object cellValue = value;
        if (number.signum() == 0 || stripped.scale() <= 0) {
            try {
                cellValue = number.longValueExact();
            } catch (ArithmeticException ex) {
                cellValue = value;
            }
        }
        v.put(KEY_VALUE, cellValue);
        v.put(KEY_DISPLAY, StrUtil.isEmpty(fa) || StrUtil.equalsIgnoreCase("General", fa) ? NumberToTextConverter.toText(value)
                : numberFormatter.formatRawCellContents(value, -1, fa));
        if (ct == null) {
            ct = new JSONObject();
            ct.put("fa", "General");
            v.put(KEY_CELL_TYPE, ct);
        }
        ct.put("t", "n");
        return true;
    }

    // ========== 横向扩展、分组与交叉表、条件隐藏行（上游跟进 UP-F05） ==========

    /**
     * 展开一个工作表之前：找出分组单元格，算出横向占多列的模板单元格，见类注释的差异 11；
     * 横向扩展伸进跨行合并区域（展开出的值会被盖住）时抛出 AJ_EXCEL_LAYOUT_UNSUPPORTED
     */
    private void prepareLayout(List<JSONObject> cellData) {
        rowGroupCells.clear();
        columnGroupCells.clear();
        rowWidths.clear();
        rowExtraShifts.clear();
        pendingShifts.clear();
        groupCache.clear();
        // 1. 分组单元格：带 group=1 的动态单元格，横向的按列登记、纵向的按行登记
        for (JSONObject cell : cellData) {
            Integer r = cell.getInteger(KEY_ROW);
            Integer c = cell.getInteger(KEY_COLUMN);
            JSONObject v = r == null || c == null || getCellType(cell) != AjExcelCellTypeEnum.DYNAMIC ? null : cell.getJSONObject(KEY_VALUE);
            if (v == null || !FLAG_TRUE.equals(v.getString(KEY_GROUP)) || parseRef(v.getString(KEY_VALUE)) == null) {
                continue;
            }
            if (isHorizontal(v)) {
                columnGroupCells.computeIfAbsent(c, k -> new TreeMap<>()).put(r, cell);
            } else {
                rowGroupCells.computeIfAbsent(r, k -> new TreeMap<>()).put(c, cell);
            }
        }
        // 2. 横向占的列数：横向扩展的单元格为数据行数（分组时为不同值的个数），交叉表的数据格为列分组的值的个数
        for (JSONObject cell : cellData) {
            Integer r = cell.getInteger(KEY_ROW);
            Integer c = cell.getInteger(KEY_COLUMN);
            if (r == null || c == null || getCellType(cell) != AjExcelCellTypeEnum.DYNAMIC) {
                continue;
            }
            // 不带横向、分组，上方也没有横向分组的普通单元格不涉及，不提前取数
            JSONObject v = cell.getJSONObject(KEY_VALUE);
            if (!isHorizontal(v) && !FLAG_TRUE.equals(v.getString(KEY_GROUP)) && !columnGroupCells.containsKey(c)) {
                continue;
            }
            DataRef ref = parseRef(v.getString(KEY_VALUE));
            List<JSONObject> rows = ref == null ? null : getDataRows(ref.setCode);
            if (rows == null) {
                continue;
            }
            int width = 1;
            if (FLAG_TRUE.equals(v.getString(KEY_GROUP))) {
                width = isHorizontal(v) ? groupRows(cell).size() : 1;
            } else if (findColumnGroup(r, c, ref.setCode) != null) {
                width = groupRows(findColumnGroup(r, c, ref.setCode)).size();
            } else if (isHorizontal(v)) {
                width = rows.size();
            }
            if (width > 1) {
                rowWidths.computeIfAbsent(r, k -> new TreeMap<>()).put(c, width);
            }
        }
        // 3. 跨行的合并区域随横向扩展右移时：它跨到的下方各行，该列及右侧的单元格同样右移，不被移来的合并区域盖住；
        //    按起始行从上到下算，被带动右移的跨行合并区域再带动更下方的行
        if (rowWidths.isEmpty()) {
            return;
        }
        List<JSONObject> mergeStarts = new ArrayList<>();
        for (JSONObject cell : cellData) {
            JSONObject v = cell.get(KEY_VALUE) instanceof Map ? cell.getJSONObject(KEY_VALUE) : null;
            if (cell.getInteger(KEY_ROW) != null && cell.getInteger(KEY_COLUMN) != null && v != null && isMergeStart(v)
                    && getInt(v.getJSONObject(KEY_MERGE_CELL), KEY_ROW_SPAN, 1) > 1) {
                mergeStarts.add(cell);
            }
        }
        mergeStarts.sort(Comparator.comparingInt(cell -> cell.getIntValue(KEY_ROW)));
        for (JSONObject cell : mergeStarts) {
            int r = cell.getIntValue(KEY_ROW);
            int c = cell.getIntValue(KEY_COLUMN);
            int shift = columnShift(r, c);
            int rs = getInt(cell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL), KEY_ROW_SPAN, 1);
            for (int row = r + 1; shift != 0 && row < r + rs; row++) {
                rowExtraShifts.computeIfAbsent(row, k -> new TreeMap<>()).merge(c, shift, Integer::sum);
            }
        }
        // 4. 跨行合并区域跨到的行，左侧自身的横向扩展伸进合并区域时，展开出的值会被合并区域盖住：不支持，明确报错
        for (JSONObject cell : mergeStarts) {
            int r = cell.getIntValue(KEY_ROW);
            int c = cell.getIntValue(KEY_COLUMN);
            JSONObject mc = cell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL);
            int rs = getInt(mc, KEY_ROW_SPAN, 1);
            int mergeColumn = mapColumn(columnShifts, r, c, false);
            for (int row = r + 1; row < r + rs; row++) {
                TreeMap<Integer, Integer> widths = rowWidths.get(row);
                for (Integer column : widths == null ? Collections.<Integer>emptySet() : widths.headMap(c, false).keySet()) {
                    if (mapColumn(columnShifts, row, column, true) >= mergeColumn) {
                        throw exception(AJ_EXCEL_LAYOUT_UNSUPPORTED, new CellReference(row, column).formatAsString()
                                + " 横向扩展后与合并区域 " + new CellRangeAddress(r, r + rs - 1, c,
                                c + Math.max(getInt(mc, KEY_COLUMN_SPAN, 1), 1) - 1).formatAsString() + " 重叠");
                    }
                }
            }
        }
    }

    /**
     * 展开横向扩展、分组，或要按分组汇总的动态单元格（不合并的），见类注释的差异 11：
     * 1. 分组单元格：数据集里每个不同的值一个单元格，纵向向下、横向向右排列（按第一次出现的顺序）
     * 2. 横向扩展、没有分组的：每行数据一个单元格，向右排列
     * 3. 同一模板行左侧有同一数据集的纵向分组单元格（行分组）、或同一模板列上方有横向分组单元格（列分组）的：
     *    行分组的每个值一行、列分组的每个值一列，值为同时属于这一行、这一列的数据行的汇总（数值求和，否则取第一个非空值），
     *    两者都有时即交叉表；没有对应数据的格子输出空值（保留样式）
     *
     * @return 是否已处理；不属于以上情况时返回 false，按普通动态单元格向下展开
     */
    private boolean handleGroupedCell(DataRef ref, String text, String cellStr, JSONObject cellObj, int cnt, int r, int c,
                                      Map<Integer, Integer> colAddCntMap, JSONArray output) {
        // 1. 判断类型
        JSONObject v = cellObj.getJSONObject(KEY_VALUE);
        boolean group = FLAG_TRUE.equals(v.getString(KEY_GROUP));
        boolean horizontal = isHorizontal(v);
        JSONObject rowGroup = group ? null : findRowGroup(r, c, ref.setCode);
        JSONObject columnGroup = group ? null : findColumnGroup(r, c, ref.setCode);
        if (!group && !horizontal && rowGroup == null && columnGroup == null) {
            return false;
        }
        List<JSONObject> rows = getDataRows(ref.setCode);
        if (rows == null) {
            return true;
        }
        String placeholder = ref.placeholder();
        String hideIf = v.getString(KEY_HIDE_IF);
        int top = cnt + r;

        // 2. 分组单元格：每个不同的值一个单元格，用该值第一次出现的数据行生成
        if (group) {
            int index = 0;
            for (List<JSONObject> groupRows : groupRows(cellObj).values()) {
                JSONObject row = groupRows.get(0);
                output.add(newDynamicCell(ref, text, placeholder, cellStr, row,
                        horizontal ? top : top + index, horizontal ? c + index : c));
                if (!horizontal && matchesCondition(hideIf, row == null ? null : row.get(ref.fieldLabel))) {
                    hideRows(top + index, 1);
                }
                index++;
            }
            if (!horizontal && index > 0) {
                colAddCntMap.put(c, cnt + index - 1);
            }
            return true;
        }
        // 3. 横向扩展、没有分组：每行数据一个单元格，向右排列
        if (rowGroup == null && columnGroup == null) {
            for (int j = 0; j < rows.size(); j++) {
                output.add(newDynamicCell(ref, text, placeholder, cellStr, rows.get(j), top, c + j));
            }
            return true;
        }
        // 4. 按行分组、列分组汇总：先把数据行按 (行分组的值, 列分组的值) 归类
        DataRef rowRef = rowGroup == null ? null : parseRef(rowGroup.getJSONObject(KEY_VALUE).getString(KEY_VALUE));
        DataRef columnRef = columnGroup == null ? null : parseRef(columnGroup.getJSONObject(KEY_VALUE).getString(KEY_VALUE));
        List<String> rowKeys = rowGroup == null ? Collections.singletonList(null) : new ArrayList<>(groupRows(rowGroup).keySet());
        List<String> columnKeys = columnGroup == null ? Collections.singletonList(null) : new ArrayList<>(groupRows(columnGroup).keySet());
        Map<List<String>, List<JSONObject>> buckets = new HashMap<>();
        for (JSONObject row : rows) {
            List<String> key = Arrays.asList(rowRef == null ? null : groupKey(row, rowRef.fieldLabel),
                    columnRef == null ? null : groupKey(row, columnRef.fieldLabel));
            buckets.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }
        // 5. 逐格输出汇总值；只有行分组时可按条件隐藏行
        for (int i = 0; i < rowKeys.size(); i++) {
            for (int j = 0; j < columnKeys.size(); j++) {
                Object value = aggregate(buckets.get(Arrays.asList(rowKeys.get(i), columnKeys.get(j))), ref.fieldLabel);
                JSONObject row = new JSONObject();
                row.put(ref.fieldLabel, value);
                output.add(newDynamicCell(ref, text, placeholder, cellStr, row, top + i, c + j));
                if (columnGroup == null && matchesCondition(hideIf, value)) {
                    hideRows(top + i, 1);
                }
            }
        }
        if (rowGroup != null && !rowKeys.isEmpty() && !columnKeys.isEmpty()) {
            colAddCntMap.put(c, cnt + rowKeys.size() - 1);
        }
        return true;
    }

    /**
     * 是否横向扩展的单元格
     */
    private static boolean isHorizontal(JSONObject v) {
        return EXPAND_HORIZONTAL.equals(v.getString(KEY_EXPAND));
    }

    /**
     * 同一模板行、左侧最近的同一数据集的纵向分组单元格
     */
    private JSONObject findRowGroup(int r, int c, String setCode) {
        TreeMap<Integer, JSONObject> cells = rowGroupCells.get(r);
        return cells == null ? null : findGroup(cells.headMap(c, false), setCode);
    }

    /**
     * 同一模板列、上方最近的同一数据集的横向分组单元格
     */
    private JSONObject findColumnGroup(int r, int c, String setCode) {
        TreeMap<Integer, JSONObject> cells = columnGroupCells.get(c);
        return cells == null ? null : findGroup(cells.headMap(r, false), setCode);
    }

    /**
     * 在候选的分组单元格里，从靠近当前位置的一端往远处找，第一个绑定同一数据集的单元格
     */
    private JSONObject findGroup(NavigableMap<Integer, JSONObject> cells, String setCode) {
        for (JSONObject cell : cells.descendingMap().values()) {
            DataRef ref = parseRef(cell.getJSONObject(KEY_VALUE).getString(KEY_VALUE));
            if (ref != null && ref.setCode.equals(setCode)) {
                return cell;
            }
        }
        return null;
    }

    /**
     * 分组单元格的数据行按字段值分组，按值第一次出现的顺序；空值归为一组
     */
    private LinkedHashMap<String, List<JSONObject>> groupRows(JSONObject groupCell) {
        return groupCache.computeIfAbsent(groupCell, cell -> {
            LinkedHashMap<String, List<JSONObject>> groups = new LinkedHashMap<>();
            DataRef ref = parseRef(cell.getJSONObject(KEY_VALUE).getString(KEY_VALUE));
            List<JSONObject> rows = ref == null ? null : getDataRows(ref.setCode);
            if (rows != null) {
                for (JSONObject row : rows) {
                    groups.computeIfAbsent(groupKey(row, ref.fieldLabel), k -> new ArrayList<>()).add(row);
                }
            }
            return groups;
        });
    }

    /**
     * 数据行在分组字段上的值；行或值为空时返回空串，即空值归为一组
     */
    private static String groupKey(JSONObject row, String field) {
        String value = row == null ? null : row.getString(field);
        return isBlank(value) ? "" : value;
    }

    /**
     * 汇总数据行的字段值：非空值都是数字时求和，否则取第一个非空值；没有非空值时为 null
     */
    static Object aggregate(List<JSONObject> rows, String field) {
        if (rows == null) {
            return null;
        }
        Object first = null;
        BigDecimal sum = BigDecimal.ZERO;
        boolean numeric = true;
        for (JSONObject row : rows) {
            Object value = row == null ? null : row.get(field);
            if (value == null || isBlank(value.toString())) {
                continue;
            }
            if (first == null) {
                first = value;
            }
            if (numeric && value instanceof Number) {
                try {
                    sum = sum.add(new BigDecimal(value.toString()));
                    continue;
                } catch (NumberFormatException ignored) { // NaN、Infinity
                }
            }
            numeric = false;
        }
        return first == null ? null : numeric ? sum : first;
    }

    /**
     * 是否满足隐藏行条件，见类注释的差异 11：空 / 为空 / empty、非空 / 不为空 / notEmpty，或「运算符 值」
     * （= == != <> > >= < <=）；两边都是数字时按数值比较，否则只支持按文本判断相等、不等；条件为空或无法识别时不满足
     */
    static boolean matchesCondition(String condition, Object value) {
        if (StrUtil.isBlank(condition)) {
            return false;
        }
        String cond = condition.trim();
        String text = value == null ? "" : (value instanceof BigDecimal ? ((BigDecimal) value).toPlainString() : value.toString()).trim();
        if (ObjectUtils.equalsAny(cond, "空", "为空", "empty")) {
            return text.isEmpty();
        }
        if (ObjectUtils.equalsAny(cond, "非空", "不为空", "notEmpty")) {
            return !text.isEmpty();
        }
        Matcher matcher = CONDITION.matcher(cond);
        if (!matcher.matches()) {
            return false;
        }
        String op = matcher.group(1);
        String expected = matcher.group(2).trim();
        BigDecimal left = NUMBER_TEXT.matcher(text).matches() ? new BigDecimal(text) : null;
        BigDecimal right = NUMBER_TEXT.matcher(expected).matches() ? new BigDecimal(expected) : null;
        if (left != null && right != null) {
            int cmp = left.compareTo(right);
            switch (op) {
                case ">": return cmp > 0;
                case ">=": return cmp >= 0;
                case "<": return cmp < 0;
                case "<=": return cmp <= 0;
                case "!=":
                case "<>": return cmp != 0;
                default: return cmp == 0;
            }
        }
        switch (op) {
            case "=":
            case "==": return text.equals(expected);
            case "!=":
            case "<>": return !text.equals(expected);
            default: return false;
        }
    }

    /**
     * 隐藏展开后的行：写入 config.rowhidden（Luckysheet 预览隐藏，导出 xlsx 为隐藏行，PDF 不输出）
     */
    private void hideRows(int from, int count) {
        for (int i = 0; i < count; i++) {
            rowHidden.put(String.valueOf(from + i), 0);
        }
    }

    /**
     * 同一模板行、本格左侧的横向扩展使本格右移的列数
     */
    private int columnShift(int r, int c) {
        return mapColumn(columnShifts, r, c, false) - c;
    }

    /**
     * 是否合并区域里被覆盖的格子（mc 不带 rs）
     */
    private static boolean isCoveredCell(JSONObject cellObj) {
        JSONObject v = cellObj.get(KEY_VALUE) instanceof Map ? cellObj.getJSONObject(KEY_VALUE) : null;
        return v != null && v.get(KEY_MERGE_CELL) instanceof Map && !isMergeStart(v);
    }

    /**
     * 模板里 (row, column) 在横向扩展后的列号（见类注释的差异 11）：同一模板行、左侧横向占多列的单元格累计右移，
     * 再加上跨行合并区域带动的右移（起始列不在右侧的）；它就是横向扩展的单元格时，end 为 false 取展开后的第一列，为 true 取展开后的最后一列
     *
     * @param shifts 工作表横向扩展造成的右移，见 {@link ColumnShifts}
     */
    static int mapColumn(ColumnShifts shifts, int row, int column, boolean end) {
        int result = column;
        TreeMap<Integer, Integer> rowWidth = shifts.widths.get(row);
        if (rowWidth != null) {
            for (int width : rowWidth.headMap(column, false).values()) {
                result += width - 1;
            }
            if (end && rowWidth.containsKey(column)) {
                result += rowWidth.get(column) - 1;
            }
        }
        TreeMap<Integer, Integer> rowExtra = shifts.extras.get(row);
        if (rowExtra != null) {
            for (int shift : rowExtra.headMap(column, true).values()) {
                result += shift;
            }
        }
        return result;
    }

    /**
     * 一个工作表横向扩展造成的右移，见类注释的差异 11：
     * widths 为横向占多列的模板单元格「模板行号 -> (列号 -> 列数)」，同一模板行右侧的单元格按它右移；
     * extras 为跨行合并区域右移带动的下方各行「模板行号 -> (起始列号 -> 右移列数)」，该列及右侧的单元格右移
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    static final class ColumnShifts {

        /**
         * 横向占多列的模板单元格：「模板行号 -> (列号 -> 列数)」
         */
        private final Map<Integer, TreeMap<Integer, Integer>> widths;
        /**
         * 跨行合并区域右移带动的下方各行：「模板行号 -> (起始列号 -> 右移列数)」
         */
        private final Map<Integer, TreeMap<Integer, Integer>> extras;

        boolean isEmpty() {
            return widths.isEmpty() && extras.isEmpty();
        }

        /**
         * 有右移的模板行（其他行的列号不变），图表按行映射列号用，见 AjExcelChartUtil#layoutRuns
         */
        Set<Integer> rows() {
            Set<Integer> rows = new HashSet<>(widths.keySet());
            rows.addAll(extras.keySet());
            return rows;
        }

    }

    /**
     * 模板里 [firstRow, lastRow] × [firstColumn, lastColumn] 的区域在横向扩展后的起止列：各行的右移相同时返回 {起始列, 结束列}；
     * 跨多个模板行且各行右移不同（不再是矩形）时返回 null
     *
     * @param endExtend 结束列落在横向扩展的单元格上时，是否延伸到展开后的最后一列（公式引用是，边框否）
     */
    private static int[] mapAreaColumns(ColumnShifts shifts, int firstRow, int lastRow,
                                        int firstColumn, int lastColumn, boolean endExtend) {
        int[] result = null;
        int rowsWithShifts = 0;
        Set<Integer> shiftedRows = new HashSet<>(shifts.widths.keySet());
        shiftedRows.addAll(shifts.extras.keySet());
        for (Integer row : shiftedRows) {
            if (row < firstRow || row > lastRow) {
                continue;
            }
            rowsWithShifts++;
            int[] columns = {mapColumn(shifts, row, firstColumn, false), mapColumn(shifts, row, lastColumn, endExtend)};
            if (result != null && !Arrays.equals(result, columns)) {
                return null;
            }
            result = columns;
        }
        // 区域里还有没有右移的行：列号不变，也要一致
        if ((long) lastRow - firstRow + 1 > rowsWithShifts) {
            int[] columns = {firstColumn, lastColumn};
            if (result != null && !Arrays.equals(result, columns)) {
                return null;
            }
            result = columns;
        }
        return result;
    }

    /**
     * 横向扩展后，config.borderInfo 里的列号按右移改写（见类注释的差异 11）：单格边框按所在行右移；选区边框各行右移相同时整体右移，
     * 不同时保持原样；边框不随扩展延伸（同纵向扩展，边框留在模板位置）。不合法的边框信息原样保留，导出时跳过
     */
    private void shiftBorders(JSONObject config) {
        if (columnShifts.isEmpty() || !(config.get("borderInfo") instanceof List)) {
            return;
        }
        for (Object item : (List<?>) config.get("borderInfo")) {
            if (!(item instanceof JSONObject)) {
                continue;
            }
            JSONObject info = (JSONObject) item;
            try {
                if ("cell".equals(info.getString("rangeType"))) {
                    JSONObject value = info.getJSONObject("value");
                    Integer row = value == null ? null : value.getInteger("row_index");
                    Integer column = value == null ? null : value.getInteger("col_index");
                    if (row != null && column != null) {
                        value.put("col_index", mapColumn(columnShifts, row, column, false));
                    }
                } else if ("range".equals(info.getString("rangeType")) && info.get("range") instanceof List) {
                    for (Object rangeItem : info.getJSONArray("range")) {
                        JSONObject range = (JSONObject) rangeItem;
                        JSONArray rows = range.getJSONArray("row");
                        JSONArray columns = range.getJSONArray("column");
                        int[] mapped = mapAreaColumns(columnShifts, rows.getIntValue(0), rows.getIntValue(rows.size() - 1),
                                columns.getIntValue(0), columns.getIntValue(columns.size() - 1), false);
                        if (mapped != null) {
                            columns.set(0, mapped[0]);
                            columns.set(columns.size() - 1, mapped[1]);
                        }
                    }
                }
            } catch (RuntimeException ignored) { // 边框信息不合法：原样保留，导出时跳过并记日志（见 AjXlsExportUtil#applyBorders）
            }
        }
    }

    /**
     * 本次输出的单元格整体右移，合并信息按新位置登记到 config.merge
     */
    private static void shiftColumns(JSONArray output, int from, int shift, JSONObject cellMerge, JSONObject merge) {
        for (int i = from; i < output.size(); i++) {
            if (output.get(i) instanceof DeferredCells) {
                ((DeferredCells) output.get(i)).shiftColumn(shift);
                continue;
            }
            JSONObject cell = output.getJSONObject(i);
            cell.put(KEY_COLUMN, cell.getIntValue(KEY_COLUMN) + shift);
            JSONObject mc = cell.get(KEY_VALUE) instanceof Map ? cell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL) : null;
            if (mc != null && mc.get(KEY_ROW_SPAN) != null) {
                mc.put(KEY_COLUMN, mc.getIntValue(KEY_COLUMN) + shift);
            }
        }
        // 合并信息与单元格的 mc 是同一个对象，列号已改，按新位置重新登记
        for (Object item : cellMerge.values()) {
            JSONObject mc = (JSONObject) item;
            merge.put(mc.getString(KEY_ROW) + "_" + mc.getString(KEY_COLUMN), mc);
        }
    }

    /**
     * 交叉表覆盖的列：处理到它下方的单元格时，本列按交叉表扩展的行数下移
     */
    private void applyPendingShifts(int r, int c, Map<Integer, Integer> colAddCntMap,
                                    Map<Integer, TreeMap<Integer, int[]>> rowShifts) {
        List<int[]> shifts = pendingShifts.get(c);
        if (shifts == null) {
            return;
        }
        for (Iterator<int[]> it = shifts.iterator(); it.hasNext(); ) {
            int[] shift = it.next();
            if (shift[0] >= r) {
                continue;
            }
            it.remove();
            int before = colAddCntMap.getOrDefault(c, 0);
            colAddCntMap.put(c, before + shift[1]);
            rowShifts.computeIfAbsent(c, k -> new TreeMap<>()).put(shift[0], new int[]{before, before + shift[1], 1, shift[2]});
        }
    }

    // ========== 静态单元格 ==========

    /**
     * 输出静态单元格：位置下移本列已扩展的行数；自动扩展的单元格按右侧单元格的行数向下合并
     *
     * @param cellType 静态类型：STATIC、STATIC_MERGE、STATIC_AUTO、STATIC_MERGE_AUTO
     */
    private void handleStaticCell(String cellStr, int cnt, int r, int c, Map<String, JSONObject> cellDataMap,
                                  JSONObject merge, Map<Integer, Integer> colAddCntMap, AjExcelCellTypeEnum cellType,
                                  JSONArray output) {
        JSONObject addCell = JSON.parseObject(cellStr);
        switch (cellType) {
            case STATIC_AUTO: {
                // 右侧动态单元格的总行数
                int rows = getRightDynamicCellRows(addCell, cellDataMap, 0, cellType);
                initCellPosition(addCell, cnt, merge);
                if (rows > 1) {
                    // 静态扩展单元格变为静态合并扩展单元格：增加 mc 与 config.merge
                    JSONObject mc = new JSONObject();
                    mc.put(KEY_ROW_SPAN, rows);
                    mc.put(KEY_COLUMN_SPAN, 1);
                    mc.put(KEY_ROW, addCell.getIntValue(KEY_ROW));
                    mc.put(KEY_COLUMN, addCell.getIntValue(KEY_COLUMN));
                    addCell.getJSONObject(KEY_VALUE).put(KEY_MERGE_CELL, mc);
                    merge.put(mc.getInteger(KEY_ROW) + "_" + mc.getString(KEY_COLUMN), mc);
                    colAddCntMap.put(c, cnt + rows - 1);
                }
                break;
            }
            case STATIC_MERGE_AUTO: {
                int rows = getRightDynamicCellRows(addCell, cellDataMap, 0, cellType);
                initCellPosition(addCell, cnt, merge);
                if (rows > 0) {
                    // 修改 mc 里的 rs
                    JSONObject cellMc = addCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL);
                    int addCnt = getInt(cellMc, KEY_ROW_SPAN, 1);
                    cellMc.put(KEY_ROW_SPAN, rows);
                    merge.put(cellMc.getInteger(KEY_ROW) + "_" + cellMc.getString(KEY_COLUMN), cellMc);
                    colAddCntMap.put(c, cnt + rows - addCnt);
                }
                break;
            }
            default:
                // STATIC、STATIC_MERGE：不扩展，只需要初始化位置
                initCellPosition(addCell, cnt, merge);
                // 记下静态合并起始格的原位置，被覆盖的格子据此跟着下移
                if (cellType == AjExcelCellTypeEnum.STATIC_MERGE) {
                    staticMergeStarts.put(r + "," + c, addCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL));
                }
                break;
        }
        output.add(addCell);
    }

    /**
     * 初始化单元格位置：加上这一列已经动态增加的行数；有合并时同步 mc 与 config.merge
     */
    private void initCellPosition(JSONObject addCell, int cnt, JSONObject merge) {
        // 1. 行号下移本列已扩展的行数
        addCell.put(KEY_ROW, cnt + addCell.getInteger(KEY_ROW));
        // 2. 合并单元格：mc 的行号跟着下移，并登记到 config.merge
        JSONObject mc = addCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL);
        if (mc != null) {
            mc.put(KEY_ROW, addCell.getInteger(KEY_ROW));
            merge.put(mc.getInteger(KEY_ROW) + "_" + mc.getString(KEY_COLUMN), mc);
        }
    }

    // ========== 被覆盖的格子 ==========

    /**
     * 输出合并区域里被覆盖、仍带隐藏值的格子，见类注释的差异 4：只在起始格已按静态合并原样输出（区域不变）、本格仍在该区域内、
     * 且本格所在列与起始格下移的行数相同时，跟着起始格下移，mc 指向起始格的新位置。
     * 其他情况不输出，同没有值的被覆盖格：起始格不存在或在本格之后、是动态或自动扩展的（区域形状已变），或两列扩展的行数不同
     *
     * @param cnt 本格所在列已经动态增加的行数
     */
    private void handleCoveredCell(JSONObject cellObj, String cellStr, int cnt, int r, int c, JSONArray output) {
        // 1. 找到已输出的静态合并起始格
        JSONObject mc = cellObj.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL);
        Integer startRow = mc.getInteger(KEY_ROW);
        Integer startColumn = mc.getInteger(KEY_COLUMN);
        JSONObject startMc = startRow == null || startColumn == null ? null : staticMergeStarts.get(startRow + "," + startColumn);
        if (startMc == null) {
            return;
        }
        // 2. 本格仍在起始格的区域内，且与起始格下移的行数相同
        int rs = getInt(startMc, KEY_ROW_SPAN, 1);
        int cs = getInt(startMc, KEY_COLUMN_SPAN, 1);
        if (r < startRow || r >= startRow + rs || c < startColumn || c >= startColumn + cs
                || startMc.getIntValue(KEY_ROW) - startRow != cnt) {
            return;
        }
        // 3. 跟着起始格下移输出；起始格因横向扩展右移时，同样右移（见类注释的差异 11）
        JSONObject addCell = JSON.parseObject(cellStr);
        addCell.put(KEY_ROW, r + cnt);
        addCell.put(KEY_COLUMN, c + startMc.getIntValue(KEY_COLUMN) - startColumn);
        addCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL).put(KEY_ROW, startMc.getIntValue(KEY_ROW));
        addCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL).put(KEY_COLUMN, startMc.getIntValue(KEY_COLUMN));
        output.add(addCell);
    }

    /**
     * 获取静态扩展单元格右侧相邻单元格的扩展行数之和，用来设置当前单元格实际合并的行数
     *
     * @param sumRows 已累计的行数，递归时传入
     */
    private int getRightDynamicCellRows(JSONObject addCell, Map<String, JSONObject> cellDataMap, int sumRows,
                                        AjExcelCellTypeEnum cellType) {
        for (JSONObject rightCell : getRightCells(addCell, cellDataMap, cellType)) {
            AjExcelCellTypeEnum rightType = getCellType(rightCell);
            switch (rightType) {
                case STATIC_AUTO:
                case STATIC_MERGE_AUTO:
                    // 右侧也是静态扩展单元格：递归
                    sumRows = getRightDynamicCellRows(rightCell, cellDataMap, sumRows, rightType);
                    break;
                case BLANK:
                case STATIC:
                    // 不扩展的单元格占 1 行
                    sumRows++;
                    break;
                case STATIC_MERGE:
                    // 静态合并单元格占 rs 行
                    sumRows += getInt(rightCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL), KEY_ROW_SPAN, 1);
                    break;
                default:
                    // 动态单元格占数据集的行数（分组、按行分组汇总时为分组的个数，横向扩展时为 1 行），至少 1 行
                    sumRows += Math.max(dynamicRowCount(rightCell, rightType), 1);
                    break;
            }
        }
        return sumRows;
    }

    /**
     * 动态单元格向下展开的行数（不计合并的 rs，同源）：数据集的行数；纵向分组为不同值的个数，按行分组汇总为行分组的个数，
     * 横向扩展、只按列分组汇总为 1 行，见类注释的差异 11；取不到数据时为 0
     */
    private int dynamicRowCount(JSONObject cell, AjExcelCellTypeEnum cellType) {
        JSONObject v = cell.getJSONObject(KEY_VALUE);
        DataRef ref = parseRef(v.getString(KEY_VALUE));
        List<JSONObject> rows = ref == null ? null : getDataRows(ref.setCode);
        if (rows == null) {
            return 0;
        }
        Integer r = cell.getInteger(KEY_ROW);
        Integer c = cell.getInteger(KEY_COLUMN);
        if (cellType != AjExcelCellTypeEnum.DYNAMIC || r == null || c == null) {
            return rows.size();
        }
        if (FLAG_TRUE.equals(v.getString(KEY_GROUP))) {
            return isHorizontal(v) ? 1 : groupRows(cell).size();
        }
        JSONObject rowGroup = findRowGroup(r, c, ref.setCode);
        if (rowGroup != null) {
            return groupRows(rowGroup).size();
        }
        return isHorizontal(v) || findColumnGroup(r, c, ref.setCode) != null ? 1 : rows.size();
    }

    /**
     * 获取扩展单元格右侧相邻的所有单元格：自身位置 (r, c)、合并 rs 行 cs 列时，取 (r .. r+rs-1, c+cs) 这些位置上存在的单元格
     */
    private List<JSONObject> getRightCells(JSONObject addCell, Map<String, JSONObject> cellDataMap,
                                           AjExcelCellTypeEnum cellType) {
        // 1. 自身占的行数、列数：不合并的扩展单元格占 1 行 1 列，合并的取 mc 的 rs、cs
        int cellR = addCell.getInteger(KEY_ROW);
        int cellC = addCell.getInteger(KEY_COLUMN);
        int rs = 0;
        int cs = 0;
        if (cellType == AjExcelCellTypeEnum.STATIC_AUTO) {
            rs = 1;
            cs = 1;
        } else if (cellType == AjExcelCellTypeEnum.STATIC_MERGE_AUTO) {
            JSONObject mc = addCell.getJSONObject(KEY_VALUE).getJSONObject(KEY_MERGE_CELL);
            rs = getInt(mc, KEY_ROW_SPAN, 1);
            cs = getInt(mc, KEY_COLUMN_SPAN, 1);
        }
        // 2. 紧挨着右边一列、同样行范围里存在的单元格
        List<JSONObject> rightCells = new ArrayList<>();
        for (int i = 0; i < rs; i++) {
            JSONObject cell = cellDataMap.get((cellR + i) + "," + (cellC + cs));
            if (cell != null) {
                rightCells.add(cell);
            }
        }
        return rightCells;
    }

    // ========== 公式引用 ==========

    /**
     * 按各列扩展的行数改写公式的引用（上游跟进 UP-30），在全部工作表展开之后执行；跨工作表的引用按被引用工作表的扩展改写：
     * 1. 引用的单元格在扩展单元格的下方：行号跟着下移，与单元格展开后的实际位置一致；扩展单元格上方、没有扩展的列不变
     * 2. 区域引用：起始行取起始格的新位置；结束行落在扩展的单元格上时延伸到展开后实际占到的最后一行，如 B2 展开 10 行后
     *    SUM(B2:B2) 改为 SUM(B2:B11)、SUM(B2:B3) 改为 SUM(B2:B12)；跨多列的区域取各列中最早的起始行、最晚的结束行。
     *    引用落在扩展单元格模板里的合并范围内（含自动扩展的合并缩短、变长）时，起始取展开后的第一行、结束取实际的最后一行，
     *    不会出现负的、倒序的行号；改写后仍倒序或越界时整个公式不改写
     * 3. 单格引用扩展单元格本身时指向展开后的第一行；整列引用（A:A）、引用其他工作簿或多个工作表的不变；
     *    跨工作表的引用按工作表名称找被引用的工作表（不区分大小写，同 Excel），扩展记录按工作表的顺序取，名称重复或为空的工作表互不影响
     * 4. 改写后的区域会包含公式单元格自身时（模板里就引用到自身，是按展开后的位置手写的旧公式，如合计行写 SUM(C3:C5)），整个公式不改写，
     *    保持旧模板的结果；跨多列的区域取外接矩形后包含自身时同样不改写
     * 5. 区域引用跨多个模板行、各行横向右移不同（如 A1 横向扩展后 B1 移到 D1、B2 不动，SUM(B1:B2) 不再是矩形）：
     *    保留原公式会读到扩展出的值，拆成多段又会改变 INDEX、ROWS 等函数的语义，抛出 AJ_EXCEL_LAYOUT_UNSUPPORTED，预览与导出都报错
     * 公式无法解析（POI 不支持的写法、引用不存在的工作表等）时原样保留，重算时按 AjXlsExportUtil 的规则显示；引用没有变化的公式文本不变。
     * 公式单元格自身的位置已在展开时下移；Luckysheet 的计算链 calcChain 记的是公式单元格的位置，同步改行号
     *
     * 与源的差异：源原样保留公式，展开后引用仍指向模板里的位置，合计等公式算到错误的区间
     */
    private void shiftFormulas(List<JSONObject> sheets) {
        // 1. 没有任何列扩展、也没有横向右移时不改
        if (sheetRowShifts.stream().allMatch(Map::isEmpty) && sheetColumnShifts.stream().allMatch(ColumnShifts::isEmpty)) {
            return;
        }
        // 2. 解析公式用的工作簿：按工作表名称建空工作表，供跨工作表的引用解析；名称不合法或重名时换成占位名称，引用它的公式无法解析、原样保留
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            for (int i = 0; i < sheets.size(); i++) {
                String name = StrUtil.toStringOrNull(sheets.get(i).get(KEY_NAME));
                try {
                    workbook.createSheet(name);
                } catch (RuntimeException ex) {
                    workbook.createSheet("aj_sheet_" + i);
                }
            }
            XSSFEvaluationWorkbook evaluationWorkbook = XSSFEvaluationWorkbook.create(workbook);
            // 3. 逐个工作表改写公式单元格的 f、计算链的行号
            for (int i = 0; i < sheets.size(); i++) {
                JSONObject sheet = sheets.get(i);
                if (sheet.get(KEY_CELL_DATA) instanceof List) {
                    for (Object item : (List<?>) sheet.get(KEY_CELL_DATA)) {
                        JSONObject cell = item instanceof JSONObject ? (JSONObject) item : null;
                        JSONObject v = cell != null && cell.get(KEY_VALUE) instanceof JSONObject ? cell.getJSONObject(KEY_VALUE) : null;
                        String formula = v == null || !(v.get(KEY_FORMULA) instanceof String) ? null : v.getString(KEY_FORMULA);
                        String shifted = StrUtil.isEmpty(formula) ? null : shiftFormula(evaluationWorkbook, i, formula,
                                cell.getIntValue(KEY_ROW), cell.getIntValue(KEY_COLUMN));
                        if (shifted != null) {
                            v.put(KEY_FORMULA, shifted);
                        }
                    }
                }
                // 图表的显式系列：各引用按同一规则改写（位置传 -1，不算引用到自身）
                int sheetIndex = i;
                AjExcelChartUtil.shiftSeriesRefs(sheet, ref -> shiftFormula(evaluationWorkbook, sheetIndex, ref, -1, -1));
                shiftCalcChain(sheet, sheetRowShifts.get(i), sheetColumnShifts.get(i));
            }
        } catch (IOException ex) {
            // 内存工作簿的 close 不会抛出
            throw new IllegalStateException(ex);
        }
    }

    /**
     * 改写一个公式的引用，规则见 {@link #shiftFormulas}
     *
     * @param row    公式单元格展开后的行号
     * @param column 公式单元格的列号
     * @return 改写后的公式（带 =）；无法解析、引用没有变化或改写后会引用到自身时返回 null
     */
    private String shiftFormula(XSSFEvaluationWorkbook workbook, int sheetIndex, String formula, int row, int column) {
        // 1. 解析
        Ptg[] ptgs;
        try {
            ptgs = FormulaParser.parse(formula.startsWith("=") ? formula.substring(1) : formula, workbook, FormulaType.CELL, sheetIndex);
        } catch (RuntimeException ex) {
            return null;
        }
        // 2. 逐个改写单格引用、区域引用
        boolean changed = false;
        for (Ptg ptg : ptgs) {
            if (!(ptg instanceof RefPtgBase) && !(ptg instanceof AreaPtgBase)) {
                continue;
            }
            // 引用的工作表：带工作表名的取它，引用其他工作簿或多个工作表的不改
            if (ptg instanceof Pxg && (((Pxg) ptg).getExternalWorkbookNumber() > 0
                    || (ptg instanceof Pxg3D && ((Pxg3D) ptg).getLastSheetName() != null))) {
                continue;
            }
            int targetSheet = ptg instanceof Pxg ? workbook.getSheetIndex(((Pxg) ptg).getSheetName()) : sheetIndex;
            Map<Integer, TreeMap<Integer, int[]>> shifts = targetSheet < 0 || targetSheet >= sheetRowShifts.size()
                    ? null : sheetRowShifts.get(targetSheet);
            ColumnShifts columns = shifts == null ? null : sheetColumnShifts.get(targetSheet);
            if (shifts == null || (shifts.isEmpty() && columns.isEmpty())) {
                continue;
            }
            if (ptg instanceof RefPtgBase) {
                // 行号按模板列、列号按模板行改写（横向右移，见类注释的差异 11）
                RefPtgBase ref = (RefPtgBase) ptg;
                int newRow = mapRow(shifts, ref.getColumn(), ref.getRow(), false);
                int newColumn = mapColumn(columns, ref.getRow(), ref.getColumn(), false);
                if (newColumn > MAX_COLUMN_INDEX) {
                    return null;
                }
                if (newRow != ref.getRow() || newColumn != ref.getColumn()) {
                    ref.setRow(newRow);
                    ref.setColumn(newColumn);
                    changed = true;
                }
                continue;
            }
            AreaPtgBase area = (AreaPtgBase) ptg;
            if (area.getFirstRow() == 0 && area.getLastRow() >= MAX_ROW_INDEX) { // 整列引用
                continue;
            }
            // 区域：各列中最早的起始行、最晚的结束行；区域里有没扩展的列时，原行号也参与比较
            int firstRow = Integer.MAX_VALUE;
            int lastRow = Integer.MIN_VALUE;
            int shiftedColumns = 0;
            for (Integer shiftedColumn : shifts.keySet()) {
                if (shiftedColumn >= area.getFirstColumn() && shiftedColumn <= area.getLastColumn()) {
                    firstRow = Math.min(firstRow, mapRow(shifts, shiftedColumn, area.getFirstRow(), false));
                    lastRow = Math.max(lastRow, mapRow(shifts, shiftedColumn, area.getLastRow(), true));
                    shiftedColumns++;
                }
            }
            if (shiftedColumns < area.getLastColumn() - area.getFirstColumn() + 1) {
                firstRow = Math.min(firstRow, area.getFirstRow());
                lastRow = Math.max(lastRow, area.getLastRow());
            }
            // 改写后包含公式单元格自身：按展开后的位置手写的旧公式，整个公式不改写，见 shiftFormulas 的规则 4
            if (firstRow < 0 || firstRow > lastRow) { // 倒序、越界：不改写，见 shiftFormulas 的规则 2
                return null;
            }
            // 列号按横向右移（见类注释的差异 11）：结束列落在横向扩展的单元格上时延伸到展开后的最后一列；
            // 各行右移不同时区域不再是矩形，保留原公式会静默算错、拆开又会改变函数语义，明确报错，见 shiftFormulas 的规则 5
            int[] areaColumns = mapAreaColumns(columns, area.getFirstRow(), area.getLastRow(),
                    area.getFirstColumn(), area.getLastColumn(), true);
            if (areaColumns == null) {
                throw exception(AJ_EXCEL_LAYOUT_UNSUPPORTED, "公式 " + formula + " 引用的区域 "
                        + area.toFormulaString() + " 横向扩展后各行错位");
            }
            if (areaColumns[1] > MAX_COLUMN_INDEX) {
                return null;
            }
            if (targetSheet == sheetIndex && row >= firstRow && row <= lastRow
                    && column >= areaColumns[0] && column <= areaColumns[1]) {
                return null;
            }
            if (firstRow != area.getFirstRow() || lastRow != area.getLastRow()
                    || areaColumns[0] != area.getFirstColumn() || areaColumns[1] != area.getLastColumn()) {
                area.setFirstRow(firstRow);
                area.setLastRow(lastRow);
                area.setFirstColumn(areaColumns[0]);
                area.setLastColumn(areaColumns[1]);
                changed = true;
            }
        }
        // 3. 有变化时重新生成公式文本
        return changed ? "=" + FormulaRenderer.toFormulaString(workbook, ptgs) : null;
    }

    /**
     * 计算链里公式单元格的行号，按本列扩展的行数下移；列号按横向右移（见类注释的差异 11），同公式单元格自身展开后的位置
     */
    private static void shiftCalcChain(JSONObject sheet, Map<Integer, TreeMap<Integer, int[]>> shifts,
                                       ColumnShifts columns) {
        if ((shifts.isEmpty() && columns.isEmpty()) || !(sheet.get(KEY_CALC_CHAIN) instanceof List)) {
            return;
        }
        for (Object item : (List<?>) sheet.get(KEY_CALC_CHAIN)) {
            if (!(item instanceof JSONObject)) {
                continue;
            }
            JSONObject chain = (JSONObject) item;
            Integer r = chain.getInteger(KEY_ROW);
            Integer c = chain.getInteger(KEY_COLUMN);
            if (r != null && c != null) {
                chain.put(KEY_ROW, mapRow(shifts, c, r, false));
                chain.put(KEY_COLUMN, mapColumn(columns, r, c, false));
            }
        }
    }

    /**
     * 模板里 (row, column) 在展开后的行号：本列在它上方扩展的行数累计下移；它落在扩展的单元格（含模板里该单元格合并的范围）上时，
     * end 为 false 取展开后的第一行，为 true 取展开后实际占到的最后一行
     */
    static int mapRow(Map<Integer, TreeMap<Integer, int[]>> shifts, int column, int row, boolean end) {
        TreeMap<Integer, int[]> columnShifts = shifts.get(column);
        if (columnShifts == null) {
            return row;
        }
        Map.Entry<Integer, int[]> floor = columnShifts.floorEntry(row);
        int result;
        if (floor != null && row < floor.getKey() + floor.getValue()[SHIFT_SPAN]) {
            int[] shift = floor.getValue();
            result = end ? shift[SHIFT_LAST_ROW] : floor.getKey() + shift[SHIFT_BEFORE];
        } else {
            result = floor == null ? row : row + floor.getValue()[SHIFT_AFTER];
        }
        return Math.min(result, MAX_ROW_INDEX);
    }

    // ========== 单元格类型、占位符、取数 ==========

    /**
     * 判断单元格类型，同源：
     * 1. 没有值对象或 v.v 为空：空白；但有样式、富文本段、公式或是合并起始格的，为静态（合并起始格为静态合并），见类注释的差异 3
     * 2. 合并区域里被覆盖、仍带隐藏值的格子：静态合并，见类注释的差异 4
     * 3. 文本里有 #{ 和 }：动态（有 mc 时为动态合并）
     * 4. auto 为 1（设计器勾选了自动扩展）：静态扩展（有 mc 时为静态合并扩展）
     * 5. 其他：静态（有 mc 时为静态合并）
     */
    AjExcelCellTypeEnum getCellType(JSONObject cellObject) {
        JSONObject value = cellObject.get(KEY_VALUE) instanceof Map ? cellObject.getJSONObject(KEY_VALUE) : null;
        if (value == null) {
            return AjExcelCellTypeEnum.BLANK;
        }
        if (!value.containsKey(KEY_VALUE) || isBlank(value.getString(KEY_VALUE))) {
            if (!hasContentWithoutValue(value)) {
                return AjExcelCellTypeEnum.BLANK;
            }
            return isMergeStart(value) ? AjExcelCellTypeEnum.STATIC_MERGE : AjExcelCellTypeEnum.STATIC;
        }
        String text = value.getString(KEY_VALUE);
        boolean auto = FLAG_TRUE.equals(value.getString(KEY_AUTO));
        boolean merged = value.get(KEY_MERGE_CELL) instanceof Map;
        // 合并区域里被覆盖、仍带隐藏值的格子：不取数、不自动扩展，由 handleCoveredCell 决定是否跟着起始格输出，见类注释的差异 4
        if (merged && !isMergeStart(value)) {
            return AjExcelCellTypeEnum.STATIC_MERGE;
        }
        if (text.contains(PLACEHOLDER_START) && text.contains(PLACEHOLDER_END)) {
            return merged ? AjExcelCellTypeEnum.DYNAMIC_MERGE : AjExcelCellTypeEnum.DYNAMIC;
        }
        if (auto) {
            return merged ? AjExcelCellTypeEnum.STATIC_MERGE_AUTO : AjExcelCellTypeEnum.STATIC_AUTO;
        }
        return merged ? AjExcelCellTypeEnum.STATIC_MERGE : AjExcelCellTypeEnum.STATIC;
    }

    /**
     * 没有值（v.v 为空）的单元格是否仍要输出：有样式（背景色、字体、对齐等）、富文本段（ct.s）、公式，或是合并区域的起始格。
     * 只有显示文本 m、格式 ct（不带 s）、auto（及 expand、group、hideIf）的不算；合并区域里被覆盖的格子（mc 不带 rs）不输出，由起始格的合并信息覆盖，
     * 否则输出后会用不完整的 mc 改写 config.merge
     */
    private static boolean hasContentWithoutValue(JSONObject value) {
        if (value.get(KEY_MERGE_CELL) instanceof Map && !isMergeStart(value)) {
            return false;
        }
        for (Map.Entry<String, Object> entry : value.entrySet()) {
            String key = entry.getKey();
            if (entry.getValue() == null || ObjectUtils.equalsAny(key, KEY_VALUE, KEY_DISPLAY, KEY_AUTO, KEY_EXPAND, KEY_GROUP, KEY_HIDE_IF)) {
                continue;
            }
            if (KEY_CELL_TYPE.equals(key)) {
                Object ct = entry.getValue();
                Object inline = ct instanceof Map ? ((Map<?, ?>) ct).get(KEY_INLINE_STRINGS) : null;
                if (inline instanceof Collection && !((Collection<?>) inline).isEmpty()) {
                    return true;
                }
                continue;
            }
            // 样式、公式（f）、合并起始格的 mc 等
            return true;
        }
        return false;
    }

    /**
     * 是否合并区域的起始格：mc 带 rs（被覆盖的格子只有 r、c）
     */
    private static boolean isMergeStart(JSONObject value) {
        Object mc = value.get(KEY_MERGE_CELL);
        return mc instanceof Map && ((Map<?, ?>) mc).get(KEY_ROW_SPAN) != null;
    }

    /**
     * 解析 #{数据集编码.字段}：取第一个 "#{" 与第一个 "}" 之间的内容，按第一个 "." 切成数据集编码与字段（上游跟进 UP-05）
     *
     * 与源的差异：源按全部 "." 切分、字段只取第二段，SQL 列标签本身带点号（未起别名的 t.name、FROM_UNIXTIME(t.c/1000) 等）时取不到值；
     * 数据集编码同源取第一个点号之前的部分，之后整段都是字段名；不带点号的字段与源相同
     *
     * @return 数据集编码与字段；不合法或数据集编码不被允许时为 null
     */
    private DataRef parseRef(String text) {
        // 1. 取 #{ 与 } 之间的内容
        if (text == null || !text.contains(PLACEHOLDER_START) || !text.contains(PLACEHOLDER_END)) {
            return null;
        }
        int start = text.indexOf(PLACEHOLDER_START) + PLACEHOLDER_START.length();
        int end = text.indexOf(PLACEHOLDER_END);
        if (start >= end) {
            return null;
        }
        // 2. 按第一个 . 切成数据集编码、字段，任一为空视为不合法
        String substring = text.substring(start, end);
        int dot = substring.indexOf('.');
        if (dot < 0) {
            return null;
        }
        String setCode = substring.substring(0, dot);
        String fieldLabel = substring.substring(dot + 1);
        if (StrUtil.isBlank(setCode) || StrUtil.isBlank(fieldLabel)) {
            return null;
        }
        // 3. 数据集编码不在允许范围（匿名分享时只允许 set_codes 里登记过的）
        if (setCodeFilter != null && !setCodeFilter.test(setCode)) {
            return null;
        }
        return new DataRef(setCode, fieldLabel);
    }

    /**
     * 取数据集的数据行，同一个数据集一次展开只取一次
     */
    private List<JSONObject> getDataRows(String setCode) {
        if (!setMap.containsKey(setCode)) {
            setMap.put(setCode, dataSetService.getDataSetDataPage(setCode, getContextData(setCode)));
        }
        PageResult<JSONObject> data = setMap.get(setCode);
        return data == null ? null : data.getList();
    }

    /**
     * 本数据集的查询参数；没有传查询参数时返回 null
     */
    private Map<String, Object> getContextData(String setCode) {
        if (setParam == null) {
            return null;
        }
        Map<String, Object> map = new HashMap<>();
        if (setParam.get(setCode) instanceof Map) {
            map.putAll(setParam.getJSONObject(setCode));
        }
        return map;
    }

    /**
     * 是否空白，同源 commons-lang3 StringUtils.isBlank：null、空串，或全部字符满足 Character.isWhitespace。
     * 与 hutool StrUtil.isBlank 不同，NBSP（U+00A0）、零宽不换行空格（U+FEFF）等不算空白
     */
    static boolean isBlank(String text) {
        return text == null || text.chars().allMatch(ch -> Character.isWhitespace((char) ch));
    }

    /**
     * 读取整数，对象为空或没有该键时返回默认值
     */
    private static int getInt(JSONObject object, String key, int defaultValue) {
        return object == null ? defaultValue : ObjUtil.defaultIfNull(object.getInteger(key), defaultValue);
    }

    /**
     * 占位符 #{数据集编码.字段} 的解析结果
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class DataRef {

        /**
         * 数据集编码
         */
        private final String setCode;
        /**
         * 字段名
         */
        private final String fieldLabel;

        /**
         * @return 还原出的占位符，用来在单元格原文里替换
         */
        private String placeholder() {
            return PLACEHOLDER_START + setCode + "." + fieldLabel + PLACEHOLDER_END;
        }

    }

}
