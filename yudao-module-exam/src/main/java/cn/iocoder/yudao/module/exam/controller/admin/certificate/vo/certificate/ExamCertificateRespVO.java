package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 证书 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ExamCertificateRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "证书编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "SAFE20261224000001")
    @ExcelProperty("证书编号")
    private String certificateNo;

    @Schema(description = "持证人姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道")
    @ExcelProperty("持证人")
    private String userName;

    @Schema(description = "部门编号", example = "100")
    private Long deptId;
    @Schema(description = "部门名称", example = "生产制造部")
    @ExcelProperty("部门")
    private String deptName;

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long examinationId;
    @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
    @ExcelProperty("考试")
    private String examName;

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long answerId;

    @Schema(description = "成绩", requiredMode = Schema.RequiredMode.REQUIRED, example = "89")
    @ExcelProperty("成绩")
    private BigDecimal finalScore;

    @Schema(description = "颁发时冻结的模板快照", requiredMode = Schema.RequiredMode.REQUIRED)
    private ExamCertificateDO.TemplateSnapshot templateSnapshot;

    @Schema(description = "颁发方式，参见 ExamCertificateIssueTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "颁发方式", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.CERTIFICATE_ISSUE_TYPE)
    private Integer issueType;

    @Schema(description = "颁发时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("颁发时间")
    private LocalDateTime issueTime;

    @Schema(description = "到期时间；为空表示永久有效")
    @ExcelProperty("到期时间")
    private LocalDateTime expireTime;

    @Schema(description = "状态，参见 ExamCertificateStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.CERTIFICATE_STATUS)
    private Integer status;

    @Schema(description = "最近一次吊销原因", example = "成绩复核后不及格")
    @ExcelProperty("吊销原因")
    private String revokeReason;

    @Schema(description = "最近一次吊销时间")
    @ExcelProperty("吊销时间")
    private LocalDateTime revokeTime;

}
