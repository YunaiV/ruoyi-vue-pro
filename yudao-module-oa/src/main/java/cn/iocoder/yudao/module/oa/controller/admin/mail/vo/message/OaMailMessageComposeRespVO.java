package cn.iocoder.yudao.module.oa.controller.admin.mail.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 写信预填 Response VO")
@Data
public class OaMailMessageComposeRespVO {

    @Schema(description = "邮箱账号编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long accountId;

    @Schema(description = "原草稿编号，编辑草稿时返回", example = "1024")
    private Long draftId;

    @Schema(description = "收件人", example = "[\"recipient@example.com\"]")
    private List<String> recipients;

    @Schema(description = "抄送人", example = "[\"cc@example.com\"]")
    private List<String> ccs;

    @Schema(description = "主题", example = "项目评审会议通知")
    private String subject;

    @Schema(description = "正文 HTML", example = "<p>请查收本周工作安排。</p>")
    private String content;

    @Schema(description = "回复或转发的原邮件编号", example = "1024")
    private Long sourceId;

    @Schema(description = "写信方式，编辑草稿时返回 new", requiredMode = Schema.RequiredMode.REQUIRED, example = "new")
    private String mode;

    @Schema(description = "保留的原邮件附件路径，编辑草稿和转发时返回")
    private List<String> attachmentParts;

    @Schema(description = "原邮件附件，编辑草稿和转发时返回")
    private List<OaMailMessageRespVO.Attachment> attachments;

}
