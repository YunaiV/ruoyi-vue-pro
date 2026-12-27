package cn.iocoder.yudao.module.exam.controller.admin.bank.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考试题库分页 Request VO")
@Data
public class ExamBankPageReqVO extends PageParam {

    @Schema(description = "题库名称", example = "消防题库")
    private String name;

    @Schema(description = "分类编号，包含它的全部下级", example = "1024")
    private Long categoryId;

    @Schema(description = "归属部门编号", example = "100")
    private Long deptId;

    @Schema(description = "是否开放刷题", example = "true")
    private Boolean practiceEnabled;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
