package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;

import java.util.Collection;
import java.util.List;

/**
 * LMS 培训计划排课 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsPlanScheduleService {

    /**
     * 新增排课
     *
     * @param createReqVO 新增信息
     * @return 排课编号
     */
    Long createSchedule(LmsPlanScheduleSaveReqVO createReqVO);

    /**
     * 更新排课；必到场次变化时重算结业
     *
     * @param updateReqVO 修改信息
     */
    void updateSchedule(LmsPlanScheduleSaveReqVO updateReqVO);

    /**
     * 取消排课，不再计入必到场次
     *
     * @param id 排课编号
     */
    void cancelSchedule(Long id);

    /**
     * 删除没有签到记录的排课
     *
     * @param id 排课编号
     */
    void deleteSchedule(Long id);

    /**
     * 删除计划下的全部排课
     *
     * @param planId 计划编号
     */
    void deleteScheduleListByPlanId(Long planId);

    /**
     * 更新排课的回放地址
     *
     * @param id        排课编号
     * @param replayUrl 回放地址
     */
    void updateScheduleReplayUrl(Long id, String replayUrl);

    /**
     * 校验排课存在
     *
     * @param id 排课编号
     * @return 排课
     */
    LmsPlanScheduleDO validateScheduleExists(Long id);

    /**
     * 查询排课
     *
     * @param id 排课编号
     * @return 排课
     */
    LmsPlanScheduleDO getSchedule(Long id);

    /**
     * 查询单个计划的排课列表，并校验计划存在
     *
     * @param planId 计划编号
     * @return 排课列表，按开始时间排列
     */
    List<LmsPlanScheduleDO> getScheduleListByPlanId(Long planId);

    /**
     * 查询多个计划的排课列表
     *
     * @param planIds 计划编号列表
     * @return 排课列表，按开始时间排列
     */
    List<LmsPlanScheduleDO> getScheduleListByPlanIds(Collection<Long> planIds);

    /**
     * 查询授课安排分页，匹配讲师或协作者/助教的计划
     *
     * @param pageReqVO   分页查询
     * @param lecturerIds 讲师编号列表
     * @param planIds     协作者/助教的计划编号列表；与讲师编号均为 null 表示不限制，均为空表示没有数据
     * @return 排课分页
     */
    PageResult<LmsPlanScheduleDO> getTeachingSchedulePage(LmsTeachingSchedulePageReqVO pageReqVO, Collection<Long> lecturerIds,
                                                          Collection<Long> planIds);

    /**
     * 查询讲师的排课数量
     *
     * @param lecturerId 讲师编号
     * @return 排课数量
     */
    Long getScheduleCountByLecturerId(Long lecturerId);

    /**
     * 查询课程的排课数量
     *
     * @param courseId 课程编号
     * @return 排课数量
     */
    Long getScheduleCountByCourseId(Long courseId);

}
