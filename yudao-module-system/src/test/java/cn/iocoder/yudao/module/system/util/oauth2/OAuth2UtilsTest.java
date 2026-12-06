package cn.iocoder.yudao.module.system.util.oauth2;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link OAuth2Utils} 的单元测试类
 *
 * @author 芋道源码
 */
public class OAuth2UtilsTest {

    @Test
    public void testBuildAuthorizationCodeRedirectUri() {
        // 准备参数
        String redirectUri = "https://www.iocoder.cn/callback";
        String authorizationCode = "test_code";
        String state = "test_state";

        // 调用
        String result = OAuth2Utils.buildAuthorizationCodeRedirectUri(redirectUri, authorizationCode, state);
        // 断言
        assertEquals("https://www.iocoder.cn/callback?code=test_code&state=test_state", result);
    }

    @Test
    public void testBuildAuthorizationCodeRedirectUri_stateNull() {
        // 准备参数
        String redirectUri = "https://www.iocoder.cn/callback?from=yudao";

        // 调用
        String result = OAuth2Utils.buildAuthorizationCodeRedirectUri(redirectUri, "test_code", null);
        // 断言：保留原有参数，且不拼接 state
        assertEquals("https://www.iocoder.cn/callback?from=yudao&code=test_code", result);
    }

    @Test
    public void testBuildImplicitRedirectUri() {
        // 准备参数
        String redirectUri = "https://www.iocoder.cn/callback";
        List<String> scopes = Arrays.asList("user.read", "user.write");
        Map<String, Object> additionalInformation = new HashMap<>();
        additionalInformation.put("tenant", "yudao");
        additionalInformation.put("ignored", null);

        // 调用
        String result = OAuth2Utils.buildImplicitRedirectUri(redirectUri, "test_token", "test_state",
                null, scopes, additionalInformation);
        // 断言：令牌放在 fragment 中，附加信息去掉 extra_ 前缀，值为 null 的附加信息不拼接
        assertEquals("https://www.iocoder.cn/callback#access_token=test_token&token_type=bearer"
                + "&state=test_state&scope=user.read%20user.write&tenant=yudao", result);
    }

    @Test
    public void testBuildImplicitRedirectUri_expiresIn() {
        // 准备参数
        LocalDateTime expireTime = LocalDateTime.now().plusSeconds(3600);

        // 调用
        String result = OAuth2Utils.buildImplicitRedirectUri("https://www.iocoder.cn/callback", "test_token",
                null, expireTime, Collections.<String>emptyList(), Collections.<String, Object>emptyMap());
        // 断言：没有 state、scope 时不拼接，expires_in 为剩余秒数
        String prefix = "https://www.iocoder.cn/callback#access_token=test_token&token_type=bearer&expires_in=";
        assertTrue(result.startsWith(prefix), result);
        long expiresIn = Long.parseLong(result.substring(prefix.length()));
        assertTrue(expiresIn > 3590 && expiresIn <= 3600, String.valueOf(expiresIn));
    }

    @Test
    public void testBuildUnsuccessfulRedirect_code() {
        // 调用
        String result = OAuth2Utils.buildUnsuccessfulRedirect("https://www.iocoder.cn/callback", "code",
                "test_state", "access_denied", "User denied access");
        // 断言：授权码模式，错误信息拼接在 query 中
        assertEquals("https://www.iocoder.cn/callback?error=access_denied"
                + "&error_description=User%20denied%20access&state=test_state", result);
    }

    @Test
    public void testBuildUnsuccessfulRedirect_token() {
        // 调用
        String result = OAuth2Utils.buildUnsuccessfulRedirect("https://www.iocoder.cn/callback", "token",
                null, "access_denied", "User denied access");
        // 断言：简化模式，错误信息拼接在 fragment 中
        assertEquals("https://www.iocoder.cn/callback#error=access_denied"
                + "&error_description=User%20denied%20access", result);
    }

    @Test
    public void testBuildScopes() {
        // 调用
        List<String> scopes = OAuth2Utils.buildScopes("user.read user.write");
        String scopeStr = OAuth2Utils.buildScopeStr(scopes);
        // 断言
        assertEquals(Arrays.asList("user.read", "user.write"), scopes);
        assertEquals("user.read user.write", scopeStr);
    }

}
