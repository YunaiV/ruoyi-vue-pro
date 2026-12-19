package cn.iocoder.yudao.module.ai1.controller.admin.agent.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - AI Agent 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AiAgentPageReqVO extends PageParam {

    @Schema(description = "名称，模糊匹配", example = "客服助手")
    private String name;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "分类，参见 ai1_agent_category 字典", example = "0")
    private Integer category;

    @Schema(description = "是否公开", example = "true")
    private Boolean publicStatus;

    @Schema(description = "创建用户编号", hidden = true)
    private Long userId;

}
