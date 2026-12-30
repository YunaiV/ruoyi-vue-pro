package cn.iocoder.yudao.module.survey.util;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyDeviceUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyDeviceUtilsTest {

    private static final String COOKIE_ID = "cookie-0123456789";
    private static final String PARAM_ID = "param_0123456789";

    @Test
    public void testGetDeviceId() {
        // 调用，并断言：优先使用 Cookie
        assertEquals(COOKIE_ID, SurveyDeviceUtils.getDeviceId(buildRequest(COOKIE_ID), PARAM_ID));

        // 调用，并断言：没有 Cookie，或 Cookie 不合法时，使用传入的标识
        assertEquals(PARAM_ID, SurveyDeviceUtils.getDeviceId(buildRequest(null), PARAM_ID));
        assertEquals(PARAM_ID, SurveyDeviceUtils.getDeviceId(buildRequest("a:b"), PARAM_ID));

        // 调用，并断言：都不合法
        assertNull(SurveyDeviceUtils.getDeviceId(buildRequest(null), null));
        assertNull(SurveyDeviceUtils.getDeviceId(buildRequest(null), "short"));
        assertNull(SurveyDeviceUtils.getDeviceId(buildRequest(null), PARAM_ID + ":*"));
    }

    @Test
    public void testGetOrCreateDeviceId_cookie() {
        // 准备参数
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用
        String deviceId = SurveyDeviceUtils.getOrCreateDeviceId(buildRequest(COOKIE_ID), response, PARAM_ID);
        // 断言：不重复写入
        assertEquals(COOKIE_ID, deviceId);
        assertNull(response.getHeader(HttpHeaders.SET_COOKIE));
    }

    @Test
    public void testGetOrCreateDeviceId_param() {
        // 准备参数
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用
        String deviceId = SurveyDeviceUtils.getOrCreateDeviceId(buildRequest(null), response, PARAM_ID);
        // 断言：沿用传入的标识，并写入 Cookie
        assertEquals(PARAM_ID, deviceId);
        String cookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(cookie);
        assertTrue(cookie.startsWith("SURVEY_DEVICE_ID=" + PARAM_ID + ";"));
        assertTrue(cookie.contains("Path=/"));
        assertTrue(cookie.contains("Max-Age=31536000"));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Lax"));
    }

    @Test
    public void testGetOrCreateDeviceId_generate() {
        // 准备参数
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用：传入的标识不合法
        String deviceId = SurveyDeviceUtils.getOrCreateDeviceId(buildRequest(null), response, "a b");
        // 断言
        assertTrue(deviceId.matches("[0-9a-f]{32}"));
        String cookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(cookie);
        assertTrue(cookie.startsWith("SURVEY_DEVICE_ID=" + deviceId + ";"));
    }

    private static MockHttpServletRequest buildRequest(String cookieValue) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (cookieValue != null) {
            request.setCookies(new Cookie(SurveyDeviceUtils.COOKIE_DEVICE_ID, cookieValue));
        }
        return request;
    }

}
