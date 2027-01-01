package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "匿名访问 - 公开问卷 Response VO")
@Data
public class SurveyShareRespVO {

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    private String code;

    @Schema(description = "问卷编号，仅内部员工问卷返回", example = "1024")
    private Long surveyId;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户满意度调查")
    private String title;

    @Schema(description = "问卷说明", example = "预计 3 分钟完成")
    private String description;

    @Schema(description = "收集状态，参见 SurveyCollectStateEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer state;

    @Schema(description = "状态提示", example = "问卷已停止收集")
    private String message;

    @Schema(description = "访问方式，参见 SurveyAccessModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer accessMode;

    @Schema(description = "是否需要滑块验证", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean captcha;

    @Schema(description = "当前设备是否已达到填写次数上限", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean deviceLimited;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "外观")
    private SurveyStyleConfig style;

    @Schema(description = "是否仅允许在微信内填写", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean wechatOnly;

    @Schema(description = "是否需要微信授权后填写", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean wechatAuthEnabled;

    @Schema(description = "微信分享标题，为空表示使用问卷标题", example = "邀您填写客户满意度调查")
    private String wechatShareTitle;

    @Schema(description = "微信分享描述，为空表示使用问卷说明", example = "只需 3 分钟")
    private String wechatShareDesc;

    @Schema(description = "微信分享图标地址，为空表示使用默认图标", example = "https://www.iocoder.cn/share.png")
    private String wechatShareImage;

}
