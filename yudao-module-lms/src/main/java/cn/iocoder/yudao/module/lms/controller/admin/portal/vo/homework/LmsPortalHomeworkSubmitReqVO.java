package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileSaveReqVO;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 学员提交作业 Request VO")
@Data
public class LmsPortalHomeworkSubmitReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课时编号不能为空")
    private Long lessonId;

    @Schema(description = "提交正文，与附件至少填写一项", example = "我的答案")
    @Size(max = 20000, message = "提交正文长度不能超过 20000 个字符")
    private String content;

    @Schema(description = "提交附件")
    @Valid
    @Size(max = 10, message = "提交附件数量不能超过 10 个")
    private List<LmsFileSaveReqVO> attachments;

    @AssertTrue(message = "请填写作业内容或上传附件")
    @JsonIgnore
    public boolean isContentValid() {
        return StrUtil.isNotBlank(content) || CollUtil.isNotEmpty(attachments);
    }

}
