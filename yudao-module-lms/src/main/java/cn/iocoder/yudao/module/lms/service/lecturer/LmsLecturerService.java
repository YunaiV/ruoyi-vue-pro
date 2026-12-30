package cn.iocoder.yudao.module.lms.service.lecturer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * LMS 讲师 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsLecturerService {

    /**
     * 新增讲师
     *
     * @param createReqVO 新增信息
     * @return 讲师编号
     */
    Long createLecturer(LmsLecturerSaveReqVO createReqVO);

    /**
     * 更新讲师；用户编号为空时转为外聘
     *
     * @param updateReqVO 更新信息
     */
    void updateLecturer(LmsLecturerSaveReqVO updateReqVO);

    /**
     * 更新讲师状态；不校验关联用户，用户停用后仍可停用讲师
     *
     * @param id     讲师编号
     * @param status 状态
     */
    void updateLecturerStatus(Long id, Integer status);

    /**
     * 删除讲师
     *
     * @param id 讲师编号
     */
    void deleteLecturer(Long id);

    /**
     * 校验讲师列表存在且启用
     *
     * @param ids 讲师编号列表，允许为空
     */
    void validateLecturerList(Collection<Long> ids);

    /**
     * 查询讲师
     *
     * @param id 讲师编号
     * @return 讲师；不存在时返回 null
     */
    LmsLecturerDO getLecturer(Long id);

    /**
     * 查询用户绑定的讲师列表
     *
     * @param userId 用户编号
     * @return 讲师列表
     */
    List<LmsLecturerDO> getLecturerListByUserId(Long userId);

    /**
     * 查询讲师分页
     *
     * @param pageReqVO 分页查询
     * @return 讲师分页
     */
    PageResult<LmsLecturerDO> getLecturerPage(LmsLecturerPageReqVO pageReqVO);

    /**
     * 查询指定状态的讲师列表
     *
     * @param status 状态，为空时查询全部
     * @return 讲师列表
     */
    List<LmsLecturerDO> getLecturerListByStatus(Integer status);

    /**
     * 按编号查询讲师列表
     *
     * @param ids 讲师编号列表
     * @return 讲师列表
     */
    List<LmsLecturerDO> getLecturerList(Collection<Long> ids);

    /**
     * 查询讲师 Map
     *
     * @param ids 讲师编号列表
     * @return 讲师 Map，KEY 为讲师编号
     */
    default Map<Long, LmsLecturerDO> getLecturerMap(Collection<Long> ids) {
        List<LmsLecturerDO> list = getLecturerList(ids);
        return convertMap(list, LmsLecturerDO::getId);
    }

    /**
     * 查询讲师的关联课程数
     *
     * @param ids 讲师编号列表
     * @return 课程数 Map，KEY 为讲师编号
     */
    Map<Long, Integer> getCourseCountMap(Collection<Long> ids);

    /**
     * 查询学员端启用中的讲师分页
     *
     * @param pageReqVO 分页查询
     * @return 讲师分页
     */
    PageResult<LmsLecturerDO> getCatalogLecturerPage(LmsPortalLecturerPageReqVO pageReqVO);

    /**
     * 校验讲师存在且已启用，用于学员端查看讲师主页
     *
     * @param id 讲师编号
     * @return 讲师
     */
    LmsLecturerDO validateCatalogLecturer(Long id);

    /**
     * 查询讲师的开放课程数：只统计已发布、开放自主选课且学员可见的课程
     *
     * @param ids    讲师编号列表
     * @param userId 学员编号
     * @return 课程数 Map，KEY 为讲师编号；没有开放课程的讲师不在 Map 中
     */
    Map<Long, Integer> getCatalogCourseCountMap(Collection<Long> ids, Long userId);

}
