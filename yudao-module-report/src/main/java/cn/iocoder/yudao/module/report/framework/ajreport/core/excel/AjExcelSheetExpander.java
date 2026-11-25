package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import java.util.*;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_DATA_TOO_LARGE;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.excel.AjLuckysheetConstants.*;

/**
 * Excel 报表的数据集展开器：把工作簿 JSON（Luckysheet 格式）里的 {@code #{数据集编码.字段}} 占位单元格，
 * 按数据集的数据行向下展开，并处理合并单元格与自动扩展（auto）。移植自 AJ-Report ReportExcelServiceImpl 的
 * analysisReportData、analysisSheetCellData、analysisCellData、handleDynamicCellObject、handleStaticCellObject 等方法
 *
 * 一个实例只用于一次展开（内部缓存本次取到的数据集）。算法与源保持一致：
 * 1. 只处理 celldata（二维的 data 丢弃）；config.merge 清空后由展开过程重建；空白单元格（v.v 为空）不输出
 * 2. 单元格按 celldata 里的顺序处理，同一列上已经向下扩展的行数累计在 colAddCntMap 里，后面的单元格整体下移
 * 3. 动态单元格：每行数据一个新单元格；有合并时每行占 rs 行，列的扩展行数记为 cnt + rs * 行数 - 1（同源）
 * 4. 静态扩展单元格（auto=1）：行数 = 右侧相邻单元格的扩展行数之和，大于 1 时变为向下合并的单元格
 * 5. 数据集为空（0 行）时，该动态单元格消失，下方单元格不下移
 *
 * 与源的差异（只在源会抛 NPE 或存在越权风险的位置）：
 * 1. 占位符不合法（如 {@code #{abc}}）或数据集编码不被允许时，按静态单元格原样输出，不报错、不取数  TODO @AI：是不是要对齐噢？
 *    CANCEL：不对齐。源在占位符不合法时抛 NPE，整张报表打不开；「不被允许」是匿名分享只取 set_codes 里登记过的数据集，对齐就会越权取数
 * 2. 缺少 config、config.merge 时自动创建；缺少行号、列号的单元格丢弃 TODO @AI：是不是要对齐噢？
 *    CANCEL：不对齐。源在这两种情况下抛 NPE；新建的空工作表就没有 merge，对齐后这类报表无法预览
 * 3. 展开后的单元格总数超过上限时抛出 AJ_EXCEL_DATA_TOO_LARGE  TODO @AI：是不是要对齐噢？
 *    DONE：管理后台已对齐（不限制，同源）；只有匿名分享传入上限，保留对公开链接的资源保护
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
     * 本次展开输出的单元格数上限，超过时抛 AJ_EXCEL_DATA_TOO_LARGE；小于等于 0 表示不限制（同源）
     */
    private final int maxCells;

    /**
     * 本次展开取到的数据集数据，key 为数据集编码
     */
    private final Map<String, PageResult<JSONObject>> setMap = new LinkedHashMap<>();
    /**
     * 已输出的单元格数，跨工作表累计，与 {@link #maxCells} 比较
     */
    private long cellCount;

    /**
     * 展开全部工作表（原地修改）
     *
     * @param sheets 工作簿 JSON 的工作表数组
     */
    public void expand(List<JSONObject> sheets) {
        if (sheets == null) {
            return;
        }
        for (JSONObject sheet : sheets) {
            expandSheet(sheet);
        }
    }

    /**
     * @return 本次用到的各数据集的数据行数之和
     */
    public long getTotal() {
        return setMap.values().stream().filter(Objects::nonNull).mapToLong(data -> CollUtil.size(data.getList())).sum();
    }

    // ========== 单个工作表 ==========

    /**
     * 展开一个工作表：按 celldata 的顺序逐个展开单元格，重建 celldata 与 config.merge
     */
    @SuppressWarnings("unchecked")
    private void expandSheet(JSONObject sheet) {
        // 1.1 清空 data 值，以 celldata 为准
        sheet.remove(KEY_DATA);
        if (!(sheet.get(KEY_CELL_DATA) instanceof List)) {
            return;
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

        // 2. 清除原有的数据：celldata 换成新数组；config、config.merge 缺少时创建，已有的合并信息清空后由展开过程重建
        JSONArray output = new JSONArray();
        sheet.put(KEY_CELL_DATA, output);
        JSONObject config = sheet.getJSONObject(KEY_CONFIG);
        if (config == null) {
            config = new JSONObject();
            sheet.put(KEY_CONFIG, config);
        }
        JSONObject merge = config.getJSONObject(KEY_MERGE);
        if (merge == null) {
            merge = new JSONObject();
            config.put(KEY_MERGE, merge);
        } else {
            merge.clear();
        }

        // 3. 逐个展开单元格；缺少行号、列号的单元格丢弃
        Map<Integer, Integer> colAddCntMap = new HashMap<>(); // 每一列已经动态扩展的行数
        for (JSONObject cellObj : cellData) {
            if (cellObj.getInteger(KEY_ROW) == null || cellObj.getInteger(KEY_COLUMN) == null) {
                continue;
            }
            expandCell(cellObj, cellObj.toJSONString(), colAddCntMap, merge, output, cellDataMap);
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
        // 1. 取数据集的数据行，校验单元格数上限
        List<JSONObject> rows = getDataRows(ref.setCode);
        if (rows == null) {
            return;
        }
        checkCellCount(rows.size());

        // 2. 每行数据一个新单元格：占位符替换成字段值，空值替换成空串
        String placeholder = ref.placeholder();
        for (int j = 0; j < rows.size(); j++) {
            String fieldValue = rows.get(j) == null ? null : rows.get(j).getString(ref.fieldLabel);
            if (StrUtil.isBlank(fieldValue)) {
                fieldValue = "";
            }
            String replace = text.replace(placeholder, fieldValue);
            // 转字符串再解析，实现深拷贝
            JSONObject addCell = JSON.parseObject(cellStr);
            addCell.put(KEY_ROW, cnt + r + j);
            addCell.put(KEY_COLUMN, c);
            addCell.getJSONObject(KEY_VALUE).put(KEY_VALUE, replace);
            addCell.getJSONObject(KEY_VALUE).put(KEY_DISPLAY, replace);
            // 3. 记录此列扩展的行数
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
            cellCount++;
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
        checkCellCount(1);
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
                break;
        }
        output.add(addCell);
        cellCount++;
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
                    // 动态单元格占数据集的行数，至少 1 行
                    List<JSONObject> rows = getDynamicDataList(rightCell.getJSONObject(KEY_VALUE).getString(KEY_VALUE));
                    if (rows != null && rows.size() > 1) {
                        sumRows += rows.size();
                    } else {
                        sumRows++;
                    }
                    break;
            }
        }
        return sumRows;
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

    // ========== 单元格类型、占位符、取数 ==========

    /**
     * 判断单元格类型，同源：
     * 1. 没有值对象或 v.v 为空：空白
     * 2. 文本里有 #{ 和 }：动态（有 mc 时为动态合并）
     * 3. auto 为 1（设计器勾选了自动扩展）：静态扩展（有 mc 时为静态合并扩展）
     * 4. 其他：静态（有 mc 时为静态合并）
     */
    AjExcelCellTypeEnum getCellType(JSONObject cellObject) {
        JSONObject value = cellObject.get(KEY_VALUE) instanceof Map ? cellObject.getJSONObject(KEY_VALUE) : null;
        if (value == null || !value.containsKey(KEY_VALUE) || StrUtil.isBlank(value.getString(KEY_VALUE))) {
            return AjExcelCellTypeEnum.BLANK;
        }
        String text = value.getString(KEY_VALUE);
        boolean auto = FLAG_TRUE.equals(value.getString(KEY_AUTO));
        boolean merged = value.get(KEY_MERGE_CELL) instanceof Map;
        if (text.contains(PLACEHOLDER_START) && text.contains(PLACEHOLDER_END)) {
            return merged ? AjExcelCellTypeEnum.DYNAMIC_MERGE : AjExcelCellTypeEnum.DYNAMIC;
        }
        if (auto) {
            return merged ? AjExcelCellTypeEnum.STATIC_MERGE_AUTO : AjExcelCellTypeEnum.STATIC_AUTO;
        }
        return merged ? AjExcelCellTypeEnum.STATIC_MERGE : AjExcelCellTypeEnum.STATIC;
    }

    /**
     * 解析 #{数据集编码.字段}：取第一个 "#{" 与第一个 "}" 之间的内容，按 "." 切分，同源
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
        // 2. 按 . 切成数据集编码、字段，任一为空视为不合法
        String substring = text.substring(start, end);
        if (!substring.contains(".")) {
            return null;
        }
        String[] split = substring.split("\\.");
        if (split.length < 2 || StrUtil.isBlank(split[0]) || StrUtil.isBlank(split[1])) {
            return null;
        }
        // 3. 数据集编码不在允许范围（匿名分享时只允许 set_codes 里登记过的）
        if (setCodeFilter != null && !setCodeFilter.test(split[0])) {
            return null;
        }
        return new DataRef(split[0], split[1]);
    }

    private List<JSONObject> getDynamicDataList(String text) {
        DataRef ref = parseRef(text);
        return ref == null ? null : getDataRows(ref.setCode);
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
     * 校验再输出 adding 个单元格后不超过上限，超过抛 AJ_EXCEL_DATA_TOO_LARGE；没有上限时不校验
     */
    private void checkCellCount(int adding) {
        if (maxCells > 0 && cellCount + adding > maxCells) {
            throw exception(AJ_EXCEL_DATA_TOO_LARGE, maxCells);
        }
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
