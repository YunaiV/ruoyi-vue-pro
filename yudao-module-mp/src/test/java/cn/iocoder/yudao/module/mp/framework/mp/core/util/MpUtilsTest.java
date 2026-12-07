package cn.iocoder.yudao.module.mp.framework.mp.core.util;

import cn.iocoder.yudao.module.mp.controller.admin.menu.vo.MpMenuSaveReqVO;
import cn.iocoder.yudao.module.mp.service.message.bo.MpMessageSendOutReqBO;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import me.chanjar.weixin.common.api.WxConsts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link MpUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class MpUtilsTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    public void testValidateMessage() {
        // 文本：必须有内容
        MpMessageSendOutReqBO text = new MpMessageSendOutReqBO();
        assertThrows(ConstraintViolationException.class,
                () -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.TEXT, text));
        text.setContent("你好");
        assertDoesNotThrow(() -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.TEXT, text));
        // 图片：只按图片的规则校验，不要求内容，必须有媒体 id
        MpMessageSendOutReqBO image = new MpMessageSendOutReqBO();
        assertThrows(ConstraintViolationException.class,
                () -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.IMAGE, image));
        image.setMediaId("media_01");
        assertDoesNotThrow(() -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.IMAGE, image));
        // 视频：除了媒体 id，还必须有标题和描述
        MpMessageSendOutReqBO video = new MpMessageSendOutReqBO().setMediaId("media_01");
        assertThrows(ConstraintViolationException.class,
                () -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.VIDEO, video));
        video.setTitle("标题").setDescription("描述");
        assertDoesNotThrow(() -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.VIDEO, video));
        // 音乐：必须有缩略图和两个音乐链接
        MpMessageSendOutReqBO music = new MpMessageSendOutReqBO().setThumbMediaId("thumb_01")
                .setMusicUrl("https://www.iocoder.cn/music.mp3");
        assertThrows(ConstraintViolationException.class,
                () -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.MUSIC, music));
        music.setHqMusicUrl("https://www.iocoder.cn/hq-music.mp3");
        assertDoesNotThrow(() -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.MUSIC, music));
        // 不支持的消息类型
        assertThrows(IllegalArgumentException.class,
                () -> MpUtils.validateMessage(validator, WxConsts.XmlMsgType.LINK, text));
    }

    @Test
    public void testValidateButton() {
        // 没有按钮类型（只作为父菜单）：不校验
        MpMenuSaveReqVO.Menu parent = new MpMenuSaveReqVO.Menu();
        assertDoesNotThrow(() -> MpUtils.validateButton(validator, null, null, parent));
        // 跳转网页：必须有链接
        MpMenuSaveReqVO.Menu view = new MpMenuSaveReqVO.Menu();
        assertThrows(ConstraintViolationException.class,
                () -> MpUtils.validateButton(validator, WxConsts.MenuButtonType.VIEW, null, view));
        view.setUrl("https://www.iocoder.cn/");
        assertDoesNotThrow(() -> MpUtils.validateButton(validator, WxConsts.MenuButtonType.VIEW, null, view));
        // 跳转小程序：除了链接，还必须有小程序的 appId 和页面路径
        assertThrows(ConstraintViolationException.class,
                () -> MpUtils.validateButton(validator, WxConsts.MenuButtonType.MINIPROGRAM, null, view));
        view.setMiniProgramAppId("wx_mini").setMiniProgramPagePath("pages/index/index");
        assertDoesNotThrow(() -> MpUtils.validateButton(validator, WxConsts.MenuButtonType.MINIPROGRAM, null, view));
        // 点击回复：按回复的消息类型校验消息内容
        MpMenuSaveReqVO.Menu click = new MpMenuSaveReqVO.Menu();
        click.setReplyMessageType(WxConsts.XmlMsgType.TEXT);
        assertThrows(ConstraintViolationException.class, () -> MpUtils.validateButton(validator,
                WxConsts.MenuButtonType.CLICK, WxConsts.XmlMsgType.TEXT, click));
        click.setReplyContent("请留言");
        assertDoesNotThrow(() -> MpUtils.validateButton(validator,
                WxConsts.MenuButtonType.CLICK, WxConsts.XmlMsgType.TEXT, click));
        // 扫码推事件等类型：不需要额外字段
        assertDoesNotThrow(() -> MpUtils.validateButton(validator, WxConsts.MenuButtonType.SCANCODE_PUSH, null, parent));
        assertDoesNotThrow(() -> MpUtils.validateButton(validator, WxConsts.MenuButtonType.LOCATION_SELECT, null, parent));
        // 不支持的按钮类型
        assertThrows(IllegalArgumentException.class,
                () -> MpUtils.validateButton(validator, WxConsts.MenuButtonType.MEDIA_ID, null, parent));
    }

    @Test
    public void testGetMediaFileType() {
        assertEquals(WxConsts.MediaFileType.IMAGE, MpUtils.getMediaFileType(WxConsts.XmlMsgType.IMAGE));
        assertEquals(WxConsts.MediaFileType.VOICE, MpUtils.getMediaFileType(WxConsts.XmlMsgType.VOICE));
        assertEquals(WxConsts.MediaFileType.VIDEO, MpUtils.getMediaFileType(WxConsts.XmlMsgType.VIDEO));
        // 其它类型按普通文件处理
        assertEquals(WxConsts.MediaFileType.FILE, MpUtils.getMediaFileType(WxConsts.XmlMsgType.SHORTVIDEO));
    }

}
