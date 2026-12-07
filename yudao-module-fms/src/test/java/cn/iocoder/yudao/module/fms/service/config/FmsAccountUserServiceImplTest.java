package cn.iocoder.yudao.module.fms.service.config;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.fms.controller.admin.config.vo.accountuser.FmsAccountUserUpdateReqVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsAccountSetDO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsAccountUserDO;
import cn.iocoder.yudao.module.fms.dal.mysql.config.FmsAccountUserMapper;
import cn.iocoder.yudao.module.fms.enums.config.FmsAccountUserLevelEnum;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link FmsAccountUserServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(FmsAccountUserServiceImpl.class)
public class FmsAccountUserServiceImplTest extends BaseDbUnitTest {

    @Resource
    private FmsAccountUserServiceImpl accountUserService;
    @Resource
    private FmsAccountUserMapper accountUserMapper;

    @MockitoBean
    private FmsAccountSetService accountSetService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testCreateAccountOwner_firstAccountSet() {
        // 准备参数
        Long accountSetId = randomLongId();
        Long userId = randomLongId();

        // 调用
        accountUserService.createAccountOwner(accountSetId, userId);
        // 断言
        FmsAccountUserDO accountUser = accountUserMapper.selectByAccountSetIdAndUserId(accountSetId, userId);
        assertTrue(accountUser.getDefaultStatus());
        assertTrue(accountUser.getFounder());
        assertEquals(FmsAccountUserLevelEnum.OWNER.getLevel(), accountUser.getLevel());
    }

    @Test
    public void testGetAccountUserList_founderFirst() {
        // mock 数据
        Long accountSetId = randomLongId();
        Long userId = randomLongId();
        Long founderUserId = randomLongId();
        accountUserMapper.insert(new FmsAccountUserDO().setAccountSetId(accountSetId).setUserId(userId)
                .setDefaultStatus(false).setFounder(false)
                .setLevel(FmsAccountUserLevelEnum.READ.getLevel()));
        accountUserMapper.insert(new FmsAccountUserDO().setAccountSetId(accountSetId).setUserId(founderUserId)
                .setDefaultStatus(true).setFounder(true)
                .setLevel(FmsAccountUserLevelEnum.OWNER.getLevel()));

        // 调用
        List<FmsAccountUserDO> accountUsers = accountUserService.getAccountUserList(accountSetId, userId);
        // 断言
        assertEquals(2, accountUsers.size());
        assertEquals(founderUserId, accountUsers.get(0).getUserId());
        assertTrue(accountUsers.get(0).getFounder());
        verify(accountSetService).validateAccountSetReadPermission(accountSetId, userId);
    }

    @Test
    public void testGetAccountUser_notExists() {
        // 调用
        FmsAccountUserDO result = accountUserService.getAccountUser(randomLongId(), randomLongId());
        // 断言
        assertNull(result);
    }

    @Test
    public void testUpdateAccountSetDefaultStatus() {
        // mock 数据：当前用户在两个账套里，默认账套是第一个
        FmsAccountUserDO defaultAccountUser = new FmsAccountUserDO().setAccountSetId(1L).setUserId(10L)
                .setDefaultStatus(true).setFounder(true).setLevel(FmsAccountUserLevelEnum.OWNER.getLevel());
        accountUserMapper.insert(defaultAccountUser);
        FmsAccountUserDO targetAccountUser = new FmsAccountUserDO().setAccountSetId(2L).setUserId(10L)
                .setDefaultStatus(false).setFounder(false).setLevel(FmsAccountUserLevelEnum.READ.getLevel());
        accountUserMapper.insert(targetAccountUser);
        // mock 数据：其他用户在两个账套里的默认状态，不应被波及
        FmsAccountUserDO otherDefaultAccountUser = new FmsAccountUserDO().setAccountSetId(1L).setUserId(20L)
                .setDefaultStatus(true).setFounder(false).setLevel(FmsAccountUserLevelEnum.WRITE.getLevel());
        accountUserMapper.insert(otherDefaultAccountUser);
        FmsAccountUserDO otherTargetAccountUser = new FmsAccountUserDO().setAccountSetId(2L).setUserId(20L)
                .setDefaultStatus(false).setFounder(true).setLevel(FmsAccountUserLevelEnum.OWNER.getLevel());
        accountUserMapper.insert(otherTargetAccountUser);

        // 调用
        accountUserService.updateAccountSetDefaultStatus(2L, 10L);
        // 断言：切换前校验了目标账套的读权限
        verify(accountSetService).validateAccountSetReadPermission(2L, 10L);
        // 断言：当前用户的默认账套切换到目标账套
        assertFalse(accountUserMapper.selectById(defaultAccountUser.getId()).getDefaultStatus());
        assertTrue(accountUserMapper.selectById(targetAccountUser.getId()).getDefaultStatus());
        // 断言：其他用户的默认账套不变
        assertTrue(accountUserMapper.selectById(otherDefaultAccountUser.getId()).getDefaultStatus());
        assertFalse(accountUserMapper.selectById(otherTargetAccountUser.getId()).getDefaultStatus());
    }

