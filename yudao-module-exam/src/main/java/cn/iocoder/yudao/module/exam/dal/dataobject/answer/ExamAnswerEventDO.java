package cn.iocoder.yudao.module.exam.dal.dataobject.answer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 答卷事件 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_answer_event", autoResultMap = true)
@KeySequence("exam_answer_event_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamAnswerEventDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 考试编号
     *
     * 关联 {@link ExamExaminationDO#getId()}
     */
    private Long examinationId;
    /**
     * 答卷编号
     *
     * 关联 {@link ExamAnswerDO#getId()}
     */
    private Long answerId;
    /**
     * 事件类型
     *
     * 枚举 {@link ExamEventTypeEnum}
     */
    private Integer eventType;
    /**
     * 客户端事件编号（UUID）；同一答卷内唯一
     */
    private String clientEventId;
    /**
     * 离开页面的时长，单位：毫秒
     */
    private Long durationMs;
    /**
     * 事件载荷
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Payload payload;
    /**
     * 操作人用户编号，不是考生；NULL 表示由系统或考生触发
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long operatorUserId;
    /**
     * 用户 IP
     */
    private String userIp;

    /**
     * 事件载荷
     */
    @Data
    public static class Payload {

        /**
         * 警告内容，或者补时、作废的原因
         */
        private String message;
        /**
         * 补时时长，单位：分钟
         */
        private Integer minutes;

    }

}
