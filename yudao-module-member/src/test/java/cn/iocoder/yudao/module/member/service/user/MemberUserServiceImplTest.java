package cn.iocoder.yudao.module.member.service.user;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.oauth2.OAuth2TokenCommonApi;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.TerminalEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.controller.admin.user.vo.MemberUserPageReqVO;
import cn.iocoder.yudao.module.member.controller.admin.user.vo.MemberUserUpdateReqVO;
import cn.iocoder.yudao.module.member.controller.app.user.vo.AppMemberUserResetPasswordReqVO;
import cn.iocoder.yudao.module.member.controller.app.user.vo.AppMemberUserUpdateMobileByWeixinReqVO;
import cn.iocoder.yudao.module.member.controller.app.user.vo.AppMemberUserUpdateMobileReqVO;
import cn.iocoder.yudao.module.member.controller.app.user.vo.AppMemberUserUpdatePasswordReqVO;
import cn.iocoder.yudao.module.member.controller.app.user.vo.AppMemberUserUpdateReqVO;
import cn.iocoder.yudao.module.member.convert.user.MemberUserConvert;
import cn.iocoder.yudao.module.member.dal.dataobject.group.MemberGroupDO;
import cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO;
import cn.iocoder.yudao.module.member.dal.mysql.user.MemberUserMapper;
import cn.iocoder.yudao.module.member.mq.producer.user.MemberUserProducer;
import cn.iocoder.yudao.module.member.service.group.MemberGroupService;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.social.dto.SocialWxPhoneNumberInfoRespDTO;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.GROUP_IS_DISABLE;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.GROUP_NOT_EXISTS;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_EMAIL_USED;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_MOBILE_NOT_EXISTS;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_MOBILE_NOT_MAINLAND;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.USER_MOBILE_USED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link MemberUserServiceImpl} 的单元测试类
 *
 * @author 宋天
 */
@Import(MemberUserServiceImpl.class)
public class MemberUserServiceImplTest extends BaseDbUnitTest {

    private static final String MOBILE = "15601691300";
    private static final String OTHER_MOBILE = "15601691301";

    @Resource
    private MemberUserServiceImpl memberUserService;

    @MockitoSpyBean // 真实读写 H2，同时核对 updateById 的入参
    private MemberUserMapper memberUserMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private SmsCodeApi smsCodeApi;
    @MockitoBean
    private SocialClientApi socialClientApi;
    @MockitoBean
    private OAuth2TokenCommonApi oauth2TokenApi;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private MemberUserProducer memberUserProducer;
    @MockitoBean
    private MemberGroupService memberGroupService;

    @Test
    public void testCreateUserIfAbsent_exists() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");

