package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.service.course.bo.LmsCoursePackageExportRespBO;

import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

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
     * 更新课程，不修改状态和统计数（课时数、总时长、学习人次）
     *
     * @param updateReqVO 修改信息
     */
    void updateCourse(LmsCourseSaveReqVO updateReqVO);

    /**
     * 更新课程状态：草稿或已下架可发布，已发布可下架
     *
     * @param id     课程编号
     * @param status 目标状态
     */
    void updateCourseStatus(Long id, Integer status);

    /**
     * 增加课程的课时数
     *
     * @param id    课程编号
     * @param count 增加数量
     */
    void updateCourseLessonCountIncr(Long id, int count);

    /**
     * 减少课程的课时数
     *
     * @param id    课程编号
     * @param count 减少数量
     */
    void updateCourseLessonCountDecr(Long id, int count);

    /**
     * 增加课程的总时长；时长不大于 0 时忽略
     *
     * @param id       课程编号
     * @param duration 增加时长，单位：秒
     */
    void updateCourseTotalDurationIncr(Long id, int duration);

    /**
     * 减少课程的总时长；时长不大于 0 时忽略
     *
     * @param id       课程编号
     * @param duration 减少时长，单位：秒
     */
    void updateCourseTotalDurationDecr(Long id, int duration);

    /**
     * 增加课程的学习人次；数量不大于 0 时忽略
     *
     * @param id    课程编号
     * @param count 增加数量
     */
    void updateCourseStudentCountIncr(Long id, int count);

    /**
     * 减少课程的学习人次；数量不大于 0 时忽略
     *
     * @param id    课程编号
     * @param count 减少数量
     */
    void updateCourseStudentCountDecr(Long id, int count);

    /**
     * 复制课程为新草稿，包含章节、课时、附件与讲师
     *
     * @param id 原课程编号
     * @return 新课程编号
     */
    Long copyCourse(Long id);

    /**
     * 导出课程包：ZIP 内仅包含 course.json，内容为课程、附件与章节课时
     *
     * @param id 课程编号
     * @return 课程包文件名与内容
     */
    LmsCoursePackageExportRespBO exportCoursePackage(Long id);

    /**
     * 导入课程包为新草稿；跨环境不存在或已停用的分类、讲师、可见部门会被忽略，证书模板不存在时置为不发证
     *
     * @param inputStream 课程包 ZIP 文件流
     * @return 新课程编号
     */
    Long importCoursePackage(InputStream inputStream);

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
     * 校验课程列表都存在，且已发布
     *
     * @param ids 课程编号列表
     */
    void validateCourseList(Collection<Long> ids);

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
     * 查询学员端开放自主选课、且学员可见的课程分页
     *
     * @param pageReqVO 分页查询
     * @param userId    学员编号
     * @return 课程分页
     */
    PageResult<LmsCourseDO> getCatalogCoursePage(LmsPortalCoursePageReqVO pageReqVO, Long userId);

    /**
     * 校验课程已发布、开放自主选课、已到上架时间（预告课程除外），且学员在课程的可见部门范围内
     *
     * @param id     课程编号
     * @param userId 学员编号
     * @return 课程
     */
    LmsCourseDO validateCatalogCourse(Long id, Long userId);

    /**
     * 判断课程是否处于即将上线预告中：开启预告，且未设置上架时间或未到上架时间
     *
     * @param course 课程
     * @return 是否即将上线
     */
    boolean isCourseUpcoming(LmsCourseDO course);

    /**
     * 校验学员在课程的可见部门范围内；课程未设置可见部门时全员可见
     *
     * @param course 课程
     * @param userId 学员编号
     */
    void validateCourseVisible(LmsCourseDO course, Long userId);

    /**
     * 按编号查询课程列表
     *
     * @param ids 课程编号列表
     * @return 课程列表
     */
    List<LmsCourseDO> getCourseList(Collection<Long> ids);

    /**
     * 查询课程 Map
     *
     * @param ids 课程编号列表
     * @return 课程 Map，KEY 为课程编号
     */
    default Map<Long, LmsCourseDO> getCourseMap(Collection<Long> ids) {
        List<LmsCourseDO> courses = getCourseList(ids);
        return convertMap(courses, LmsCourseDO::getId);
    }

    /**
     * 查询讲师参与的课程列表
     *
     * @param lecturerIds 讲师编号列表
     * @return 课程列表
     */
    List<LmsCourseDO> getCourseListByLecturerIds(Collection<Long> lecturerIds);

    /**
     * 查询讲师参与的、已发布、开放自主选课且学员可见的课程列表
     *
     * @param lecturerIds 讲师编号列表
     * @param userId      学员编号
     * @return 课程列表
     */
    List<LmsCourseDO> getCatalogCourseListByLecturerIds(Collection<Long> lecturerIds, Long userId);

    /**
     * 按名称或简介检索学员端开放自主选课、且学员可见的课程，按显示顺序正序、编号倒序
     *
     * @param keyword 关键词
     * @param userId  学员编号
     * @param limit   数量
     * @return 课程列表
     */
    List<LmsCourseDO> searchCatalogCourseList(String keyword, Long userId, int limit);

    /**
     * 查询学员端开放自主选课、学员可见、且已上架的课程编号列表；不包含即将上线预告中的课程
     *
     * @param userId 学员编号
     * @return 课程编号列表
     */
    List<Long> getVisibleCatalogCourseIdList(Long userId);

    /**
     * 查询分类下的课程数量
     *
     * @param categoryId 分类编号
     * @return 课程数量
     */
    Long getCourseCountByCategoryId(Long categoryId);

    /**
     * 查询讲师参与的课程数量
     *
     * @param lecturerId 讲师编号
     * @return 课程数量
     */
    Long getCourseCountByLecturerId(Long lecturerId);

    /**
     * 按名称模糊查询课程列表
     *
     * @param name 课程名称
     * @return 课程列表
     */
    List<LmsCourseDO> getCourseListByName(String name);

    /**
     * 查询已发布的热门课程列表，按学习人次倒序，学习人次相同时按编号倒序
     *
     * @param limit 数量
     * @return 课程列表
     */
    List<LmsCourseDO> getPublishedCourseList(int limit);

    /**
     * 查询使用证书模板的课程数量
     *
     * @param certificateTemplateId 证书模板编号
     * @return 课程数量
     */
    Long getCourseCountByCertificateTemplateId(Long certificateTemplateId);

    /**
     * 查询指定状态的课程数量
     *
     * @param status 状态
     * @return 课程数量
     */
    Long getCourseCountByStatus(Integer status);

}
