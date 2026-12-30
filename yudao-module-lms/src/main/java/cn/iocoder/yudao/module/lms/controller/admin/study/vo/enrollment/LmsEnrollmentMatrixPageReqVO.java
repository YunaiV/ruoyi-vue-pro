package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 部门学习进度矩阵分页 Request VO")
@Data
public class LmsEnrollmentMatrixPageReqVO extends PageParam {

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "学员昵称，模糊匹配", example = "张")
    private String nickname;

    @Schema(description = "课程编号列表，最多取前 20 门；为空时取热门的 10 门已发布课程", example = "[1024, 2048]")
    private List<Long> courseIds;

}