    @Test
    public void testUpdateAccountUserList_replaceAndRejoin() {
        // mock 数据
        Long accountSetId = randomLongId();
        Long founderUserId = randomLongId();
        Long oldMemberUserId = randomLongId();
        Long newMemberUserId = randomLongId();
        when(accountSetService.validateAccountSetOwnerPermission(accountSetId, founderUserId))
                .thenReturn(new FmsAccountSetDO().setId(accountSetId));
        accountUserMapper.insert(new FmsAccountUserDO().setAccountSetId(accountSetId)
                .setUserId(founderUserId).setDefaultStatus(true).setFounder(true)
                .setLevel(FmsAccountUserLevelEnum.OWNER.getLevel()));
        accountUserMapper.insert(new FmsAccountUserDO().setAccountSetId(accountSetId)
                .setUserId(oldMemberUserId).setDefaultStatus(false).setFounder(false)
                .setLevel(FmsAccountUserLevelEnum.READ.getLevel()));
        // 准备参数
        FmsAccountUserUpdateReqVO reqVO = new FmsAccountUserUpdateReqVO().setAccountSetId(accountSetId)
                .setMembers(Arrays.asList(
                        buildAccountUserMember(founderUserId, FmsAccountUserLevelEnum.OWNER),
                        buildAccountUserMember(oldMemberUserId, FmsAccountUserLevelEnum.WRITE),
                        buildAccountUserMember(newMemberUserId, FmsAccountUserLevelEnum.READ)));

        // 调用：首次替换成员
        accountUserService.updateAccountUserList(reqVO, founderUserId);
        // 断言：旧成员的级别更新，新成员加入
        assertEquals(FmsAccountUserLevelEnum.WRITE.getLevel(), accountUserMapper
                .selectByAccountSetIdAndUserId(accountSetId, oldMemberUserId).getLevel());
        FmsAccountUserDO newMember = accountUserMapper.selectByAccountSetIdAndUserId(
                accountSetId, newMemberUserId);
        assertNotNull(newMember);
        assertFalse(newMember.getDefaultStatus());
        assertFalse(newMember.getFounder());
        assertEquals(FmsAccountUserLevelEnum.READ.getLevel(), newMember.getLevel());
        verify(accountSetService).validateAccountSetOwnerPermission(accountSetId, founderUserId);
        verify(adminUserApi).validateUserList(new HashSet<>(Arrays.asList(oldMemberUserId, newMemberUserId)));

        // 调用：移出新成员，并调整旧成员的级别
        reqVO.setMembers(Arrays.asList(
                buildAccountUserMember(founderUserId, FmsAccountUserLevelEnum.OWNER),
                buildAccountUserMember(oldMemberUserId, FmsAccountUserLevelEnum.READ)));
        accountUserService.updateAccountUserList(reqVO, founderUserId);
        // 断言：旧成员的级别更新，新成员被移出
        assertEquals(FmsAccountUserLevelEnum.READ.getLevel(), accountUserMapper
                .selectByAccountSetIdAndUserId(accountSetId, oldMemberUserId).getLevel());
        assertNull(accountUserMapper.selectByAccountSetIdAndUserId(accountSetId, newMemberUserId));

        // 调用：被移出的成员再次加入
        reqVO.setMembers(Arrays.asList(
                buildAccountUserMember(founderUserId, FmsAccountUserLevelEnum.OWNER),
                buildAccountUserMember(oldMemberUserId, FmsAccountUserLevelEnum.READ),
                buildAccountUserMember(newMemberUserId, FmsAccountUserLevelEnum.WRITE)));
        accountUserService.updateAccountUserList(reqVO, founderUserId);
        // 断言：逻辑删除的成员可以再次加入
        assertEquals(FmsAccountUserLevelEnum.WRITE.getLevel(), accountUserMapper
                .selectByAccountSetIdAndUserId(accountSetId, newMemberUserId).getLevel());
    }

    // ========== 随机对象 ==========

    private FmsAccountUserUpdateReqVO.Member buildAccountUserMember(
            Long userId, FmsAccountUserLevelEnum level) {
        return new FmsAccountUserUpdateReqVO.Member().setUserId(userId).setLevel(level.getLevel());
    }

}
