package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import lombok.Data;

/**
 * 系统投影上下文
 *
 * @author 芋道源码
 */
@Data
public class SurveySystemItemContext {

    /**
     * 是否匿名
     */
    private Boolean anonymous;
    /**
     * 是否内部问卷
     */
    private Boolean internal;
    /**
     * 渠道码
     */
    private String channelCode;
    /**
     * 作答用时，单位：秒
     */
    private Integer duration;
    /**
     * 设备类型，枚举 {@link cn.iocoder.yudao.module.survey.enums.answer.SurveyDeviceEnum}
     */
    private Integer device;
    /**
     * 部门编号
     */
    private Long deptId;
    /**
     * 测评得分
     */
    private SurveyScoreResult score;
}
