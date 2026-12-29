package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendancePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingReplayUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * LMS 培训计划签到 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsPlanAttendanceService {

    /**
     * 查询授课安排分页，默认只查询本人的场次
     *
     * @param userId    用户编号
     * @param pageReqVO 分页查询
     * @return 排课分页
     */
    PageResult<LmsPlanScheduleDO> getTeachingSchedulePage(Long userId, LmsTeachingSchedulePageReqVO pageReqVO);

    /**
     * 生成签到令牌，旧令牌立即失效
     *
     * @param userId     用户编号
     * @param scheduleId 排课编号
     * @return 签到令牌
     */
    String createSignToken(Long userId, Long scheduleId);

    /**
     * 查询场次的考勤分页，包含未签到的学员
     *
     * @param userId    用户编号
     * @param pageReqVO 分页查询
     * @return 计划学员分页
     */
    PageResult<LmsPlanUserDO> getAttendancePage(Long userId, LmsTeachingAttendancePageReqVO pageReqVO);

    /**
     * 查询学员在场次的考勤记录
     *
     * @param scheduleId 排课编号
     * @param userIds    学员用户编号列表
     * @return 考勤 Map，KEY 为学员用户编号
     */
    Map<Long, LmsPlanAttendanceDO> getAttendanceMap(Long scheduleId, Collection<Long> userIds);

    /**
     * 查询学员在多个计划的考勤记录
     *
     * @param userId  学员用户编号
     * @param planIds 计划编号列表
     * @return 考勤 Map，KEY 为排课编号
     */
    Map<Long, LmsPlanAttendanceDO> getAttendanceMapByUserId(Long userId, Collection<Long> planIds);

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
     * 手动修改考勤，并重算学员结业；支持批量，任一学员不在班时全部不修改
     *
     * @param userId      操作人用户编号
     * @param updateReqVO 考勤信息
     */
    void updateAttendance(Long userId, LmsTeachingAttendanceUpdateReqVO updateReqVO);

    /**
     * 修改直播回放地址
     *
     * @param userId      操作人用户编号
     * @param updateReqVO 回放信息
     */
    void updateReplay(Long userId, LmsTeachingReplayUpdateReqVO updateReqVO);

    /**
     * 学员自助签到；扫码与手工输入使用同一口令
     *
     * @param userId      学员用户编号
     * @param signInReqVO 签到信息
     */
    void signIn(Long userId, LmsPortalSignInReqVO signInReqVO);

    /**
     * 判断排课当前是否在签到时间内
     *
     * @param schedule 排课
     * @return 是否允许签到
     */
    boolean isSignInOpen(LmsPlanScheduleDO schedule);

}
