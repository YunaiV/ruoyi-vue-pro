package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseOutlineSortReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * LMS 课程章节 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCourseChapterService {

    /**
     * 新增章节，排在最后
     *
     * @param createReqVO 新增信息
     * @return 章节编号
     */
    Long createChapter(LmsCourseChapterSaveReqVO createReqVO);

    /**
     * 批量新增章节，用于复制课程
     *
     * @param chapters 章节列表，新增后会回填编号
     */
    void createChapterList(List<LmsCourseChapterDO> chapters);

    /**
     * 更新章节
     *
     * @param updateReqVO 修改信息
     */
    void updateChapter(LmsCourseChapterSaveReqVO updateReqVO);

    /**
     * 保存课程大纲的排序，支持课时跨章移动
     *
     * @param sortReqVO 排序信息，需包含课程的全部章节与课时
     */
    void updateOutlineSort(LmsCourseOutlineSortReqVO sortReqVO);

    /**
     * 删除章节
     *
     * @param id 章节编号
     */
    void deleteChapter(Long id);

    /**
     * 删除课程的全部章节
     *
     * @param courseId 课程编号
     */
    void deleteChapterListByCourseId(Long courseId);

    /**
     * 校验章节存在，且属于指定课程
     *
     * @param id       章节编号
     * @param courseId 课程编号
     */
    void validateChapterExists(Long id, Long courseId);

    /**
     * 查询章节
     *
     * @param id 章节编号
     * @return 章节
     */
    LmsCourseChapterDO getChapter(Long id);

    /**
     * 查询课程的章节列表
     *
     * @param courseId 课程编号
     * @return 章节列表，按显示顺序排列
     */
    List<LmsCourseChapterDO> getChapterListByCourseId(Long courseId);

    /**
     * 按编号查询章节列表
     *
     * @param ids 章节编号列表
     * @return 章节列表
     */
    List<LmsCourseChapterDO> getChapterList(Collection<Long> ids);

    /**
     * 查询章节 Map
     *
     * @param ids 章节编号列表
     * @return 章节 Map，KEY 为章节编号
     */
    default Map<Long, LmsCourseChapterDO> getChapterMap(Collection<Long> ids) {
        List<LmsCourseChapterDO> chapters = getChapterList(ids);
        return convertMap(chapters, LmsCourseChapterDO::getId);
    }

}
