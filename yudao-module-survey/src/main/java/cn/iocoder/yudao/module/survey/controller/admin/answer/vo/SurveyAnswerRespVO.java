package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 答卷 Response VO")
@Data
public class SurveyAnswerRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer version;

    @Schema(description = "渠道码；匿名为空", example = "default")
    private String channelCode;

    @Schema(description = "状态，参见 SurveyAnswerStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "审核状态，参见 SurveyAnswerAuditStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer auditStatus;

    @Schema(description = "审核备注", example = "重复提交")
    private String reviewRemark;

    @Schema(description = "答案，Key 为题目 Key", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, Object> answers;

    @Schema(description = "测评总分", example = "86.5")
    private BigDecimal totalScore;

    @Schema(description = "总分等级名", example = "优秀")
    private String levelName;

    @Schema(description = "提交人编号；匿名为空", example = "1")
    private Long userId;
    @Schema(description = "提交人昵称；匿名为空", example = "芋道")
    private String userName;
    @Schema(description = "提交时的部门编号；匿名为空", example = "100")
    private Long deptId;

    @Schema(description = "提交时的部门名；匿名为空", example = "研发部")
    private String deptName;

    @Schema(description = "开始时间；匿名为空")
    private LocalDateTime startTime;

    @Schema(description = "提交时间；匿名时只精确到天", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "作答用时，单位：秒", example = "120")
    private Integer duration;

    @Schema(description = "作答期间切屏次数；没有开启切屏监测时为 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer switchScreenCount;

    @Schema(description = "核销码；没有开启签到核销时为空", example = "CK8H3M9QWX")
    private String checkInCode;

    @Schema(description = "核销时间；未核销时为空")
    private LocalDateTime checkInTime;

    @Schema(description = "提交 IP；匿名为空", example = "127.0.0.1")
    private String userIp;

    @Schema(description = "IP 归属地；匿名为空", example = "浙江省 杭州市")
    private String ipRegion;

    @Schema(description = "浏览器标识；匿名为空", example = "Mozilla/5.0")
    private String userAgent;

    @Schema(description = "操作系统；匿名为空", example = "macOS")
    private String os;

    @Schema(description = "浏览器；匿名为空", example = "Chrome")
    private String browser;

    @Schema(description = "外部参数；匿名为空", example = "A001")
    private String extValue;

    @Schema(hidden = true)
    @JsonIgnore // 只用于导出时关联填报对象；匿名为空
    private Long respondentId;
    @Schema(hidden = true)
    @JsonIgnore // 敏感信息，只在导出时指定该列后填充
    private String wechatOpenid;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

}
