package cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsCreditBizTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学分流水分页 Request VO")
@Data
public class LmsCreditRecordPageReqVO extends PageParam {

    @Schema(description = "学员昵称，模糊匹配", example = "张")
    private String nickname;

    @Schema(description = "学员用户编号", example = "1")
    private Long userId;

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "归属年度", example = "2026")
    private Integer creditYear;

    @Schema(description = "流水类型，参见 LmsCreditBizTypeEnum 枚举", example = "1")
    @InEnum(value = LmsCreditBizTypeEnum.class, message = "流水类型必须是 {value}")
    private Integer bizType;

}
