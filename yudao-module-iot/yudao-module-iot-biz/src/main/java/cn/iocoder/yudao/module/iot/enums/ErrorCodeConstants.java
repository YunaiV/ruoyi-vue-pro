package cn.iocoder.yudao.module.iot.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * iot 错误码枚举类
 * <p>
 * iot 系统，使用 1-050-000-000 段
 */
public interface ErrorCodeConstants {

    // ========== 产品相关 1-050-001-000 ============
    ErrorCode PRODUCT_NOT_EXISTS = new ErrorCode(1_050_001_000, "产品不存在");
    ErrorCode PRODUCT_KEY_EXISTS = new ErrorCode(1_050_001_001, "产品标识已经存在");
    ErrorCode PRODUCT_STATUS_NOT_DELETE = new ErrorCode(1_050_001_002, "产品状是发布状态，不允许删除");
    ErrorCode PRODUCT_STATUS_NOT_ALLOW_THING_MODEL = new ErrorCode(1_050_001_003, "产品状是发布状态，不允许操作物模型");
    ErrorCode PRODUCT_DELETE_FAIL_HAS_DEVICE = new ErrorCode(1_050_001_004, "产品下存在设备，不允许删除");

    // ========== 产品物模型 1-050-002-000 ============
    ErrorCode THING_MODEL_NOT_EXISTS = new ErrorCode(1_050_002_000, "产品物模型不存在");
    ErrorCode THING_MODEL_EXISTS_BY_PRODUCT_KEY = new ErrorCode(1_050_002_001, "ProductKey 对应的产品物模型已存在");
    ErrorCode THING_MODEL_IDENTIFIER_EXISTS = new ErrorCode(1_050_002_002, "存在重复的功能标识符。");
    ErrorCode THING_MODEL_NAME_EXISTS = new ErrorCode(1_050_002_003, "存在重复的功能名称。");
    ErrorCode THING_MODEL_IDENTIFIER_INVALID = new ErrorCode(1_050_002_004, "产品物模型标识无效");

