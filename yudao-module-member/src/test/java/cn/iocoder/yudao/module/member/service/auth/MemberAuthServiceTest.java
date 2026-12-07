package cn.iocoder.yudao.module.member.service.auth;

import cn.iocoder.yudao.framework.common.biz.system.oauth2.OAuth2TokenCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.oauth2.dto.OAuth2AccessTokenRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.collection.ArrayUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.member.controller.app.auth.vo.AppAuthLoginReqVO;
import cn.iocoder.yudao.module.member.controller.app.auth.vo.AppAuthLoginRespVO;
import cn.iocoder.yudao.module.member.controller.app.auth.vo.AppAuthRegisterReqVO;
import cn.iocoder.yudao.module.member.controller.app.auth.vo.AppAuthSmsSendReqVO;
import cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO;
import cn.iocoder.yudao.module.member.service.user.MemberUserService;
import cn.iocoder.yudao.module.system.api.logger.LoginLogApi;
import cn.iocoder.yudao.module.system.api.logger.dto.LoginLogCreateReqDTO;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeSendReqDTO;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.social.SocialUserApi;
import cn.iocoder.yudao.module.system.enums.logger.LoginLogTypeEnum;
import cn.iocoder.yudao.module.system.enums.logger.LoginResultEnum;
import cn.iocoder.yudao.module.system.enums.oauth2.OAuth2ClientConstants;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.function.Consumer;

import static cn.hutool.core.util.RandomUtil.randomEle;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.AUTH_LOGIN_BAD_CREDENTIALS;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.AUTH_LOGIN_USER_DISABLED;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.AUTH_MOBILE_USED;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_MOBILE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

// TODO @芋艿：单测的 review，等逻辑都达成一致后
/**
 * {@link MemberAuthService} 的单元测试类
 *
 * @author 宋天
 */
public class MemberAuthServiceTest extends BaseMockitoUnitTest {

    private static final String MOBILE = "15601691300";
    private static final String PASSWORD = "yudao123";

    @InjectMocks
    private MemberAuthServiceImpl authService;

    @Mock
    private MemberUserService userService;
    @Mock
    private SmsCodeApi smsCodeApi;
    @Mock
    private LoginLogApi loginLogApi;
    @Mock
    private OAuth2TokenCommonApi oauth2TokenApi;
    @Mock
    private SocialUserApi socialUserApi;
    @Mock
    private SocialClientApi socialClientApi;

