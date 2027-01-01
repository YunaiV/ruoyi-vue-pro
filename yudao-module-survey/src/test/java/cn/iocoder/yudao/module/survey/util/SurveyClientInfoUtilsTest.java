package cn.iocoder.yudao.module.survey.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyClientInfoUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyClientInfoUtilsTest {

    private static final String WEBKIT = " AppleWebKit/537.36 (KHTML, like Gecko) ";
    private static final String WINDOWS = "Mozilla/5.0 (Windows NT 10.0; Win64; x64)" + WEBKIT;
    private static final String MAC = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)" + WEBKIT;
    private static final String IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_1 like Mac OS X)" + WEBKIT;
    private static final String ANDROID = "Mozilla/5.0 (Linux; Android 13; V2 Build/TP1A)" + WEBKIT;

    @Test
    public void testIsWechatBrowser() {
        assertTrue(SurveyClientInfoUtils.isWechatBrowser(IPHONE + "Mobile/15E148 MicroMessenger/8.0.49(0x18003137) NetType/WIFI"));
        assertTrue(SurveyClientInfoUtils.isWechatBrowser(ANDROID + "Chrome/116.0.0.0 micromessenger/8.0.49"));
        assertFalse(SurveyClientInfoUtils.isWechatBrowser(IPHONE + "Version/17.1 Mobile/15E148 Safari/604.1"));
        assertFalse(SurveyClientInfoUtils.isWechatBrowser(null));
    }

    @Test
    public void testGetIpRegion() {
        // 国内：省 + 市
        assertEquals("湖北省 襄阳市", SurveyClientInfoUtils.getIpRegion("120.202.4.50"));
        assertEquals("江西省 宜春市", SurveyClientInfoUtils.getIpRegion(" 120.203.123.250 "));
        // 直辖市：省、市同名，只保留一级
        assertEquals("上海市", SurveyClientInfoUtils.getIpRegion("202.96.209.5"));
        // 海外：国家
        assertEquals("美国", SurveyClientInfoUtils.getIpRegion("8.8.8.8"));
        // 内网
        assertEquals("内网IP", SurveyClientInfoUtils.getIpRegion("127.0.0.1"));
        assertEquals("内网IP", SurveyClientInfoUtils.getIpRegion("192.168.1.1"));
        assertEquals("内网IP", SurveyClientInfoUtils.getIpRegion("localhost"));
        assertEquals("内网IP", SurveyClientInfoUtils.getIpRegion("::1"));
        assertEquals("内网IP", SurveyClientInfoUtils.getIpRegion("0:0:0:0:0:0:0:1"));
        // 未收录的公网 IP：不当成内网
        assertNull(SurveyClientInfoUtils.getIpRegion("32.0.0.1"));
        // 空、IPv6、非法 IP
        assertNull(SurveyClientInfoUtils.getIpRegion(null));
        assertNull(SurveyClientInfoUtils.getIpRegion(" "));
        assertNull(SurveyClientInfoUtils.getIpRegion("240e::1"));
        assertNull(SurveyClientInfoUtils.getIpRegion("999.1.1.1"));
        assertNull(SurveyClientInfoUtils.getIpRegion("abc"));
    }

    @Test
    public void testGetProvinceName() {
        // 国内：省
        assertEquals("湖北省", SurveyClientInfoUtils.getProvinceName("120.202.4.50"));
        assertEquals("上海市", SurveyClientInfoUtils.getProvinceName("202.96.209.5"));
        // 没有省份：国家、内网
        assertEquals("美国", SurveyClientInfoUtils.getProvinceName("8.8.8.8"));
        assertEquals("内网IP", SurveyClientInfoUtils.getProvinceName("127.0.0.1"));
        assertEquals("内网IP", SurveyClientInfoUtils.getProvinceName("::1"));
        // 未收录、空、IPv6、非法 IP
        assertNull(SurveyClientInfoUtils.getProvinceName("32.0.0.1"));
        assertNull(SurveyClientInfoUtils.getProvinceName(null));
        assertNull(SurveyClientInfoUtils.getProvinceName(""));
        assertNull(SurveyClientInfoUtils.getProvinceName("240e::1"));
        assertNull(SurveyClientInfoUtils.getProvinceName("1.2.3"));
    }

    @Test
    public void testGetOsName_getBrowserName() {
        // 主流系统与浏览器
        assertClient("Windows", "Chrome", WINDOWS + "Chrome/120.0.0.0 Safari/537.36");
        assertClient("macOS", "Safari", MAC + "Version/17.1 Safari/605.1.15");
        assertClient("Linux", "Firefox", "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0");
        assertClient("Windows", "Edge", WINDOWS + "Chrome/120.0.0.0 Safari/537.36 Edg/120.0.0.0");
        assertClient("Windows", "Opera", WINDOWS + "Chrome/120.0.0.0 Safari/537.36 OPR/106.0.0.0");
        assertClient("iOS", "Firefox", IPHONE + "FxiOS/120.0 Mobile/15E148 Safari/605.1.15");
        assertClient("iOS", "Safari", "Mozilla/5.0 (iPad; CPU OS 16_0 like Mac OS X)" + WEBKIT
                + "Version/16.0 Mobile/15E148 Safari/604.1");
        // App 内置浏览器；企业微信的 UA 也带微信标识
        assertClient("iOS", "微信", IPHONE + "Mobile/15E148 MicroMessenger/8.0.43");
        assertClient("Windows", "企业微信", WINDOWS + "Chrome/108.0 Safari/537.36 wxwork/4.1.10 MicroMessenger/7.0.1");
        assertClient("Android", "钉钉", ANDROID + "Chrome/100.0.0.0 Mobile Safari/537.36 AliApp(DingTalk/7.0.40)");
        assertClient("macOS", "飞书", MAC + "Chrome/110.0 Safari/537.36 Lark/6.0 LarkLocale/zh_CN");
        assertClient("Android", "QQ浏览器", ANDROID + "Version/4.0 Chrome/98.0 MQQBrowser/13.0 Mobile Safari/537.36");
        // 鸿蒙：兼容安卓的 UA 也带 Android 标识
        assertClient("HarmonyOS", "Chrome", "Mozilla/5.0 (Linux; Android 10; HarmonyOS; NOH-AN00)" + WEBKIT
                + "Chrome/99.0 Mobile Safari/537.36");
        assertClient("HarmonyOS", "Chrome", "Mozilla/5.0 (Phone; OpenHarmony 5.0)" + WEBKIT
                + "Chrome/114.0.0.0 Safari/537.36 ArkWeb/4.1.6.1 Mobile");
        // 无法识别、空
        assertClient("其他", "其他", "curl/8.0");
        assertClient(null, null, null);
        assertClient(null, null, " ");
    }

    private static void assertClient(String os, String browser, String userAgent) {
        assertEquals(os, SurveyClientInfoUtils.getOsName(userAgent), userAgent);
        assertEquals(browser, SurveyClientInfoUtils.getBrowserName(userAgent), userAgent);
    }

}