    // ========== 设备 1-050-003-000 ============
    ErrorCode DEVICE_NOT_EXISTS = new ErrorCode(1_050_003_000, "设备不存在");
    ErrorCode DEVICE_NAME_EXISTS = new ErrorCode(1_050_003_001, "设备名称在同一产品下必须唯一");
    ErrorCode DEVICE_GATEWAY_HAS_SUB = new ErrorCode(1_050_003_002, "网关设备存在已绑定的子设备，不允许删除");
    ErrorCode DEVICE_KEY_EXISTS = new ErrorCode(1_050_003_003, "设备标识已经存在");
    ErrorCode DEVICE_GATEWAY_NOT_EXISTS = new ErrorCode(1_050_003_004, "网关设备不存在");
    ErrorCode DEVICE_NOT_GATEWAY = new ErrorCode(1_050_003_005, "设备不是网关设备");
    ErrorCode DEVICE_IMPORT_LIST_IS_EMPTY = new ErrorCode(1_050_003_006, "导入设备数据不能为空！");
    ErrorCode DEVICE_DOWNSTREAM_FAILED_SERVER_ID_NULL = new ErrorCode(1_050_003_007, "下行设备消息失败，原因：设备未连接网关");
    ErrorCode DEVICE_SERIAL_NUMBER_EXISTS = new ErrorCode(1_050_003_008, "设备序列号已存在，序列号必须全局唯一");
    ErrorCode DEVICE_NOT_GATEWAY_SUB = new ErrorCode(1_050_003_009, "设备【{}/{}】不是网关子设备类型，无法绑定到网关");
    ErrorCode DEVICE_GATEWAY_BINDTO_EXISTS = new ErrorCode(1_050_003_010, "设备【{}/{}】已绑定到其他网关，请先解绑");
    // 拓扑管理相关错误码 1-050-003-100
    ErrorCode DEVICE_TOPO_PARAMS_INVALID = new ErrorCode(1_050_003_100, "拓扑管理参数无效");
    ErrorCode DEVICE_TOPO_SUB_DEVICE_USERNAME_INVALID = new ErrorCode(1_050_003_101, "子设备用户名格式无效");
    ErrorCode DEVICE_TOPO_SUB_DEVICE_AUTH_FAILED = new ErrorCode(1_050_003_102, "子设备认证失败");
    ErrorCode DEVICE_TOPO_SUB_NOT_BINDTO_GATEWAY = new ErrorCode(1_050_003_103, "子设备【{}/{}】未绑定到该网关");
    // 设备注册相关错误码 1-050-003-200
    ErrorCode DEVICE_SUB_REGISTER_PARAMS_INVALID = new ErrorCode(1_050_003_200, "子设备注册参数无效");
    ErrorCode DEVICE_SUB_REGISTER_PRODUCT_NOT_GATEWAY_SUB = new ErrorCode(1_050_003_201, "产品【{}】不是网关子设备类型");
    ErrorCode DEVICE_REGISTER_DISABLED = new ErrorCode(1_050_003_210, "该产品未开启动态注册功能");
    ErrorCode DEVICE_REGISTER_SECRET_INVALID = new ErrorCode(1_050_003_211, "产品密钥验证失败");
    ErrorCode DEVICE_REGISTER_ALREADY_EXISTS = new ErrorCode(1_050_003_212, "设备已存在，不允许重复注册");
    // 设备属性存储相关错误码 1-050-003-300
    ErrorCode DEVICE_PROPERTY_HISTORY_TIMES_INVALID = new ErrorCode(1_050_003_300, "设备属性历史的时间范围，必须包含开始、结束两个时间");
    ErrorCode DEVICE_PROPERTY_FIELD_NAME_INVALID = new ErrorCode(1_050_003_301, "属性标识符({}) 不合法，无法作为存储字段");
    ErrorCode DEVICE_PROPERTY_FIELD_NAME_RESERVED = new ErrorCode(1_050_003_302, "属性标识符({}) 与存储保留字段({}) 冲突");
    ErrorCode DEVICE_PROPERTY_FIELD_NAME_DUPLICATE = new ErrorCode(1_050_003_303, "属性标识符({}) 与({}) 的存储字段({}) 重复");
    // 设备消息相关错误码 1-050-003-400
    ErrorCode DEVICE_MESSAGE_RAW_PAYLOAD_INVALID = new ErrorCode(1_050_003_400, "透传载荷不合法：{}");
    ErrorCode DEVICE_MESSAGE_RAW_PROTOCOL_NOT_SUPPORTED = new ErrorCode(1_050_003_401, "协议({}) 不支持透传下发");
    ErrorCode DEVICE_MESSAGE_RAW_METHOD_RESERVED = new ErrorCode(1_050_003_402, "透传上报只能由网关创建");
    ErrorCode DEVICE_MESSAGE_PROPERTY_SET_PARAMS_INVALID = new ErrorCode(1_050_003_410, "属性设置参数需要是非空的属性 Map（属性标识符 → 属性值）");
    ErrorCode DEVICE_MESSAGE_PROPERTY_NOT_WRITABLE = new ErrorCode(1_050_003_411, "属性({}) 不存在或不可写（物模型读写类型需要为读写）");

    // ========== 产品分类 1-050-004-000 ==========
    ErrorCode PRODUCT_CATEGORY_NOT_EXISTS = new ErrorCode(1_050_004_000, "产品分类不存在");
    ErrorCode PRODUCT_CATEGORY_IS_DISABLE = new ErrorCode(1_050_004_001, "产品分类已停用");

    // ========== 设备分组 1-050-005-000 ==========
    ErrorCode DEVICE_GROUP_NOT_EXISTS = new ErrorCode(1_050_005_000, "设备分组不存在");
    ErrorCode DEVICE_GROUP_DELETE_FAIL_DEVICE_EXISTS = new ErrorCode(1_050_005_001, "设备分组下存在设备，不允许删除");
    ErrorCode DEVICE_GROUP_IS_DISABLE = new ErrorCode(1_050_005_002, "设备分组({})已停用");

