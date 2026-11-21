package cn.iocoder.yudao.module.report.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * Report 错误码枚举类
 *
 * report 系统，使用 1-003-000-000 段
 */
public interface ErrorCodeConstants {

    // ========== GoView 模块 1-003-000-000 ==========
    ErrorCode GO_VIEW_PROJECT_NOT_EXISTS = new ErrorCode(1_003_000_000, "GoView 项目不存在");
    ErrorCode GO_VIEW_SQL_INVALID = new ErrorCode(1_003_000_001, "GoView SQL 不合法：{}");
    ErrorCode GO_VIEW_SQL_DB_NOT_SUPPORTED = new ErrorCode(1_003_000_002,
            "GoView SQL 查询不支持当前数据库（{}），仅支持 MySQL、MariaDB、PostgreSQL");
    ErrorCode GO_VIEW_SQL_TRANSACTION_NOT_SUPPORTED = new ErrorCode(1_003_000_003,
            "GoView SQL 查询不能在多数据源本地事务（@DSTransactional）中执行");
    ErrorCode GO_VIEW_SQL_ROWS_EXCEED = new ErrorCode(1_003_000_004, "GoView SQL 查询结果超过 {} 行，请缩小查询范围");

    // ========== UReport2 模块 1-003-001-000 ==========
    ErrorCode UREPORT2_FILE_NOT_EXISTS = new ErrorCode(1_003_001_000, "UReport2 报表模板不存在");

    // ========== AJ-Report 模块 1-003-002-000 ==========
    // TODO @AI：也要按照小模块拆分； === 这种
    // 通用 000–019
    ErrorCode AJ_TENANT_NOT_ALLOWED = new ErrorCode(1_003_002_000, "当前租户无权访问 AJ 报表");
    ErrorCode AJ_DATA_VERSION_CONFLICT = new ErrorCode(1_003_002_001, "数据已被他人修改，请刷新后重试");
    ErrorCode AJ_PARAM_TOO_LONG = new ErrorCode(1_003_002_002, "{} 长度不能超过 {}");
    ErrorCode AJ_PARAM_REQUIRED = new ErrorCode(1_003_002_003, "{} 不能为空");
    ErrorCode AJ_OUTBOUND_NOT_ALLOWED = new ErrorCode(1_003_002_004, "目标 {} 不在允许访问的范围内，请联系管理员配置 yudao.report.ajreport.outbound.allowed-hosts");
    ErrorCode AJ_OUTBOUND_URL_INVALID = new ErrorCode(1_003_002_005, "连接地址不合法：{}");
    ErrorCode AJ_OUTBOUND_PARAM_DANGEROUS = new ErrorCode(1_003_002_006, "连接参数 {} 不允许使用");
    ErrorCode AJ_OUTBOUND_DRIVER_NOT_ALLOWED = new ErrorCode(1_003_002_007, "驱动类 {} 不被允许");
    ErrorCode AJ_OUTBOUND_HEADER_INVALID = new ErrorCode(1_003_002_008, "请求头不合法：{}");
    ErrorCode AJ_HTTP_RESPONSE_TOO_LARGE = new ErrorCode(1_003_002_009, "响应体超过 {} 字节，请缩小查询范围");

