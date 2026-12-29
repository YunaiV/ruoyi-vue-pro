package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课程中心课程分页 Request VO")
@Data
public class LmsPortalCoursePageReqVO extends PageParam {

    @Schema(description = "课程名称，模糊匹配", example = "安全")
    private String name;

    @Schema(description = "分类编号，包含子分类", example = "1024")
    private Long categoryId;

    @Schema(description = "讲师编号", example = "1024")
    private Long lecturerId;

}
