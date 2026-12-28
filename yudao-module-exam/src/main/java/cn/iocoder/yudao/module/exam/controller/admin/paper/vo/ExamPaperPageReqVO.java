package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考试试卷分页 Request VO")
@Data
public class ExamPaperPageReqVO extends PageParam {

    @Schema(description = "试卷名称", example = "安全考核卷")
    private String name;

    @Schema(description = "分类编号，包含它的全部下级", example = "1024")
    private Long categoryId;

    @Schema(description = "组卷模式，参见 ExamPaperModeEnum 枚举", example = "1")
    @InEnum(ExamPaperModeEnum.class)
    private Integer mode;

    @Schema(description = "状态，参见 ExamPaperStatusEnum 枚举", example = "0")
    @InEnum(ExamPaperStatusEnum.class)
    private Integer status;

}
