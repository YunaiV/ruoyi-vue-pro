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
import cn.iocoder.yudao.module.member.controller.app.auth.vo.AppAuthSmsValidateReqVO;
import cn.iocoder.yudao.module.member.controller.app.auth.vo.AppAuthSocialLoginReqVO;
import cn.iocoder.yudao.module.member.controller.app.auth.vo.AppAuthWeixinMiniAppLoginReqVO;
import cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO;
import cn.iocoder.yudao.module.member.service.user.MemberUserService;
import cn.iocoder.yudao.module.system.api.logger.LoginLogApi;
import cn.iocoder.yudao.module.system.api.logger.dto.LoginLogCreateReqDTO;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeSendReqDTO;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeValidateReqDTO;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.social.SocialUserApi;
import cn.iocoder.yudao.module.system.api.social.dto.SocialUserRespDTO;
import cn.iocoder.yudao.module.system.enums.logger.LoginLogTypeEnum;
import cn.iocoder.yudao.module.system.enums.logger.LoginResultEnum;
import cn.iocoder.yudao.module.system.enums.oauth2.OAuth2ClientConstants;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import cn.iocoder.yudao.module.system.enums.social.SocialTypeEnum;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.time.LocalDateTime;
import java.util.function.Consumer;

import static cn.hutool.core.util.RandomUtil.randomEle;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.AUTH_LOGIN_BAD_CREDENTIALS;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.AUTH_LOGIN_USER_DISABLED;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.AUTH_MOBILE_USED;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_MOBILE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

// TODO @芋艿：单测的 review，等逻辑都达成一致后
/**
 * {@link MemberAuthService} 的单元测试类
 *
 * @author 宋天
 */
