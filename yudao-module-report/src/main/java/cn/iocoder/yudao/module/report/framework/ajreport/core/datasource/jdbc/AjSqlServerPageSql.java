package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.jdbc;

import com.alibaba.druid.DbType;
import com.alibaba.druid.sql.SQLUtils;
import com.alibaba.druid.sql.ast.SQLStatement;
import com.alibaba.druid.sql.ast.statement.SQLSelect;
import com.alibaba.druid.sql.ast.statement.SQLSelectQuery;
import com.alibaba.druid.sql.ast.statement.SQLSelectQueryBlock;
import com.alibaba.druid.sql.ast.statement.SQLSelectStatement;
import com.alibaba.druid.sql.ast.statement.SQLUnionQuery;
import com.alibaba.druid.sql.parser.Lexer;
import com.alibaba.druid.sql.parser.SQLParserUtils;
import com.alibaba.druid.sql.parser.Token;
import lombok.AllArgsConstructor;
import lombok.Getter;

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
        return new AjSqlServerPageSql(text.substring(0, queryStart), text.substring(queryStart), ordered);
    }

}
