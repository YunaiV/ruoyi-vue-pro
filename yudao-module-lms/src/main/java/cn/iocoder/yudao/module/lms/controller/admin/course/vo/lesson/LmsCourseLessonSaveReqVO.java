package cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课时新增/修改 Request VO")
@Data
public class LmsCourseLessonSaveReqVO {

    @Schema(description = "课时编号", example = "1024")
    private Long id;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long courseId;

    @Schema(description = "章节编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "章节编号不能为空")
    private Long chapterId;

    @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一课")
    @NotBlank(message = "课时名称不能为空")
    @Size(max = 128, message = "课时名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "课时类型，参见 LmsLessonTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "课时类型不能为空")
    @InEnum(value = LmsLessonTypeEnum.class, message = "课时类型必须是 {value}")
    private Integer type;

    @Schema(description = "文件地址或外链地址，类型为 VIDEO、AUDIO、PDF、LINK 时必填", example = "https://www.iocoder.cn/a.mp4")
    @Size(max = 1024, message = "文件地址或外链地址长度不能超过 1024 个字符")
    private String url;

    @Schema(description = "图文正文或作业要求，类型为 ARTICLE、HOMEWORK 时必填", example = "<p>正文</p>")
    private String content;

    @Schema(description = "音视频时长或非视频最低停留时长，单位：秒；音视频必填且大于 0，PDF/图文/外链选填（0 表示不限制）", example = "600")
    @Min(value = 0, message = "时长不能小于 0")
    private Integer duration;

    @Schema(description = "讲师备注，仅管理端可见", example = "重点讲解")
    private String instructorNotes;

    @Schema(description = "是否发布：false 草稿，仅管理端可见；true 已发布，学员可见。为空时默认 true", example = "true")
    private Boolean published;

    @Schema(description = "是否允许未选课试看，作业课时不支持试看。为空时默认 false", example = "false")
    private Boolean preview;

    @Schema(description = "作业是否提交即完课：false 批改通过完课；true 提交即完课。仅作业课时有效，为空时默认 false；已有学习记录后不可修改", example = "false")
    private Boolean completeOnSubmit;

    @AssertTrue(message = "该类型课时必须填写内容")
    @JsonIgnore
    public boolean isContentValid() {
        if (ObjectUtils.equalsAny(type, LmsLessonTypeEnum.ARTICLE.getType(), LmsLessonTypeEnum.HOMEWORK.getType())) {
            return StrUtil.isNotBlank(content);
        }
        return true;
    }

    @AssertTrue(message = "该类型课时必须填写资源地址")
    @JsonIgnore
    public boolean isUrlValid() {
        return !(LmsLessonTypeEnum.isFile(type) || LmsLessonTypeEnum.LINK.getType().equals(type))
                || StrUtil.isNotBlank(url);
    }

    @AssertTrue(message = "外链地址必须以 http:// 或 https:// 开头")
    @JsonIgnore
    public boolean isLinkValid() {
        return !LmsLessonTypeEnum.LINK.getType().equals(type) || StrUtil.isBlank(url)
                || HttpUtil.isHttp(url) || HttpUtil.isHttps(url);
    }

    @AssertTrue(message = "音视频课时必须填写时长")
    @JsonIgnore
    public boolean isDurationValid() {
        return !LmsLessonTypeEnum.isMedia(type) || (duration != null && duration > 0);
    }

}
