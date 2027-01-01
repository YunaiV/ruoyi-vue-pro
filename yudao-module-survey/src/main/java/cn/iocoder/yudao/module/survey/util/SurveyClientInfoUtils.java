package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.lang.Validator;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.net.NetUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.useragent.UserAgentUtil;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.ip.core.Area;
import cn.iocoder.yudao.framework.ip.core.enums.AreaTypeEnum;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.framework.ip.core.utils.IPUtils;
import lombok.experimental.UtilityClass;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 答卷客户端信息工具类：由 IP 解析归属地，由浏览器 UA 解析操作系统与浏览器
 *
 * 匿名答卷必须先隐藏身份再解析，参见 {@link SurveyPrivacyUtils}
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyClientInfoUtils {

    /**
     * 内网 IP 的归属地
     */
    public static final String REGION_INNER = "内网IP";
    /**
     * 无法识别的操作系统、浏览器
     */
    public static final String NAME_OTHER = "其他";

    /**
     * 微信内置浏览器的 UA 标识
     */
    private static final String KEYWORD_WECHAT = "MicroMessenger";

    private static final String OS_HARMONY = "HarmonyOS";
    /**
     * 操作系统名称，Key 为 Hutool 的平台名
     */
    private static final Map<String, String> OS_NAMES = MapUtil.<String, String>builder()
            .put("Windows", "Windows").put("Mac", "macOS")
            .put("iPhone", "iOS").put("iPad", "iOS").put("iPod", "iOS")
            .put("Android", "Android").put("Linux", "Linux").build();

    /**
     * 优先按 UA 关键字识别的浏览器：App 容器，以及 Hutool 会误判的浏览器
     *
     * 按顺序匹配：企业微信的 UA 也带微信标识，微信的 UA 可能带 QQ 浏览器标识
     */
    private static final Map<String, String> BROWSER_KEYWORDS = MapUtil.builder(new LinkedHashMap<String, String>())
            .put("wxwork", "企业微信").put(KEYWORD_WECHAT, "微信").put("DingTalk", "钉钉")
            .put("Lark", "飞书").put("Feishu", "飞书").put("QQBrowser", "QQ浏览器")
            .put("OPR/", "Opera").put("FxiOS", "Firefox").build();
    /**
     * 浏览器名称，Key 为 Hutool 的浏览器名
     */
    private static final Map<String, String> BROWSER_NAMES = MapUtil.<String, String>builder()
            .put("MSEdge", "Edge").put("Chrome", "Chrome").put("Safari", "Safari")
            .put("Firefox", "Firefox").put("Opera", "Opera").build();

    /**
     * 是否为微信内置浏览器，企业微信也视为微信
     *
     * @param userAgent 浏览器 UA，可为空
     * @return 是否为微信内置浏览器
     */
    public static boolean isWechatBrowser(String userAgent) {
        return StrUtil.containsIgnoreCase(userAgent, KEYWORD_WECHAT);
    }

    /**
     * 获得 IP 归属地
     *
     * @param ip IP 地址
     * @return 归属地，如「浙江省 杭州市」「美国」「内网IP」；为空或无法解析时返回 null
     */
    public static String getIpRegion(String ip) {
        if (isInnerIp(ip)) {
            return REGION_INNER;
        }
        Area area = getArea(ip);
        if (area == null) {
            return null;
        }
        // 直辖市的省、市同名，只保留一级
        Area parent = area.getParent();
        return parent != null && area.getName().equals(parent.getName()) ? area.getName() : AreaUtils.format(area.getId());
    }

    /**
     * 获得 IP 所属的省份，用于地域分布统计
     *
     * @param ip IP 地址
     * @return 省份名，如「浙江省」；没有省份时为国家名或「内网IP」；为空或无法解析时返回 null
     */
    public static String getProvinceName(String ip) {
        if (isInnerIp(ip)) {
            return REGION_INNER;
        }
        Area area = getArea(ip);
        if (area == null) {
            return null;
        }
        Integer provinceId = AreaUtils.getParentIdByType(area.getId(), AreaTypeEnum.PROVINCE);
        return provinceId != null ? AreaUtils.getArea(provinceId).getName() : area.getName();
    }

    /**
     * 判断是否为本机或内网 IP；IP 库对内网与未收录的公网 IP 返回相同的结果，不能用来区分
     */
    private static boolean isInnerIp(String ip) {
        String address = StrUtil.trim(ip);
        return ObjectUtils.equalsAny(address, "localhost", "::1", "0:0:0:0:0:0:0:1")
                || (Validator.isIpv4(address) && NetUtil.isInnerIP(address));
    }

    /**
     * 获得公网 IP 对应的地区；为空、未收录或无法解析时返回 null
     */
    private static Area getArea(String ip) {
        if (StrUtil.isBlank(ip)) {
            return null;
        }
        try {
            Area area = IPUtils.getArea(ip);
            return area != null && ObjUtil.notEqual(area.getId(), Area.ID_GLOBAL) ? area : null;
        } catch (Exception ignored) {
            // IPv6、非法 IP 没有归属地，不影响答卷的查询与统计
            return null;
        }
    }

    /**
     * 由浏览器 UA 识别操作系统
     *
     * @param userAgent 浏览器 UA
     * @return 操作系统名；没有 UA 时返回 null，无法识别时返回「其他」
     */
    public static String getOsName(String userAgent) {
        if (StrUtil.isBlank(userAgent)) {
            return null;
        }
        // 兼容安卓的鸿蒙 UA 同时带有 Android 标识，需要优先识别
        if (StrUtil.containsAnyIgnoreCase(userAgent, "HarmonyOS", "OpenHarmony")) {
            return OS_HARMONY;
        }
        return OS_NAMES.getOrDefault(UserAgentUtil.parse(userAgent).getPlatform().getName(), NAME_OTHER);
    }

    /**
     * 由浏览器 UA 识别浏览器，包括微信、钉钉等 App 内置的浏览器
     *
     * @param userAgent 浏览器 UA
     * @return 浏览器名；没有 UA 时返回 null，无法识别时返回「其他」
     */
    public static String getBrowserName(String userAgent) {
        if (StrUtil.isBlank(userAgent)) {
            return null;
        }
        for (Map.Entry<String, String> entry : BROWSER_KEYWORDS.entrySet()) {
            if (StrUtil.containsIgnoreCase(userAgent, entry.getKey())) {
                return entry.getValue();
            }
        }
        return BROWSER_NAMES.getOrDefault(UserAgentUtil.parse(userAgent).getBrowser().getName(), NAME_OTHER);
    }

}
