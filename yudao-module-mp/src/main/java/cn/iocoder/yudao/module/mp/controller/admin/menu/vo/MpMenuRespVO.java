package cn.iocoder.yudao.module.mp.controller.admin.menu.vo;

import cn.iocoder.yudao.module.mp.dal.dataobject.message.MpMessageDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 公众号菜单 Response VO")
@Data
public class MpMenuRespVO {

    @Schema(description = "菜单名称", example = "我的")
    private String name;

    @Schema(description = "菜单标识，对应公众号按钮的 key", example = "V1001_TODAY_MUSIC")
    private String menuKey;

    @Schema(description = "父菜单编号", example = "1024")
    private Long parentId;

    // ========== 按钮操作 ==========

    @Schema(description = "按钮类型，参见 WxConsts.MenuButtonType 枚举", example = "click")
    private String type;

    @Schema(description = "网页链接", example = "https://www.iocoder.cn/")
    private String url;

    @Schema(description = "小程序的 appId", example = "wx1234567890")
    private String miniProgramAppId;

    @Schema(description = "小程序的页面路径", example = "pages/index/index")
    private String miniProgramPagePath;

    @Schema(description ="跳转图文的媒体编号", example = "jCQk93AIIgp8ixClWcW_NXXqBKInNWNmq2XnPeDZl7IMVqWiNeL4FfELtggRXd83")
    private String articleId;

    // ========== 消息内容 ==========

    @Schema(description = "回复的消息类型 枚举 TEXT、IMAGE、VOICE、VIDEO、NEWS、MUSIC", example = "text")
    private String replyMessageType;

    @Schema(description = "回复的消息内容", example = "欢迎关注")
    private String replyContent;

    @Schema(description = "回复的媒体 id", example = "123456")
    private String replyMediaId;
    @Schema(description = "回复的媒体 URL", example = "https://www.iocoder.cn/xxx.jpg")
    private String replyMediaUrl;

    @Schema(description = "缩略图的媒体 id", example = "123456")
    private String replyThumbMediaId;
    @Schema(description = "缩略图的媒体 URL",example = "https://www.iocoder.cn/xxx.jpg")
    private String replyThumbMediaUrl;

    @Schema(description = "回复的标题", example = "视频标题")
    private String replyTitle;
    @Schema(description = "回复的描述", example = "视频描述")
    private String replyDescription;

    @Schema(description = "回复的图文消息数组，消息类型为 NEWS 时使用")
    private List<MpMessageDO.Article> replyArticles;

    @Schema(description = "回复的音乐链接", example = "https://www.iocoder.cn/xxx.mp3")
    private String replyMusicUrl;
    @Schema(description = "高质量音乐链接", example = "https://www.iocoder.cn/xxx.mp3")
    private String replyHqMusicUrl;

    // ========== 其它 ==========

    @Schema(description = "主键", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "公众号账号的编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long accountId;

    @Schema(description = "公众号 appId", requiredMode = Schema.RequiredMode.REQUIRED, example = "wx1234567890ox")
    private String appId;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
