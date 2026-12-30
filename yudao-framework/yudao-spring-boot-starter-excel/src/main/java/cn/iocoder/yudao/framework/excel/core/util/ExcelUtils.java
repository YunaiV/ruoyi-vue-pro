package cn.iocoder.yudao.framework.excel.core.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.excel.core.annotations.ExcelColumnSelect;
import cn.iocoder.yudao.framework.excel.core.handler.ColumnWidthMatchStyleStrategy;
import cn.iocoder.yudao.framework.excel.core.handler.SelectSheetWriteHandler;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.fesod.sheet.ExcelReader;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.converters.longconverter.LongStringConverter;
import org.apache.fesod.sheet.enums.CellDataTypeEnum;
import org.apache.fesod.sheet.event.SyncReadListener;
import org.apache.fesod.sheet.read.builder.ExcelReaderBuilder;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.apache.fesod.sheet.read.metadata.ReadSheet;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * Excel 工具类
 *
 * @author 芋道源码
 */
public class ExcelUtils {

    /**
     * Long 转 String 的转换器，避免 Long 类型丢失精度
     *
     * 参考 https://t.zsxq.com/a0w1V 帖子：Fesod 写入 xlsx 时，按 supportExcelTypeKey 为 null 查找全局转换器，
     * 所以需要返回 null，否则 registerConverter 的 LongStringConverter 不生效。关联 https://github.com/apache/fesod/issues/648
     */
    private static final Converter<Long> LONG_STRING_CONVERTER = new LongStringConverter() {

        @Override
        public CellDataTypeEnum supportExcelTypeKey() {
            return null;
        }

    };

    /**
     * Excel 单元格的最大字符数
     */
    private static final int CELL_MAX_LENGTH = 32767;
    /**
     * 单元格内容超长截断后追加的提示
     */
    private static final String CELL_TRUNCATED_SUFFIX = "…（内容过长，已截断）";
    /**
     * 会被表格软件当作公式或借以拼出公式的首字符
     */
    private static final String FORMULA_PREFIXES = "=+-@\t\r\n";
    /**
     * Excel 数值的最大有效位数，超出会丢精度
     */
    private static final int NUMBER_MAX_PRECISION = 15;

