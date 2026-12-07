package cn.iocoder.yudao.module.member.service.user;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.member.controller.app.user.vo.AppMemberUserUpdateReqVO;
import cn.iocoder.yudao.module.member.convert.user.MemberUserConvert;
import cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO;
import cn.iocoder.yudao.module.member.dal.mysql.user.MemberUserMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/**
 * 会员个人简介的单元测试类：{@link MemberUserServiceImpl} 的更新、请求 VO 的长度校验、各出口的转换
 *
 * @author 芋道源码
 */
class MemberUserIntroductionTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MemberUserServiceImpl userService;
    @Mock
    private MemberUserMapper memberUserMapper;

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"热爱阅读\n分享技术"})
    void shouldUpdateIntroductionWithoutChangingOtherFields(String introduction) {
        // 准备参数
        AppMemberUserUpdateReqVO request = new AppMemberUserUpdateReqVO().setIntroduction(introduction);
        // mock 方法（用户存在）
        when(memberUserMapper.selectById(1L)).thenReturn(MemberUserDO.builder().id(1L).introduction("原简介").build());

        // 调用
        userService.updateUser(1L, request);
        // 断言：只带个人简介，不带其它字段
        verify(memberUserMapper).updateById(argThat((MemberUserDO user) -> user.getId().equals(1L)
                && Objects.equals(introduction, user.getIntroduction()) && user.getMobile() == null
                && user.getNickname() == null && user.getAreaId() == null));
    }

    @Test
    void shouldLimitIntroductionTo500Characters() {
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
    void shouldReturnIntroductionToAppAndCms() {
        // 用户端的两个出口、模块 API、管理端，转换后都带个人简介
        MemberUserDO user = MemberUserDO.builder().id(1L).introduction("热爱阅读").build();
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert(user).getIntroduction());
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert(user, null).getIntroduction());
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert2(user).getIntroduction());
        assertEquals(user.getIntroduction(), MemberUserConvert.INSTANCE.convert03(user).getIntroduction());
    }
}
