package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendancePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingReplayUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.service.plan.bo.LmsSignTokenRespBO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * LMS 培训计划签到 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsPlanAttendanceService {

    /**
     * 查询授课安排分页，默认只查询本人的场次
     *
     * @param pageReqVO 分页查询
     * @param userId    用户编号
     * @return 排课分页
     */
    PageResult<LmsPlanScheduleDO> getTeachingSchedulePage(LmsTeachingSchedulePageReqVO pageReqVO, Long userId);

    /**
     * 生成签到令牌，旧令牌立即失效
     *
     * @param scheduleId 排课编号
     * @param userId     用户编号
     * @return 签到令牌，包含过期时间
     */
    LmsSignTokenRespBO createSignToken(Long scheduleId, Long userId);

    /**
     * 查询场次的考勤分页，包含未签到的学员
     *
     * @param pageReqVO 分页查询
     * @param userId    用户编号
     * @return 计划学员分页
     */
    PageResult<LmsPlanUserDO> getAttendancePage(LmsTeachingAttendancePageReqVO pageReqVO, Long userId);

    /**
     * 查询多个学员在场次的考勤列表
     *
     * @param scheduleId 排课编号
     * @param userIds    学员用户编号列表
     * @return 考勤列表
     */
    List<LmsPlanAttendanceDO> getAttendanceListByScheduleIdAndUserIds(Long scheduleId, Collection<Long> userIds);

    /**
     * 查询多个学员在场次的考勤 Map
     *
     * @param scheduleId 排课编号
     * @param userIds    学员用户编号列表
     * @return 考勤 Map，KEY 为学员用户编号
     */
    default Map<Long, LmsPlanAttendanceDO> getAttendanceMap(Long scheduleId, Collection<Long> userIds) {
        List<LmsPlanAttendanceDO> attendances = getAttendanceListByScheduleIdAndUserIds(scheduleId, userIds);
        return convertMap(attendances, LmsPlanAttendanceDO::getUserId);
    }

    /**
     * 查询学员在多个计划的考勤列表
     *
     * @param userId  学员用户编号
     * @param planIds 计划编号列表
     * @return 考勤列表
     */
    List<LmsPlanAttendanceDO> getAttendanceListByUserId(Long userId, Collection<Long> planIds);

    /**
     * 查询学员在多个计划的考勤 Map
     *
     * @param userId  学员用户编号
     * @param planIds 计划编号列表
     * @return 考勤 Map，KEY 为排课编号
     */
    default Map<Long, LmsPlanAttendanceDO> getAttendanceMapByUserId(Long userId, Collection<Long> planIds) {
        List<LmsPlanAttendanceDO> attendances = getAttendanceListByUserId(userId, planIds);
        return convertMap(attendances, LmsPlanAttendanceDO::getScheduleId);
    }

    /**
     * 查询多个学员在计划内的考勤记录
     *
     * @param planId  计划编号
     * @param userIds 学员用户编号列表
     * @return 考勤列表
     */
    List<LmsPlanAttendanceDO> getAttendanceListByPlanIdAndUserIds(Long planId, Collection<Long> userIds);

    /**
     * 查询场次的考勤记录数量
     *
     * @param scheduleId 排课编号
     * @return 考勤记录数量
     */
    Long getAttendanceCountByScheduleId(Long scheduleId);

    /**
     * 手动更新考勤，并重算学员结业；支持批量，任一学员不在班时全部不修改
     *
     * @param updateReqVO 考勤信息
     * @param userId      操作人用户编号
     */
    void updateAttendance(LmsTeachingAttendanceUpdateReqVO updateReqVO, Long userId);

    /**
     * 更新直播回放地址
     *
     * @param updateReqVO 回放信息
     * @param userId      操作人用户编号
     */
    void updateReplay(LmsTeachingReplayUpdateReqVO updateReqVO, Long userId);

    /**
     * 学员自助签到；扫码与手工输入使用同一口令
     *
     * @param signInReqVO 签到信息
     * @param userId      学员用户编号
     */
    void signIn(LmsPortalSignInReqVO signInReqVO, Long userId);

    /**
     * 判断学员当前是否可以自助签到
     *
     * @param plan       培训计划
     * @param planUser   计划学员
     * @param schedule   排课
     * @param attendance 学员在该排课的考勤，允许为空
     * @return 是否可以签到
     */
    boolean isSignInAllowed(LmsPlanDO plan, LmsPlanUserDO planUser, LmsPlanScheduleDO schedule,
                            LmsPlanAttendanceDO attendance);

}
