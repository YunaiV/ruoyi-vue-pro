package cn.iocoder.yudao.module.report.framework.ajreport.core.excel;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.*;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_EXCEL_DATA_TOO_LARGE;

// TODO @AI：使用 hutool 可以简化么？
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
 * 2. 缺少 config、config.merge 时自动创建；缺少行号、列号的单元格丢弃 TODO @AI：是不是要对齐噢？
 * 3. 展开后的单元格总数超过上限时抛出 AJ_EXCEL_DATA_TOO_LARGE  TODO @AI：是不是要对齐噢？
 *
 * @author 芋道源码
 */
public class AjExcelSheetExpander {

    private static final String PLACEHOLDER_START = "#{";

    private final AjDataSetService dataSetService;

    /**
     * 查询参数，形如 {数据集编码: {参数名: 值}}；为 null 表示没有传查询参数
     */
    private final JSONObject setParam;
    /**
     * 允许取数的数据集编码；为 null 表示不限制
     */
    private final Predicate<String> setCodeFilter;
    // TODO @AI：变量注释
    private final int maxCells;

    /**
     * 本次展开取到的数据集数据，key 为数据集编码
     */
    private final Map<String, PageResult<JSONObject>> setMap = new LinkedHashMap<>();
    // TODO @AI：变量注释
    private long cellCount;

    // TODO @AI：lombok 简化？
    public AjExcelSheetExpander(AjDataSetService dataSetService, JSONObject setParam,
                                Predicate<String> setCodeFilter, int maxCells) {
        this.dataSetService = dataSetService;
        this.setParam = setParam;
        this.setCodeFilter = setCodeFilter;
        this.maxCells = maxCells;
    }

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
    // TODO @AI：CollectionUtils 简化？
    public long getTotal() {
        long total = 0;
        for (PageResult<JSONObject> data : setMap.values()) {
            if (data != null && data.getList() != null) {
                total += data.getList().size();
            }
        }
        return total;
    }

    // ========== 单个工作表 ==========

    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    @SuppressWarnings("unchecked")
    private void expandSheet(JSONObject sheet) {
        // 清空 data 值，以 celldata 为准
        sheet.remove("data");
        if (!(sheet.get("celldata") instanceof List)) {
            return;
        }
        List<JSONObject> cellData = new ArrayList<>();
        for (Object item : (List<?>) sheet.get("celldata")) {
            if (item instanceof JSONObject) {
                cellData.add((JSONObject) item);
            } else if (item instanceof Map) {
                cellData.add(new JSONObject((Map<String, Object>) item));
            }
        }
        // 位置 -> 单元格，方便按行列取单元格
        Map<String, JSONObject> cellDataMap = new HashMap<>();
        for (JSONObject cell : cellData) {
            cellDataMap.put(cell.getString("r") + "," + cell.getString("c"), cell);
        }
        // 清除原有的数据
        JSONArray output = new JSONArray();
        sheet.put("celldata", output);
        JSONObject config = sheet.getJSONObject("config");
        if (config == null) {
            config = new JSONObject();
            sheet.put("config", config);
        }
        JSONObject merge = config.getJSONObject("merge");
        if (merge == null) {
            merge = new JSONObject();
            config.put("merge", merge);
        } else {
            merge.clear();
        }
        // 每一列已经动态扩展的行数
        Map<Integer, Integer> colAddCntMap = new HashMap<>();
        for (JSONObject cellObj : cellData) {
            if (cellObj.getInteger("r") == null || cellObj.getInteger("c") == null) {
                continue;
            }
            expandCell(cellObj, cellObj.toJSONString(), colAddCntMap, merge, output, cellDataMap);
        }
    }

    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private void expandCell(JSONObject cellObj, String cellStr, Map<Integer, Integer> colAddCntMap, JSONObject merge,
                            JSONArray output, Map<String, JSONObject> cellDataMap) {
        int r = cellObj.getInteger("r");
        int c = cellObj.getInteger("c");
        // 此列已经动态增加的行数，默认 0 行
        int cnt = colAddCntMap.getOrDefault(c, 0);
        AjExcelCellType cellType = getCellType(cellObj);
        switch (cellType) {
            case BLANK:
                // 空白单元格不处理
                break;
            case DYNAMIC_MERGE:
            case DYNAMIC:
                DataRef ref = parseRef(cellObj.getJSONObject("v").getString("v"));
                if (ref == null) {
                    // 占位符不合法或数据集不被允许：按静态单元格输出
                    AjExcelCellType staticType = cellType == AjExcelCellType.DYNAMIC_MERGE
                            ? AjExcelCellType.STATIC_MERGE : AjExcelCellType.STATIC;
                    handleStaticCell(cellStr, cnt, r, c, cellDataMap, merge, colAddCntMap, staticType, output);
                } else {
                    handleDynamicCell(ref, cellObj.getJSONObject("v").getString("v"), cellStr, cnt, r, c, merge,
                            colAddCntMap, output);
                }
                break;
            default:
                handleStaticCell(cellStr, cnt, r, c, cellDataMap, merge, colAddCntMap, cellType, output);
                break;
        }
    }

