package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考试中心的个人题本分页 Request VO")
@Data
public class ExamPortalUserQuestionPageReqVO extends PageParam {

    @Schema(description = "是否错题", example = "true")
    private Boolean wrong;

    @Schema(description = "是否收藏", example = "true")
    private Boolean favorite;

    @Schema(description = "题库编号", example = "1024")
    private Long bankId;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", example = "1")
    @InEnum(ExamQuestionTypeEnum.class)
    private Integer questionType;

    @Schema(description = "题干关键字", example = "火警")
    private String keyword;

}