    @Test
    public void testLogin_userNotExists() {
        // 准备参数
        AppAuthLoginReqVO reqVO = AppAuthLoginReqVO.builder().mobile(MOBILE).password(PASSWORD).build();
        // mock 方法：账号不存在
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> authService.login(reqVO), AUTH_LOGIN_BAD_CREDENTIALS);
        // 断言：记录登录失败日志，不校验密码，不签发令牌
        assertLoginLog(null, LoginResultEnum.BAD_CREDENTIALS);
        verify(userService, never()).isPasswordMatch(anyString(), anyString());
        verifyNoTokenIssued();
    }

    @Test
    public void testLogin_badPassword() {
        // 准备参数
        AppAuthLoginReqVO reqVO = AppAuthLoginReqVO.builder().mobile(MOBILE).password(PASSWORD).build();
        // mock 方法：密码不匹配
        MemberUserDO user = randomUserDO(o -> o.setMobile(MOBILE).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(user);
        when(userService.isPasswordMatch(eq(PASSWORD), eq(user.getPassword()))).thenReturn(false);

        // 调用，并断言异常
        assertServiceException(() -> authService.login(reqVO), AUTH_LOGIN_BAD_CREDENTIALS);
        // 断言：记录登录失败日志，不签发令牌
        assertLoginLog(user.getId(), LoginResultEnum.BAD_CREDENTIALS);
        verifyNoTokenIssued();
    }

    @Test
    public void testLogin_userDisabled() {
        // 准备参数
        AppAuthLoginReqVO reqVO = AppAuthLoginReqVO.builder().mobile(MOBILE).password(PASSWORD).build();
        // mock 方法：密码正确，但用户被禁用
        MemberUserDO user = randomUserDO(o -> o.setMobile(MOBILE).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(user);
        when(userService.isPasswordMatch(eq(PASSWORD), eq(user.getPassword()))).thenReturn(true);

        // 调用，并断言异常
        assertServiceException(() -> authService.login(reqVO), AUTH_LOGIN_USER_DISABLED);
        // 断言：记录登录失败日志，不签发令牌
        assertLoginLog(user.getId(), LoginResultEnum.USER_DISABLED);
        verifyNoTokenIssued();
    }

    @Test
    public void testLogin_success() {
        // 准备参数
        AppAuthLoginReqVO reqVO = AppAuthLoginReqVO.builder().mobile(MOBILE).password(PASSWORD).build();
        // mock 方法：用户
        MemberUserDO user = randomUserDO(o -> o.setMobile(MOBILE).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(user);
        when(userService.isPasswordMatch(eq(PASSWORD), eq(user.getPassword()))).thenReturn(true);
        // mock 方法：令牌
        OAuth2AccessTokenRespDTO accessToken = new OAuth2AccessTokenRespDTO().setAccessToken("access-token")
                .setRefreshToken("refresh-token").setUserId(user.getId())
                .setUserType(UserTypeEnum.MEMBER.getValue()).setExpiresTime(LocalDateTime.of(2026, 1, 2, 3, 4, 5));
        when(oauth2TokenApi.createAccessToken(argThat(o -> user.getId().equals(o.getUserId())
                && UserTypeEnum.MEMBER.getValue().equals(o.getUserType())
                && OAuth2ClientConstants.CLIENT_ID_DEFAULT.equals(o.getClientId())))).thenReturn(accessToken);

        // 调用
        AppAuthLoginRespVO respVO = authService.login(reqVO);
        // 断言：返回结果
        assertEquals(user.getId(), respVO.getUserId());
        assertEquals("access-token", respVO.getAccessToken());
        assertEquals("refresh-token", respVO.getRefreshToken());
        assertEquals(LocalDateTime.of(2026, 1, 2, 3, 4, 5), respVO.getExpiresTime());
        assertNull(respVO.getOpenid());
        // 断言：登录日志、最后登录时间
        assertLoginLog(user.getId(), LoginResultEnum.SUCCESS);
        verify(userService).updateUserLogin(eq(user.getId()), isNull());
        verify(oauth2TokenApi).createAccessToken(any());
        verify(socialUserApi, never()).bindSocialUser(any());
        verifyNoInteractions(smsCodeApi);
    }

    // ========== register ==========

    @Test
    public void testRegister_mobileUsed() {
        // 准备参数
        AppAuthRegisterReqVO reqVO = new AppAuthRegisterReqVO().setMobile(MOBILE).setCode("9999")
                .setPassword(PASSWORD);
        // mock 方法（手机号已注册）
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(randomUserDO(o -> o.setMobile(MOBILE)));

        // 调用，并断言异常
        assertServiceException(() -> authService.register(reqVO), AUTH_MOBILE_USED);
        // 断言：不消费验证码，不创建用户，不发令牌
        verify(userService, never()).createUserForRegister(any(), any(), any(), any(), any());
        verify(oauth2TokenApi, never()).createAccessToken(any());
        verifyNoInteractions(smsCodeApi, loginLogApi);
    }

    @Test
    public void testRegister_success() {
        // 准备参数
        AppAuthRegisterReqVO reqVO = new AppAuthRegisterReqVO().setMobile(MOBILE).setCode("9999")
                .setNickname("芋道").setPassword(PASSWORD);
        // mock 方法（手机号未注册）
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(null);
        // mock 方法（创建用户）
        MemberUserDO user = randomUserDO(o -> o.setMobile(MOBILE).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.createUserForRegister(eq(MOBILE), eq("芋道"), eq(PASSWORD), isNull(), anyInt()))
                .thenReturn(user);
        // mock 方法（令牌）
        OAuth2AccessTokenRespDTO accessToken = new OAuth2AccessTokenRespDTO().setAccessToken("access-token")
                .setRefreshToken("refresh-token").setUserId(user.getId());
        when(oauth2TokenApi.createAccessToken(any())).thenReturn(accessToken);

        // 调用
        AppAuthLoginRespVO respVO = authService.register(reqVO);
        // 断言：返回结果
        assertEquals(user.getId(), respVO.getUserId());
        assertEquals("access-token", respVO.getAccessToken());
        // 断言：消费注册场景的验证码
        verify(smsCodeApi).useSmsCode(argThat((SmsCodeUseReqDTO o) -> MOBILE.equals(o.getMobile())
                && "9999".equals(o.getCode()) && SmsSceneEnum.MEMBER_REGISTER.getScene().equals(o.getScene())));
        // 断言：登录日志、最后登录时间
        verify(loginLogApi).createLoginLog(argThat((LoginLogCreateReqDTO o) -> user.getId().equals(o.getUserId())
                && LoginResultEnum.SUCCESS.getResult().equals(o.getResult())));
        verify(userService).updateUserLogin(eq(user.getId()), isNull());
    }

    // ========== sendSmsCode ==========

    @Test
    public void testSendSmsCode_registerMobileUsed() {
        // 准备参数
        AppAuthSmsSendReqVO reqVO = new AppAuthSmsSendReqVO().setMobile(MOBILE)
                .setScene(SmsSceneEnum.MEMBER_REGISTER.getScene());
        // mock 方法（手机号已注册）
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(randomUserDO());

        // 调用，并断言异常
        assertServiceException(() -> authService.sendSmsCode(null, reqVO), AUTH_MOBILE_USED);
        // 断言：不发送验证码
        verifyNoInteractions(smsCodeApi);
    }

    @Test
    public void testSendSmsCode_updateMobileUsedByOther() {
        // 准备参数
        Long userId = 1L;
        AppAuthSmsSendReqVO reqVO = new AppAuthSmsSendReqVO().setMobile(MOBILE)
                .setScene(SmsSceneEnum.MEMBER_UPDATE_MOBILE.getScene());
        // mock 方法（手机号属于另一个用户）
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(randomUserDO(o -> o.setId(2L)));

        // 调用，并断言异常
        assertServiceException(() -> authService.sendSmsCode(userId, reqVO), AUTH_MOBILE_USED);
        // 断言：不发送验证码
        verifyNoInteractions(smsCodeApi);
    }

    @Test
    public void testSendSmsCode_resetPasswordMobileNotExists() {
        // 准备参数
        AppAuthSmsSendReqVO reqVO = new AppAuthSmsSendReqVO().setMobile(MOBILE)
                .setScene(SmsSceneEnum.MEMBER_RESET_PASSWORD.getScene());
        // mock 方法（手机号未注册）
        when(userService.getUserByMobile(eq(MOBILE))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> authService.sendSmsCode(null, reqVO), USER_MOBILE_NOT_EXISTS);
        // 断言：不发送验证码
        verifyNoInteractions(smsCodeApi);
    }

    @Test
    public void testSendSmsCode_updatePassword() {
        // 准备参数（修改密码时不用传手机号）
        Long userId = 1L;
        AppAuthSmsSendReqVO reqVO = new AppAuthSmsSendReqVO()
                .setScene(SmsSceneEnum.MEMBER_UPDATE_PASSWORD.getScene());
        // mock 方法（当前登录的用户）
        when(userService.getUser(eq(userId))).thenReturn(randomUserDO(o -> o.setId(userId).setMobile(MOBILE)));

        // 调用
        authService.sendSmsCode(userId, reqVO);
        // 断言：发到当前用户自己的手机号
        verify(smsCodeApi).sendSmsCode(argThat((SmsCodeSendReqDTO o) -> MOBILE.equals(o.getMobile())
                && SmsSceneEnum.MEMBER_UPDATE_PASSWORD.getScene().equals(o.getScene())));
    }

    // ========== 私有方法 ==========

    private void assertLoginLog(Long userId, LoginResultEnum result) {
        ArgumentCaptor<LoginLogCreateReqDTO> captor = ArgumentCaptor.forClass(LoginLogCreateReqDTO.class);
        verify(loginLogApi).createLoginLog(captor.capture());
        LoginLogCreateReqDTO reqDTO = captor.getValue();
        assertEquals(LoginLogTypeEnum.LOGIN_MOBILE.getType(), reqDTO.getLogType());
        assertEquals(result.getResult(), reqDTO.getResult());
        assertEquals(userId, reqDTO.getUserId());
        assertEquals(UserTypeEnum.MEMBER.getValue(), reqDTO.getUserType());
        assertEquals(MOBILE, reqDTO.getUsername());
    }

    private void verifyNoTokenIssued() {
        verify(oauth2TokenApi, never()).createAccessToken(any());
        verify(userService, never()).updateUserLogin(any(), any());
        verifyNoInteractions(socialUserApi, smsCodeApi);
    }

    // ========== 随机对象 ==========

    @SafeVarargs
    private static MemberUserDO randomUserDO(Consumer<MemberUserDO>... consumers) {
        Consumer<MemberUserDO> consumer = (o) -> {
            o.setStatus(randomEle(CommonStatusEnum.values()).getStatus()); // 保证 status 的范围
            o.setPassword(randomString());
        };
        return randomPojo(MemberUserDO.class, ArrayUtils.append(consumer, consumers));
    }


}
