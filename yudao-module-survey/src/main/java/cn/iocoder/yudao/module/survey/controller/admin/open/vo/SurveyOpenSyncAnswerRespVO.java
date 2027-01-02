package cn.iocoder.yudao.module.survey.controller.admin.open.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "开放接口 - 数据同步 API 的答卷 Response VO")
@Data
public class SurveyOpenSyncAnswerRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer version;

    @Schema(description = "状态，参见 SurveyAnswerStatusEnum 枚举；1 有效，2 作废", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "审核状态，参见 SurveyAnswerAuditStatusEnum 枚举；0 无需审核，1 待审核，2 通过，3 不通过", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer auditStatus;

    @Schema(description = "核销签到码；没有开启签到核销或匿名时为空", example = "CK2345ABCD")
    private String checkInCode;

    @Schema(description = "核销签到时间；未核销或匿名时为空")
    private LocalDateTime checkInTime;

    @Schema(description = "提交时间；匿名时只精确到天", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "更新时间；匿名时只精确到天", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

    @Schema(description = "作答用时，单位：秒", example = "120")
    private Integer duration;

    @Schema(description = "测评总分", example = "86.5")
    private BigDecimal totalScore;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "渠道码；匿名为空", example = "default")
    private String channelCode;

    @Schema(description = "提交人编号；匿名为空", example = "1")
    private Long userId;

    @Schema(description = "提交 IP；匿名为空", example = "127.0.0.1")
    private String userIp;

    @Schema(description = "IP 归属地；匿名为空", example = "浙江省 杭州市")
    private String ipRegion;

    @Schema(description = "操作系统；匿名为空", example = "macOS")
    private String os;

    @Schema(description = "浏览器；匿名为空", example = "Chrome")
    private String browser;

    @Schema(description = "外部参数；匿名为空", example = "A001")
    private String extValue;

    @Schema(description = "答案，Key 为题目 Key", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, Object> answers;

    @Schema(description = "答案的可读文本，Key 为题目 Key；按答卷所属版本翻译，不含未作答的题目", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, String> answerTexts;

}
