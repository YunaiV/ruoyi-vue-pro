package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ReUtil;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.experimental.UtilityClass;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import java.time.Duration;

/**
 * 填写设备标识工具类：优先使用 Cookie；前后端跨域、Cookie 不可用时，使用前端传入的标识
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyDeviceUtils {

    /**
     * 保存设备标识的 Cookie 名
     */
    public static final String COOKIE_DEVICE_ID = "SURVEY_DEVICE_ID";

    /**
     * Cookie 的有效期
     */
    private static final Duration COOKIE_MAX_AGE = Duration.ofDays(365);
    /**
     * 设备标识的格式；标识会拼接到 Redis Key，不能包含其它字符
     */
    private static final String REGEX_DEVICE_ID = "^[0-9a-zA-Z_-]{16,64}$";

    /**
     * 获得设备标识
     *
     * @param request 请求
     * @param deviceId 前端传入的设备标识，可为空
     * @return 设备标识；Cookie 与传入值都不合法时返回 null
     */
    public static String getDeviceId(HttpServletRequest request, String deviceId) {
        String cookieDeviceId = getCookieDeviceId(request);
        if (cookieDeviceId != null) {
            return cookieDeviceId;
        }
        return isValid(deviceId) ? deviceId : null;
    }

    /**
     * 获得设备标识，不存在时生成；Cookie 中没有时写入 Cookie
     *
     * @param request 请求
     * @param response 响应
     * @param deviceId 前端传入的设备标识，可为空
     * @return 设备标识
     */
    public static String getOrCreateDeviceId(HttpServletRequest request, HttpServletResponse response, String deviceId) {
        // 1. Cookie 中已有时，直接使用
        String cookieDeviceId = getCookieDeviceId(request);
        if (cookieDeviceId != null) {
            return cookieDeviceId;
        }
        // 2. 沿用前端已有的标识，没有时生成，并写入 Cookie；Servlet 的 Cookie 不支持 SameSite，因此直接写响应头
        String newDeviceId = isValid(deviceId) ? deviceId : IdUtil.fastSimpleUUID();
        ResponseCookie cookie = ResponseCookie.from(COOKIE_DEVICE_ID, newDeviceId)
                .httpOnly(true).path("/").maxAge(COOKIE_MAX_AGE).sameSite("Lax").build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return newDeviceId;
    }

    private static String getCookieDeviceId(HttpServletRequest request) {
        Cookie cookie = ServletUtils.getCookie(request, COOKIE_DEVICE_ID);
        return cookie != null && isValid(cookie.getValue()) ? cookie.getValue() : null;
    }

    private static boolean isValid(String deviceId) {
        return ReUtil.isMatch(REGEX_DEVICE_ID, deviceId);
    }

}
