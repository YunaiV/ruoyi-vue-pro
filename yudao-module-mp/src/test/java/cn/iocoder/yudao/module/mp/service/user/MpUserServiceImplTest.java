package cn.iocoder.yudao.module.mp.service.user;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.user.vo.MpUserUpdateReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.user.MpUserDO;
import cn.iocoder.yudao.module.mp.dal.mysql.user.MpUserMapper;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import jakarta.annotation.Resource;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.api.WxMpUserService;
import me.chanjar.weixin.mp.api.WxMpUserTagService;
import me.chanjar.weixin.mp.bean.result.WxMpUser;
import me.chanjar.weixin.mp.bean.result.WxMpUserList;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.USER_UPDATE_TAG_FAIL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpUserServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MpUserServiceImpl.class)
public class MpUserServiceImplTest extends BaseDbUnitTest {

    /**
     * 当前公众号账号编号
     */
    private static final Long ACCOUNT_ID = 1L;
    /**
     * 当前公众号的 appId
     */
    private static final String APP_ID = "wx_app";
    /**
     * 其它公众号账号编号
     */
    private static final Long OTHER_ACCOUNT_ID = 2L;
    /**
     * 其它公众号的 appId
     */
    private static final String OTHER_APP_ID = "wx_other";
    /**
     * 关注时间：公众号平台返回的是秒级时间戳，落库按系统时区转换
     */
    private static final Long SUBSCRIBE_TIMESTAMP = 1700000000L;
    /**
     * 关注时间
     */
    private static final LocalDateTime SUBSCRIBE_TIME = LocalDateTime.ofInstant(
            Instant.ofEpochSecond(SUBSCRIBE_TIMESTAMP), ZoneId.systemDefault());

    @Resource
    private MpUserServiceImpl userService;

    @Resource
    private MpUserMapper mpUserMapper;

    @MockitoBean
    private MpAccountService mpAccountService;
    @MockitoBean
    private MpServiceFactory mpServiceFactory;

