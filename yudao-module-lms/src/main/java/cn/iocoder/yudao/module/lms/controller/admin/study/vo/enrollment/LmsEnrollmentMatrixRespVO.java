package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - LMS 部门学习进度矩阵 Response VO")
@Data
public class LmsEnrollmentMatrixRespVO {

    @Schema(description = "展示的课程列表，即矩阵的列", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Course> courses;

    @Schema(description = "学员行列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Row> list;

    @Schema(description = "符合条件的学员总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long total;

    @Schema(description = "矩阵课程")
    @Data
    public static class Course {

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "课程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息安全必修课")
        private String name;

        @Schema(description = "课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer lessonCount;

    }

    @Schema(description = "学员行")
    @Data
    public static class Row {

        @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Long userId;

        @Schema(description = "学员昵称", example = "张三")
        private String nickname;

        @Schema(description = "部门名称", example = "研发部")
        private String deptName;

        @Schema(description = "已选展示课程数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
        private Integer enrolledCourseCount;

        @Schema(description = "已完成展示课程数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer finishedCourseCount;

        @Schema(description = "已选展示课程的平均进度百分比；未选任何展示课程时为 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "66.66")
        private BigDecimal avgProgress;

        @Schema(description = "课程学习进度 Map，KEY 为课程编号；未选课的课程不返回", requiredMode = Schema.RequiredMode.REQUIRED)
        private Map<Long, Cell> courseProgressMap;

    }

    @Schema(description = "课程学习进度单元格")
    @Data
    public static class Cell {

        @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long enrollmentId;

        @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer status;

        @Schema(description = "学习进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "50.00")
        private BigDecimal progress;

        @Schema(description = "已完成课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
        private Integer finishedLessonCount;

        @Schema(description = "课程课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer lessonCount;

    }

}
