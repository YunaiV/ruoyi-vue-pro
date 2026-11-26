package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import com.alibaba.druid.DbType;
import com.alibaba.druid.sql.SQLUtils;
import com.alibaba.druid.sql.ast.SQLExpr;
import com.alibaba.druid.sql.ast.SQLName;
import com.alibaba.druid.sql.ast.SQLOrderBy;
import com.alibaba.druid.sql.ast.SQLOrderingSpecification;
import com.alibaba.druid.sql.ast.SQLStatement;
import com.alibaba.druid.sql.ast.expr.SQLAllColumnExpr;
import com.alibaba.druid.sql.ast.expr.SQLIdentifierExpr;
import com.alibaba.druid.sql.ast.expr.SQLIntegerExpr;
import com.alibaba.druid.sql.ast.expr.SQLPropertyExpr;
import com.alibaba.druid.sql.ast.statement.SQLExprTableSource;
import com.alibaba.druid.sql.ast.statement.SQLJoinTableSource;
import com.alibaba.druid.sql.ast.statement.SQLSelect;
import com.alibaba.druid.sql.ast.statement.SQLSelectItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectOrderByItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectQuery;
import com.alibaba.druid.sql.ast.statement.SQLSelectQueryBlock;
import com.alibaba.druid.sql.ast.statement.SQLSelectStatement;
import com.alibaba.druid.sql.ast.statement.SQLTableSource;
import com.alibaba.druid.sql.ast.statement.SQLUnionQuery;
import com.alibaba.druid.sql.dialect.sqlserver.ast.SQLServerSelectQueryBlock;
import com.alibaba.druid.sql.parser.Lexer;
import com.alibaba.druid.sql.parser.SQLParserUtils;
import com.alibaba.druid.sql.parser.Token;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/**
 * SQL Server 分页（上游 !97）对绑定好的 SQL 的结构判断：用 Druid 按 SQL Server 方言解析（同 WallFilter 的解析器），
 * 只读 AST 和词法位置，不用它重新生成 SQL。改写只在原文上删掉末尾分号、在 CTE 与主查询之间切开，
 * 其余字节（含注释）与 ? 的个数、顺序不变，绑定值照旧
 *
 * 1. 只处理 Druid 能解析成单条 SELECT 的 SQL（含 UNION、CTE）；解析不了、多条语句或不是 SELECT 时 {@link #parse} 返回 null，
 *    由调用方按原 SQL 分页，交给 WallFilter、数据库报错（WallFilter 同样拒绝 Druid 解析不了的 SQL）
 * 2. 顶层 ORDER BY：AST 里最外层查询（含 UNION）的排序；子查询、开窗函数、字符串、注释、标识符里的不算
 * 3. 末尾分号：已确认是单条语句时，最后一个 token 是分号就去掉这一个字符，之后的注释保留
 * 4. CTE：WITH 子句之后第一个括号外的 SELECT 是主查询的开头；主查询以括号开头时不拆，返回 null
 * 5. 已限定行数：主查询顶层的 TOP（含 TOP (?)、PERCENT），或已自带的 OFFSET FETCH（含 UNION 的）。SQL Server 不允许 TOP 与 OFFSET
 *    在同一层（错误 10741），也不能再追加一个 OFFSET，由调用方包一层派生表分页；外层的排序由顶层 ORDER BY 换成结果里的列，
 *    见 {@link #outerOrderBy}。UNION 分支里的 TOP 不算（分支是各自的查询）；TOP … WITH TIES 等 Druid 解析不了的写法同 1
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public class AjSqlServerPageSql {

    /**
     * SELECT 关键字的长度：词法器的 {@link Lexer#pos()} 是 token 的结束位置
     */
    private static final int SELECT_LENGTH = "select".length();

    /**
     * CTE 的 WITH 子句，到主查询的 SELECT 之前（含其间的空白、注释）；没有 CTE 时为空串
     */
    private final String with;
    /**
     * 主查询：WITH 子句之后的部分，已去掉末尾分号
     */
    private final String query;
    /**
     * 是否有顶层 ORDER BY
     */
    private final boolean ordered;
    /**
     * 是否已限定行数：顶层 TOP，或已自带 OFFSET FETCH
     */
    private final boolean limited;
    /**
     * 已限定行数时，外层派生表的排序（ORDER BY 之后的部分）：顶层 ORDER BY 的每一项换成结果里的列，方向不变——
     * 序号原样（外层 SELECT * 的列顺序相同），其余按结果的列名加方括号；
     * 有换不成结果列的项（不在结果里的表达式、COLLATE 等）时为 null。没有限定行数时为 null
     */
    private final String outerOrderBy;

    /**
     * 解析
     *
     * @param sql 绑定好的 SQL，参数已是 ?
     * @return 结构；不是 Druid 能解析的单条 SELECT 时为 null
     */
    public static AjSqlServerPageSql parse(String sql) {
        // 1. 解析成 AST：单条 SELECT
        SQLStatement statement;
        try {
            statement = SQLUtils.parseSingleStatement(sql, DbType.sqlserver);
        } catch (RuntimeException ex) { // ParserException 等：语法不支持、多条语句
            return null;
        }
        if (!(statement instanceof SQLSelectStatement)) {
            return null;
        }
        SQLSelect select = ((SQLSelectStatement) statement).getSelect();
        SQLSelectQuery query = select.getQuery();
        boolean ordered = select.getOrderBy() != null
                || (query instanceof SQLSelectQueryBlock && ((SQLSelectQueryBlock) query).getOrderBy() != null)
                || (query instanceof SQLUnionQuery && ((SQLUnionQuery) query).getOrderBy() != null);
        // 1.2 已限定行数（顶层 TOP、OFFSET FETCH）时，外层派生表的排序
        boolean limited = isLimited(select);
        SQLOrderBy orderBy = select.getOrderBy() != null ? select.getOrderBy()
                : query instanceof SQLSelectQueryBlock ? ((SQLSelectQueryBlock) query).getOrderBy()
                : query instanceof SQLUnionQuery ? ((SQLUnionQuery) query).getOrderBy() : null;
        String outerOrderBy = limited && orderBy != null ? buildOuterOrderBy(orderBy, getFirstBlock(query)) : null;

        // 2. 词法位置：括号、方括号外 WITH 之后的第一个 SELECT；最后一个 token 是否分号（注释不是 token）
        boolean cte = select.getWithSubQuery() != null;
        int queryStart = cte ? -1 : 0;
        int semicolon = -1;
        int depth = 0;
        Lexer lexer = SQLParserUtils.createLexer(sql, DbType.sqlserver);
        for (lexer.nextToken(); lexer.token() != Token.EOF; lexer.nextToken()) {
            Token token = lexer.token();
            semicolon = token == Token.SEMI ? lexer.pos() - 1 : -1;
            if (token == Token.LPAREN || token == Token.LBRACKET) {
                depth++;
            } else if (token == Token.RPAREN || token == Token.RBRACKET) {
                depth--;
            } else if (queryStart < 0 && depth == 0 && token == Token.SELECT) {
                queryStart = lexer.pos() - SELECT_LENGTH;
            }
        }
        // 非 CTE 的主查询即整条 SQL（可有前导空白、注释），AST 已确定；CTE 才校验切分位置是 SELECT
        if (queryStart < 0 || (cte && !sql.regionMatches(true, queryStart, "select", 0, SELECT_LENGTH))) {
            return null;
        }
        String text = semicolon >= 0 && sql.charAt(semicolon) == ';'
                ? sql.substring(0, semicolon) + sql.substring(semicolon + 1) : sql;
        return new AjSqlServerPageSql(text.substring(0, queryStart), text.substring(queryStart), ordered, limited, outerOrderBy);
    }

    /**
     * 是否已限定行数：顶层查询块的 TOP，或主查询（含 UNION）已自带的 OFFSET FETCH
     */
    private static boolean isLimited(SQLSelect select) {
        SQLSelectQuery query = select.getQuery();
        if (select.getLimit() != null || select.getOffset() != null || select.getRowCount() != null) {
            return true;
        }
        if (query instanceof SQLServerSelectQueryBlock && ((SQLServerSelectQueryBlock) query).getTop() != null) {
            return true;
        }
        if (query instanceof SQLSelectQueryBlock) {
            return ((SQLSelectQueryBlock) query).getLimit() != null;
        }
        return query instanceof SQLUnionQuery && ((SQLUnionQuery) query).getLimit() != null;
    }

    /**
     * 第一个查询块：UNION 的结果列名取自第一个分支
     */
    private static SQLSelectQueryBlock getFirstBlock(SQLSelectQuery query) {
        while (query instanceof SQLUnionQuery) {
            query = ((SQLUnionQuery) query).getLeft();
        }
        return query instanceof SQLSelectQueryBlock ? (SQLSelectQueryBlock) query : null;
    }

    /**
     * 外层派生表的排序：顶层 ORDER BY 的每一项换成结果里的列，见 {@link #outerOrderBy}
     *
     * @return 排序；有换不成结果列的项时为 null
     */
    private static String buildOuterOrderBy(SQLOrderBy orderBy, SQLSelectQueryBlock block) {
        if (block == null) {
            return null;
        }
        List<String> items = new ArrayList<>();
        for (SQLSelectOrderByItem item : orderBy.getItems()) {
            if (item.getCollate() != null) {
                return null;
            }
            String column = item.getExpr() instanceof SQLIntegerExpr ? item.getExpr().toString()
                    : findColumn(item.getExpr(), block);
            if (column == null) {
                return null;
            }
            items.add(item.getType() == SQLOrderingSpecification.DESC ? column + " DESC" : column);
        }
        return String.join(", ", items);
    }

    /**
     * 排序项对应的结果列，同 SQL Server 解析 ORDER BY 的先后：
     * 1. 有来源限定（t.列名）时只按来源对应，见 {@link #findQualifiedColumn}，同名的投影别名不抢先
     * 2. 名称与某个选择项的结果列名（别名，或列名）相同：没有来源限定的名称，SQL Server 优先按投影别名解析
     * 3. 与某个选择项的表达式相同，如 ORDER BY qty * price 对应 qty * price AS amount
     * 4. 选择项有 *（含 t.*）时，名称按原样当作结果列名；不存在时由数据库报错
     *
     * @return 方括号括起的列名；找不到时为 null
     */
    private static String findColumn(SQLExpr expr, SQLSelectQueryBlock block) {
        if (expr instanceof SQLPropertyExpr) {
            return findQualifiedColumn((SQLPropertyExpr) expr, block);
        }
        List<SQLSelectItem> selectList = block.getSelectList();
        String name = expr instanceof SQLName && !(expr instanceof SQLAllColumnExpr)
                ? unquote(((SQLName) expr).getSimpleName()) : null;
        // 1. 结果列名
        if (name != null) {
            for (SQLSelectItem item : selectList) {
                String column = getColumnName(item);
                if (name.equalsIgnoreCase(column)) {
                    return quote(column);
                }
            }
        }
        // 2. 表达式
        boolean allColumns = false;
        for (SQLSelectItem item : selectList) {
            String column = getColumnName(item);
            if (column != null && expr.equals(item.getExpr())) {
                return quote(column);
            }
            allColumns |= item.getExpr() instanceof SQLAllColumnExpr
                    || (item.getExpr() instanceof SQLPropertyExpr && "*".equals(((SQLPropertyExpr) item.getExpr()).getName()));
        }
        // 3. *
        return allColumns && name != null ? quote(name) : null;
    }

    /**
     * 有来源限定的排序项（t.列名）对应的结果列：只认确定来自该来源的选择项，按选择项的先后
     * 1. 同一来源、同名的列，如 t.id AS actual_id；同名的投影别名（如 -t.id AS id）不算
     * 2. FROM 只有一个来源、且就是 t 时，没有来源限定的同名列（id、id AS x）
     * 3. t.* 或不带来源的 *：列名按原样当作结果列名；不存在、重名时由数据库报错
     * 其余（如 t.x 没有投影、只有 s.x）不按同名猜测，返回 null
     *
     * @return 方括号括起的列名；找不到时为 null
     */
    private static String findQualifiedColumn(SQLPropertyExpr expr, SQLSelectQueryBlock block) {
        String owner = getOwnerName(expr.getOwner());
        String name = unquote(expr.getName());
        boolean singleSource = isSingleSource(block.getFrom(), owner);
        boolean allColumns = false;
        for (SQLSelectItem item : block.getSelectList()) {
            SQLExpr itemExpr = item.getExpr();
            if (itemExpr instanceof SQLAllColumnExpr) {
                SQLExpr itemOwner = ((SQLAllColumnExpr) itemExpr).getOwner();
                allColumns |= itemOwner == null || owner.equalsIgnoreCase(getOwnerName(itemOwner));
            } else if (itemExpr instanceof SQLPropertyExpr) {
                SQLPropertyExpr property = (SQLPropertyExpr) itemExpr;
                if (owner.equalsIgnoreCase(getOwnerName(property.getOwner())) && name.equalsIgnoreCase(unquote(property.getName()))) {
                    return quote(getColumnName(item));
                }
            } else if (singleSource && itemExpr instanceof SQLIdentifierExpr
                    && name.equalsIgnoreCase(unquote(((SQLIdentifierExpr) itemExpr).getName()))) {
                return quote(getColumnName(item));
            }
        }
        return allColumns ? quote(name) : null;
    }

    /**
     * 来源名：t、[t] 为 t，dbo.t 取最后一段 t
     */
    private static String getOwnerName(SQLExpr owner) {
        return owner instanceof SQLName ? unquote(((SQLName) owner).getSimpleName()) : String.valueOf(owner);
    }

    /**
     * FROM 是否只有一个来源、且别名（没有别名时为表名）是 owner
     */
    private static boolean isSingleSource(SQLTableSource from, String owner) {
        if (from == null || from instanceof SQLJoinTableSource) {
            return false;
        }
        if (from.getAlias() != null) {
            return owner.equalsIgnoreCase(unquote(from.getAlias()));
        }
        return from instanceof SQLExprTableSource && ((SQLExprTableSource) from).getExpr() instanceof SQLName
                && owner.equalsIgnoreCase(unquote(((SQLName) ((SQLExprTableSource) from).getExpr()).getSimpleName()));
    }

    /**
     * 选择项的结果列名：别名，或列名（含 t.列名）；计算表达式没有别名、* 时为 null
     */
    private static String getColumnName(SQLSelectItem item) {
        if (item.getAlias() != null) {
            return unquote(item.getAlias());
        }
        SQLExpr expr = item.getExpr();
        if (!(expr instanceof SQLName) || expr instanceof SQLAllColumnExpr) {
            return null;
        }
        String name = unquote(((SQLName) expr).getSimpleName());
        return "*".equals(name) ? null : name;
    }

    /**
     * 去掉标识符、别名的引号：[a]]b] 为 a]b，"a""b" 为 a"b，'a''b' 为 a'b；没有引号时原样
     */
    private static String unquote(String name) {
        if (name == null || name.length() < 2) {
            return name;
        }
        char first = name.charAt(0);
        char last = name.charAt(name.length() - 1);
        String inner = name.substring(1, name.length() - 1);
        if (first == '[' && last == ']') {
            return inner.replace("]]", "]");
        }
        if ((first == '"' || first == '\'') && last == first) {
            return inner.replace(String.valueOf(first) + first, String.valueOf(first));
        }
        return name;
    }

    /**
     * 方括号括起列名，其中的 ] 写成 ]]
     */
    private static String quote(String column) {
        return "[" + column.replace("]", "]]") + "]";
    }

}
