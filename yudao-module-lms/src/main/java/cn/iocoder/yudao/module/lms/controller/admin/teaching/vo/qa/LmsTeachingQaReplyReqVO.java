package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

import java.util.List;

@Schema(description = "管理后台 - LMS 答疑回复 Request VO")
@Data
public class LmsTeachingQaReplyReqVO {

    @Schema(description = "提问编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "提问编号不能为空")
    private Long id;

    @Schema(description = "回复内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "请参考第二节")
    @NotBlank(message = "回复内容不能为空")
    @Size(max = 2000, message = "回复内容长度不能超过 2000 个字符")
    private String content;

    @Schema(description = "图片地址列表", example = "[\"https://www.iocoder.cn/a.png\"]")
    @Size(max = 9, message = "图片地址列表数量不能超过 9 个")
    private List<@NotBlank(message = "图片地址不能为空") @URL(message = "图片地址格式不正确") String> picUrls;

}
