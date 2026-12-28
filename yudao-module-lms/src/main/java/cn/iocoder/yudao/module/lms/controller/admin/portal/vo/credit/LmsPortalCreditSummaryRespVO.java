package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.credit;

import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - LMS 我的年度学分 Response VO")
@Data
public class LmsPortalCreditSummaryRespVO {

    @Schema(description = "归属年度", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026")
    private Integer creditYear;

    @Schema(description = "年度学分", requiredMode = Schema.RequiredMode.REQUIRED, example = "36.5")
    private BigDecimal totalCredit;

    @Schema(description = "学分流水", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<LmsCreditRecordRespVO> records;

}