    // 数据源 020–049
    ErrorCode AJ_DATA_SOURCE_NOT_EXISTS = new ErrorCode(1_003_002_020, "数据源不存在");
    ErrorCode AJ_DATA_SOURCE_CODE_DUPLICATE = new ErrorCode(1_003_002_021, "数据源编码已存在");
    ErrorCode AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_022, "数据源类型 {} 不支持");
    ErrorCode AJ_DATA_SOURCE_CONFIG_INVALID = new ErrorCode(1_003_002_023, "数据源连接配置不合法：{}");
    ErrorCode AJ_DATA_SOURCE_CONFIG_TOO_LONG = new ErrorCode(1_003_002_024, "数据源连接配置过长（加密后不能超过 {} 个字符）");
    ErrorCode AJ_DATA_SOURCE_CONNECTION_FAILED = new ErrorCode(1_003_002_025, "数据源连接失败：{}");
    ErrorCode AJ_DATA_SOURCE_EXECUTE_FAILED = new ErrorCode(1_003_002_026, "数据源执行失败：{}");
    ErrorCode AJ_DATA_SOURCE_QUERY_TIMEOUT = new ErrorCode(1_003_002_027, "数据源查询超时（{} 秒），请缩小查询范围");
    ErrorCode AJ_DATA_SOURCE_ROWS_EXCEED = new ErrorCode(1_003_002_028, "数据源查询结果超过 {} 行，请缩小查询范围");
    ErrorCode AJ_DATA_SOURCE_IMMUTABLE = new ErrorCode(1_003_002_029, "数据源的编码和类型创建后不可修改");
    ErrorCode AJ_DATA_SOURCE_PASSWORD_REQUIRED = new ErrorCode(1_003_002_030, "连接地址或用户名已修改，请重新输入密码");
    ErrorCode AJ_DATA_SOURCE_VERSION_REQUIRED = new ErrorCode(1_003_002_031, "缺少版本号，请刷新后重试");

    // 数据集 050–089
    ErrorCode AJ_DATA_SET_NOT_EXISTS = new ErrorCode(1_003_002_050, "数据集不存在");
    ErrorCode AJ_DATA_SET_CODE_DUPLICATE = new ErrorCode(1_003_002_051, "数据集编码已存在");
    ErrorCode AJ_DATA_SET_IMMUTABLE = new ErrorCode(1_003_002_052, "数据集的编码创建后不可修改");
    ErrorCode AJ_DATA_SET_VERSION_REQUIRED = new ErrorCode(1_003_002_053, "缺少版本号，请刷新后重试");
    ErrorCode AJ_DATA_SET_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_054, "数据集类型 {} 不支持，仅支持 sql、http");
    ErrorCode AJ_DATA_SET_TRANSFORM_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_055, "数据转换类型 {} 不支持，仅支持 js、javaBean、dict");
    ErrorCode AJ_DATA_SET_SCRIPT_FORBIDDEN = new ErrorCode(1_003_002_056, "没有脚本权限（report:aj-data-set:script），不能新增、修改含 JS/Groovy 脚本的内容");
    ErrorCode AJ_DATA_SET_SCRIPT_SANDBOX_DISABLED = new ErrorCode(1_003_002_057, "脚本沙箱未启用，无法执行 JS/Groovy 脚本，请联系管理员");
    ErrorCode AJ_DATA_SET_PARAM_VERIFY_FAILED = new ErrorCode(1_003_002_058, "查询参数校验未通过");
    ErrorCode AJ_DATA_SET_PARAM_INCOMPLETE = new ErrorCode(1_003_002_059, "查询参数替换不完整，请检查占位符对应的参数");
    ErrorCode AJ_DATA_SET_PARAM_INVALID = new ErrorCode(1_003_002_060, "查询参数 {} 的值不合法：{}");
    ErrorCode AJ_DATA_SET_PARAM_TOO_LONG = new ErrorCode(1_003_002_061, "查询参数 {} 的值长度不能超过 {}");
    ErrorCode AJ_DATA_SET_SQL_INVALID = new ErrorCode(1_003_002_062, "SQL 不合法：{}");
    ErrorCode AJ_DATA_SET_SQL_DIALECT_UNKNOWN = new ErrorCode(1_003_002_063, "无法确定数据源（{}）的 SQL 方言，已拒绝执行");
    ErrorCode AJ_DATA_SET_PAGE_INVALID = new ErrorCode(1_003_002_064, "分页参数不合法：{}");
    ErrorCode AJ_DATA_SET_PAGE_NOT_SUPPORTED = new ErrorCode(1_003_002_065, "数据源类型 {} 不支持分页取数");
    ErrorCode AJ_DATA_SET_HTTP_CONFIG_INVALID = new ErrorCode(1_003_002_066, "HTTP 数据集配置不合法：{}");
    ErrorCode AJ_DATA_SET_RESULT_PARSE_FAILED = new ErrorCode(1_003_002_067, "解析返回数据失败：{}");
    ErrorCode AJ_DATA_SET_DICT_INVALID = new ErrorCode(1_003_002_068, "字典转换配置不合法：{}");
    ErrorCode AJ_DATA_SET_DEFINITION_INVALID = new ErrorCode(1_003_002_069, "数据集定义不合法：{}");

}
