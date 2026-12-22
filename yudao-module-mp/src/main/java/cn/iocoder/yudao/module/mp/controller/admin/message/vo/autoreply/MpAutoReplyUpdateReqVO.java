package cn.iocoder.yudao.module.mp.controller.admin.message.vo.autoreply;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mp.dal.dataobject.message.MpMessageDO;
import cn.iocoder.yudao.module.mp.enums.message.MpAutoReplyMatchEnum;
import cn.iocoder.yudao.module.mp.enums.message.MpAutoReplyTypeEnum;
import cn.iocoder.yudao.module.mp.framework.mp.core.util.MpUtils.ImageMessageGroup;
import cn.iocoder.yudao.module.mp.framework.mp.core.util.MpUtils.MusicMessageGroup;
import cn.iocoder.yudao.module.mp.framework.mp.core.util.MpUtils.NewsMessageGroup;
import cn.iocoder.yudao.module.mp.framework.mp.core.util.MpUtils.TextMessageGroup;
import cn.iocoder.yudao.module.mp.framework.mp.core.util.MpUtils.VideoMessageGroup;
import cn.iocoder.yudao.module.mp.framework.mp.core.util.MpUtils.ViewLimitedButtonGroup;
import cn.iocoder.yudao.module.mp.framework.mp.core.util.MpUtils.VoiceMessageGroup;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

// 回复类型、请求消息、响应消息三组字段及其校验与 MpAutoReplyCreateReqVO 相同，两处要一起改。
// 没有继承它，是因为创建必填的 accountId 不属于更新请求
@Schema(description = "管理后台 - 公众号自动回复的更新 Request VO")
@Data
public class MpAutoReplyUpdateReqVO {

    @Schema(description = "回复类型，参见 MpAutoReplyTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "回复类型不能为空")
    @InEnum(MpAutoReplyTypeEnum.class)
    private Integer type;

    // ==================== 请求消息 ====================

    @Schema(description = "请求的关键字 当 type 为 MpAutoReplyTypeEnum#KEYWORD 时，必填", example = "关键字")
    private String requestKeyword;
    @Schema(description = "请求的匹配方式，参见 MpAutoReplyMatchEnum 枚举；当 type 为 MpAutoReplyTypeEnum#KEYWORD 时，必填", example = "1")
    @InEnum(MpAutoReplyMatchEnum.class)
    private Integer requestMatch;

    @Schema(description = "请求的消息类型 当 type 为 MpAutoReplyTypeEnum#MESSAGE 时，必填", example = "text")
    private String requestMessageType;

    // ==================== 响应消息 ====================

    @Schema(description = "回复的消息类型，参见 WxConsts.XmlMsgType 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "text")
    @NotEmpty(message = "回复的消息类型不能为空")
    private String responseMessageType;

    @Schema(description = "回复的消息内容", example = "欢迎关注")
    @NotEmpty(message = "回复的消息内容不能为空", groups = TextMessageGroup.class)
    private String responseContent;

    @Schema(description = "回复的媒体 id", example = "123456")
    @NotEmpty(message = "回复的消息 mediaId 不能为空",
            groups = {ImageMessageGroup.class, VoiceMessageGroup.class, VideoMessageGroup.class})
    private String responseMediaId;
    @Schema(description = "回复的媒体 URL", example = "https://www.iocoder.cn/xxx.jpg")
    @NotEmpty(message = "回复的消息 mediaId 不能为空",
            groups = {ImageMessageGroup.class, VoiceMessageGroup.class, VideoMessageGroup.class})
    private String responseMediaUrl;

    @Schema(description = "缩略图的媒体 id", example = "123456")
    @NotEmpty(message = "回复的消息 thumbMediaId 不能为空", groups = {MusicMessageGroup.class})
    private String responseThumbMediaId;
    @Schema(description = "缩略图的媒体 URL", example = "https://www.iocoder.cn/xxx.jpg")
    @NotEmpty(message = "回复的消息 thumbMedia 地址不能为空", groups = {MusicMessageGroup.class})
    private String responseThumbMediaUrl;

    @Schema(description = "回复的标题", example = "视频标题")
    @NotEmpty(message = "回复的消息标题不能为空", groups = VideoMessageGroup.class)
    private String responseTitle;
    @Schema(description = "回复的描述", example = "视频描述")
    @NotEmpty(message = "消息描述不能为空", groups = VideoMessageGroup.class)
    private String responseDescription;

    @Schema(description = "回复的图文消息，消息类型为 NEWS 时使用")
    @NotNull(message = "回复的图文消息不能为空", groups = {NewsMessageGroup.class, ViewLimitedButtonGroup.class})
    @Valid
    private List<MpMessageDO.Article> responseArticles;

    @Schema(description = "回复的音乐链接", example = "https://www.iocoder.cn/xxx.mp3")
    @NotEmpty(message = "回复的音乐链接不能为空", groups = MusicMessageGroup.class)
    @URL(message = "回复的高质量音乐链接格式不正确", groups = MusicMessageGroup.class)
    private String responseMusicUrl;
    @Schema(description = "高质量音乐链接", example = "https://www.iocoder.cn/xxx.mp3")
    @NotEmpty(message = "回复的高质量音乐链接不能为空", groups = MusicMessageGroup.class)
    @URL(message = "回复的高质量音乐链接格式不正确", groups = MusicMessageGroup.class)
    private String responseHqMusicUrl;

    // ==================== 主键 ====================

    @Schema(description = "主键", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "主键不能为空")
    private Long id;

    // ==================== 组合校验 ====================
    // 兼容：isRequestKeywordValid 不加 @JsonIgnore，它已作为 requestKeywordValid 属性出现在已发布的 OpenAPI 模型里，
    // 加上会改变 schema。type 与枚举常量的比较恒不相等、校验恒通过，是待确认的存量问题，这里不改

    @AssertTrue(message = "请求的关键字不能为空")
    public boolean isRequestKeywordValid() {
        return ObjectUtil.notEqual(type, MpAutoReplyTypeEnum.KEYWORD)
                || requestKeyword != null;
    }

    @AssertTrue(message = "请求的关键字的匹配不能为空")
    @JsonIgnore
    public boolean isRequestMatchValid() {
        return ObjectUtil.notEqual(type, MpAutoReplyTypeEnum.KEYWORD)
                || requestMatch != null;
    }

    @AssertTrue(message = "请求的消息类型不能为空")
    @JsonIgnore
    public boolean isRequestMessageTypeValid() {
        return ObjectUtil.notEqual(type, MpAutoReplyTypeEnum.MESSAGE)
                || requestMessageType != null;
    }

}
