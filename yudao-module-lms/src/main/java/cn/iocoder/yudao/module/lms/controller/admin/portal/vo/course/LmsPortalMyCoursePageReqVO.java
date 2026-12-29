package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 我的课程分页 Request VO")
@Data
public class LmsPortalMyCoursePageReqVO extends PageParam {

    @Schema(description = "课程名称，模糊匹配", example = "安全")
    private String name;

    @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", example = "10")
    @InEnum(value = LmsEnrollmentStatusEnum.class, message = "选课状态必须是 {value}")
    private Integer status;

    @Schema(description = "是否仅看收藏", example = "false")
    private Boolean onlyFavorite;

}
