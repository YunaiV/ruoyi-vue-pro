package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SET_PAGE_INVALID;

/**
 * AJ-Report 数据集的取数请求：数据集已完成参数预处理（示例值、前置处理、参数校验、登录用户变量），交给 {@link AjDataSourceExecutor} 执行
 *
 * 分页参数 pageNo、pageSize 在 {@link #params} 里，由各执行器按自己的规则处理：
 * 关系型先判断方言是否支持分页、再解析；MongoDB、Redis 直接解析；HTTP 不解析，只判断是否带了分页参数
 *
 * @author 芋道源码
 */
@Data
public class AjDataSourceQuery {

    /**
     * 分页参数名：页码
     */
    public static final String PAGE_NO = "pageNo";
    /**
     * 分页参数名：每页条数
     */
    public static final String PAGE_SIZE = "pageSize";

    /**
     * 分页参数的合法取值：整数，允许 .0 结尾（前端数字转字符串）
     */
    private static final Pattern PAGE_VALUE_PATTERN = Pattern.compile("[0-9]{1,12}(?:\\.0+)?");

    /**
     * 查询内容，含 ${参数}：关系型为 SQL；HTTP、Elasticsearch SQL 为请求体；MongoDB、Redis 为查询配置 JSON
     */
    private String query;
    /**
     * 查询参数：校验脚本的替换值已写入；关系型还含登录用户变量
     */
    private Map<String, Object> params;
    /**
     * 校验脚本执行前的查询参数：关系型 SQL 片段里的占位符使用，其它类型不使用
     */
    private Map<String, Object> rawParams;
    /**
     * SQL 片段参数的参数名：关系型使用，其它类型不使用
     */
    private Set<String> fragmentNames;
    /**
     * 由服务端写入、不能作为 SQL 片段的参数名（登录用户变量）：关系型使用，其它类型不使用
     */
    private Set<String> serverParamNames;
    /**
     * 结果集的列名（输出）：测试预览时由调用方传入空列表，关系型执行器按数据行查询的结果集元数据（getColumnLabel）依次写入，
     * 查询 0 行时也有（上游跟进 UP-35）；为 null 时不写入。其它类型不使用
     */
    private List<String> columns;

    /**
     * 是否带分页参数：pageNo、pageSize 同时存在
     */
    public boolean containsPage() {
        return params != null && params.containsKey(PAGE_NO) && params.containsKey(PAGE_SIZE);
    }

    /**
     * 解析分页参数：没有分页参数时为 null；页码、条数须是正整数，条数不能超过 max-rows（配置时）
     *
     * @param maxRows 单次查询的最大行数，yudao.report.ajreport.sql.max-rows；不大于 0 时不限制
     * @return 分页参数
     */
    // TODO @AI：链式调用；DONE：项目 lombok.config 开了 lombok.accessors.chain，PageParam 的 setter 可链式，同 AiDramaTaskServiceImpl
    // TODO @AI：方法内注释；DONE：已按「判断是否分页、解析、校验上限、构建」补充
    public PageParam buildPageParam(int maxRows) {
        // 1. pageNo、pageSize 没有同时传时不分页，按 max-rows 返回全部
        if (!containsPage()) {
            return null;
        }
        // 2. 解析页码、条数：须是正整数
        int pageNo = parsePageValue(params.get(PAGE_NO), PAGE_NO);
        int pageSize = parsePageValue(params.get(PAGE_SIZE), PAGE_SIZE);
        // 3. 条数不能超过 max-rows，避免借分页绕过单次查询的行数上限
        if (maxRows > 0 && pageSize > maxRows) {
            throw exception(AJ_DATA_SET_PAGE_INVALID, PAGE_SIZE + " 不能超过 " + maxRows);
        }
        // 4. 构建分页参数：不经过 PageParam 的 @Max(200) 校验，上限只以 max-rows 为准
        return new PageParam().setPageNo(pageNo).setPageSize(pageSize);
    }

    /**
     * 分页参数必须是正整数
     */
    private static int parsePageValue(Object value, String name) {
        String text = value == null ? "" : value.toString().trim();
        // 只认十进制整数（允许 5.0 这样值为整数的写法，JSON 数字可能被解析成 Double）；不认指数、符号、十六进制
        if (PAGE_VALUE_PATTERN.matcher(text).matches()) {
            BigDecimal number = new BigDecimal(text);
            if (number.signum() > 0 && number.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0) {
                return number.intValueExact();
            }
        }
        throw exception(AJ_DATA_SET_PAGE_INVALID, name + " 必须是正整数");
    }

}
