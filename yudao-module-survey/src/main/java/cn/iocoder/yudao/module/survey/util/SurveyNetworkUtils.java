package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.StrUtil;
import com.google.common.annotations.VisibleForTesting;
import lombok.experimental.UtilityClass;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

/**
 * 网络安全工具类：服务端请求用户填写的地址时，避免借服务器探测内网或读取云主机元数据
 *
 * 地址分为三类：公网地址允许访问；私网地址默认禁止，可由调用方放行；回环、链路本地（含云主机元数据）、未指定、组播与保留地址始终禁止
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyNetworkUtils {

    /**
     * 位于 IPv6 私网网段的云主机元数据地址，放行私网时也不能访问；依次为 AWS、GCP
     */
    private static final List<String> METADATA_IPV6_ADDRESSES = Arrays.asList(
            "fd00:ec2:0:0:0:0:0:254", "fd20:ce:0:0:0:0:0:254");

    /**
     * 构建 HTTP 客户端：不跟随重定向、不使用代理；建立连接时只使用校验过的地址，避免校验后域名又解析到内网
     *
     * 地址的主机为 IP 时不经过域名解析，因此发送前仍须使用 {@link #isForbiddenUrl(String, boolean)} 校验
     *
     * @param timeout 请求的总超时时间，包含建立连接与读取响应
     * @param allowPrivate 是否允许访问私网地址
     * @return HTTP 客户端
     */
    public static OkHttpClient buildHttpClient(Duration timeout, boolean allowPrivate) {
        return new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false).proxy(Proxy.NO_PROXY)
                .dns(host -> resolveAddressList(host, allowPrivate))
                .callTimeout(timeout).connectTimeout(timeout).readTimeout(timeout).writeTimeout(timeout).build();
    }

    /**
     * 判断地址是否指向禁止访问的主机，会解析域名；域名无法解析时视为否，由请求时提示
     *
     * @param url http(s) 地址，须能被 {@link HttpUrl#parse(String)} 解析
     * @param allowPrivate 是否允许访问私网地址
     * @return 是否禁止访问
     */
    public static boolean isForbiddenUrl(String url, boolean allowPrivate) {
        String host = HttpUrl.parse(url).host();
        if (isForbiddenHost(host, allowPrivate)) {
            return true;
        }
        try {
            return !Arrays.stream(InetAddress.getAllByName(host))
                    .allMatch(address -> isAllowedAddress(address, allowPrivate));
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /**
     * 判断主机是否为 localhost 或禁止访问的 IP；不解析域名，其它域名在请求时解析后再校验
     *
     * @param host 主机，须由 {@link HttpUrl} 解析得到
     * @param allowPrivate 是否允许访问私网地址
     * @return 是否禁止访问
     */
    public static boolean isForbiddenHost(String host, boolean allowPrivate) {
        if (StrUtil.equalsIgnoreCase(host, "localhost") || StrUtil.endWithIgnoreCase(host, ".localhost")) {
            return true;
        }
        // 只有 IP 才会包含冒号，或全部由数字与点组成
        if (!host.contains(":") && !host.matches("[\\d.]+")) {
            return false;
        }
        try {
            return !isAllowedAddress(InetAddress.getByName(host), allowPrivate);
        } catch (UnknownHostException e) {
            return true;
        }
    }

    /**
     * 解析域名，任一地址禁止访问时拒绝
     */
    @VisibleForTesting
    static List<InetAddress> resolveAddressList(String host, boolean allowPrivate) throws UnknownHostException {
        List<InetAddress> addresses = Arrays.asList(InetAddress.getAllByName(host));
        for (InetAddress address : addresses) {
            if (!isAllowedAddress(address, allowPrivate)) {
                throw new UnknownHostException("禁止访问内网地址");
            }
        }
        return addresses;
    }

    private static boolean isAllowedAddress(InetAddress address, boolean allowPrivate) {
        return isPublicAddress(address) || (allowPrivate && isPrivateAddress(address));
    }

    /**
     * 判断是否为公网地址；回环、内网、链路本地（含云主机元数据）、运营商内网、保留与组播地址都不是
     */
    @VisibleForTesting
    public static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 0xFF;
        int second = bytes[1] & 0xFF;
        int third = bytes[2] & 0xFF;
        if (address instanceof Inet4Address) {
            return first != 0 && first < 224
                    && !(first == 100 && second >= 64 && second < 128)
                    && !(first == 192 && second == 0 && third == 0)
                    && !(first == 198 && (second == 18 || second == 19));
        }
        // IPv6 只允许 2000::/3 全球单播地址，并排除能嵌入 IPv4 地址的 6to4（2002::/16）与 Teredo（2001::/32）
        boolean globalUnicast = (first & 0xE0) == 0x20;
        boolean sixToFour = first == 0x20 && second == 0x02;
        boolean teredo = first == 0x20 && second == 0x01 && third == 0 && bytes[3] == 0;
        return globalUnicast && !sixToFour && !teredo;
    }

    /**
     * 判断是否为私网地址：IPv4 为 10/8、172.16/12、192.168/16，IPv6 为 fc00::/7 且不是云主机元数据
     */
    @VisibleForTesting
    static boolean isPrivateAddress(InetAddress address) {
        if (address instanceof Inet4Address) {
            return address.isSiteLocalAddress();
        }
        return address instanceof Inet6Address && (address.getAddress()[0] & 0xFE) == 0xFC
                && !METADATA_IPV6_ADDRESSES.contains(StrUtil.subBefore(address.getHostAddress(), "%", false));
    }

}