    /**
     * 将列表以 Excel 响应给前端
     *
     * @param response  响应
     * @param filename  文件名
     * @param sheetName Excel sheet 名
     * @param head      Excel head 头
     * @param data      数据列表哦
     * @param <T>       泛型，保证 head 和 data 类型的一致性
     * @throws IOException 写入失败的情况
     */
    public static <T> void write(HttpServletResponse response, String filename, String sheetName,
                                 Class<T> head, List<T> data) throws IOException {
        // 输出 Excel
        FesodSheet.write(response.getOutputStream(), head)
                .autoCloseStream(false) // 不要自动关闭，交给 Servlet 自己处理
                .registerWriteHandler(new ColumnWidthMatchStyleStrategy()) // 基于 column 长度，自动适配。最大 255 宽度
                .registerWriteHandler(new SelectSheetWriteHandler(head)) // 基于固定 sheet 实现下拉框
                .registerConverter(LONG_STRING_CONVERTER) // 避免 Long 类型丢失精度
                .sheet(sheetName).doWrite(data);
        // 设置 header 和 contentType。写在最后的原因是，避免报错时，响应 contentType 已经被修改了
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(filename));
        response.setContentType("application/vnd.ms-excel;charset=UTF-8");
    }

    /**
     * 将动态表头和数据以 Excel 响应给前端
     *
     * @param response 响应
     * @param filename 文件名
     * @param sheetName Excel sheet 名
     * @param head Excel head 头
     * @param data 数据列表
     * @throws IOException 写入失败的情况
     */
    public static void write(HttpServletResponse response, String filename, String sheetName,
                             List<List<String>> head, List<List<Object>> data) throws IOException {
        // 输出 Excel
        write(response.getOutputStream(), sheetName, head, data);
        // 设置 header 和 contentType。写在最后的原因是，避免报错时，响应 contentType 已经被修改了
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(filename));
        response.setContentType("application/vnd.ms-excel;charset=UTF-8");
    }

    /**
     * 将动态表头和数据以 Excel 写入输出流
     *
     * @param outputStream 输出流，由调用方关闭
     * @param sheetName Excel sheet 名
     * @param head Excel head 头
     * @param data 数据列表
     */
    public static void write(OutputStream outputStream, String sheetName,
                             List<List<String>> head, List<List<Object>> data) {
        FesodSheet.write(outputStream)
                .autoCloseStream(false) // 不要自动关闭，交给调用方自己处理
                .registerWriteHandler(new ColumnWidthMatchStyleStrategy()) // 基于 column 长度，自动适配。最大 255 宽度
                .registerConverter(LONG_STRING_CONVERTER) // 避免 Long 类型丢失精度
                .head(head).sheet(sheetName).doWrite(data);
    }

    @SuppressWarnings("unchecked")
    public static <T> List<T> read(MultipartFile file, Class<T> head) throws IOException {
        if (file == null || file.isEmpty()) {
            return Collections.emptyList();
        }
        // 参考 https://t.zsxq.com/zM77F 帖子，增加 try 处理，兼容 windows 场景
        try (InputStream inputStream = file.getInputStream()) {
            SyncReadListener listener = new SyncReadListener();
            doReadAll(FesodSheet.read(inputStream, head, listener)
                    .autoCloseStream(false)); // 不要自动关闭，交给 Servlet 自己处理
            return (List<T>) listener.getList();
        }
    }

    /**
     * 读取指定数量以内的 Excel 数据，达到上限后停止继续解析。
     *
     * @param file Excel 文件，可为空
     * @param head Excel 表头类型
     * @param maxRowCount 最大读取行数
     * @return Excel 数据
     */
    public static <T> List<T> read(MultipartFile file, Class<T> head, int maxRowCount) throws IOException {
        if (file == null || file.isEmpty()) {
            return Collections.emptyList();
        }
        if (maxRowCount <= 0) {
            throw new IllegalArgumentException("maxRowCount must be greater than 0");
        }
        List<T> rows = new ArrayList<>(Math.min(maxRowCount, 1024));
        try (InputStream inputStream = file.getInputStream()) {
            doReadAll(FesodSheet.read(inputStream, head, new ReadListener<T>() {

                @Override
                public void invoke(T data, AnalysisContext context) {
                    rows.add(data);
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    // 无需处理
                }

                @Override
                public boolean hasNext(AnalysisContext context) {
                    return rows.size() < maxRowCount;
                }

            }).autoCloseStream(false));
        }
        return rows;
    }

    /**
     * 读取全部 sheet，跳过 {@link SelectSheetWriteHandler} 生成的下拉数据源 sheet
     *
     * 参考 https://t.zsxq.com/A5A0i 帖子：导入模板使用 {@link ExcelColumnSelect} 下拉时，
     * 如果一起读取「字典sheet」，下拉选项会被解析成大量全空对象
     *
     * @param builder Excel 读取构建器
     */
    private static void doReadAll(ExcelReaderBuilder builder) {
        try (ExcelReader excelReader = builder.build()) {
            // 只按编号读取：Fesod 按名称匹配时会 trim，「 字典sheet」这类业务 sheet 会再次匹配到「字典sheet」
            List<ReadSheet> sheets = convertList(excelReader.excelExecutor().sheetList(),
                    sheet -> new ReadSheet(sheet.getSheetNo()),
                    sheet -> ObjUtil.notEqual(sheet.getSheetName(), SelectSheetWriteHandler.DICT_SHEET_NAME));
            if (CollUtil.isNotEmpty(sheets)) {
                excelReader.read(sheets);
            }
        }
    }

    /**
     * 读取动态表头 Excel 数据
     *
     * @param file Excel 文件，可为空
     * @return 按列下标存储的行数据
     * @throws IOException 读取失败
     */
    public static List<Map<Integer, String>> read(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return Collections.emptyList();
        }
        // 参考 https://t.zsxq.com/zM77F 帖子，增加 try 处理，兼容 windows 场景
        try (InputStream inputStream = file.getInputStream()) {
            return FesodSheet.read(inputStream)
                    .autoCloseStream(false) // 不要自动关闭，交给 Servlet 自己处理
                    .headRowNumber(1)
                    .sheet()
                    .doReadSync();
        }
    }

    /**
     * 将一行数据转为可安全写入 Excel 的单元格，用于导出来自用户输入的动态数据
     *
     * @param values 原始值
     * @return 转换后的单元格
     */
    public static List<Object> toSafeRow(List<Object> values) {
        return convertList(values, ExcelUtils::toSafeCell);
    }

    /**
     * 将单个值转为可安全写入 Excel 的单元格：文本防公式注入并截断，数值在精度允许时保持数值
     *
     * @param value 原始值
     * @return BigDecimal 或 String；空值返回空串
     */
    public static Object toSafeCell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number) {
            return toSafeNumber((Number) value);
        }
        return toSafeText(value.toString());
    }

    private static Object toSafeNumber(Number value) {
        // 情况一：NaN、Infinity 不是有效的 Excel 数值，转为文本
        if ((value instanceof Double || value instanceof Float) && !Double.isFinite(value.doubleValue())) {
            return toSafeText(value.toString());
        }
        // 情况二：零值归一，避免 0E+20 按指数被误判为超出精度
        BigDecimal number = toBigDecimal(value);
        if (number.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        // 情况三：精度和范围都在 Excel 允许内，保持数值
        if (isExcelNumber(number)) {
            return number;
        }
        // 情况四：超出精度或范围，转为文本；展开后超过单元格上限时使用科学计数法，避免极端指数耗尽内存
        long plainLength = (long) number.precision() + Math.abs((long) number.scale());
        return toSafeText(plainLength > CELL_MAX_LENGTH ? number.toString() : number.toPlainString());
    }

    private static BigDecimal toBigDecimal(Number value) {
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof BigInteger) {
            return new BigDecimal((BigInteger) value);
        }
        return new BigDecimal(value.toString());
    }

    /**
     * 判断非零数值能否以 Excel 数值保存，不丢精度，也不会下溢成 0
     *
     * @param number 非零数值
     * @return 是否可以保存
     */
    private static boolean isExcelNumber(BigDecimal number) {
        // 使用 long 计算，避免极端指数溢出
        BigDecimal stripped = number.stripTrailingZeros();
        long digits = (long) stripped.precision() - Math.min((long) stripped.scale(), 0L);
        if (digits > NUMBER_MAX_PRECISION) {
            return false;
        }
        double doubleValue = number.doubleValue();
        return Double.isFinite(doubleValue) && Math.abs(doubleValue) >= Double.MIN_NORMAL;
    }

    /**
     * 将文本转为可安全写入 Excel 的文本：防公式注入，超长时截断
     *
     * @param text 原始文本
     * @return 转换后的文本；空值返回空串
     */
    public static String toSafeText(String text) {
        if (StrUtil.isEmpty(text)) {
            return "";
        }
        String result = FORMULA_PREFIXES.indexOf(text.charAt(0)) >= 0 ? "'" + text : text;
        if (result.length() <= CELL_MAX_LENGTH) {
            return result;
        }
        int end = CELL_MAX_LENGTH - CELL_TRUNCATED_SUFFIX.length();
        // 不能从代理对中间截断，否则写出的 XML 非法
        if (Character.isHighSurrogate(result.charAt(end - 1))) {
            end--;
        }
        return result.substring(0, end) + CELL_TRUNCATED_SUFFIX;
    }

}
