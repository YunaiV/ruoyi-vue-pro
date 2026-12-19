package cn.iocoder.yudao.module.iot.core.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.crypto.digest.HmacAlgorithm;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceAuthReqDTO;
import cn.iocoder.yudao.module.iot.core.topic.IotDeviceIdentity;

/**
 * IoT 设备【认证】的工具类，参考阿里云
 *
 * @see <a href="https://help.aliyun.com/zh/iot/user-guide/how-do-i-obtain-mqtt-parameters-for-authentication">如何计算 MQTT 签名参数</a>
 */
public class IotDeviceAuthUtils {

    /**
     * 生成设备的认证三元组：clientId、username、password
     *
     * @param productKey   产品标识
     * @param deviceName   设备名称
     * @param deviceSecret 设备密钥
     * @return 认证信息
     */
    public static IotDeviceAuthReqDTO getAuthInfo(String productKey, String deviceName, String deviceSecret) {
        String clientId = buildClientId(productKey, deviceName);
        String username = buildUsername(productKey, deviceName);
        String password = buildPassword(deviceSecret,
                buildContent(clientId, productKey, deviceName, deviceSecret));
        return new IotDeviceAuthReqDTO(clientId, username, password);
    }

    /**
     * 构建 clientId，格式为 productKey.deviceName
     */
    public static String buildClientId(String productKey, String deviceName) {
        return String.format("%s.%s", productKey, deviceName);
    }

    /**
     * 从 username 解析出设备标识，再构建 clientId
     *
     * @param username 用户名
     * @return clientId；username 格式不对时返回 null
     */
    public static String buildClientIdFromUsername(String username) {
        IotDeviceIdentity identity = parseUsername(username);
        if (identity == null) {
            return null;
        }
        return buildClientId(identity.getProductKey(), identity.getDeviceName());
    }

    /**
     * 构建 username，格式为 deviceName&amp;productKey
     */
    public static String buildUsername(String productKey, String deviceName) {
        return String.format("%s&%s", deviceName, productKey);
    }

    /**
     * 构建 password：以 deviceSecret 为密钥，对签名内容做 HmacSHA256，输出十六进制
     */
    public static String buildPassword(String deviceSecret, String content) {
        return DigestUtil.hmac(HmacAlgorithm.HmacSHA256, StrUtil.utf8Bytes(deviceSecret))
                .digestHex(content);
    }

    /**
     * 构建签名内容：clientId、deviceName、deviceSecret、productKey 按参数名升序拼接
     */
    private static String buildContent(String clientId, String productKey, String deviceName, String deviceSecret) {
        return "clientId" + clientId +
                "deviceName" + deviceName +
                "deviceSecret" + deviceSecret +
                "productKey" + productKey;
    }

    /**
     * 解析 username（deviceName&amp;productKey）得到设备标识
     *
     * @param username 用户名，不能为 null
     * @return 设备标识；格式不对时返回 null
     */
    public static IotDeviceIdentity parseUsername(String username) {
        String[] usernameParts = username.split("&");
        if (usernameParts.length != 2) {
            return null;
        }
        return new IotDeviceIdentity(usernameParts[1], usernameParts[0]);
    }

}
