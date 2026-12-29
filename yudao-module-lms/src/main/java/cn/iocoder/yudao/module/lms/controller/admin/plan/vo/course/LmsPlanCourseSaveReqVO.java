package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Schema(description = "管理后台 - LMS 培训计划课程保存 Request VO")
@Data
public class LmsPlanCourseSaveReqVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "课程列表，按学习顺序排列，允许为空数组", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "课程列表不能为空")
    @Valid
    private List<Course> courses;

    @AssertTrue(message = "培训计划课程重复")
    @JsonIgnore
    public boolean isCoursesValid() {
        List<Long> courseIds = convertList(courses, Course::getCourseId);
        return convertSet(courseIds).size() == courseIds.size();
    }

    @Schema(description = "课程")
    @Data
    public static class Course {

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "课程编号不能为空")
        private Long courseId;

        @Schema(description = "是否必修", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        @NotNull(message = "是否必修不能为空")
        private Boolean required;

        @Schema(description = "课程截止时间")
        private LocalDateTime deadlineTime;

    }

}
