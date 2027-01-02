package cn.iocoder.yudao.module.survey.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyNetworkUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyNetworkUtilsTest {

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0", "10.0.0.1", "100.100.100.200", "127.0.0.1", "169.254.169.254", "172.16.0.1",
            "192.0.0.192", "192.168.1.1", "198.18.0.1", "224.0.0.1", "255.255.255.255", "::", "::1", "::127.0.0.1",
            "::ffff:10.0.0.1", "64:ff9b::7f00:1", "fc00::1", "fd00:ec2::254", "fe80::1", "ff02::1", "2001::1",
            "2002:7f00:1::1"})
    public void testIsPublicAddress_intranet(String ip) throws Exception {
        assertFalse(SurveyNetworkUtils.isPublicAddress(InetAddress.getByName(ip)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.1.1.1", "100.63.0.1", "106.14.26.226", "172.32.0.1", "192.1.0.1", "198.20.0.1",
            "223.5.5.5", "2400:3200::1", "2606:4700::1111"})
    public void testIsPublicAddress_public(String ip) throws Exception {
        assertTrue(SurveyNetworkUtils.isPublicAddress(InetAddress.getByName(ip)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.1", "10.255.255.255", "172.16.0.1", "172.31.255.255", "192.168.1.1",
            "::ffff:10.0.0.1", "fc00::1", "fd12:3456::1"})
    public void testIsPrivateAddress(String ip) throws Exception {
        assertTrue(SurveyNetworkUtils.isPrivateAddress(InetAddress.getByName(ip)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost/a", "http://api.localhost/a", "http://127.0.0.1:8080/a", "http://127.1/a",
            "http://2130706433/a", "http://[::1]/a", "http://[::ffff:127.0.0.1]/a", "http://169.254.169.254/latest",
            "http://[::ffff:169.254.169.254]/latest", "http://[fe80::1]/a", "http://[fd00:ec2::254]/latest",
            "http://[fd20:ce::254]/latest", "http://100.100.100.200/latest", "http://0.0.0.0/a", "http://[::]/a",
            "http://224.0.0.1/a", "http://[ff02::1]/a", "http://[64:ff9b::7f00:1]/a", "http://[2002:7f00:1::1]/a"})
    public void testIsForbiddenUrl_always(String url) {
        // 调用，并断言：不论是否放行私网，都禁止访问
        assertTrue(SurveyNetworkUtils.isForbiddenUrl(url, false));
        assertTrue(SurveyNetworkUtils.isForbiddenUrl(url, true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://10.0.0.1/a", "http://172.16.0.1/a", "http://192.168.0.1/a",
            "http://[::ffff:192.168.0.1]/a", "http://[fc00::1]/a"})
    public void testIsForbiddenUrl_private(String url) {
        // 调用，并断言：默认禁止，放行私网后允许
        assertTrue(SurveyNetworkUtils.isForbiddenUrl(url, false));
        assertFalse(SurveyNetworkUtils.isForbiddenUrl(url, true));
    }

    @Test
    public void testIsForbiddenUrl_public() {
        // 调用，并断言：公网 IP 允许；无法解析的域名由请求时提示
        assertFalse(SurveyNetworkUtils.isForbiddenUrl("https://1.1.1.1/a", false));
        assertFalse(SurveyNetworkUtils.isForbiddenUrl("https://survey.invalid/a", false));
    }

    @Test
    public void testResolveAddressList() throws Exception {
        // 调用，并断言：建立连接时，按解析后的地址判断
        assertEquals(1, SurveyNetworkUtils.resolveAddressList("1.1.1.1", false).size());
        assertEquals(1, SurveyNetworkUtils.resolveAddressList("10.0.0.1", true).size());

        // 调用，并断言异常
        assertThrows(UnknownHostException.class, () -> SurveyNetworkUtils.resolveAddressList("10.0.0.1", false));
        assertThrows(UnknownHostException.class, () -> SurveyNetworkUtils.resolveAddressList("localhost", true));
    }

}
