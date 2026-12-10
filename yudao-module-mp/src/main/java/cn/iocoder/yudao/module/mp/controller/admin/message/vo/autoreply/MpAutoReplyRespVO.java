package cn.iocoder.yudao.module.mp.controller.admin.message.vo.autoreply;

import cn.iocoder.yudao.module.mp.dal.dataobject.message.MpMessageDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 公众号自动回复 Response VO")
@Data
public class MpAutoReplyRespVO {

    @Schema(description = "回复类型，参见 MpAutoReplyTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    // ==================== 请求消息 ====================

    @Schema(description = "请求的关键字 当 type 为 MpAutoReplyTypeEnum#KEYWORD 时，必填", example = "关键字")
    private String requestKeyword;
    @Schema(description = "请求的匹配方式，参见 MpAutoReplyMatchEnum 枚举；当 type 为 MpAutoReplyTypeEnum#KEYWORD 时，必填", example = "1")
    private Integer requestMatch;

    @Schema(description = "请求的消息类型 当 type 为 MpAutoReplyTypeEnum#MESSAGE 时，必填", example = "text")
    private String requestMessageType;

    // ==================== 响应消息 ====================

    @Schema(description = "回复的消息类型，参见 WxConsts.XmlMsgType 枚举", requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, example = "text")
    private String responseMessageType;

    @Schema(description = "回复的消息内容", example = "欢迎关注")
    private String responseContent;

    @Schema(description = "回复的媒体 id", example = "123456")
    private String responseMediaId;
    @Schema(description = "回复的媒体 URL", example = "https://www.iocoder.cn/xxx.jpg")
    private String responseMediaUrl;

    @Schema(description = "缩略图的媒体 id", example = "123456")
    private String responseThumbMediaId;
    @Schema(description = "缩略图的媒体 URL", example = "https://www.iocoder.cn/xxx.jpg")
    private String responseThumbMediaUrl;

    @Schema(description = "回复的标题", example = "视频标题")
    private String responseTitle;
    @Schema(description = "回复的描述", example = "视频描述")
    private String responseDescription;

    @Schema(description = "回复的图文消息，消息类型为 NEWS 时使用")
    private List<MpMessageDO.Article> responseArticles;

    @Schema(description = "回复的音乐链接", example = "https://www.iocoder.cn/xxx.mp3")
    private String responseMusicUrl;
    @Schema(description = "高质量音乐链接", example = "https://www.iocoder.cn/xxx.mp3")
    private String responseHqMusicUrl;

    // ==================== 其它 ====================

    @Schema(description = "主键", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "公众号账号的编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long accountId;
    @Schema(description = "公众号 appId", requiredMode = Schema.RequiredMode.REQUIRED, example = "wx1234567890")
    private String appId;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    // ==================== 兼容输出 ====================
    // 下面三个只读属性没有业务含义。响应类原来继承请求基类，基类里三个 @AssertTrue 校验方法被序列化成了恒为 true 的字段。
    // 拆成独立的响应类后原样保留这三个输出，避免改变已有的响应字段；确认各端不依赖之后可以直接删除

    public boolean isRequestKeywordValid() {
        return true;
    }

    public boolean isRequestMatchValid() {
        return true;
    }

    public boolean isRequestMessageTypeValid() {
        return true;
    }

}
