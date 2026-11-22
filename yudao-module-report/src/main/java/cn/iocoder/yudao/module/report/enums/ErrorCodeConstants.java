package cn.iocoder.yudao.module.report.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * Report 错误码枚举类
 *
 * report 系统，使用 1-003-000-000 段
 *
 * @author 芋道源码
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

    // ========== AJ-Report 通用 1-003-002-000 ==========
    // AJ-Report 使用 1-003-002-000 ~ 1-003-002-219 段，按小模块再分：通用 000–019、数据源 020–049、数据集 050–089、
    // 脚本沙箱 090–109、报表 110–129、大屏 130–159、Excel 160–189、分享 190–219
    ErrorCode AJ_TENANT_NOT_ALLOWED = new ErrorCode(1_003_002_000, "当前租户无权访问 AJ 报表");
    ErrorCode AJ_DATA_VERSION_CONFLICT = new ErrorCode(1_003_002_001, "数据已被他人修改，请刷新后重试");
    ErrorCode AJ_PARAM_TOO_LONG = new ErrorCode(1_003_002_002, "{} 长度不能超过 {}");
    ErrorCode AJ_PARAM_REQUIRED = new ErrorCode(1_003_002_003, "{} 不能为空");
    ErrorCode AJ_HTTP_RESPONSE_TOO_LARGE = new ErrorCode(1_003_002_009, "响应体超过 {} 字节，请缩小查询范围");

    // ========== AJ-Report 数据源 1-003-002-020 ==========
    ErrorCode AJ_DATA_SOURCE_NOT_EXISTS = new ErrorCode(1_003_002_020, "数据源不存在");
    ErrorCode AJ_DATA_SOURCE_CODE_DUPLICATE = new ErrorCode(1_003_002_021, "数据源编码已存在");
    ErrorCode AJ_DATA_SOURCE_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_022, "数据源类型 {} 不支持");
    ErrorCode AJ_DATA_SOURCE_CONFIG_INVALID = new ErrorCode(1_003_002_023, "数据源连接配置不合法：{}");
    ErrorCode AJ_DATA_SOURCE_CONNECTION_FAILED = new ErrorCode(1_003_002_025, "数据源连接失败：{}");
    ErrorCode AJ_DATA_SOURCE_EXECUTE_FAILED = new ErrorCode(1_003_002_026, "数据源执行失败：{}");
    ErrorCode AJ_DATA_SOURCE_QUERY_TIMEOUT = new ErrorCode(1_003_002_027, "数据源查询超时（{} 秒），请缩小查询范围");
    ErrorCode AJ_DATA_SOURCE_ROWS_EXCEED = new ErrorCode(1_003_002_028, "数据源查询结果超过 {} 行，请缩小查询范围");
    ErrorCode AJ_DATA_SOURCE_IMMUTABLE = new ErrorCode(1_003_002_029, "数据源的编码和类型创建后不可修改");
    ErrorCode AJ_DATA_SOURCE_VERSION_REQUIRED = new ErrorCode(1_003_002_031, "缺少版本号，请刷新后重试");
    ErrorCode AJ_DATA_SOURCE_TYPE_DISABLED = new ErrorCode(1_003_002_032, "数据源类型 {} 未启用，请在字典 report_aj_data_source_type 中启用");

    // ========== AJ-Report 数据集 1-003-002-050 ==========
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

    // ========== AJ-Report 脚本沙箱 1-003-002-090 ==========
    ErrorCode AJ_SCRIPT_TIMEOUT = new ErrorCode(1_003_002_090, "脚本执行超时（超过 {} 毫秒）");
    ErrorCode AJ_SCRIPT_EXECUTE_ERROR = new ErrorCode(1_003_002_091, "脚本执行错误：{}");
    ErrorCode AJ_SCRIPT_SANDBOX_UNAVAILABLE = new ErrorCode(1_003_002_092, "脚本沙箱不可用，请稍后重试");
    ErrorCode AJ_SCRIPT_PAYLOAD_TOO_LARGE = new ErrorCode(1_003_002_093, "脚本的输入或输出超过上限（{} 字节）");
    ErrorCode AJ_SCRIPT_GROOVY_NOT_ALLOWED = new ErrorCode(1_003_002_094, "当前 JDK 不允许执行 Groovy 脚本");

    // ========== AJ-Report 报表 1-003-002-110 ==========
    ErrorCode AJ_REPORT_NOT_EXISTS = new ErrorCode(1_003_002_110, "报表不存在");
    ErrorCode AJ_REPORT_CODE_DUPLICATE = new ErrorCode(1_003_002_111, "报表编码已存在");
    ErrorCode AJ_REPORT_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_112, "报表类型 {} 不支持");
    ErrorCode AJ_REPORT_IMMUTABLE = new ErrorCode(1_003_002_113, "报表的编码和类型创建后不可修改");
    ErrorCode AJ_REPORT_VERSION_REQUIRED = new ErrorCode(1_003_002_114, "缺少版本号，请刷新后重试");

    // ========== AJ-Report 大屏 1-003-002-130 ==========
    ErrorCode AJ_DASHBOARD_REPORT_TYPE_INVALID = new ErrorCode(1_003_002_130, "报表 {} 不是大屏报表");
    ErrorCode AJ_DASHBOARD_NOT_DESIGNED = new ErrorCode(1_003_002_131, "大屏尚未保存设计内容，无法导出");
    ErrorCode AJ_DASHBOARD_IMPORT_FILE_INVALID = new ErrorCode(1_003_002_132, "导入文件不合法：{}");
    ErrorCode AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED = new ErrorCode(1_003_002_133, "导入文件超出限制：{}");
    ErrorCode AJ_DASHBOARD_IMPORT_PERMISSION_DENIED = new ErrorCode(1_003_002_134,
            "导入文件包含数据集定义，需要权限 {}，当前账号没有该权限，已拒绝整个导入");
    ErrorCode AJ_DASHBOARD_EXPORT_FAILED = new ErrorCode(1_003_002_135, "导出大屏失败：{}");
    ErrorCode AJ_DASHBOARD_CHART_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_136, "图表类型 {} 不支持");

    // ========== AJ-Report Excel 1-003-002-160 ==========
    // 通用的参数校验（长度超限、必填）复用 AJ_PARAM_TOO_LONG、AJ_PARAM_REQUIRED
    ErrorCode AJ_EXCEL_REPORT_NOT_EXISTS = new ErrorCode(1_003_002_160, "报表不存在");
    ErrorCode AJ_EXCEL_REPORT_TYPE_INVALID = new ErrorCode(1_003_002_161, "报表 {} 不是 Excel 报表");
    ErrorCode AJ_EXCEL_CONTENT_NOT_EXISTS = new ErrorCode(1_003_002_162, "报表尚未保存内容，请先在设计器中保存");
    ErrorCode AJ_EXCEL_JSON_INVALID = new ErrorCode(1_003_002_163, "报表内容不是合法的工作簿 JSON");
    ErrorCode AJ_EXCEL_JSON_TOO_LARGE = new ErrorCode(1_003_002_164, "报表内容过大（{} 字节），不能超过 {} 字节");
    ErrorCode AJ_EXCEL_SET_PARAM_INVALID = new ErrorCode(1_003_002_165, "查询参数不是合法的 JSON 对象：{}");
    ErrorCode AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED = new ErrorCode(1_003_002_166, "不支持的导出类型：{}");
    ErrorCode AJ_EXCEL_DATA_TOO_LARGE = new ErrorCode(1_003_002_167, "报表展开后的单元格数超过 {} 个，请缩小查询范围");
    ErrorCode AJ_EXCEL_EXPORT_FAILED = new ErrorCode(1_003_002_168, "报表导出失败：{}");
    ErrorCode AJ_EXCEL_PDF_FONT_NOT_FOUND = new ErrorCode(1_003_002_169,
            "导出 PDF 找不到可用的中文字体，请在服务器安装中文字体，或配置 yudao.report.ajreport.excel.pdf-font-path 指向一个带 TrueType 轮廓的中文字体文件（.ttf、.ttc，如文泉驿微米黑；CFF 轮廓的 .otf、Noto Sans CJK 不支持子集嵌入）");
    ErrorCode AJ_EXCEL_PDF_FONT_INVALID = new ErrorCode(1_003_002_170,
            "yudao.report.ajreport.excel.pdf-font-path 配置的字体文件无法使用：{}");

    // ========== AJ-Report 分享 1-003-002-190 ==========
    ErrorCode AJ_SHARE_NOT_EXISTS = new ErrorCode(1_003_002_190, "分享不存在");
    ErrorCode AJ_SHARE_LINK_INVALID = new ErrorCode(1_003_002_191, "分享链接已失效");
    ErrorCode AJ_SHARE_NO_PERMISSION = new ErrorCode(1_003_002_192, "没有权限分享该类型的报表");
    ErrorCode AJ_SHARE_VALID_DAYS_INVALID = new ErrorCode(1_003_002_193, "分享有效天数不合法");
    ErrorCode AJ_SHARE_CODE_GENERATE_FAILED = new ErrorCode(1_003_002_194, "生成分享编码失败，请重试");
    ErrorCode AJ_SHARE_VERIFY_FAILED = new ErrorCode(1_003_002_195, "分享码输入不正确");
    ErrorCode AJ_SHARE_VERIFY_LOCKED = new ErrorCode(1_003_002_196, "分享码输错次数过多，请稍后再试");
    ErrorCode AJ_SHARE_DATA_SET_NOT_ALLOWED = new ErrorCode(1_003_002_197, "数据集不在该分享的访问范围内");
    ErrorCode AJ_SHARE_URL_INVALID = new ErrorCode(1_003_002_198, "分享链接前缀不合法");

}
