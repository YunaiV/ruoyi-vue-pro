package cn.iocoder.yudao.module.report.enums.ajreport.datasource;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * AJ-Report 数据源类型
 *
 * 类型取值、连接表单定义来自 AJ-Report 源的字典 SOURCE_TYPE（V1.0.0__init.sql、V1.4.2__update.sql 的 gaea_dict_item：
 * item_value 为类型取值，item_name 为名称，sort 为顺序，item_extend 为连接表单）。
 * 注意：openGauss、Kingbase 的取值大小写与源一致
 *
 * 与宿主字典 {@link cn.iocoder.yudao.module.report.enums.DictTypeConstants#AJ_DATA_SOURCE_TYPE} 的分工：
 * 1. 本枚举定义合法取值：每个类型绑定连接方式和连接表单。
 *    字典里多出的取值一律不认，新增类型只能改代码
 * 2. 宿主字典是可用类型的唯一来源：名称、排序、启用状态都取字典，取值必须是本枚举的子集。字典停用或缺少某个取值，
 *    等于关闭该类型；字典为空或读取失败时没有可用类型。新建、修改、测试连接、取数都拒绝未启用的类型，
 *    见 AjDataSourceServiceImpl#getDataSourceTypeList。本枚举的 name、sort 与初始化 SQL 的种子一致（AjDataSourceTypeDictSeedTest 校验）
 * 3. 前端列表、搜索和新增/修改弹窗的类型下拉直接用宿主字典；/report/aj/data-source/type-list 只按类型提供连接表单字段（全部取本枚举）
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjDataSourceTypeEnum implements ArrayValuable<String> {

    MYSQL("mysql", "mysql", 1, Family.JDBC,
            jdbcForm("com.mysql.cj.jdbc.Driver",
                    "jdbc:mysql://127.0.0.1:3306/test_db?useUnicode=true&characterEncoding=UTF-8&serverTimezone=GMT%2B8",
                    "root", "root")),
    ORACLE("oracle", "oracle", 2, Family.JDBC,
            jdbcForm("oracle.jdbc.driver.OracleDriver", "jdbc:oracle:thin:@//localhost:1521/orcl", "root", "root")),
    SQL_SERVER("mssqlserver", "mssqlserver", 3, Family.JDBC,
            jdbcForm("com.microsoft.sqlserver.jdbc.SQLServerDriver",
                    "jdbc:sqlserver://127.0.0.1:1433;DatabaseName=test_db", "root", "root")),
    POSTGRESQL("postgresql", "postgresql", 4, Family.JDBC,
            jdbcForm("org.postgresql.Driver", "jdbc:postgresql://127.0.0.1:5432/pgdb", "root", "root")),
    DAMENG("dameng", "达梦", 11, Family.JDBC,
            jdbcForm("dm.jdbc.driver.DmDriver", "jdbc:dm://127.0.0.1:5236", "SYSDBA", "SYSDBA")),
    OPENGAUSS("openGauss", "openGauss", 12, Family.JDBC,
            jdbcForm("org.opengauss.Driver", "jdbc:opengauss://127.0.0.1:5432/postgres", "gaussdb", "gaussdb")),
    KINGBASE("Kingbase", "人大金仓", 13, Family.JDBC,
            jdbcForm("com.kingbase8.Driver", "jdbc:kingbase8://127.0.0.1:54321/test", "SYSTEM", "123456")),
    /**
     * SAP HANA：SAP 官方驱动 ngdbc（com.sap.cloud.db.jdbc:ngdbc），需在类路径上；分页用 LIMIT ? OFFSET ?。
     * 源 !65 只拼 LIMIT .. OFFSET 文本，这里复用关系型数据源的绑定值、分页与总数；通用 jdbc 类型填 jdbc:sap: 连接串时同样按 HANA 分页
     */
    SAP_HANA("sap_hana", "SAP HANA", 14, Family.JDBC,
            jdbcForm("com.sap.db.jdbc.Driver", "jdbc:sap://127.0.0.1:30013/?databaseName=HXE", "SYSTEM", "")),
    ELASTIC_SEARCH_SQL("elasticsearch_sql", "elasticsearch_sql", 31, Family.HTTP,
            httpForm("http://10.108.26.164:9200/_xpack/sql?format=json", "POST",
                    "{\"Content-Type\":\"application/json\"}", "{\"query\":\"select 1\"}")),
    KUDU_IMPALA("kudu_impala", "kudu impala", 32, Family.JDBC,
            jdbcForm("com.cloudera.impala.jdbc41.Driver", "jdbc:impala://10.108.3.111:21050/ods", "", "")),
    /**
     * 通用 JDBC：驱动类、连接串由用户填写
     */
    JDBC("jdbc", "jdbc", 33, Family.JDBC,
            jdbcForm("com.mysql.cj.jdbc.Driver",
                    "jdbc:mysql://127.0.0.1:3306/test_db?useUnicode=true&characterEncoding=UTF-8&serverTimezone=GMT%2B8",
                    "root", "root")),
    HTTP("http", "http", 34, Family.HTTP,
            httpForm("https://gateway.test.com/api/getdata", "POST",
                    "{\"Content-Type\":\"application/json;charset=UTF-8\"}",
                    "{\"username\":\"admin\",\"password\":\"de12878c0ef5beb7d8848c3af8f54afb\",\"verifyCode\":\"\"}")),
    /**
     * TDengine：默认经 taosAdapter 的 WebSocket 连接（taos-jdbcdriver 的 WebSocketDriver），驱动需在类路径上。
     * 源 !179 的取值为 TDEngine、默认 REST 驱动；这里取值统一小写，默认改为 WebSocket，表单里仍可改用其他驱动
     */
    TDENGINE("tdengine", "TDengine", 35, Family.JDBC,
            jdbcForm("com.taosdata.jdbc.ws.WebSocketDriver", "jdbc:TAOS-WS://127.0.0.1:6041/数据库名", "root", "taosdata")),
    /**
     * MongoDB：只读的文档查询（collection + filter、projection、sort），见 AjMongoExecutor。
     * 连接地址不带用户名、口令，账号、口令单独填写（源 !63 的 connectUrl 带账号口令）
     */
    MONGODB("mongodb", "MongoDB", 36, Family.MONGODB,
            Collections.unmodifiableList(Arrays.asList(new FormItem("connectUrl", "mongodb://127.0.0.1:27017/?authSource=admin", "连接地址"),
                    new FormItem("database", "test", "数据库"), new FormItem("username", "", "用户名"),
                    new FormItem("password", "", "密码")))),
    /**
     * Redis：单实例，只读单个 key 的字符串、列表、哈希、集合、有序集合，见 AjRedisExecutor（源 !107、!125 用 Jedis）
     */
    REDIS("redis", "Redis", 37, Family.REDIS,
            Collections.unmodifiableList(Arrays.asList(new FormItem("host", "127.0.0.1", "主机"),
                    new FormItem("port", "6379", "端口"), new FormItem("database", "0", "数据库编号"),
                    new FormItem("username", "", "用户名"), new FormItem("password", "", "密码"),
                    new FormItem("ssl", "false", "SSL（true/false）"))));

    /**
     * 全部类型值
     */
    public static final String[] ARRAYS = Arrays.stream(values()).map(AjDataSourceTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型取值，即 report_aj_data_source.type 列的值
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;
    /**
     * 顺序
     */
    private final Integer sort;
    /**
     * 连接方式
     */
    private final Family family;
    /**
     * 连接表单定义，原样来自源字典的 item_extend
     */
    private final List<FormItem> formItems;

    public static AjDataSourceTypeEnum of(String type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public boolean isJdbc() {
        return family == Family.JDBC;
    }

    public boolean isHttp() {
        return family == Family.HTTP;
    }

    public boolean isMongodb() {
        return family == Family.MONGODB;
    }

    public boolean isRedis() {
        return family == Family.REDIS;
    }

    public enum Family {
        /**
         * 关系型数据库，经 JDBC 连接
         */
        JDBC,
        /**
         * HTTP 接口（含 Elasticsearch SQL）
         */
        HTTP,
        /**
         * MongoDB，经 MongoDB Java 驱动连接
         */
        MONGODB,
        /**
         * Redis，经 Redisson 的低层客户端连接
         */
        REDIS
    }

    /**
     * 连接表单的一项，对应源 item_extend 的元素：label 为配置项的键，value 为默认值，labelValue 为显示名
     */
    @Data
    @AllArgsConstructor
    public static class FormItem {

        /**
         * 配置项的键
         */
        private String label;
        /**
         * 默认值
         */
        private String value;
        /**
         * 显示名
         */
        private String labelValue;

    }

    private static List<FormItem> jdbcForm(String driverName, String jdbcUrl, String username, String password) {
        return Collections.unmodifiableList(Arrays.asList(new FormItem("driverName", driverName, "驱动类"), new FormItem("jdbcUrl", jdbcUrl, "连接串"),
                new FormItem("username", username, "用户名"), new FormItem("password", password, "密码")));
    }

    private static List<FormItem> httpForm(String apiUrl, String method, String header, String body) {
        return Collections.unmodifiableList(Arrays.asList(new FormItem("apiUrl", apiUrl, "请求路径"), new FormItem("method", method, "请求方式"),
                new FormItem("header", header, "请求头"), new FormItem("body", body, "请求体")));
    }

}