        // 调用
        MemberUserDO user = memberUserService.createUserIfAbsent(MOBILE, "127.0.0.2",
                TerminalEnum.WECHAT_MINI_PROGRAM.getTerminal());
        // 断言：返回已有用户，不新建，也不发送用户创建消息
        assertEquals(dbUser.getId(), user.getId());
        assertEquals(1, memberUserMapper.selectCount());
        verify(memberUserProducer, never()).sendUserCreateMessage(any());
    }

    @Test
    public void testCreateUserIfAbsent_create() {
        // mock 方法
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");

        // 调用：外层再包一层事务，提交之前先核对消息还没有发送
        MemberUserDO user = new TransactionTemplate(transactionManager).execute(status -> {
            MemberUserDO result = memberUserService.createUserIfAbsent(MOBILE, "127.0.0.1",
                    TerminalEnum.WECHAT_MINI_PROGRAM.getTerminal());
            verify(memberUserProducer, never()).sendUserCreateMessage(any());
            return result;
        });
        // 断言：落库的用户
        MemberUserDO dbUser = memberUserMapper.selectById(user.getId());
        assertEquals(MOBILE, dbUser.getMobile());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dbUser.getStatus());
        assertEquals("encoded-password", dbUser.getPassword());
        assertEquals("127.0.0.1", dbUser.getRegisterIp());
        assertEquals(TerminalEnum.WECHAT_MINI_PROGRAM.getTerminal(), dbUser.getRegisterTerminal());
        assertTrue(dbUser.getNickname().startsWith("用户")); // 没有昵称时随机生成
        // 断言：外层事务提交后，才发送用户创建消息
        verify(memberUserProducer).sendUserCreateMessage(eq(user.getId()));
    }

    @Test
    public void testCreateUserIfAbsent_outerTransactionRollback() {
        // mock 方法
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");

        // 调用：外层事务回滚
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            memberUserService.createUserIfAbsent(MOBILE, "127.0.0.1",
                    TerminalEnum.WECHAT_MINI_PROGRAM.getTerminal());
            status.setRollbackOnly();
        });
        // 断言：用户没有落库，也不发送用户创建消息
        assertEquals(0, memberUserMapper.selectCount());
        verify(memberUserProducer, never()).sendUserCreateMessage(any());
    }

    @Test
    public void testCreateUserForRegister_success() {
        // mock 方法
        when(passwordEncoder.encode(eq("yudao123"))).thenReturn("encoded-password");

        // 调用
        MemberUserDO user = memberUserService.createUserForRegister(MOBILE, "芋道", "yudao123", "127.0.0.1",
                TerminalEnum.WECHAT_MINI_PROGRAM.getTerminal());
        // 断言：落库的用户
        MemberUserDO dbUser = memberUserMapper.selectById(user.getId());
        assertEquals(MOBILE, dbUser.getMobile());
        assertEquals("芋道", dbUser.getNickname());
        assertEquals("encoded-password", dbUser.getPassword());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dbUser.getStatus());
        // 断言：事务提交后发送用户创建消息
        verify(memberUserProducer).sendUserCreateMessage(eq(user.getId()));
    }

    @Test
    public void testCreateUserForRegister_mobileUsed() {
        // mock 数据
        insertUser(MOBILE, "芋道");

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.createUserForRegister(MOBILE, "土豆", "yudao123",
                "127.0.0.1", TerminalEnum.WECHAT_MINI_PROGRAM.getTerminal()), USER_MOBILE_USED, MOBILE);
        // 断言：没有新建用户，也不发送用户创建消息
        assertEquals(1, memberUserMapper.selectCount());
        verify(memberUserProducer, never()).sendUserCreateMessage(any());
    }

    @Test
    public void testUpdateUser_app() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setEmail("yudao@iocoder.cn"));
        MemberUserDO otherUser = insertUser(OTHER_MOBILE, "土豆");
        // 准备参数（邮箱是自己正在用的，不算被使用）
        AppMemberUserUpdateReqVO reqVO = new AppMemberUserUpdateReqVO().setNickname("芋道源码")
                .setEmail("yudao@iocoder.cn");

        // 调用
        memberUserService.updateUser(dbUser.getId(), reqVO);
        // 断言：昵称已更新，没有传的字段保持不变
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals("芋道源码", user.getNickname());
        assertEquals(MOBILE, user.getMobile());
        // 断言：其它用户不受影响
        assertEquals("土豆", memberUserMapper.selectById(otherUser.getId()).getNickname());
    }

    @Test
    public void testUpdateUser_app_emailUsed() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        insertUser(OTHER_MOBILE, "土豆", o -> o.setEmail("tudou@iocoder.cn"));
        // 准备参数（邮箱属于另一个用户）
        AppMemberUserUpdateReqVO reqVO = new AppMemberUserUpdateReqVO().setNickname("芋道源码")
                .setEmail("tudou@iocoder.cn");

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.updateUser(dbUser.getId(), reqVO),
                USER_EMAIL_USED, "tudou@iocoder.cn");
        // 断言：用户没有被修改
        assertEquals("芋道", memberUserMapper.selectById(dbUser.getId()).getNickname());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"热爱阅读\n分享技术"})
    public void testUpdateUser_onlyIntroduction(String introduction) {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setIntroduction("原简介"));
        // 准备参数
        AppMemberUserUpdateReqVO request = new AppMemberUserUpdateReqVO().setIntroduction(introduction);

        // 调用
        memberUserService.updateUser(dbUser.getId(), request);
        // 断言：只带个人简介，不带其它字段
        verify(memberUserMapper).updateById(argThat((MemberUserDO user) -> user.getId().equals(dbUser.getId())
                && Objects.equals(introduction, user.getIntroduction()) && user.getMobile() == null
                && user.getNickname() == null && user.getAreaId() == null));
        // 断言：落库的个人简介（MyBatis-Plus 默认更新策略 NOT_NULL，null 不参与更新，保留原简介），其它字段不变
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals(introduction != null ? introduction : "原简介", user.getIntroduction());
        assertEquals(MOBILE, user.getMobile());
        assertEquals("芋道", user.getNickname());
    }

    @Test
    public void testValidate_introductionLength() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            // 500 个字符：通过
            AppMemberUserUpdateReqVO request = new AppMemberUserUpdateReqVO().setIntroduction(StrUtil.repeat("简", 500));
            assertTrue(validator.validate(request).isEmpty());
            // 501 个字符：不通过
            request.setIntroduction(StrUtil.repeat("简", 501));
            assertTrue(validator.validate(request).stream().anyMatch(v -> v.getPropertyPath().toString().equals("introduction")));
            // 空字符串：通过
            request.setIntroduction("");
            assertTrue(validator.validate(request).isEmpty());
        }
    }

    @Test
    public void testConvert_introduction() {
        // 用户端的两个出口、模块 API、管理端，转换后都带个人简介
        MemberUserDO user = MemberUserDO.builder().id(1L).introduction("热爱阅读").build();
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert(user).getIntroduction());
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert(user, null).getIntroduction());
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert2(user).getIntroduction());
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert03(user).getIntroduction());
    }

    @Test
    public void testUpdateUserMobile_success() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // 准备参数
        AppMemberUserUpdateMobileReqVO reqVO = new AppMemberUserUpdateMobileReqVO().setMobile(OTHER_MOBILE)
                .setCode("1111").setOldCode("2222");

        // 调用
        memberUserService.updateUserMobile(dbUser.getId(), reqVO);
        // 断言：原手机号消费原验证码，新手机号消费新验证码
        verify(smsCodeApi).useSmsCode(argThat((SmsCodeUseReqDTO o) -> MOBILE.equals(o.getMobile())
                && "2222".equals(o.getCode()) && SmsSceneEnum.MEMBER_UPDATE_MOBILE.getScene().equals(o.getScene())));
        verify(smsCodeApi).useSmsCode(argThat((SmsCodeUseReqDTO o) -> OTHER_MOBILE.equals(o.getMobile())
                && "1111".equals(o.getCode()) && SmsSceneEnum.MEMBER_UPDATE_MOBILE.getScene().equals(o.getScene())));
        // 断言：手机号已更新，其它字段不变
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals(OTHER_MOBILE, user.getMobile());
        assertEquals("芋道", user.getNickname());
    }

    @Test
    public void testUpdateUserMobile_withoutOldCode() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // 准备参数（不传原手机的验证码）
        AppMemberUserUpdateMobileReqVO reqVO = new AppMemberUserUpdateMobileReqVO().setMobile(OTHER_MOBILE)
                .setCode("1111");

        // 调用
        memberUserService.updateUserMobile(dbUser.getId(), reqVO);
        // 断言：只消费新手机号的验证码
        verify(smsCodeApi, times(1)).useSmsCode(any());
        verify(smsCodeApi).useSmsCode(argThat((SmsCodeUseReqDTO o) -> OTHER_MOBILE.equals(o.getMobile())
                && "1111".equals(o.getCode())));
        assertEquals(OTHER_MOBILE, memberUserMapper.selectById(dbUser.getId()).getMobile());
    }

    @Test
    public void testUpdateUserMobile_mobileUsed() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        insertUser(OTHER_MOBILE, "土豆");
        // 准备参数（新手机号属于另一个用户）
        AppMemberUserUpdateMobileReqVO reqVO = new AppMemberUserUpdateMobileReqVO().setMobile(OTHER_MOBILE)
                .setCode("1111");

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.updateUserMobile(dbUser.getId(), reqVO),
                USER_MOBILE_USED, OTHER_MOBILE);
        // 断言：不消费验证码，手机号没有被修改
        verifyNoInteractions(smsCodeApi);
        assertEquals(MOBILE, memberUserMapper.selectById(dbUser.getId()).getMobile());
    }

    @Test
    public void testUpdateUserMobileByWeixin_success() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // 准备参数
        AppMemberUserUpdateMobileByWeixinReqVO reqVO = new AppMemberUserUpdateMobileByWeixinReqVO();
        reqVO.setCode("phone-code");
        // mock 方法
        mockWeixinPhoneNumber("phone-code", "86", OTHER_MOBILE);

        // 调用
        memberUserService.updateUserMobileByWeixin(dbUser.getId(), reqVO);
        // 断言：手机号已更新，其它字段不变
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals(OTHER_MOBILE, user.getMobile());
        assertEquals("芋道", user.getNickname());
    }

    @ParameterizedTest
    @CsvSource({
            "852, 51234567", // 香港手机号
            "1, 15601691301", // 区号不是大陆，去掉区号后恰好符合大陆号段
            "86, 12345678901", // 区号是大陆，但号段不合法
            "86, +8615601691301", // 手机号带区号前缀
            "86, '14,12345678'", // 手机号第三位是逗号
            ", 15601691301" // 没有返回区号
    })
    public void testUpdateUserMobileByWeixin_notMainland(String countryCode, String purePhoneNumber) {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // 准备参数
        AppMemberUserUpdateMobileByWeixinReqVO reqVO = new AppMemberUserUpdateMobileByWeixinReqVO();
        reqVO.setCode("phone-code");
        // mock 方法
        mockWeixinPhoneNumber("phone-code", countryCode, purePhoneNumber);

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.updateUserMobileByWeixin(dbUser.getId(), reqVO),
                USER_MOBILE_NOT_MAINLAND);
        // 断言：手机号没有被修改
        assertEquals(MOBILE, memberUserMapper.selectById(dbUser.getId()).getMobile());
    }

    @Test
    public void testUpdateUserPassword_success() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // 准备参数
        AppMemberUserUpdatePasswordReqVO reqVO = new AppMemberUserUpdatePasswordReqVO().setPassword("new-password")
                .setCode("1111");
        // mock 方法
        when(passwordEncoder.encode(eq("new-password"))).thenReturn("encoded-new-password");

        // 调用
        memberUserService.updateUserPassword(dbUser.getId(), reqVO);
        // 断言：验证码发到用户自己的手机号，由它消费
        verify(smsCodeApi).useSmsCode(argThat((SmsCodeUseReqDTO o) -> MOBILE.equals(o.getMobile())
                && "1111".equals(o.getCode()) && SmsSceneEnum.MEMBER_UPDATE_PASSWORD.getScene().equals(o.getScene())));
        // 断言：密码已更新
        assertEquals("encoded-new-password", memberUserMapper.selectById(dbUser.getId()).getPassword());
    }

    @Test
    public void testResetUserPassword_success() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        MemberUserDO otherUser = insertUser(OTHER_MOBILE, "土豆");
        // 准备参数
        AppMemberUserResetPasswordReqVO reqVO = new AppMemberUserResetPasswordReqVO().setMobile(MOBILE)
                .setCode("1111").setPassword("new-password");
        // mock 方法
        when(passwordEncoder.encode(eq("new-password"))).thenReturn("encoded-new-password");

        // 调用
        memberUserService.resetUserPassword(reqVO);
        // 断言：消费重置密码场景的验证码
        verify(smsCodeApi).useSmsCode(argThat((SmsCodeUseReqDTO o) -> MOBILE.equals(o.getMobile())
                && "1111".equals(o.getCode()) && SmsSceneEnum.MEMBER_RESET_PASSWORD.getScene().equals(o.getScene())));
        // 断言：只更新该手机号对应用户的密码
        assertEquals("encoded-new-password", memberUserMapper.selectById(dbUser.getId()).getPassword());
        assertEquals("old-password", memberUserMapper.selectById(otherUser.getId()).getPassword());
    }

    @Test
    public void testResetUserPassword_mobileNotExists() {
        // 准备参数
        AppMemberUserResetPasswordReqVO reqVO = new AppMemberUserResetPasswordReqVO().setMobile(MOBILE)
                .setCode("1111").setPassword("new-password");

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.resetUserPassword(reqVO), USER_MOBILE_NOT_EXISTS);
        // 断言：不消费验证码
        verifyNoInteractions(smsCodeApi);
    }

    @Test
    public void testUpdateUser_admin_mobileUsed() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        insertUser(OTHER_MOBILE, "土豆");
        // 准备参数（手机号属于另一个用户）
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(dbUser.getId());
        reqVO.setMobile(OTHER_MOBILE);

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.updateUser(reqVO), USER_MOBILE_USED, OTHER_MOBILE);
        // 断言：用户没有被修改，也没有撤销令牌
        assertEquals(MOBILE, memberUserMapper.selectById(dbUser.getId()).getMobile());
        verifyNoInteractions(oauth2TokenApi);
    }

    @Test
    public void testUpdateUser_admin_success() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // mock 方法（分组已启用）
        when(memberGroupService.getGroup(eq(2L))).thenReturn(new MemberGroupDO().setId(2L).setName("活跃用户")
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // 准备参数
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(dbUser.getId())
                .setNickname("芋道源码").setGroupId(2L);

        // 调用
        memberUserService.updateUser(reqVO);
        // 断言
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals("芋道源码", user.getNickname());
        assertEquals(2L, user.getGroupId());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L})
    public void testUpdateUser_admin_withoutGroup(Long emptyId) {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setGroupId(2L));
        // 准备参数（空和 0 都表示没有分组）
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(dbUser.getId())
                .setNickname("芋道源码").setGroupId(emptyId);

        // 调用
        memberUserService.updateUser(reqVO);
        // 断言：不校验分组
        verifyNoInteractions(memberGroupService);
        // 断言：0 会落库，null 不参与更新，保留原值
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals("芋道源码", user.getNickname());
        assertEquals(emptyId != null ? 0L : 2L, user.getGroupId());
    }

    @Test
    public void testUpdateUser_admin_groupNotExists() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // 准备参数（分组不存在）
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(dbUser.getId())
                .setNickname("芋道源码").setGroupId(2L);

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.updateUser(reqVO), GROUP_NOT_EXISTS);
        // 断言：用户没有被修改
        assertEquals("芋道", memberUserMapper.selectById(dbUser.getId()).getNickname());
    }

    @Test
    public void testUpdateUser_admin_groupDisabled() {
        // mock 数据（用户已经在这个分组）
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setGroupId(2L));
        // mock 方法（分组已停用）
        when(memberGroupService.getGroup(eq(2L))).thenReturn(new MemberGroupDO().setId(2L).setName("活跃用户")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 准备参数（分组没有变化）
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(dbUser.getId())
                .setNickname("芋道源码").setGroupId(2L);

        // 调用，并断言异常
        assertServiceException(() -> memberUserService.updateUser(reqVO), GROUP_IS_DISABLE, "活跃用户");
        // 断言：用户没有被修改
        assertEquals("芋道", memberUserMapper.selectById(dbUser.getId()).getNickname());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, 1L, 3L})
    public void testUpdateUser_admin_ignoreLevel(Long levelId) {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setLevelId(1L).setExperience(200));
        // 准备参数（等级编号分别是：空、0、原等级、其它等级）
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(dbUser.getId())
                .setNickname("芋道源码").setLevelId(levelId);

        // 调用
        memberUserService.updateUser(reqVO);
        // 断言：更新时不带等级和经验
        verify(memberUserMapper).updateById(argThat((MemberUserDO user) -> user.getId().equals(dbUser.getId())
                && user.getLevelId() == null && user.getExperience() == null));
        // 断言：昵称已更新，等级和经验保持不变
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals("芋道源码", user.getNickname());
        assertEquals(1L, user.getLevelId());
        assertEquals(200, user.getExperience());
    }

    @Test
    public void testUpdateUser_disableRevokesToken() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道");
        // 准备参数
        Long userId = dbUser.getId();
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(userId);
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus().byteValue());

        // 调用
        memberUserService.updateUser(reqVO);
        // 断言：按编号更新为禁用，并撤销会员的访问令牌
        verify(memberUserMapper).updateById(argThat((MemberUserDO user) -> user.getId().equals(userId)
                && CommonStatusEnum.isDisable(user.getStatus())));
        verify(oauth2TokenApi).removeAccessToken(userId, UserTypeEnum.MEMBER.getValue());
        // 断言：落库为禁用，没有传的字段保持不变
        MemberUserDO user = memberUserMapper.selectById(userId);
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), user.getStatus());
        assertEquals(MOBILE, user.getMobile());
        assertEquals("芋道", user.getNickname());
    }

    @Test
    public void testUpdateUser_enableKeepsToken() {
        // mock 数据（已禁用的会员）
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 准备参数
        Long userId = dbUser.getId();
        MemberUserUpdateReqVO reqVO = new MemberUserUpdateReqVO().setId(userId);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus().byteValue());

        // 调用
        memberUserService.updateUser(reqVO);
        // 断言：启用不撤销令牌
        verify(oauth2TokenApi, never()).removeAccessToken(userId, UserTypeEnum.MEMBER.getValue());
        // 断言：落库为启用
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), memberUserMapper.selectById(userId).getStatus());
    }

    @Test
    public void testUpdateUserLevel_cancel() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setLevelId(10L).setExperience(200));

        // 调用：等级编号为空，表示取消等级
        memberUserService.updateUserLevel(dbUser.getId(), null, 0);
        // 断言：等级编号落库为 0，代表没有等级
        MemberUserDO user = memberUserMapper.selectById(dbUser.getId());
        assertEquals(0L, user.getLevelId());
        assertEquals(0, user.getExperience());
    }

    @Test
    public void testUpdateUserPoint() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setPoint(100));
        MemberUserDO otherUser = insertUser(OTHER_MOBILE, "土豆", o -> o.setPoint(100));

        // 调用：增加积分
        boolean success = memberUserService.updateUserPoint(dbUser.getId(), 50);
        // 断言
        assertTrue(success);
        assertEquals(150, memberUserMapper.selectById(dbUser.getId()).getPoint());

        // 调用：扣减积分，刚好扣完
        success = memberUserService.updateUserPoint(dbUser.getId(), -150);
        // 断言
        assertTrue(success);
        assertEquals(0, memberUserMapper.selectById(dbUser.getId()).getPoint());

        // 调用：扣减积分，积分不够
        success = memberUserService.updateUserPoint(dbUser.getId(), -1);
        // 断言：扣减失败，积分没有被扣成负数
        assertFalse(success);
        assertEquals(0, memberUserMapper.selectById(dbUser.getId()).getPoint());
        // 断言：其它用户的积分不受影响
        assertEquals(100, memberUserMapper.selectById(otherUser.getId()).getPoint());
    }

    @Test
    public void testUpdateUserPoint_minValue() {
        // mock 数据
        MemberUserDO dbUser = insertUser(MOBILE, "芋道", o -> o.setPoint(100));

        // 调用：扣减 Integer.MIN_VALUE
        boolean success = memberUserService.updateUserPoint(dbUser.getId(), Integer.MIN_VALUE);
        // 断言：取反不溢出，按积分不够处理，积分没有变化
        assertFalse(success);
        assertEquals(100, memberUserMapper.selectById(dbUser.getId()).getPoint());
    }

    @Test
    public void testGetUserPage() {
        // mock 数据
        Consumer<MemberUserDO> matched = o -> o.setLevelId(1L).setGroupId(2L);
        MemberUserDO dbUser = insertUser(MOBILE, "芋道源码", matched);
        // 测试 nickname 不匹配
        insertUser(MOBILE, "土豆", matched);
        // 测试 mobile 不匹配
        insertUser(OTHER_MOBILE, "芋道源码", matched);
        // 测试 status 不匹配
        insertUser(MOBILE, "芋道源码", matched.andThen(o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 测试 levelId 不匹配
        insertUser(MOBILE, "芋道源码", matched.andThen(o -> o.setLevelId(3L)));
        // 测试 groupId 不匹配
        insertUser(MOBILE, "芋道源码", matched.andThen(o -> o.setGroupId(3L)));
        // 准备参数
        MemberUserPageReqVO reqVO = new MemberUserPageReqVO().setNickname("芋道").setMobile(MOBILE)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setLevelId(1L).setGroupId(2L);

        // 调用
        PageResult<MemberUserDO> pageResult = memberUserService.getUserPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(dbUser.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetUserPage_tagIds() {
        // mock 数据（标签分别是：1 和 2、2 和 3、只有 12、没有标签）
        MemberUserDO user12 = insertUser(MOBILE, "芋道", o -> o.setTagIds(Arrays.asList(1L, 2L)));
        MemberUserDO user23 = insertUser(MOBILE, "土豆", o -> o.setTagIds(Arrays.asList(2L, 3L)));
        insertUser(MOBILE, "番茄", o -> o.setTagIds(Collections.singletonList(12L)));
        insertUser(MOBILE, "黄瓜");

        // 调用：按一个标签筛选
        PageResult<MemberUserDO> pageResult = memberUserService.getUserPage(
                new MemberUserPageReqVO().setTagIds(Collections.singletonList(1L)));
        // 断言：按完整的标签编号匹配，12 不算包含 1
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(user12.getId()),
                convertList(pageResult.getList(), MemberUserDO::getId));

        // 调用：按多个标签筛选，不带其它条件
        pageResult = memberUserService.getUserPage(new MemberUserPageReqVO().setTagIds(Arrays.asList(1L, 3L)));
        // 断言：带其中任意一个标签的会员都返回，按编号倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(user23.getId(), user12.getId()),
                convertList(pageResult.getList(), MemberUserDO::getId));
    }

    @Test
    public void testGetUserCountByTagId() {
        // mock 数据（标签分别是：1 和 2、2 和 3、只有 12、没有标签）
        insertUser(MOBILE, "芋道", o -> o.setTagIds(Arrays.asList(1L, 2L)));
        insertUser(MOBILE, "土豆", o -> o.setTagIds(Arrays.asList(2L, 3L)));
        insertUser(MOBILE, "番茄", o -> o.setTagIds(Collections.singletonList(12L)));
        insertUser(MOBILE, "黄瓜");

        // 调用
        Long tag2Count = memberUserService.getUserCountByTagId(2L);
        Long tag1Count = memberUserService.getUserCountByTagId(1L);
        Long tag4Count = memberUserService.getUserCountByTagId(4L);
        // 断言：按完整的标签编号统计，12 不算包含 1 或 2
        assertEquals(2L, tag2Count);
        assertEquals(1L, tag1Count);
        assertEquals(0L, tag4Count);
    }

    @Test
    public void testGetUserList_empty() {
        // 调用
        List<MemberUserDO> users = memberUserService.getUserList(Collections.<Long>emptyList());
        // 断言：编号为空时直接返回空列表
        assertTrue(users.isEmpty());
    }

    private void mockWeixinPhoneNumber(String phoneCode, String countryCode, String purePhoneNumber) {
        SocialWxPhoneNumberInfoRespDTO phoneNumberInfo = new SocialWxPhoneNumberInfoRespDTO();
        phoneNumberInfo.setCountryCode(countryCode);
        phoneNumberInfo.setPurePhoneNumber(purePhoneNumber);
        when(socialClientApi.getWxMaPhoneNumberInfo(eq(UserTypeEnum.MEMBER.getValue()), eq(phoneCode)))
                .thenReturn(phoneNumberInfo);
    }

    private MemberUserDO insertUser(String mobile, String nickname) {
        return insertUser(mobile, nickname, null);
    }

    private MemberUserDO insertUser(String mobile, String nickname, Consumer<MemberUserDO> consumer) {
        MemberUserDO user = new MemberUserDO().setMobile(mobile).setNickname(nickname)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setRegisterIp("127.0.0.1")
                .setPassword("old-password").setPoint(0);
        if (consumer != null) {
            consumer.accept(user);
        }
        memberUserMapper.insert(user);
        return user;
    }

}