    @Test
    public void testSaveUser_insert() {
        // mock 数据（其它公众号下 openid 相同的粉丝）
        MpUserDO otherUser = insertUser(OTHER_ACCOUNT_ID, OTHER_APP_ID, "openid_01", "其它公众号的粉丝");
        // 准备参数
        WxMpUser wxMpUser = buildWxMpUser("openid_01", SUBSCRIBE_TIMESTAMP);
        wxMpUser.setUnionId("union_01");
        wxMpUser.setLanguage("zh_CN");
        wxMpUser.setTagIds(new Long[]{2L, 3L});
        // mock 方法（公众号账号）
        mockAccountCache();

        // 调用
        MpUserDO user = userService.saveUser(APP_ID, wxMpUser);
        // 断言：新增到当前公众号
        MpUserDO dbUser = mpUserMapper.selectById(user.getId());
        assertEquals(ACCOUNT_ID, dbUser.getAccountId());
        assertEquals(APP_ID, dbUser.getAppId());
        assertEquals("openid_01", dbUser.getOpenid());
        assertEquals("union_01", dbUser.getUnionId());
        assertEquals("zh_CN", dbUser.getLanguage());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dbUser.getSubscribeStatus());
        assertEquals(SUBSCRIBE_TIME, dbUser.getSubscribeTime());
        assertEquals(Arrays.asList(2L, 3L), dbUser.getTagIds());
        // 断言：其它公众号下 openid 相同的粉丝不受影响
        assertEquals(2, mpUserMapper.selectCount());
        assertEquals("其它公众号的粉丝", mpUserMapper.selectById(otherUser.getId()).getNickname());
    }

    @Test
    public void testSaveUser_update() {
        // mock 数据（已取消关注的粉丝）
        MpUserDO dbUser = insertUser(ACCOUNT_ID, APP_ID, "openid_01", "老粉丝");
        mpUserMapper.updateById(new MpUserDO().setId(dbUser.getId()).setSubscribeStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 准备参数
        WxMpUser wxMpUser = buildWxMpUser("openid_01", SUBSCRIBE_TIMESTAMP);
        // mock 方法（公众号账号）
        mockAccountCache();

        // 调用
        MpUserDO user = userService.saveUser(APP_ID, wxMpUser);
        // 断言：按 appId + openid 更新原记录，不新增
        assertEquals(dbUser.getId(), user.getId());
        assertEquals(1, mpUserMapper.selectCount());
        MpUserDO updatedUser = mpUserMapper.selectById(dbUser.getId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), updatedUser.getSubscribeStatus());
        assertEquals(SUBSCRIBE_TIME, updatedUser.getSubscribeTime());
    }

    @Test
    public void testSyncUser_success() throws WxErrorException {
        // mock 数据（当前公众号已有 openid_01，其它公众号有 openid_02）
        MpUserDO dbUser = insertUser(ACCOUNT_ID, APP_ID, "openid_01", "老粉丝");
        MpUserDO otherUser = insertUser(OTHER_ACCOUNT_ID, OTHER_APP_ID, "openid_02", "其它公众号的粉丝");
        // mock 方法（公众号账号）
        when(mpAccountService.getRequiredAccount(eq(ACCOUNT_ID)))
                .thenReturn(new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID));
        // mock 方法（公众号平台：一页两个粉丝，没有下一页）
        WxMpService mpService = mock(WxMpService.class);
        WxMpUserService wxUserService = mock(WxMpUserService.class);
        when(mpServiceFactory.getRequiredMpService(eq(ACCOUNT_ID))).thenReturn(mpService);
        when(mpService.getUserService()).thenReturn(wxUserService);
        WxMpUserList wxUserList = new WxMpUserList();
        wxUserList.setOpenids(Arrays.asList("openid_01", "openid_02"));
        wxUserList.setNextOpenid("");
        when(wxUserService.userList(isNull())).thenReturn(wxUserList);
        WxMpUser wxUser1 = buildWxMpUser("openid_01", SUBSCRIBE_TIMESTAMP);
        wxUser1.setRemark("平台上的备注");
        WxMpUser wxUser2 = buildWxMpUser("openid_02", SUBSCRIBE_TIMESTAMP);
        when(wxUserService.userInfoList(eq(Arrays.asList("openid_01", "openid_02"))))
                .thenReturn(Arrays.asList(wxUser1, wxUser2));

        // 调用
        userService.syncUser(ACCOUNT_ID);
        // 断言：已有的粉丝被更新
        assertEquals(3, mpUserMapper.selectCount());
        assertEquals("平台上的备注", mpUserMapper.selectById(dbUser.getId()).getRemark());
        // 断言：新粉丝插入到当前公众号
        MpUserDO newUser = mpUserMapper.selectByAppIdAndOpenid(APP_ID, "openid_02");
        assertEquals(ACCOUNT_ID, newUser.getAccountId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), newUser.getSubscribeStatus());
        // 断言：其它公众号下 openid 相同的粉丝不受影响
        MpUserDO otherDbUser = mpUserMapper.selectById(otherUser.getId());
        assertEquals(OTHER_APP_ID, otherDbUser.getAppId());
        assertEquals("其它公众号的粉丝", otherDbUser.getNickname());
    }

    @Test
    public void testUpdateUserUnsubscribed_success() {
        // mock 数据（两个公众号下 openid 相同的粉丝）
        MpUserDO dbUser = insertUser(ACCOUNT_ID, APP_ID, "openid_01", "粉丝");
        MpUserDO otherUser = insertUser(OTHER_ACCOUNT_ID, OTHER_APP_ID, "openid_01", "其它公众号的粉丝");

        // 调用
        userService.updateUserUnsubscribed(APP_ID, "openid_01");
        // 断言：只有当前公众号的粉丝变成取消关注
        MpUserDO user = mpUserMapper.selectById(dbUser.getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), user.getSubscribeStatus());
        assertNotNull(user.getUnsubscribeTime());
        MpUserDO otherDbUser = mpUserMapper.selectById(otherUser.getId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), otherDbUser.getSubscribeStatus());
        assertNull(otherDbUser.getUnsubscribeTime());
    }

    @Test
    public void testUpdateUser_success() throws WxErrorException {
        // mock 数据
        MpUserDO dbUser = insertUser(ACCOUNT_ID, APP_ID, "openid_01", "粉丝");
        // 准备参数
        MpUserUpdateReqVO reqVO = new MpUserUpdateReqVO().setId(dbUser.getId())
                .setNickname("新昵称").setRemark("新备注").setTagIds(Arrays.asList(2L, 3L));
        // mock 方法（公众号平台：粉丝原来有标签 1）
        WxMpUserTagService wxUserTagService = mockUserTagService();
        when(wxUserTagService.userTagList(eq("openid_01"))).thenReturn(Collections.singletonList(1L));

        // 调用
        userService.updateUser(reqVO);
        // 断言：公众号平台上先取消原标签，再打上新标签
        verify(wxUserTagService).batchUntagging(eq(1L), eq(new String[]{"openid_01"}));
        verify(wxUserTagService).batchTagging(eq(2L), eq(new String[]{"openid_01"}));
        verify(wxUserTagService).batchTagging(eq(3L), eq(new String[]{"openid_01"}));
        // 断言：数据库更新
        MpUserDO user = mpUserMapper.selectById(dbUser.getId());
        assertEquals("新昵称", user.getNickname());
        assertEquals("新备注", user.getRemark());
        assertEquals(Arrays.asList(2L, 3L), user.getTagIds());
    }

    @Test
    public void testUpdateUser_wxError() throws WxErrorException {
        // mock 数据
        MpUserDO dbUser = insertUser(ACCOUNT_ID, APP_ID, "openid_01", "粉丝");
        // 准备参数
        MpUserUpdateReqVO reqVO = new MpUserUpdateReqVO().setId(dbUser.getId())
                .setNickname("新昵称").setTagIds(Collections.singletonList(2L));
        // mock 方法（公众号平台报错）
        WxMpUserTagService wxUserTagService = mockUserTagService();
        when(wxUserTagService.userTagList(eq("openid_01")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(45159).errorMsg("invalid tag").build()));

        // 调用，并断言异常
        assertServiceException(() -> userService.updateUser(reqVO), USER_UPDATE_TAG_FAIL, "invalid tag");
        // 断言：数据库未更新
        assertEquals("粉丝", mpUserMapper.selectById(dbUser.getId()).getNickname());
        verify(wxUserTagService, never()).batchTagging(any(), any());
    }

    @Test
    public void testUpdateUser_notExists() {
        // 准备参数
        MpUserUpdateReqVO reqVO = new MpUserUpdateReqVO().setId(-1L).setNickname("新昵称");

        // 调用，并断言异常
        assertServiceException(() -> userService.updateUser(reqVO), USER_NOT_EXISTS);
    }

    private MpUserDO insertUser(Long accountId, String appId, String openid, String nickname) {
        MpUserDO user = new MpUserDO().setAccountId(accountId).setAppId(appId).setOpenid(openid)
                .setNickname(nickname).setSubscribeStatus(CommonStatusEnum.ENABLE.getStatus());
        mpUserMapper.insert(user);
        return user;
    }

    private static WxMpUser buildWxMpUser(String openid, Long subscribeTime) {
        WxMpUser wxMpUser = new WxMpUser();
        wxMpUser.setOpenId(openid);
        wxMpUser.setSubscribe(true);
        wxMpUser.setSubscribeTime(subscribeTime);
        return wxMpUser;
    }

    private void mockAccountCache() {
        when(mpAccountService.getAccountFromCache(eq(APP_ID)))
                .thenReturn(new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID));
    }

    private WxMpUserTagService mockUserTagService() {
        WxMpService mpService = mock(WxMpService.class);
        WxMpUserTagService wxUserTagService = mock(WxMpUserTagService.class);
        when(mpServiceFactory.getRequiredMpService(eq(APP_ID))).thenReturn(mpService);
        when(mpService.getUserTagService()).thenReturn(wxUserTagService);
        return wxUserTagService;
    }

}
