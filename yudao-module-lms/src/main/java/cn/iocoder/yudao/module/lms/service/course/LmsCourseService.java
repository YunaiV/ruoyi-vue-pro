package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseCopyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * LMS 课程 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCourseService {

    /**
     * 新增课程，初始为草稿
     *
     * @param createReqVO 新增信息
     * @return 课程编号
     */
    Long createCourse(LmsCourseSaveReqVO createReqVO);

    /**
     * 修改课程，不修改状态和课时数
     *
     * @param updateReqVO 修改信息
     */
    void updateCourse(LmsCourseSaveReqVO updateReqVO);

    /**
     * 修改课程状态：草稿或已下架可发布，已发布可下架
     *
     * @param id     课程编号
     * @param status 目标状态
     */
    void updateCourseStatus(Long id, Integer status);

    /**
     * 复制课程为新草稿，包含章节、课时、附件与讲师
     *
     * @param copyReqVO 复制信息
     * @return 新课程编号
     */
    Long copyCourse(LmsCourseCopyReqVO copyReqVO);

    /**
     * 删除课程
     *
     * @param id 课程编号
     */
    void deleteCourse(Long id);

    /**
     * 校验课程存在
     *
     * @param id 课程编号
     * @return 课程
     */
    LmsCourseDO validateCourseExists(Long id);

    /**
     * 查询课程
     *
     * @param id 课程编号
     * @return 课程
     */
    LmsCourseDO getCourse(Long id);

    /**
     * 查询课程分页
     *
     * @param pageReqVO 分页查询
     * @return 课程分页
     */
    PageResult<LmsCourseDO> getCoursePage(LmsCoursePageReqVO pageReqVO);

    /**
     * 查询学员端开放自主选课的课程分页
     *
     * @param pageReqVO 分页查询
     * @return 课程分页
     */
    PageResult<LmsCourseDO> getCatalogCoursePage(LmsPortalCoursePageReqVO pageReqVO);

    /**
     * 校验课程已发布且开放自主选课
     *
     * @param id 课程编号
     * @return 课程
     */
    LmsCourseDO validateCatalogCourse(Long id);

    /**
     * 查询课程 Map
     *
     * @param ids 课程编号列表
     * @return 课程 Map，KEY 为课程编号
     */
    Map<Long, LmsCourseDO> getCourseMap(Collection<Long> ids);

    /**
     * 查询课程的讲师列表
     *
     * @param courseIds 课程编号列表
     * @return 讲师列表 Map，KEY 为课程编号，讲师按主讲顺序排列
     */
    Map<Long, List<LmsLecturerDO>> getLecturerListMap(Collection<Long> courseIds);

}
