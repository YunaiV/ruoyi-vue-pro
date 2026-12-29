package cn.iocoder.yudao.module.lms.util;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import lombok.experimental.UtilityClass;

import java.time.LocalDateTime;

/**
 * LMS 培训计划排课工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class LmsPlanScheduleUtils {

    /**
     * 未设置签到开放时间时，默认提前开放的分钟数
     */
    private static final int SIGN_IN_ADVANCE_MINUTES = 30;

    /**
     * 获得签到开放时间，默认为开始前 30 分钟
     *
     * @param signInStartTime 签到开放时间，允许为空
     * @param startTime       排课开始时间
     * @return 签到开放时间
     */
    public static LocalDateTime getSignInStartTime(LocalDateTime signInStartTime, LocalDateTime startTime) {
        return ObjUtil.defaultIfNull(signInStartTime, startTime.minusMinutes(SIGN_IN_ADVANCE_MINUTES));
    }

    /**
     * 获得签到关闭时间，默认为结束时间
     *
     * @param signInEndTime 签到关闭时间，允许为空
     * @param endTime       排课结束时间
     * @return 签到关闭时间
     */
    public static LocalDateTime getSignInEndTime(LocalDateTime signInEndTime, LocalDateTime endTime) {
        return ObjUtil.defaultIfNull(signInEndTime, endTime);
    }

    /**
     * 判断排课当前是否在签到时间内
     *
     * @param schedule 排课
     * @return 是否在签到时间内；已取消的排课返回 false
     */
    public static boolean isSignInOpen(LmsPlanScheduleDO schedule) {
        if (ObjUtil.notEqual(schedule.getStatus(), LmsPlanScheduleStatusEnum.NORMAL.getStatus())) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        return LocalDateTimeUtils.isAfterOrEqual(now, getSignInStartTime(schedule.getSignInStartTime(), schedule.getStartTime()))
                && LocalDateTimeUtils.isBeforeOrEqual(now, getSignInEndTime(schedule.getSignInEndTime(), schedule.getEndTime()));
    }

}