    // ========== 设备 Modbus 配置 1-050-006-000 ==========
    ErrorCode DEVICE_MODBUS_CONFIG_NOT_EXISTS = new ErrorCode(1_050_006_000, "设备 Modbus 连接配置不存在");
    ErrorCode DEVICE_MODBUS_CONFIG_EXISTS = new ErrorCode(1_050_006_001, "设备 Modbus 连接配置已存在");
    ErrorCode DEVICE_MODBUS_CONFIG_IP_REQUIRED = new ErrorCode(1_050_006_002, "Client 模式下，IP 地址不能为空");
    ErrorCode DEVICE_MODBUS_CONFIG_PORT_REQUIRED = new ErrorCode(1_050_006_003, "Client 模式下，端口不能为空");
    ErrorCode DEVICE_MODBUS_CONFIG_TIMEOUT_REQUIRED = new ErrorCode(1_050_006_004, "Client 模式下，连接超时时间不能为空");
    ErrorCode DEVICE_MODBUS_CONFIG_RETRY_INTERVAL_REQUIRED = new ErrorCode(1_050_006_005, "Client 模式下，重试间隔不能为空");
    ErrorCode DEVICE_MODBUS_CONFIG_MODE_REQUIRED = new ErrorCode(1_050_006_006, "Server 模式下，工作模式不能为空");
    ErrorCode DEVICE_MODBUS_CONFIG_FRAME_FORMAT_REQUIRED = new ErrorCode(1_050_006_007, "Server 模式下，数据帧格式不能为空");

    // ========== 设备 Modbus 点位 1-050-007-000 ==========
    ErrorCode DEVICE_MODBUS_POINT_NOT_EXISTS = new ErrorCode(1_050_007_000, "设备 Modbus 点位配置不存在");
    ErrorCode DEVICE_MODBUS_POINT_EXISTS = new ErrorCode(1_050_007_001, "设备 Modbus 点位配置已存在");
    ErrorCode DEVICE_MODBUS_POINT_BIT_INDEX_INVALID = new ErrorCode(1_050_007_002,
            "位索引仅支持功能码 03/04、数据类型 BOOLEAN、寄存器数量为 1 的点位");

    // ========== 设备影子 1-050-007-100 ==========
    ErrorCode DEVICE_SHADOW_NOT_ENABLED = new ErrorCode(1_050_007_100, "设备影子未启用");
    ErrorCode DEVICE_SHADOW_VERSION_CONFLICT = new ErrorCode(1_050_007_101, "设备影子版本冲突");
    ErrorCode DEVICE_SHADOW_PROPERTY_COUNT_EXCEEDED = new ErrorCode(1_050_007_102, "设备影子属性数超过限制");

    // ========== OTA 固件相关 1-050-008-000 ==========

    ErrorCode OTA_FIRMWARE_NOT_EXISTS = new ErrorCode(1_050_008_000, "固件信息不存在");
    ErrorCode OTA_FIRMWARE_PRODUCT_VERSION_DUPLICATE = new ErrorCode(1_050_008_001, "产品版本号重复");
    ErrorCode OTA_FIRMWARE_DELETE_FAIL_TASK_IN_PROGRESS = new ErrorCode(1_050_008_002,
            "删除 OTA 固件失败，原因：存在进行中的升级任务");

    // ========== OTA 升级任务相关 1-050-008-100 ==========

    ErrorCode OTA_TASK_NOT_EXISTS = new ErrorCode(1_050_008_100, "升级任务不存在");
    ErrorCode OTA_TASK_CREATE_FAIL_NAME_DUPLICATE = new ErrorCode(1_050_008_101, "创建 OTA 任务失败，原因：任务名称重复");
    ErrorCode OTA_TASK_CREATE_FAIL_DEVICE_FIRMWARE_EXISTS = new ErrorCode(1_050_008_102,
            "创建 OTA 任务失败，原因：设备({})已经是该固件版本");
    ErrorCode OTA_TASK_CREATE_FAIL_DEVICE_OTA_IN_PROCESS = new ErrorCode(1_050_008_105,
            "创建 OTA 任务失败，原因：设备({})已经在升级中...");
    ErrorCode OTA_TASK_CREATE_FAIL_DEVICE_EMPTY = new ErrorCode(1_050_008_103, "创建 OTA 任务失败，原因：没有可升级的设备");
    ErrorCode OTA_TASK_CANCEL_FAIL_STATUS_END = new ErrorCode(1_050_008_104, "取消 OTA 任务失败，原因：任务状态不是进行中");

