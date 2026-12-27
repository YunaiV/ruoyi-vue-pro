package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 答卷时间工具类：开考、个人调整、监考补时、考试延期，都使用这里的口径
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamAnswerTimeUtils {

    /**
     * 收卷宽限时间，单位：秒；用于吸收网络延迟
     */
    public static final int SUBMIT_GRACE_SECONDS = 30;
    /**
     * 在线判断时间，单位：秒；考生端每 30 秒心跳一次，允许丢失一次
     */
    public static final int ONLINE_SECONDS = 75;

    /**
     * 考生的截止时间：优先使用个人截止时间
     *
     * @param exam 考试
     * @param candidate 考生
     * @return 截止时间
     */
    public static LocalDateTime getCandidateEndTime(ExamExaminationDO exam, ExamCandidateDO candidate) {
        return ObjUtil.defaultIfNull(candidate.getCustomEndTime(), exam.getEndTime());
    }

    /**
     * 考生的最晚进场时间
     *
     * 迟到限制只对首次考试有效；补考、设置了个人截止时间的考生，只受截止时间限制
     *
     * @param exam 考试
     * @param candidate 考生
     * @return 最晚进场时间
     */
    public static LocalDateTime getEntryEndTime(ExamExaminationDO exam, ExamCandidateDO candidate) {
        LocalDateTime endTime = getCandidateEndTime(exam, candidate);
        if (candidate.getCustomEndTime() != null
                || ObjUtil.equal(exam.getLateLimitMinutes(), ExamExaminationDO.UNLIMITED)
                || candidate.getAttemptCount() > 0) {
            return endTime;
        }
        LocalDateTime lateTime = exam.getStartTime().plusMinutes(exam.getLateLimitMinutes());
        return lateTime.isBefore(endTime) ? lateTime : endTime;
    }

    /**
     * 答卷的截止时间 = min(开考时间 + 限时 + 个人加时, 考生的截止时间)
     *
     * @param exam 考试
     * @param candidate 考生
     * @param startTime 开考时间
     * @return 答卷的截止时间
     */
    public static LocalDateTime getDeadlineTime(ExamExaminationDO exam, ExamCandidateDO candidate, LocalDateTime startTime) {
        LocalDateTime endTime = getCandidateEndTime(exam, candidate);
        if (ObjUtil.equal(exam.getDurationMinutes(), ExamExaminationDO.UNLIMITED)) {
            return endTime;
        }
        LocalDateTime limitTime = startTime.plusMinutes(exam.getDurationMinutes() + candidate.getExtraMinutes());
        return limitTime.isBefore(endTime) ? limitTime : endTime;
    }

    /**
     * 判断答卷是否已超时，包含宽限时间
     *
     * @param deadlineTime 答卷的截止时间
     * @param now 当前时间
     * @return 是否超时
     */
    public static boolean isTimeout(LocalDateTime deadlineTime, LocalDateTime now) {
        return now.isAfter(deadlineTime.plusSeconds(SUBMIT_GRACE_SECONDS));
    }

    /**
     * 判断考生是否在线
     *
     * @param lastHeartbeatTime 最近心跳时间
     * @param now 当前时间
     * @return 是否在线
     */
    public static boolean isOnline(LocalDateTime lastHeartbeatTime, LocalDateTime now) {
        return lastHeartbeatTime != null && !lastHeartbeatTime.isBefore(now.minusSeconds(ONLINE_SECONDS));
    }

}
