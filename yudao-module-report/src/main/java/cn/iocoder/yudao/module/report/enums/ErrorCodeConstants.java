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
    // AJ-Report 使用 1-003-002-000 ~ 1-003-002-279 段，按小模块再分：通用 000–019、数据源 020–049、数据集 050–089、
    // 数据集脚本 090–109、报表 110–129、大屏 130–159、Excel 160–189、分享 190–219、Word 220–249、PDF 250–279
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
    ErrorCode AJ_DATA_SOURCE_AUTH_FAILED = new ErrorCode(1_003_002_033, "HTTP 数据源鉴权失败：{}");
    ErrorCode AJ_DATA_SOURCE_DISABLED = new ErrorCode(1_003_002_034, "数据源 {} 已关闭");

    // ========== AJ-Report 数据集 1-003-002-050 ==========
    ErrorCode AJ_DATA_SET_NOT_EXISTS = new ErrorCode(1_003_002_050, "数据集不存在");
    ErrorCode AJ_DATA_SET_CODE_DUPLICATE = new ErrorCode(1_003_002_051, "数据集编码已存在");
    ErrorCode AJ_DATA_SET_IMMUTABLE = new ErrorCode(1_003_002_052, "数据集的编码创建后不可修改");
    ErrorCode AJ_DATA_SET_VERSION_REQUIRED = new ErrorCode(1_003_002_053, "缺少版本号，请刷新后重试");
    ErrorCode AJ_DATA_SET_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_054, "数据集类型 {} 不支持，仅支持 sql、http");
    ErrorCode AJ_DATA_SET_TRANSFORM_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_055, "数据转换类型 {} 不支持，仅支持 js、javaBean、dict");
    ErrorCode AJ_DATA_SET_SCRIPT_FORBIDDEN = new ErrorCode(1_003_002_056, "没有脚本权限（report:aj:data-set:script），不能新增、修改含 JS/Groovy 脚本的内容");
    ErrorCode AJ_DATA_SET_PARAM_VERIFY_FAILED = new ErrorCode(1_003_002_058, "查询参数校验未通过");
    ErrorCode AJ_DATA_SET_PARAM_INCOMPLETE = new ErrorCode(1_003_002_059, "查询参数替换不完整，请检查占位符对应的参数");
    ErrorCode AJ_DATA_SET_SQL_TEMPLATE_INVALID = new ErrorCode(1_003_002_060, "SQL 里的参数无法绑定：{}");
    ErrorCode AJ_DATA_SET_SQL_DYNAMIC_INVALID = new ErrorCode(1_003_002_061, "动态 SQL 指令不合法：{}");
    ErrorCode AJ_DATA_SET_PAGE_INVALID = new ErrorCode(1_003_002_064, "分页参数不合法：{}");
    ErrorCode AJ_DATA_SET_PAGE_NOT_SUPPORTED = new ErrorCode(1_003_002_065, "数据源类型 {} 不支持分页取数");
    ErrorCode AJ_DATA_SET_HTTP_CONFIG_INVALID = new ErrorCode(1_003_002_066, "HTTP 数据集配置不合法：{}");
    ErrorCode AJ_DATA_SET_RESULT_PARSE_FAILED = new ErrorCode(1_003_002_067, "解析返回数据失败：{}");
    ErrorCode AJ_DATA_SET_DICT_INVALID = new ErrorCode(1_003_002_068, "字典转换配置不合法：{}");
    ErrorCode AJ_DATA_SET_DEFINITION_INVALID = new ErrorCode(1_003_002_069, "数据集定义不合法：{}");
    ErrorCode AJ_DATA_SET_CHILD_ID_DUPLICATE = new ErrorCode(1_003_002_070, "数据集{}的编号 {} 重复，请刷新后重试");
    ErrorCode AJ_DATA_SET_TRANSFORM_STAGE_INVALID = new ErrorCode(1_003_002_071, "数据转换的执行阶段不合法：{}");
    ErrorCode AJ_DATA_SET_QUERY_INVALID = new ErrorCode(1_003_002_072, "数据集查询配置不合法：{}");
    ErrorCode AJ_DATA_SET_PAGE_ORDER_REQUIRED = new ErrorCode(1_003_002_073,
            "数据源类型 {} 分页取数需要 SQL 带最外层的 ORDER BY，请按唯一键（或含唯一键的列组合）排序后重试");
    ErrorCode AJ_DATA_SET_PAGE_ORDER_NOT_COLUMN = new ErrorCode(1_003_002_074,
            "数据源类型 {} 的 SQL 已用 TOP 或 OFFSET 限定行数，分页取数时最外层 ORDER BY 须是查询结果里的列（列名、别名或序号；库区分大小写时须与查询中的大小写相同）");
    ErrorCode AJ_DATA_SET_SQL_XML_INVALID = new ErrorCode(1_003_002_075, "SQL 的 MyBatis 动态标签不合法：{}");

    // ========== AJ-Report 数据集脚本 1-003-002-090 ==========
    ErrorCode AJ_SCRIPT_EXECUTE_ERROR = new ErrorCode(1_003_002_091, "脚本执行错误：{}");

    // ========== AJ-Report 报表 1-003-002-110 ==========
    ErrorCode AJ_REPORT_NOT_EXISTS = new ErrorCode(1_003_002_110, "报表不存在");
    ErrorCode AJ_REPORT_CODE_DUPLICATE = new ErrorCode(1_003_002_111, "报表编码已存在");
    ErrorCode AJ_REPORT_TYPE_NOT_SUPPORTED = new ErrorCode(1_003_002_112, "报表类型 {} 不支持");
    ErrorCode AJ_REPORT_IMMUTABLE = new ErrorCode(1_003_002_113, "报表的编码和类型创建后不可修改");
    ErrorCode AJ_REPORT_VERSION_REQUIRED = new ErrorCode(1_003_002_114, "缺少版本号，请刷新后重试");
    ErrorCode AJ_REPORT_NO_ACCESS = new ErrorCode(1_003_002_115, "没有该报表的访问权限");

    // ========== AJ-Report 大屏 1-003-002-130 ==========
    ErrorCode AJ_DASHBOARD_REPORT_TYPE_INVALID = new ErrorCode(1_003_002_130, "报表 {} 不是大屏报表");
    ErrorCode AJ_DASHBOARD_NOT_DESIGNED = new ErrorCode(1_003_002_131, "大屏尚未保存设计内容，无法导出");
    ErrorCode AJ_DASHBOARD_IMPORT_FILE_INVALID = new ErrorCode(1_003_002_132, "导入文件不合法：{}");
    ErrorCode AJ_DASHBOARD_IMPORT_LIMIT_EXCEEDED = new ErrorCode(1_003_002_133, "导入文件超出限制：{}");
    ErrorCode AJ_DASHBOARD_IMPORT_PERMISSION_DENIED = new ErrorCode(1_003_002_134,
            "导入文件包含数据集定义，需要权限 {}，当前账号没有该权限，已拒绝整个导入");
    ErrorCode AJ_DASHBOARD_EXPORT_FAILED = new ErrorCode(1_003_002_135, "导出大屏失败：{}");
    ErrorCode AJ_DASHBOARD_EXPORT_TYPE_INVALID = new ErrorCode(1_003_002_136, "导出方式 {} 不支持，只能是 0、1、2");
    ErrorCode AJ_DASHBOARD_EXPORT_PERMISSION_DENIED = new ErrorCode(1_003_002_137,
            "导出完整包（含数据集定义）需要权限 {}，当前账号没有该权限");
    ErrorCode AJ_DASHBOARD_DATA_PAGE_TABLE_ONLY = new ErrorCode(1_003_002_138, "只有表格组件支持分页取数");
    ErrorCode AJ_DASHBOARD_DATA_SET_NOT_ALLOWED = new ErrorCode(1_003_002_139, "数据集不在该大屏的访问范围内");
    ErrorCode AJ_DASHBOARD_CONTENT_INVALID = new ErrorCode(1_003_002_129, "大屏设计内容不是合法的 JSON 对象");

    // ========== AJ-Report 数据报表（Excel、Word、PDF 共用） 1-003-002-140 ==========
    ErrorCode AJ_DOCUMENT_PRINT_UNSUPPORTED = new ErrorCode(1_003_002_140, "该类型的报表不支持打印");
    ErrorCode AJ_DOCUMENT_EXPORT_TYPE_UNSUPPORTED = new ErrorCode(1_003_002_141, "该类型的报表不支持导出为 {}");

    // ========== AJ-Report Excel 1-003-002-160 ==========
    ErrorCode AJ_EXCEL_CONTENT_NOT_EXISTS = new ErrorCode(1_003_002_162, "报表尚未保存内容，请先在设计器中保存");
    ErrorCode AJ_EXCEL_JSON_INVALID = new ErrorCode(1_003_002_163, "报表内容不是合法的工作簿 JSON");
    ErrorCode AJ_EXCEL_JSON_TOO_LARGE = new ErrorCode(1_003_002_164, "报表内容过大（{} 字节），不能超过 {} 字节");
    ErrorCode AJ_EXCEL_SET_PARAM_INVALID = new ErrorCode(1_003_002_165, "查询参数不是合法的 JSON 对象：{}");
    ErrorCode AJ_EXCEL_EXPORT_TYPE_UNSUPPORTED = new ErrorCode(1_003_002_166, "不支持的导出类型：{}");
    ErrorCode AJ_EXCEL_EXPORT_FAILED = new ErrorCode(1_003_002_168, "报表导出失败：{}");
    ErrorCode AJ_EXCEL_PDF_FONT_NOT_FOUND = new ErrorCode(1_003_002_169,
            "导出 PDF 找不到可用的中文字体，请在服务器安装中文字体，或配置 yudao.report.ajreport.excel.pdf-font-path 指向一个带 TrueType 轮廓的中文字体文件（.ttf、.ttc，如文泉驿微米黑；CFF 轮廓的 .otf、Noto Sans CJK 不支持子集嵌入）");
    ErrorCode AJ_EXCEL_PDF_FONT_INVALID = new ErrorCode(1_003_002_170,
            "yudao.report.ajreport.excel.pdf-font-path 配置的字体文件无法使用：{}");
    ErrorCode AJ_EXCEL_LAYOUT_UNSUPPORTED = new ErrorCode(1_003_002_171, "模板暂不支持：{}，请调整模板后重试");
    ErrorCode AJ_EXCEL_IMPORT_FAILED = new ErrorCode(1_003_002_172, "Excel 文件导入失败：{}");

    // ========== AJ-Report 分享 1-003-002-190 ==========
    ErrorCode AJ_SHARE_NOT_EXISTS = new ErrorCode(1_003_002_190, "分享不存在");
    ErrorCode AJ_SHARE_LINK_INVALID = new ErrorCode(1_003_002_191, "分享链接已失效");
    ErrorCode AJ_SHARE_NO_PERMISSION = new ErrorCode(1_003_002_192, "没有权限分享该类型的报表");
    ErrorCode AJ_SHARE_CODE_GENERATE_FAILED = new ErrorCode(1_003_002_194, "生成分享编码失败，请重试");
    ErrorCode AJ_SHARE_VERIFY_FAILED = new ErrorCode(1_003_002_195, "分享码输入不正确");
    ErrorCode AJ_SHARE_VERIFY_LOCKED = new ErrorCode(1_003_002_196, "分享码输错次数过多，请稍后再试");
    ErrorCode AJ_SHARE_DATA_SET_NOT_ALLOWED = new ErrorCode(1_003_002_197, "数据集不在该分享的访问范围内");

    // ========== AJ-Report Word 1-003-002-220 ==========
    ErrorCode AJ_WORD_JSON_INVALID = new ErrorCode(1_003_002_222, "报表内容不是合法的文档 JSON");
    ErrorCode AJ_WORD_JSON_TOO_LARGE = new ErrorCode(1_003_002_223, "报表内容过大（{} 字节），不能超过 {} 字节");
    ErrorCode AJ_WORD_SET_PARAM_INVALID = new ErrorCode(1_003_002_224, "查询参数不是合法的 JSON 对象：{}");
    ErrorCode AJ_WORD_CONTENT_NOT_EXISTS = new ErrorCode(1_003_002_225, "报表尚未保存内容，请先在设计器中保存");
    ErrorCode AJ_WORD_TEMPLATE_UNSUPPORTED = new ErrorCode(1_003_002_226, "模板暂不支持：{}，请调整模板后重试");
    ErrorCode AJ_WORD_EXPORT_FAILED = new ErrorCode(1_003_002_227, "报表导出失败：{}");
    ErrorCode AJ_WORD_IMPORT_FAILED = new ErrorCode(1_003_002_228, "Word 文件导入失败：{}");

    // ========== AJ-Report PDF 1-003-002-250 ==========
    ErrorCode AJ_PDF_JSON_INVALID = new ErrorCode(1_003_002_252, "报表内容不是合法的 PDF 快照 JSON");
    ErrorCode AJ_PDF_JSON_TOO_LARGE = new ErrorCode(1_003_002_253, "报表内容过大（{} 字节），不能超过 {} 字节");
    ErrorCode AJ_PDF_SET_PARAM_INVALID = new ErrorCode(1_003_002_254, "查询参数不是合法的 JSON 对象：{}");
    ErrorCode AJ_PDF_CONTENT_NOT_EXISTS = new ErrorCode(1_003_002_255, "报表尚未保存内容，请先在设计器中保存");
    ErrorCode AJ_PDF_TEMPLATE_UNSUPPORTED = new ErrorCode(1_003_002_256, "模板暂不支持：{}，请调整模板后重试");
    ErrorCode AJ_PDF_EXPORT_FAILED = new ErrorCode(1_003_002_257, "报表导出失败：{}");
    ErrorCode AJ_PDF_IMPORT_FAILED = new ErrorCode(1_003_002_258, "PDF 文件导入失败：{}");

    // ========== AJ 打印模板（HiPrint）1-003-003-000 ==========
    ErrorCode AJ_PRINT_NOT_EXISTS = new ErrorCode(1_003_003_000, "打印模板不存在");
    ErrorCode AJ_PRINT_CODE_DUPLICATE = new ErrorCode(1_003_003_001, "打印模板编码已存在");
    ErrorCode AJ_PRINT_VERSION_CONFLICT = new ErrorCode(1_003_003_002, "打印模板已被他人修改，请刷新后重试");
    ErrorCode AJ_PRINT_CONTENT_INVALID = new ErrorCode(1_003_003_003, "打印模板内容不合法：{}（{}）");
    ErrorCode AJ_PRINT_DATA_SET_NOT_BOUND = new ErrorCode(1_003_003_004, "打印模板未关联数据集，请先在设计器中选择并保存");
    ErrorCode AJ_PRINT_SET_PARAM_INVALID = new ErrorCode(1_003_003_006, "查询参数不是合法的 JSON 对象：{}");
    ErrorCode AJ_PRINT_DATA_VERSION_CHANGED = new ErrorCode(1_003_003_007, "打印模板已被修改（如更换了数据集），请重新打开后再取数");

}
