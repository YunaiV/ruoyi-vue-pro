package cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 讲师 Response VO")
@Data
public class LmsLecturerRespVO {

    @Schema(description = "讲师编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "后台用户编号，为空表示外聘讲师", example = "1")
    private Long userId;

    @Schema(description = "后台用户昵称", example = "张三")
    private String userNickname;

    @Schema(description = "讲师姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    private String name;

    @Schema(description = "联系电话", example = "15601691300")
    private String mobile;

    @Schema(description = "职位或头衔", example = "高级讲师")
    private String position;

    @Schema(description = "头像地址", example = "https://www.iocoder.cn/a.png")
    private String avatar;

    @Schema(description = "讲师介绍", example = "十年授课经验")
    private String introduction;

    @Schema(description = "显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "关联课程数", example = "3")
    private Integer courseCount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