    // ========== 动态单元格 ==========

    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private void handleDynamicCell(DataRef ref, String v, String cellStr, int cnt, int r, int c, JSONObject merge,
                                   Map<Integer, Integer> colAddCntMap, JSONArray output) {
        List<JSONObject> rows = getDataRows(ref.setCode);
        if (rows == null) {
            return;
        }
        checkCellCount(rows.size());
        String placeholder = ref.placeholder();
        for (int j = 0; j < rows.size(); j++) {
            String fieldValue = rows.get(j) == null ? null : rows.get(j).getString(ref.fieldLabel);
            if (StrUtil.isBlank(fieldValue)) {
                fieldValue = "";
            }
            String replace = v.replace(placeholder, fieldValue);
            // 转字符串再解析，实现深拷贝
            JSONObject addCell = JSON.parseObject(cellStr);
            addCell.put("r", cnt + r + j);
            addCell.put("c", c);
            addCell.getJSONObject("v").put("v", replace);
            addCell.getJSONObject("v").put("m", replace);
            JSONObject cellMc = addCell.getJSONObject("v").getJSONObject("mc");
            if (cellMc != null) {
                // 合并单元格：每行数据占 rs 行
                int rs = getInt(cellMc, "rs", 1);
                cellMc.put("r", cnt + r + rs * j);
                cellMc.put("c", c);
                addCell.put("r", cnt + r + rs * j);
                merge.put(cellMc.getString("r") + "_" + cellMc.getString("c"), cellMc);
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

    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private void handleStaticCell(String cellStr, int cnt, int r, int c, Map<String, JSONObject> cellDataMap,
                                  JSONObject merge, Map<Integer, Integer> colAddCntMap, AjExcelCellType cellType,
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
                    mc.put("rs", rows);
                    mc.put("cs", 1);
                    mc.put("r", addCell.getIntValue("r"));
                    mc.put("c", addCell.getIntValue("c"));
                    addCell.getJSONObject("v").put("mc", mc);
                    merge.put(mc.getInteger("r") + "_" + mc.getString("c"), mc);
                    colAddCntMap.put(c, cnt + rows - 1);
                }
                break;
            }
            case STATIC_MERGE_AUTO: {
                int rows = getRightDynamicCellRows(addCell, cellDataMap, 0, cellType);
                initCellPosition(addCell, cnt, merge);
                if (rows > 0) {
                    // 修改 mc 里的 rs
                    JSONObject cellMc = addCell.getJSONObject("v").getJSONObject("mc");
                    int addCnt = getInt(cellMc, "rs", 1);
                    cellMc.put("rs", rows);
                    merge.put(cellMc.getInteger("r") + "_" + cellMc.getString("c"), cellMc);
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
    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private void initCellPosition(JSONObject addCell, int cnt, JSONObject merge) {
        addCell.put("r", cnt + addCell.getInteger("r"));
        JSONObject mc = addCell.getJSONObject("v").getJSONObject("mc");
        if (mc != null) {
            mc.put("r", addCell.getInteger("r"));
            merge.put(mc.getInteger("r") + "_" + mc.getString("c"), mc);
        }
    }

    /**
     * 获取静态扩展单元格右侧相邻单元格的扩展行数之和，用来设置当前单元格实际合并的行数
     */
    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private int getRightDynamicCellRows(JSONObject addCell, Map<String, JSONObject> cellDataMap, int sumRows,
                                        AjExcelCellType cellType) {
        for (JSONObject rightCell : getRightCells(addCell, cellDataMap, cellType)) {
            AjExcelCellType rightType = getCellType(rightCell);
            switch (rightType) {
                case STATIC_AUTO:
                case STATIC_MERGE_AUTO:
                    // 右侧也是静态扩展单元格：递归
                    sumRows = getRightDynamicCellRows(rightCell, cellDataMap, sumRows, rightType);
                    break;
                case BLANK:
                case STATIC:
                    sumRows++;
                    break;
                case STATIC_MERGE:
                    sumRows += getInt(rightCell.getJSONObject("v").getJSONObject("mc"), "rs", 1);
                    break;
                default:
                    List<JSONObject> rows = getDynamicDataList(rightCell.getJSONObject("v").getString("v"));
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
    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private List<JSONObject> getRightCells(JSONObject addCell, Map<String, JSONObject> cellDataMap,
                                           AjExcelCellType cellType) {
        int cellR = addCell.getInteger("r");
        int cellC = addCell.getInteger("c");
        int rs = 0;
        int cs = 0;
        if (cellType == AjExcelCellType.STATIC_AUTO) {
            rs = 1;
            cs = 1;
        } else if (cellType == AjExcelCellType.STATIC_MERGE_AUTO) {
            JSONObject mc = addCell.getJSONObject("v").getJSONObject("mc");
            rs = getInt(mc, "rs", 1);
            cs = getInt(mc, "cs", 1);
        }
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
     * 判断单元格类型，同源
     */
    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    // TODO @AI：1 是啥。。。
    AjExcelCellType getCellType(JSONObject cellObject) {
        JSONObject v1 = cellObject.get("v") instanceof Map ? cellObject.getJSONObject("v") : null;
        if (v1 == null || !v1.containsKey("v") || StrUtil.isBlank(v1.getString("v"))) {
            return AjExcelCellType.BLANK;
        }
        String text = v1.getString("v");
        String auto = v1.getString("auto");
        JSONObject mc = v1.get("mc") instanceof Map ? v1.getJSONObject("mc") : null;
        if (text.contains(PLACEHOLDER_START) && text.contains("}")) {
            return mc != null ? AjExcelCellType.DYNAMIC_MERGE : AjExcelCellType.DYNAMIC;
        }
        if (mc != null && "1".equals(auto)) {
            return AjExcelCellType.STATIC_MERGE_AUTO;
        }
        if ("1".equals(auto)) {
            return AjExcelCellType.STATIC_AUTO;
        }
        return mc != null ? AjExcelCellType.STATIC_MERGE : AjExcelCellType.STATIC;
    }

    /**
     * 解析 #{数据集编码.字段}：取第一个 "#{" 与第一个 "}" 之间的内容，按 "." 切分，同源
     *
     * @return 数据集编码与字段；不合法或数据集编码不被允许时为 null
     */
    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private DataRef parseRef(String v) {
        if (v == null || !v.contains(PLACEHOLDER_START) || !v.contains("}")) {
            return null;
        }
        int start = v.indexOf(PLACEHOLDER_START) + 2;
        int end = v.indexOf("}");
        if (start >= end) {
            return null;
        }
        String substring = v.substring(start, end);
        if (!substring.contains(".")) {
            return null;
        }
        String[] split = substring.split("\\.");
        if (split.length < 2 || StrUtil.isBlank(split[0]) || StrUtil.isBlank(split[1])) {
            return null;
        }
        if (setCodeFilter != null && !setCodeFilter.test(split[0])) {
            return null;
        }
        return new DataRef(split[0], split[1]);
    }

    private List<JSONObject> getDynamicDataList(String v) {
        DataRef ref = parseRef(v);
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

    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private void checkCellCount(int adding) {
        if (cellCount + adding > maxCells) {
            throw exception(AJ_EXCEL_DATA_TOO_LARGE, maxCells);
        }
    }

    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    // TODO @AI：hutool 的方法，可以简化一些么？
    private static int getInt(JSONObject object, String key, int defaultValue) {
        Integer value = object == null ? null : object.getInteger(key);
        return value != null ? value : defaultValue;
    }

    // TODO @AI：方法内注释？方法注释
    // TODO @AI：可以使用 jsonutils 替代掉一些么？
    // TODO @AI：一些 key 要不要枚举噢？
    // TODO @AI：JSONObject 可能是个对象？
    private static final class DataRef {

        private final String setCode;
        private final String fieldLabel;

        private DataRef(String setCode, String fieldLabel) {
            this.setCode = setCode;
            this.fieldLabel = fieldLabel;
        }

        private String placeholder() {
            return PLACEHOLDER_START + setCode + "." + fieldLabel + "}";
        }

    }

}
