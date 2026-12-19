package cn.iocoder.yudao.module.iot.dal.redis;

import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDevicePropertyDO;

/**
 * IoT Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 设备属性的数据缓存，采用 HASH 结构
     * <p>
     * KEY 格式：iot:device_property:{deviceId}
     * HASH KEY：identifier 属性标识
     * VALUE 数据类型：String(JSON) {@link IotDevicePropertyDO}
     */
    String DEVICE_PROPERTY = "iot:device_property:%d";

    /**
     * 设备影子数据缓存，采用 STRING 结构
     * <p>
     * 影子缓存：DB 为准，Redis 仅作读缓存（cache-aside），写后失效，过期时间 60 秒。
     * KEY 格式：iot:device_shadow:{deviceId}
     * VALUE 数据类型：String(JSON) {@link cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceShadowDO}
     */
    String DEVICE_SHADOW = "iot:device_shadow:%d";

    /**
     * 设备的最后上报时间，采用 ZSET 结构
     *
     * KEY 格式：iot:device_report_times
     * MEMBER：{deviceId}
     * SCORE：上报时间
     */
    String DEVICE_REPORT_TIMES = "iot:device_report_times";

    /**
     * 设备关联的网关 serverId 缓存，采用 HASH 结构
     *
     * KEY 格式：iot:device_server_id
     * HASH KEY：{deviceId}
     * VALUE 数据类型：String serverId
     */
    String DEVICE_SERVER_ID = "iot:device_server_id";

    /**
     * 设备信息的数据缓存，使用 Spring Cache 操作（忽略租户）
     *
     * KEY 格式 1：iot:device:{id}
     * KEY 格式 2：iot:device:{productKey}_{deviceName}
     * VALUE 数据类型：String(JSON)
     */
    String DEVICE = "iot:device";

    /**
     * 产品信息的数据缓存，使用 Spring Cache 操作（忽略租户）
     *
     * KEY 格式：iot:product:{id}
     * VALUE 数据类型：String(JSON)
     */
    String PRODUCT = "iot:product";

    /**
     * 物模型的数据缓存，使用 Spring Cache 操作（忽略租户）
     *
     * KEY 格式：iot:thing_model_list:{productId}
     * VALUE 数据类型：String 数组(JSON)，即 {@link cn.iocoder.yudao.module.iot.dal.dataobject.thingmodel.IotThingModelDO} 列表
     */
    String THING_MODEL_LIST = "iot:thing_model_list";

    /**
     * 数据流转规则的数据缓存，使用 Spring Cache 操作
     *
     * KEY 格式：iot:data_rule_list:{deviceId}_{method}_{identifier}，identifier 为空时为空字符串
     * VALUE 数据类型：String 数组(JSON)，即 {@link cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataRuleDO} 列表
     */
    String DATA_RULE_LIST = "iot:data_rule_list";

    /**
     * 数据目的的数据缓存，使用 Spring Cache 操作
     *
     * KEY 格式：iot:data_sink:{id}
     * VALUE 数据类型：String(JSON)，即 {@link cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO}
     */
    String DATA_SINK = "iot:data_sink";

    /**
     * 场景联动规则的数据缓存，使用 Spring Cache 操作
     * <p>
     * KEY 格式：iot:scene_rule_list:{productId}_{deviceId}
     * VALUE 数据类型：String 数组(JSON)，即 {@link cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotSceneRuleDO} 列表
     */
    String SCENE_RULE_LIST = "iot:scene_rule_list";

    /**
     * WebSocket 连接分布式锁
     * <p>
     * KEY 格式：websocket_connect_lock:${serverUrl}
     * 用于保证 WebSocket 重连操作的线程安全
     */
    String WEBSOCKET_CONNECT_LOCK = "iot:websocket_connect_lock:%s";

}
