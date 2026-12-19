package cn.iocoder.yudao.module.crm.controller.admin.receivable.vo.plan;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.crm.enums.common.CrmSceneTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - CRM 回款计划分页 Request VO")
@Data
public class CrmReceivablePlanPageReqVO extends PageParam {

    /**
     * 提醒类型 - 待回款
     */
    public final static Integer REMIND_TYPE_NEEDED = 1;
    /**
     * 提醒类型 - 已逾期
     */
    public final static Integer REMIND_TYPE_EXPIRED = 2;
    /**
     * 提醒类型 - 已回款
     */
    public final static Integer REMIND_TYPE_RECEIVED = 3;

    @Schema(description = "客户编号", example = "18026")
    private Long customerId;

    @Schema(description = "合同编号", example = "H3473")
    private String contractNo;

    @Schema(description = "合同编号", example = "3473")
    private Long contractId;

    @Schema(description = "场景类型，参见 CrmSceneTypeEnum 枚举；为空时表示全部", example = "1")
    @InEnum(CrmSceneTypeEnum.class)
    private Integer sceneType;

    @Schema(description = "提醒类型，1 待回款，2 已逾期，3 已回款；为空时表示全部", example = "1")
    private Integer remindType;

}