    // ========== OTA 升级任务记录相关 1-050-008-200 ==========

    ErrorCode OTA_TASK_RECORD_NOT_EXISTS = new ErrorCode(1_050_008_200, "升级记录不存在");
    ErrorCode OTA_TASK_RECORD_CANCEL_FAIL_STATUS_ERROR = new ErrorCode(1_050_008_201, "取消 OTA 升级记录失败，原因：记录状态不是进行中");
    ErrorCode OTA_TASK_RECORD_UPDATE_PROGRESS_FAIL_NO_EXISTS = new ErrorCode(1_050_008_202, "更新 OTA 升级记录进度失败，原因：该设备没有进行中的升级记录");

    // ========== IoT 产品数据解析脚本 1-050-009-000 ==========
    ErrorCode PRODUCT_SCRIPT_TOO_LONG = new ErrorCode(1_050_009_000, "数据解析脚本不能超过 {} 字节");
    ErrorCode PRODUCT_SCRIPT_COMPILE_FAILED = new ErrorCode(1_050_009_001, "数据解析脚本语法错误：{}");
    ErrorCode PRODUCT_SCRIPT_EMPTY = new ErrorCode(1_050_009_002, "启用数据解析脚本时，脚本内容不能为空");
    ErrorCode PRODUCT_SCRIPT_DEBUG_BUSY = new ErrorCode(1_050_009_003, "脚本调试繁忙或已熔断，请稍后再试");

    // ========== IoT 数据流转规则 1-050-010-000 ==========
    ErrorCode DATA_RULE_NOT_EXISTS = new ErrorCode(1_050_010_000, "数据流转规则不存在");
    ErrorCode DATA_RULE_NAME_EXISTS = new ErrorCode(1_050_010_001, "数据流转规则名称已存在");

    // ========== IoT 数据流转目的 1-050-011-000 ==========
    ErrorCode DATA_SINK_NOT_EXISTS = new ErrorCode(1_050_011_000, "数据桥梁不存在");
    ErrorCode DATA_SINK_DELETE_FAIL_USED_BY_RULE = new ErrorCode(1_050_011_001, "数据流转目的正在被数据流转规则使用，无法删除");
    ErrorCode DATA_SINK_NAME_EXISTS = new ErrorCode(1_050_011_002, "数据流转目的名称已存在");
    ErrorCode DATA_SINK_DEVICE_PROTOCOL_NOT_SUPPORTED = new ErrorCode(1_050_011_003, "目标产品的接入协议({})不支持转发到设备");
    ErrorCode DATA_SINK_DEVICE_GATEWAY_SUB_NOT_SUPPORTED = new ErrorCode(1_050_011_004, "目标产品是网关子设备类型，不支持转发到设备");
    ErrorCode DATA_SINK_DEVICE_PRODUCT_NOT_MATCH = new ErrorCode(1_050_011_005, "目标设备不属于所选的产品");
    ErrorCode DATA_SINK_IS_DISABLE = new ErrorCode(1_050_011_006, "数据流转目的({})已停用");

    // ========== IoT 场景联动 1-050-012-000 ==========
    ErrorCode RULE_SCENE_NOT_EXISTS = new ErrorCode(1_050_012_000, "场景联动不存在");
    ErrorCode RULE_SCENE_IS_DISABLE = new ErrorCode(1_050_012_001, "场景联动({})已停用");

    // ========== IoT 告警配置 1-050-013-000 ==========
    ErrorCode ALERT_CONFIG_NOT_EXISTS = new ErrorCode(1_050_013_000, "IoT 告警配置不存在");
    ErrorCode ALERT_CONFIG_SMS_TEMPLATE_REQUIRED = new ErrorCode(1_050_013_001, "已选择短信接收方式，短信模板不能为空");
    ErrorCode ALERT_CONFIG_MAIL_TEMPLATE_REQUIRED = new ErrorCode(1_050_013_002, "已选择邮件接收方式，邮件模板不能为空");
    ErrorCode ALERT_CONFIG_NOTIFY_TEMPLATE_REQUIRED = new ErrorCode(1_050_013_003, "已选择站内信接收方式，站内信模板不能为空");

