package cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 题库参考资料分页 Request VO")
@Data
public class ExamBankDocumentPageReqVO extends PageParam {

    @Schema(description = "题库编号；不传时检索全部题库", example = "1024")
    private Long bankId;

    @Schema(description = "关键词，匹配标题或正文", example = "灭火器")
    @Size(max = 100, message = "关键词长度不能超过 100 个字符")
    private String keyword;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
