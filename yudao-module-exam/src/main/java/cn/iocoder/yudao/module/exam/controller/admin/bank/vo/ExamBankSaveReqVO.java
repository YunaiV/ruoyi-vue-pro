package cn.iocoder.yudao.module.exam.controller.admin.bank.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试题库新增/修改 Request VO")
@Data
public class ExamBankSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "题库名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "消防题库")
    @NotBlank(message = "题库名称不能为空")
    @Size(max = 100, message = "题库名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "分类编号，0 表示未分类", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "分类编号不能为空")
    private Long categoryId;

    @Schema(description = "归属部门编号，仅用于归属与筛选", example = "100")
    private Long deptId;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "是否开放刷题", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "是否开放刷题不能为空")
    private Boolean practiceEnabled;

    @Schema(description = "开放刷题的部门编号列表，与用户编号列表都为空时表示全员", example = "[100, 101]")
    private List<Long> practiceDeptIds;

    @Schema(description = "开放刷题的用户编号列表，与部门编号列表都为空时表示全员", example = "[1, 104]")
    private List<Long> practiceUserIds;

    @Schema(description = "备注", example = "安全部维护")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
