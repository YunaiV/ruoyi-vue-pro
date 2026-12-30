package cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

@Schema(description = "管理后台 - 题库参考资料新增/修改 Request VO")
@Data
public class ExamBankDocumentSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "题库编号不能为空")
    private Long bankId;

    @Schema(description = "资料标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "消防安全手册")
    @NotBlank(message = "资料标题不能为空")
    @Size(max = 200, message = "资料标题长度不能超过 200 个字符")
    private String title;

    @Schema(description = "附件地址，只支持 http、https", example = "https://www.iocoder.cn/fire.pdf")
    @Size(max = 512, message = "附件地址长度不能超过 512 个字符")
    @URL(regexp = "^$|^https?://.+", message = "附件地址格式不正确")
    private String fileUrl;

    @Schema(description = "附件原文件名", example = "消防安全手册.pdf")
    @Size(max = 255, message = "附件原文件名长度不能超过 255 个字符")
    private String fileName;

    @Schema(description = "资料正文，用于关键词检索", example = "灭火器应当放置在明显的位置")
    @Size(max = ExamBankDocumentDO.CONTENT_MAX_LENGTH, message = "资料正文长度不能超过 {max} 个字符")
    private String content;

    @Schema(description = "显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "显示顺序不能为空")
    private Integer sort;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "备注", example = "2026 版")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