public class MemberAuthServiceImplTest extends BaseMockitoUnitTest {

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
    public void testLogin_validateFail() {
        // 准备参数：密码为空
        AppAuthLoginReqVO reqVO = AppAuthLoginReqVO.builder().mobile(MOBILE).build();
        // mock 方法：参数校验由 Spring 代理触发
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(Validation.buildDefaultValidatorFactory().getValidator());
        processor.afterPropertiesSet();
        MemberAuthService proxyService = (MemberAuthService) processor.postProcessAfterInitialization(
                authService, "authService");

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> proxyService.login(reqVO));
        // 断言：不查询用户，不记录登录日志，不签发令牌
        verifyNoInteractions(userService, loginLogApi, oauth2TokenApi);
    }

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

    @Test
    public void testSocialLogin_userDisabled() {
        // 准备参数
        AppAuthSocialLoginReqVO reqVO = AppAuthSocialLoginReqVO.builder()
                .type(SocialTypeEnum.GITEE.getType()).code("code").state("state").build();
        // mock 方法（社交账号绑定的会员已被禁用）
        MemberUserDO user = MemberUserDO.builder().id(1L).mobile("15601691300")
                .status(CommonStatusEnum.DISABLE.getStatus()).build();
        when(socialUserApi.getSocialUserByCode(UserTypeEnum.MEMBER.getValue(), reqVO.getType(),
                reqVO.getCode(), reqVO.getState(), reqVO.getRedirectUri()))
                .thenReturn(new SocialUserRespDTO("openid", "nickname", "avatar", user.getId()));
        when(userService.getUser(user.getId())).thenReturn(user);

        // 调用，并断言异常
        assertServiceException(() -> authService.socialLogin(reqVO), AUTH_LOGIN_USER_DISABLED);
        // 断言：记录登录失败日志，不签发令牌
        verify(loginLogApi).createLoginLog(argThat(o ->
                o.getLogType().equals(LoginLogTypeEnum.LOGIN_SOCIAL.getType())
                        && o.getResult().equals(LoginResultEnum.USER_DISABLED.getResult())
                        && o.getUserId().equals(user.getId())));
        verify(oauth2TokenApi, never()).createAccessToken(any());
    }

    @Test
    public void testWeixinMiniAppLogin_userDisabled() {
        // 准备参数
        AppAuthWeixinMiniAppLoginReqVO reqVO = AppAuthWeixinMiniAppLoginReqVO.builder()
                .phoneCode("phone-code").loginCode("login-code").state("state").build();
        // mock 方法（微信返回的手机号对应的会员已被禁用）
        when(userService.getMobileByWeixinPhoneCode(eq(reqVO.getPhoneCode()))).thenReturn(MOBILE);
        MemberUserDO user = MemberUserDO.builder().id(1L).mobile(MOBILE)
                .status(CommonStatusEnum.DISABLE.getStatus()).build();
        when(userService.createUserIfAbsent(eq(MOBILE), isNull(), anyInt())).thenReturn(user);

        // 调用，并断言异常
        assertServiceException(() -> authService.weixinMiniAppLogin(reqVO), AUTH_LOGIN_USER_DISABLED);
        // 断言：记录登录失败日志，不绑定社交账号，不签发令牌
        verify(loginLogApi).createLoginLog(argThat(o ->
                o.getLogType().equals(LoginLogTypeEnum.LOGIN_SOCIAL.getType())
                        && o.getResult().equals(LoginResultEnum.USER_DISABLED.getResult())
                        && o.getUserId().equals(user.getId())));
        verify(socialUserApi, never()).bindSocialUser(any());
        verify(oauth2TokenApi, never()).createAccessToken(any());
    }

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

    @ParameterizedTest
    @ValueSource(ints = {21, 24, 999}) // 后台登录、问卷填写、未知场景
    public void testSendSmsCode_sceneNotAllowed(Integer scene) {
        // 准备参数
        AppAuthSmsSendReqVO reqVO = new AppAuthSmsSendReqVO().setMobile(MOBILE)
                .setScene(scene);

        // 调用，并断言异常
        assertServiceException(() -> authService.sendSmsCode(null, reqVO), BAD_REQUEST);
        // 断言：不查询用户，不发送验证码
        verifyNoInteractions(userService, smsCodeApi);
    }

    @Test
    public void testValidateSmsCode_success() {
        // 准备参数
        AppAuthSmsValidateReqVO reqVO = new AppAuthSmsValidateReqVO().setMobile(MOBILE).setCode("9999")
                .setScene(SmsSceneEnum.MEMBER_UPDATE_MOBILE.getScene());

        // 调用
        authService.validateSmsCode(null, reqVO);
        // 断言
        verify(smsCodeApi).validateSmsCode(argThat((SmsCodeValidateReqDTO o) -> MOBILE.equals(o.getMobile())
                && "9999".equals(o.getCode())
                && SmsSceneEnum.MEMBER_UPDATE_MOBILE.getScene().equals(o.getScene())));
    }

    @ParameterizedTest
    @ValueSource(ints = {21, 24, 999}) // 后台登录、问卷填写、未知场景
    public void testValidateSmsCode_sceneNotAllowed(Integer scene) {
        // 准备参数
        AppAuthSmsValidateReqVO reqVO = new AppAuthSmsValidateReqVO().setMobile(MOBILE).setCode("9999")
                .setScene(scene);

        // 调用，并断言异常
        assertServiceException(() -> authService.validateSmsCode(null, reqVO), BAD_REQUEST);
        // 断言：不校验验证码
        verifyNoInteractions(smsCodeApi);
    }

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

    @SafeVarargs
    private static MemberUserDO randomUserDO(Consumer<MemberUserDO>... consumers) {
        Consumer<MemberUserDO> consumer = (o) -> {
            o.setStatus(randomEle(CommonStatusEnum.values()).getStatus()); // 保证 status 的范围
            o.setPassword(randomString());
        };
        return randomPojo(MemberUserDO.class, ArrayUtils.append(consumer, consumers));
    }


}
