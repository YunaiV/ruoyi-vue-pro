package cn.iocoder.yudao.module.mp.service.menu;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.menu.vo.MpMenuSaveReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.menu.MpMenuDO;
import cn.iocoder.yudao.module.mp.dal.mysql.menu.MpMenuMapper;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import cn.iocoder.yudao.module.mp.service.message.MpMessageService;
import cn.iocoder.yudao.module.mp.service.message.bo.MpMessageSendOutReqBO;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import me.chanjar.weixin.common.api.WxConsts;
import me.chanjar.weixin.common.bean.menu.WxMenu;
import me.chanjar.weixin.common.bean.menu.WxMenuButton;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpMenuService;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.message.WxMpXmlOutMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MENU_DELETE_FAIL;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MENU_SAVE_FAIL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpMenuServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({MpMenuServiceImpl.class, ValidationAutoConfiguration.class})
public class MpMenuServiceImplTest extends BaseDbUnitTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final String APP_ID = "wx_app";
    private static final Long OTHER_ACCOUNT_ID = 2L;
    private static final String OTHER_APP_ID = "wx_other";

    @Resource
    private MpMenuServiceImpl menuService;

    @Resource
    private MpMenuMapper mpMenuMapper;

    @MockitoBean
    private MpMessageService mpMessageService;
    @MockitoBean
    private MpAccountService mpAccountService;
    @MockitoBean
    private MpServiceFactory mpServiceFactory;

    /**
     * 公众号平台的菜单接口
     */
    private WxMpMenuService wxMenuService;

    @BeforeEach
    public void setUp() {
        WxMpService mpService = mock(WxMpService.class);
        wxMenuService = mock(WxMpMenuService.class);
        when(mpServiceFactory.getRequiredMpService(eq(ACCOUNT_ID))).thenReturn(mpService);
        when(mpService.getMenuService()).thenReturn(wxMenuService);
        when(mpAccountService.getRequiredAccount(eq(ACCOUNT_ID)))
                .thenReturn(new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID));
    }

    @Test
    public void testSaveMenu_success() throws WxErrorException {
        // mock 数据（当前公众号的旧菜单、其它公众号的菜单）
        MpMenuDO oldMenu = insertClickMenu(ACCOUNT_ID, APP_ID, "old_key", "旧菜单的回复");
        MpMenuDO otherMenu = insertClickMenu(OTHER_ACCOUNT_ID, OTHER_APP_ID, "other_key", "其它公众号的回复");
        // 准备参数：一个带子菜单的父菜单，一个点击回复文本的顶级菜单
        MpMenuSaveReqVO.Menu child = new MpMenuSaveReqVO.Menu();
        child.setName("官网").setType(WxConsts.MenuButtonType.VIEW).setUrl("https://www.iocoder.cn/");
        MpMenuSaveReqVO.Menu parent = new MpMenuSaveReqVO.Menu();
        parent.setChildren(Collections.singletonList(child));
        parent.setName("更多").setType(WxConsts.MenuButtonType.VIEW).setUrl("https://www.iocoder.cn/parent");
        MpMenuSaveReqVO.Menu click = new MpMenuSaveReqVO.Menu();
        click.setName("联系我们").setMenuKey("contact_key").setType(WxConsts.MenuButtonType.CLICK)
                .setReplyMessageType(WxConsts.XmlMsgType.TEXT).setReplyContent("请留言");
        MpMenuSaveReqVO reqVO = new MpMenuSaveReqVO().setAccountId(ACCOUNT_ID).setMenus(Arrays.asList(parent, click));

        // 调用
        menuService.saveMenu(reqVO);
        // 断言：同步给公众号平台的菜单结构
        ArgumentCaptor<WxMenu> wxMenuCaptor = ArgumentCaptor.forClass(WxMenu.class);
        verify(wxMenuService).menuCreate(wxMenuCaptor.capture());
        List<WxMenuButton> buttons = wxMenuCaptor.getValue().getButtons();
        assertEquals(2, buttons.size());
        assertEquals("更多", buttons.get(0).getName());
        assertEquals(1, buttons.get(0).getSubButtons().size());
        assertEquals("官网", buttons.get(0).getSubButtons().get(0).getName());
        assertEquals("https://www.iocoder.cn/", buttons.get(0).getSubButtons().get(0).getUrl());
        assertEquals("contact_key", buttons.get(1).getKey());
        assertEquals(WxConsts.MenuButtonType.CLICK, buttons.get(1).getType());
        // 断言：当前公众号的菜单整体替换
        assertNull(mpMenuMapper.selectById(oldMenu.getId()));
        Map<String, MpMenuDO> menus = convertMap(mpMenuMapper.selectListByAccountId(ACCOUNT_ID), MpMenuDO::getName);
        assertEquals(3, menus.size());
        // 断言：有子菜单的父菜单只保存名称
        MpMenuDO parentMenu = menus.get("更多");
        assertEquals(MpMenuDO.ID_ROOT, parentMenu.getParentId());
        assertEquals(APP_ID, parentMenu.getAppId());
        assertNull(parentMenu.getType());
        assertNull(parentMenu.getUrl());
        // 断言：子菜单挂在父菜单下
        MpMenuDO childMenu = menus.get("官网");
        assertEquals(parentMenu.getId(), childMenu.getParentId());
        assertEquals(WxConsts.MenuButtonType.VIEW, childMenu.getType());
        assertEquals("https://www.iocoder.cn/", childMenu.getUrl());
        // 断言：点击菜单保存回复内容
        MpMenuDO clickMenu = menus.get("联系我们");
        assertEquals(MpMenuDO.ID_ROOT, clickMenu.getParentId());
        assertEquals("contact_key", clickMenu.getMenuKey());
        assertEquals(WxConsts.XmlMsgType.TEXT, clickMenu.getReplyMessageType());
        assertEquals("请留言", clickMenu.getReplyContent());
        // 断言：其它公众号的菜单不受影响
        assertNotNull(mpMenuMapper.selectById(otherMenu.getId()));
    }

    @Test
    public void testSaveMenu_wxError() throws WxErrorException {
        // mock 数据（当前公众号的旧菜单）
        MpMenuDO oldMenu = insertClickMenu(ACCOUNT_ID, APP_ID, "old_key", "旧菜单的回复");
        // 准备参数
        MpMenuSaveReqVO.Menu view = new MpMenuSaveReqVO.Menu();
        view.setName("官网").setType(WxConsts.MenuButtonType.VIEW).setUrl("https://www.iocoder.cn/");
        MpMenuSaveReqVO reqVO = new MpMenuSaveReqVO().setAccountId(ACCOUNT_ID).setMenus(Collections.singletonList(view));
        // mock 方法（公众号平台报错）
        when(wxMenuService.menuCreate(any(WxMenu.class)))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(40018).errorMsg("invalid button name size").build()));

        // 调用，并断言异常
        assertServiceException(() -> menuService.saveMenu(reqVO), MENU_SAVE_FAIL, "invalid button name size");
        // 断言：旧菜单还在，没有新增
        assertNotNull(mpMenuMapper.selectById(oldMenu.getId()));
        assertEquals(1, mpMenuMapper.selectCount());
    }

    @Test
    public void testSaveMenu_viewWithoutUrl() throws WxErrorException {
        // 准备参数：跳转网页的菜单没有链接
        MpMenuSaveReqVO.Menu view = new MpMenuSaveReqVO.Menu();
        view.setName("官网").setType(WxConsts.MenuButtonType.VIEW);
        MpMenuSaveReqVO reqVO = new MpMenuSaveReqVO().setAccountId(ACCOUNT_ID).setMenus(Collections.singletonList(view));

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> menuService.saveMenu(reqVO));
        // 断言：没有同步给公众号平台
        verify(wxMenuService, never()).menuCreate(any(WxMenu.class));
    }

    @Test
    public void testSaveMenu_clickWithoutReplyContent() throws WxErrorException {
        // 准备参数：点击回复文本的菜单没有回复内容
        MpMenuSaveReqVO.Menu click = new MpMenuSaveReqVO.Menu();
        click.setName("联系我们").setMenuKey("contact_key").setType(WxConsts.MenuButtonType.CLICK)
                .setReplyMessageType(WxConsts.XmlMsgType.TEXT);
        MpMenuSaveReqVO reqVO = new MpMenuSaveReqVO().setAccountId(ACCOUNT_ID).setMenus(Collections.singletonList(click));

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> menuService.saveMenu(reqVO));
        // 断言：没有同步给公众号平台
        verify(wxMenuService, never()).menuCreate(any(WxMenu.class));
    }

    @Test
    public void testDeleteMenuListByAccountId_success() throws WxErrorException {
        // mock 数据（当前公众号和其它公众号的菜单）
        MpMenuDO menu = insertClickMenu(ACCOUNT_ID, APP_ID, "key", "回复");
        MpMenuDO otherMenu = insertClickMenu(OTHER_ACCOUNT_ID, OTHER_APP_ID, "key", "其它公众号的回复");

        // 调用
        menuService.deleteMenuListByAccountId(ACCOUNT_ID);
        // 断言：公众号平台和数据库里当前公众号的菜单都被删除
        verify(wxMenuService).menuDelete();
        assertNull(mpMenuMapper.selectById(menu.getId()));
        assertNotNull(mpMenuMapper.selectById(otherMenu.getId()));
    }

    @Test
    public void testDeleteMenuListByAccountId_wxError() throws WxErrorException {
        // mock 数据
        MpMenuDO menu = insertClickMenu(ACCOUNT_ID, APP_ID, "key", "回复");
        // mock 方法（公众号平台报错）
        doThrow(new WxErrorException(WxError.builder().errorCode(48001).errorMsg("api unauthorized").build()))
                .when(wxMenuService).menuDelete();

        // 调用，并断言异常
        assertServiceException(() -> menuService.deleteMenuListByAccountId(ACCOUNT_ID), MENU_DELETE_FAIL, "api unauthorized");
        // 断言：菜单未被删除
        assertNotNull(mpMenuMapper.selectById(menu.getId()));
    }

    @Test
    public void testReply_success() {
        // mock 数据（两个公众号的菜单标识相同）
        insertClickMenu(ACCOUNT_ID, APP_ID, "key", "当前公众号的回复");
        insertClickMenu(OTHER_ACCOUNT_ID, OTHER_APP_ID, "key", "其它公众号的回复");
        // mock 方法（发送消息）
        WxMpXmlOutMessage outMessage = WxMpXmlOutMessage.TEXT().content("当前公众号的回复").build();
        when(mpMessageService.sendOutMessage(any())).thenReturn(outMessage);

        // 调用
        WxMpXmlOutMessage result = menuService.reply(APP_ID, "key", "openid_01");
        // 断言：按 appId + 菜单标识找到菜单，用它的回复内容发送
        assertSame(outMessage, result);
        ArgumentCaptor<MpMessageSendOutReqBO> captor = ArgumentCaptor.forClass(MpMessageSendOutReqBO.class);
        verify(mpMessageService).sendOutMessage(captor.capture());
        assertEquals(APP_ID, captor.getValue().getAppId());
        assertEquals("openid_01", captor.getValue().getOpenid());
        assertEquals(WxConsts.XmlMsgType.TEXT, captor.getValue().getType());
        assertEquals("当前公众号的回复", captor.getValue().getContent());
    }

    @Test
    public void testReply_menuNotFound() {
        // mock 数据（只有其它公众号有这个菜单标识）
        insertClickMenu(OTHER_ACCOUNT_ID, OTHER_APP_ID, "key", "其它公众号的回复");

        // 调用
        WxMpXmlOutMessage result = menuService.reply(APP_ID, "key", "openid_01");
        // 断言：不回复
        assertNull(result);
        verify(mpMessageService, never()).sendOutMessage(any());
    }

    private MpMenuDO insertClickMenu(Long accountId, String appId, String menuKey, String replyContent) {
        MpMenuDO menu = new MpMenuDO().setAccountId(accountId).setAppId(appId)
                .setName("菜单-" + menuKey).setMenuKey(menuKey).setParentId(MpMenuDO.ID_ROOT)
                .setType(WxConsts.MenuButtonType.CLICK)
                .setReplyMessageType(WxConsts.XmlMsgType.TEXT).setReplyContent(replyContent);
        mpMenuMapper.insert(menu);
        return menu;
    }

}
