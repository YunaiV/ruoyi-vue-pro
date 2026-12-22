package cn.iocoder.yudao.module.iot.core.enums;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Set;

/**
 * IoT 设备消息的方法枚举
 *
 * @author haohao
 */
@Getter
@AllArgsConstructor
public enum IotDeviceMessageMethodEnum implements ArrayValuable<String> {

    // ========== 设备状态 ==========

    STATE_UPDATE("thing.state.update", "设备状态更新", true),

    // TODO 芋艿：要不要加个 ping 消息；

    // ========== 拓扑管理 ==========
    // 可参考：https://help.aliyun.com/zh/iot/user-guide/manage-topological-relationships

    TOPO_ADD("thing.topo.add", "添加拓扑关系", true),
    TOPO_DELETE("thing.topo.delete", "删除拓扑关系", true),
    TOPO_GET("thing.topo.get", "获取拓扑关系", true),
    TOPO_CHANGE("thing.topo.change", "拓扑关系变更通知", false),

    // ========== 设备注册 ==========
    // 可参考：https://help.aliyun.com/zh/iot/user-guide/unique-certificate-per-product-verification

    DEVICE_REGISTER("thing.auth.register", "设备动态注册", true),
    SUB_DEVICE_REGISTER("thing.auth.register.sub", "子设备动态注册", true),

    // ========== 设备属性 ==========
    // 可参考：https://help.aliyun.com/zh/iot/user-guide/device-properties-events-and-services

    PROPERTY_POST("thing.property.post", "属性上报", true),
    PROPERTY_SET("thing.property.set", "属性设置", false),

    PROPERTY_PACK_POST("thing.event.property.pack.post", "批量上报（属性 + 事件 + 子设备）", true), // 网关独有

    // ========== 设备事件 ==========
    // 可参考：https://help.aliyun.com/zh/iot/user-guide/device-properties-events-and-services

    EVENT_POST("thing.event.post", "事件上报", true),

    // ========== 设备服务调用 ==========
    // 可参考：https://help.aliyun.com/zh/iot/user-guide/device-properties-events-and-services

    SERVICE_INVOKE("thing.service.invoke", "服务调用", false),

    // ========== 设备配置 ==========
    // 可参考：https://help.aliyun.com/zh/iot/user-guide/remote-configuration-1

    CONFIG_PUSH("thing.config.push", "配置推送", false),

    // ========== OTA 固件 ==========
    // 可参考：https://help.aliyun.com/zh/iot/user-guide/perform-ota-updates

    OTA_UPGRADE("thing.ota.upgrade", "OTA 固件信息推送", false),
    OTA_PROGRESS("thing.ota.progress", "OTA 升级进度上报", true),

    // ========== 设备影子 ==========

    SHADOW_UPDATE("thing.shadow.update", "设备影子更新", true),

    // ========== 透传 ==========

    RAW_POST("thing.raw.post", "透传上报", true), // 只能由网关的 raw 入口创建
    RAW_PUSH("thing.raw.push", "透传下发", false),

    // ========== 消息转发 ==========

    MESSAGE_FORWARD("thing.message.forward", "消息转发", false), // 数据流转「转发到设备」「转发到 Topic」使用

    ;

    public static final String[] ARRAYS = Arrays.stream(values()).map(IotDeviceMessageMethodEnum::getMethod)
            .toArray(String[]::new);

    /**
     * 不进行 reply 回复的方法集合
     */
    public static final Set<String> REPLY_DISABLED = SetUtils.asSet(
            STATE_UPDATE.getMethod(),
            OTA_PROGRESS.getMethod(), // 参考阿里云，OTA 升级进度上报，不进行回复
            SHADOW_UPDATE.getMethod(), // 设备影子由影子 Service 主动下发回复（thing/shadow/update_reply）
            RAW_POST.getMethod() // 透传原始消息（未解析为业务消息）只记日志
    );

    /**
     * 方法
     */
    private final String method;
    /**
     * 名称
     */
    private final String name;
    /**
     * 是否上行：true 为设备上报给平台，false 为平台下发给设备
     */
    private final Boolean upstream;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static IotDeviceMessageMethodEnum of(String method) {
        return ArrayUtil.firstMatch(item -> item.getMethod().equals(method),
                IotDeviceMessageMethodEnum.values());
    }

    public static boolean isReplyDisabled(String method) {
        return REPLY_DISABLED.contains(method);
    }

}
