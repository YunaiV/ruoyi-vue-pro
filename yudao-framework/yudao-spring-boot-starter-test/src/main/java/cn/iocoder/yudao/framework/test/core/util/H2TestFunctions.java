package cn.iocoder.yudao.framework.test.core.util;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * 单元测试，H2 函数工具类：补充 H2 不支持、但业务 SQL 用到的 MySQL 函数
 *
 * 目前只有 DATE_FORMAT，由 SqlInitializationTestConfiguration 在执行初始化脚本前注册
 *
 * @author 芋道源码
 */
public class H2TestFunctions {

    /**
     * H2 的数据库产品名
     */
    private static final String H2_PRODUCT_NAME = "H2";

    /**
     * 注册函数别名。数据源不是 H2 时不执行，重复注册时不报错
     *
     * 别名按大写 DATE_FORMAT 注册。单元测试的 H2 连接串带 DATABASE_TO_UPPER=false，函数名区分大小写，SQL 里要写成大写
     *
     * @param dataSource 数据源
     */
    public static void register(DataSource dataSource) {
        new JdbcTemplate(dataSource).execute((ConnectionCallback<Void>) connection -> {
            if (!H2_PRODUCT_NAME.equals(connection.getMetaData().getDatabaseProductName())) {
                return null;
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE ALIAS IF NOT EXISTS DATE_FORMAT FOR \""
                        + H2TestFunctions.class.getName() + ".dateFormat\"");
            }
            return null;
        });
    }

    /**
     * 为 H2 查询提供 MySQL DATE_FORMAT 的能力
     *
     * 只支持 %Y（四位年）、%m（两位月）、%d（两位日）三个占位符，可以和分隔符任意组合，例如 %Y-%m-%d、%Y%m、%Y-%m。
     * 其它占位符直接报错，避免查询结果和 MySQL 不一致
     *
     * @param time   时间
     * @param format MySQL 的格式
     * @return 格式化后的时间；时间或格式为 NULL 时返回 NULL，和 MySQL 一致
     */
    public static String dateFormat(Timestamp time, String format) {
        if (time == null || format == null) {
            return null;
        }
        LocalDateTime dateTime = time.toLocalDateTime();
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < format.length(); i++) {
            char ch = format.charAt(i);
            // 情况一：普通字符，原样输出
            if (ch != '%') {
                result.append(ch);
                continue;
            }
            // 情况二：占位符，取 % 的下一个字符
            String specifier = format.substring(i, Math.min(i + 2, format.length()));
            i++;
            // 补零固定用 Locale.ROOT：默认 Locale 是阿拉伯语等时，String.format 会输出非 ASCII 数字
            switch (specifier) {
                case "%Y":
                    result.append(String.format(Locale.ROOT, "%04d", dateTime.getYear()));
                    break;
                case "%m":
                    result.append(String.format(Locale.ROOT, "%02d", dateTime.getMonthValue()));
                    break;
                case "%d":
                    result.append(String.format(Locale.ROOT, "%02d", dateTime.getDayOfMonth()));
                    break;
                default:
                    throw new IllegalArgumentException("H2 的 DATE_FORMAT 只支持 %Y、%m、%d，不支持 " + specifier);
            }
        }
        return result.toString();
    }

}
