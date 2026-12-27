package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学员答疑分页 Request VO")
@Data
public class LmsTeachingQaPageReqVO extends PageParam {

    @Schema(description = "是否查看全部，需要对应权限", example = "false")
    private Boolean queryAll;

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "提问内容，模糊匹配", example = "如何")
    private String content;

    @Schema(description = "是否已答复", example = "false")
    private Boolean replied;

    @Schema(description = "是否隐藏", example = "false")
    private Boolean hidden;

}
