package cn.iocoder.yudao.module.survey.controller.admin.group.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷分组列表 Request VO")
@Data
public class SurveyGroupListReqVO {

    @Schema(description = "分组名称，模糊匹配", example = "客户")
    private String name;

}
