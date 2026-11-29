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
import com.alibaba.druid.sql.ast.expr.SQLVariantRefExpr;
import com.alibaba.druid.sql.ast.statement.SQLDDLStatement;
import com.alibaba.druid.sql.ast.statement.SQLDeleteStatement;
import com.alibaba.druid.sql.ast.statement.SQLExprTableSource;
import com.alibaba.druid.sql.ast.statement.SQLInsertStatement;
import com.alibaba.druid.sql.ast.statement.SQLJoinTableSource;
import com.alibaba.druid.sql.ast.statement.SQLMergeStatement;
import com.alibaba.druid.sql.ast.statement.SQLSelect;
import com.alibaba.druid.sql.ast.statement.SQLSelectItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectOrderByItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectQuery;
import com.alibaba.druid.sql.ast.statement.SQLSelectQueryBlock;
import com.alibaba.druid.sql.ast.statement.SQLSelectStatement;
import com.alibaba.druid.sql.ast.statement.SQLTableSource;
import com.alibaba.druid.sql.ast.statement.SQLTruncateStatement;
import com.alibaba.druid.sql.ast.statement.SQLUnionQuery;
import com.alibaba.druid.sql.ast.statement.SQLUpdateStatement;
import com.alibaba.druid.sql.dialect.sqlserver.ast.SQLServerSelectQueryBlock;
import com.alibaba.druid.sql.parser.Lexer;
import com.alibaba.druid.sql.parser.SQLParserUtils;
import com.alibaba.druid.sql.parser.Token;
import com.alibaba.druid.sql.visitor.SQLASTVisitorAdapter;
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
 * 6. 名称的大小写：默认只认写法完全相同的（大小写敏感的库里，仅大小写不同的可能是另一列）；调用方查明库的排序规则不区分大小写时，
 *    按 {@link #parse(String, boolean)} 忽略大小写对应，同 SQL Server 自身的解析（上游跟进 UP-F16）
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
     * 解析：名称按大小写敏感对应
     *
     * @param sql 绑定好的 SQL，参数已是 ?
     * @return 结构；不是 Druid 能解析的单条 SELECT 时为 null
     */
    public static AjSqlServerPageSql parse(String sql) {
        return parse(sql, false);
    }

    /**
     * 是否为修改数据或结构的单条语句：INSERT、UPDATE、DELETE、MERGE、TRUNCATE、CREATE / ALTER / DROP 等 DDL，以及 SELECT … INTO 建表
     *
     * SQL Server 驱动的 executeQuery 先在库里执行完语句，再报「The statement did not return a result set.」，
     * 默认自动提交时修改已经生效（上游 I93S4B），调用方据此在执行前拒绝。只认 Druid 能解析的单条语句；
     * 解析不了、多条语句、EXEC 存储过程等返回 false，照旧交给 WallFilter、数据库
     *
     * @param sql 绑定好的 SQL，参数已是 ?
     * @return 是否修改数据或结构
     */
    public static boolean isModify(String sql) {
        SQLStatement statement;
        try {
            statement = SQLUtils.parseSingleStatement(sql, DbType.sqlserver);
        } catch (RuntimeException ex) { // ParserException 等：语法不支持、多条语句
            return false;
        }
        if (statement instanceof SQLSelectStatement) {
            return hasInto(((SQLSelectStatement) statement).getSelect().getQuery());
        }
        return statement instanceof SQLInsertStatement || statement instanceof SQLUpdateStatement
                || statement instanceof SQLDeleteStatement || statement instanceof SQLMergeStatement
                || statement instanceof SQLTruncateStatement || statement instanceof SQLDDLStatement;
    }

    /**
     * 查询是否带 INTO（建表）：集合查询（UNION、UNION ALL、EXCEPT、INTERSECT，可嵌套）的 INTO 在 Druid 里留在分支上，逐个分支查
     */
    private static boolean hasInto(SQLSelectQuery query) {
        if (query instanceof SQLSelectQueryBlock) {
            return ((SQLSelectQueryBlock) query).getInto() != null;
        }
        if (query instanceof SQLUnionQuery) {
            for (SQLSelectQuery relation : ((SQLUnionQuery) query).getRelations()) {
                if (hasInto(relation)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 解析
     *
     * @param sql             绑定好的 SQL，参数已是 ?
     * @param caseInsensitive 库的排序规则是否不区分大小写：是时排序项与结果列、原列名、来源的名称忽略大小写对应
     * @return 结构；不是 Druid 能解析的单条 SELECT 时为 null
     */
    public static AjSqlServerPageSql parse(String sql, boolean caseInsensitive) {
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
        String outerOrderBy = limited && orderBy != null ? buildOuterOrderBy(orderBy, getFirstBlock(query), caseInsensitive) : null;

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
    private static String buildOuterOrderBy(SQLOrderBy orderBy, SQLSelectQueryBlock block, boolean caseInsensitive) {
        if (block == null) {
            return null;
        }
        List<String> items = new ArrayList<>();
        for (SQLSelectOrderByItem item : orderBy.getItems()) {
            if (item.getCollate() != null) {
                return null;
            }
            String column = item.getExpr() instanceof SQLIntegerExpr ? item.getExpr().toString()
                    : findColumn(item.getExpr(), block, caseInsensitive);
            if (column == null) {
                return null;
            }
            items.add(item.getType() == SQLOrderingSpecification.DESC ? column + " DESC" : column);
        }
        return String.join(", ", items);
    }

    /**
     * 排序项对应的结果列，同 SQL Server 解析 ORDER BY 的先后。不知道表结构；名称（结果列名、原列名、来源）默认只认写法完全相同的，
     * 不把仅大小写不同的已投影列猜成要排的列（大小写敏感的库里可能是另一列，如未投影的 [id]）；
     * caseInsensitive 为 true（调用方查明库不区分大小写）时名称忽略大小写对应，结果列按投影里的写法。表达式始终按写法完全相同：
     * 1. 有来源限定（t.列名）时只按来源对应，见 {@link #findQualifiedColumn}，同名的投影别名不抢先
     * 2. 名称与某个选择项的结果列名（别名，或列名）完全相同：没有来源限定的名称，SQL Server 优先按投影别名解析
     * 3. 选择项有 *（含 t.*）时，名称按原样当作结果列名，由数据库按自身的大小写规则解析；不存在时由数据库报错
     * 4. 名称是某个选择项的原列名：没有来源限定的列（id AS x）；FROM 只有一个来源、且不在 UNION 里时，也认该来源限定的列（t.id AS x）。
     *    大小写敏感对应时，有仅大小写不同的结果列名（大小写不敏感的库按投影别名解析），不确定，返回 null
     * 5. 与某个选择项的表达式相同，如 ORDER BY qty * price 对应 qty * price AS amount，见 {@link #findExprColumn}
     * 对不上时返回 null，由调用方提示写成投影里同样大小写的别名或序号
     *
     * @return 方括号括起的列名；找不到时为 null
     */
    private static String findColumn(SQLExpr expr, SQLSelectQueryBlock block, boolean caseInsensitive) {
        if (expr instanceof SQLPropertyExpr) {
            return findQualifiedColumn((SQLPropertyExpr) expr, block, caseInsensitive);
        }
        if (expr instanceof SQLAllColumnExpr) {
            return null;
        }
        if (!(expr instanceof SQLName)) {
            return findExprColumn(expr, block.getSelectList());
        }
        String name = unquote(((SQLName) expr).getSimpleName());
        // 各选择项的结果列名、原列名（不是列时为 null）
        List<SQLSelectItem> selectList = block.getSelectList();
        String source = block.getParent() instanceof SQLUnionQuery ? null : getSingleSource(block.getFrom());
        List<String> columns = new ArrayList<>();
        List<String> names = new ArrayList<>();
        boolean allColumns = false;
        boolean caseColumn = false;
        for (SQLSelectItem item : selectList) {
            SQLExpr itemExpr = item.getExpr();
            String column = getColumnName(item);
            columns.add(column);
            allColumns |= isAllColumns(itemExpr);
            caseColumn |= name.equalsIgnoreCase(column);
            String itemName = null;
            if (itemExpr instanceof SQLIdentifierExpr) {
                itemName = unquote(((SQLIdentifierExpr) itemExpr).getName());
            } else if (source != null && itemExpr instanceof SQLPropertyExpr && !isAllColumns(itemExpr)
                    && same(source, getOwnerName(((SQLPropertyExpr) itemExpr).getOwner()), caseInsensitive)) {
                itemName = unquote(((SQLPropertyExpr) itemExpr).getName());
            }
            names.add(itemName);
        }
        // 1. 结果列名（同名）
        int column = indexOf(columns, name, caseInsensitive);
        if (column >= 0) {
            return quote(columns.get(column));
        }
        // 2. *
        if (allColumns) {
            return quote(name);
        }
        // 3. 原列名（同名）；大小写敏感对应时，有仅大小写不同的结果列名时不确定
        int origin = indexOf(names, name, caseInsensitive);
        return origin >= 0 && (caseInsensitive || !caseColumn) ? quote(columns.get(origin)) : null;
    }

    /**
     * 名称在列表里的位置：按大小写敏感或忽略大小写对应；列表里的 null 不对应
     */
    private static int indexOf(List<String> list, String name, boolean caseInsensitive) {
        for (int i = 0; i < list.size(); i++) {
            if (same(list.get(i), name, caseInsensitive)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 两个名称是否相同：按大小写敏感或忽略大小写；null 不与任何名称相同
     */
    private static boolean same(String a, String b, boolean caseInsensitive) {
        return a != null && b != null && (caseInsensitive ? a.equalsIgnoreCase(b) : a.equals(b));
    }

    /**
     * 计算表达式的排序项对应的结果列：写法完全相同（含标识符大小写）的第一个选择项。
     * 含 ? 等变量时，写法相同、绑定的值也可能不同（如 id * ? 与 id * ?），不比较，返回 null
     *
     * @return 方括号括起的列名；找不到时为 null
     */
    private static String findExprColumn(SQLExpr expr, List<SQLSelectItem> selectList) {
        if (hasVariable(expr)) {
            return null;
        }
        String sql = SQLUtils.toSQLString(expr, DbType.sqlserver);
        for (SQLSelectItem item : selectList) {
            String column = getColumnName(item);
            if (column != null && !hasVariable(item.getExpr())
                    && sql.equals(SQLUtils.toSQLString(item.getExpr(), DbType.sqlserver))) {
                return quote(column);
            }
        }
        return null;
    }

    /**
     * 有来源限定的排序项（t.列名）对应的结果列：只认确定来自该来源的选择项，按选择项的先后
     * 1. 同一来源、同名的列，如 t.id AS actual_id；同名的投影别名（如 -t.id AS id）不算
     * 2. FROM 只有一个来源、且就是 t 时，没有来源限定的同名列（id、id AS x）
     * 3. t.* 或不带来源的 *：列名按原样当作结果列名；不存在、重名时由数据库报错
     * 其余（如 t.x 没有投影、只有 s.x）不按同名猜测，返回 null。列名、来源的大小写同 {@link #findColumn}
     *
     * @return 方括号括起的列名；找不到时为 null
     */
    private static String findQualifiedColumn(SQLPropertyExpr expr, SQLSelectQueryBlock block, boolean caseInsensitive) {
        String owner = getOwnerName(expr.getOwner());
        String name = unquote(expr.getName());
        boolean singleSource = same(owner, getSingleSource(block.getFrom()), caseInsensitive);
        boolean allColumns = false;
        for (SQLSelectItem item : block.getSelectList()) {
            SQLExpr itemExpr = item.getExpr();
            if (isAllColumns(itemExpr)) {
                SQLExpr itemOwner = itemExpr instanceof SQLAllColumnExpr ? ((SQLAllColumnExpr) itemExpr).getOwner()
                        : ((SQLPropertyExpr) itemExpr).getOwner();
                allColumns |= itemOwner == null || same(owner, getOwnerName(itemOwner), caseInsensitive);
            } else if (itemExpr instanceof SQLPropertyExpr) {
                SQLPropertyExpr property = (SQLPropertyExpr) itemExpr;
                if (same(owner, getOwnerName(property.getOwner()), caseInsensitive)
                        && same(name, unquote(property.getName()), caseInsensitive)) {
                    return quote(getColumnName(item));
                }
            } else if (singleSource && itemExpr instanceof SQLIdentifierExpr
                    && same(name, unquote(((SQLIdentifierExpr) itemExpr).getName()), caseInsensitive)) {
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
     * FROM 只有一个来源时，它的名称：别名，没有别名时为表名（最后一段）；其余（JOIN、没有 FROM 等）为 null
     */
    private static String getSingleSource(SQLTableSource from) {
        if (from == null || from instanceof SQLJoinTableSource) {
            return null;
        }
        if (from.getAlias() != null) {
            return unquote(from.getAlias());
        }
        return from instanceof SQLExprTableSource && ((SQLExprTableSource) from).getExpr() instanceof SQLName
                ? unquote(((SQLName) ((SQLExprTableSource) from).getExpr()).getSimpleName()) : null;
    }

    /**
     * 是否 * 或 t.*
     */
    private static boolean isAllColumns(SQLExpr expr) {
        return expr instanceof SQLAllColumnExpr
                || (expr instanceof SQLPropertyExpr && "*".equals(((SQLPropertyExpr) expr).getName()));
    }

    /**
     * 是否含 ? 等变量
     */
    private static boolean hasVariable(SQLExpr expr) {
        final boolean[] found = {false};
        expr.accept(new SQLASTVisitorAdapter() {

            @Override
            public boolean visit(SQLVariantRefExpr x) {
                found[0] = true;
                return false;
            }

        });
        return found[0];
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
