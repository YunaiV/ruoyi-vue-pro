package cn.iocoder.yudao.module.lms.controller.admin.course.vo.course;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileSaveReqVO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 课程新增/修改 Request VO")
@Data
public class LmsCourseSaveReqVO {

    @Schema(description = "课程编号", example = "1024")
    private Long id;

    @Schema(description = "课程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息安全必修课")
    @NotBlank(message = "课程名称不能为空")
    @Size(max = 128, message = "课程名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "分类编号数组", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1024, 2048]")
    @NotEmpty(message = "课程分类不能为空")
    private List<Long> categoryIds;

    @Schema(description = "封面图地址", example = "https://www.iocoder.cn/a.png")
    @Size(max = 512, message = "封面图地址长度不能超过 512 个字符")
    private String coverUrl;

    @Schema(description = "课程短简介", example = "全员必修")
    @Size(max = 512, message = "课程短简介长度不能超过 512 个字符")
    private String introduction;

    @Schema(description = "课程详情，富文本", example = "<p>课程详情</p>")
    private String description;

    @Schema(description = "上架时间；留空则发布时立即上架，填未来时间则定时上架")
    private LocalDateTime publishTime;

    @Schema(description = "是否即将上线预告", example = "false")
    private Boolean upcoming;

    @Schema(description = "是否禁止自主选课", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "是否禁止自主选课不能为空")
    private Boolean disableSelfLearning;

    @Schema(description = "是否按顺序解锁课时", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否按顺序解锁课时不能为空")
    private Boolean sequential;

    @Schema(description = "是否允许拖动进度", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否允许拖动进度不能为空")
    private Boolean allowDrag;

    @Schema(description = "是否允许倍速播放", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否允许倍速播放不能为空")
    private Boolean allowSpeed;

    @Schema(description = "是否需要学员完课合规承诺", example = "false")
    private Boolean requireAcknowledgement;

    @Schema(description = "合规承诺文案，空时使用默认承诺文案", example = "本人已认真学习全部内容，并承诺遵守相关规定")
    @Size(max = 500, message = "合规承诺文案长度不能超过 500 个字符")
    private String acknowledgementText;

    @Schema(description = "是否需要讲师当面签字核验", example = "false")
    private Boolean requireSignOff;

    @Schema(description = "完课奖励学分，0 表示不奖励", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.5")
    @NotNull(message = "完课奖励学分不能为空")
    @Min(value = 0, message = "完课奖励学分不能小于 0")
    @Digits(integer = 4, fraction = 2, message = "完课奖励学分最多 4 位整数、2 位小数")
    private BigDecimal credit;

    @Schema(description = "完课证书模板编号，0 表示不发证", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "完课证书模板编号不能为空")
    @Min(value = 0, message = "完课证书模板编号不能小于 0")
    private Long certificateTemplateId;

    @Schema(description = "证书有效天数，0 表示永久有效", requiredMode = Schema.RequiredMode.REQUIRED, example = "365")
    @NotNull(message = "证书有效天数不能为空")
    @Min(value = 0, message = "证书有效天数不能小于 0")
    private Integer certificateValidDays;

    @Schema(description = "附件列表")
    @Valid
    private List<LmsFileSaveReqVO> attachments;

    @Schema(description = "讲师编号列表，第一个为主讲", example = "[1, 2]")
    private List<Long> lecturerIds;

    @Schema(description = "可见部门编号数组，为空表示全员可见", example = "[100, 101]")
    private List<Long> deptIds;

    @Schema(description = "显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "显示顺序不能为空")
    @Min(value = 0, message = "显示顺序不能小于 0")
    private Integer sort;

}