    // ========== IoT 告警记录 1-050-014-000 ==========
    ErrorCode ALERT_RECORD_NOT_EXISTS = new ErrorCode(1_050_014_000, "IoT 告警记录不存在");

    // ========== 设备 OPC UA 配置 1-050-015-000 ==========
    ErrorCode DEVICE_OPC_UA_CONFIG_NOT_EXISTS = new ErrorCode(1_050_015_000, "设备 OPC UA 连接配置不存在");
    ErrorCode DEVICE_OPC_UA_CONFIG_PROTOCOL_INVALID = new ErrorCode(1_050_015_001, "产品协议不是 OPC UA Client，不能配置 OPC UA 连接和点位");
    ErrorCode DEVICE_OPC_UA_DOWNSTREAM_NOT_SUPPORTED = new ErrorCode(1_050_015_100,
            "OPC UA 设备只支持属性设置下发，不支持服务调用、透传、配置推送、OTA 等下行消息");
    ErrorCode DEVICE_OPC_UA_POINT_NOT_WRITABLE = new ErrorCode(1_050_015_101, "属性({}) 没有启用且可写的 OPC UA 点位");

    // ========== 设备 OPC UA 点位 1-050-016-000 ==========
    ErrorCode DEVICE_OPC_UA_POINT_NOT_EXISTS = new ErrorCode(1_050_016_000, "设备 OPC UA 点位配置不存在");
    ErrorCode DEVICE_OPC_UA_POINT_EXISTS = new ErrorCode(1_050_016_001, "该物模型属性已配置 OPC UA 点位");
    ErrorCode DEVICE_OPC_UA_POINT_THING_MODEL_INVALID = new ErrorCode(1_050_016_002, "物模型不是该设备所属产品的属性");
    ErrorCode DEVICE_OPC_UA_POINT_NODE_ID_INVALID = new ErrorCode(1_050_016_003, "NodeId 格式不正确：{}");
    ErrorCode DEVICE_OPC_UA_POINT_DEVICE_MISMATCH = new ErrorCode(1_050_016_004, "点位不属于该设备，不能修改");
    ErrorCode DEVICE_OPC_UA_POINT_WRITABLE_INVALID = new ErrorCode(1_050_016_005, "物模型属性为只读，点位不能设为可写");

    // ========== OPC UA Server 配置 1-050-017-000 ==========
    ErrorCode OPC_UA_SERVER_CONFIG_NOT_EXISTS = new ErrorCode(1_050_017_000, "OPC UA Server 配置不存在");
    ErrorCode OPC_UA_SERVER_CONFIG_CREDENTIAL_ALIAS_EXISTS = new ErrorCode(1_050_017_001, "凭据别名已被其它 OPC UA Server 配置使用");
    ErrorCode OPC_UA_SERVER_CONFIG_HAS_NODES = new ErrorCode(1_050_017_002, "OPC UA Server 配置下还有节点，不能删除");

    // ========== OPC UA Server 节点 1-050-018-000 ==========
    ErrorCode OPC_UA_SERVER_NODE_NOT_EXISTS = new ErrorCode(1_050_018_000, "OPC UA Server 节点不存在");
    ErrorCode OPC_UA_SERVER_NODE_BROWSE_NAME_EXISTS = new ErrorCode(1_050_018_001, "该配置下已存在相同浏览名称的节点");
    ErrorCode OPC_UA_SERVER_NODE_EXISTS = new ErrorCode(1_050_018_002, "该设备属性已在此配置下暴露为节点");
    ErrorCode OPC_UA_SERVER_NODE_THING_MODEL_INVALID = new ErrorCode(1_050_018_003, "物模型不是该设备所属产品的属性");
    ErrorCode OPC_UA_SERVER_NODE_CONFIG_MISMATCH = new ErrorCode(1_050_018_004, "节点不属于该配置，不能修改");

}
