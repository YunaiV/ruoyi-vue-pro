package cn.iocoder.yudao.module.crm.controller.admin.followup.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 跟进记录分页 Request VO")
@Data
public class CrmFollowUpRecordPageReqVO extends PageParam {

    @Schema(description = "数据类型，参见 CrmBizTypeEnum 枚举", example = "2")
    @InEnum(CrmBizTypeEnum.class)
    private Integer bizType;

    @Schema(description = "数据编号", example = "5564")
    private Long bizId;

}