package cn.iocoder.yudao.module.lms.service.lecturer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertCountMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertListByFlatMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 讲师 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsLecturerServiceImpl implements LmsLecturerService {

    @Resource
    private LmsLecturerMapper lecturerMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseService courseService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanScheduleService planScheduleService;

    @Resource
    private AdminUserApi adminUserApi;

    @Override
    public Long createLecturer(LmsLecturerSaveReqVO createReqVO) {
        // 1. 校验用户存在且未绑定其他讲师
        validateLecturerUser(null, createReqVO.getUserId());

        // 2. 插入讲师
        LmsLecturerDO lecturer = BeanUtils.toBean(createReqVO, LmsLecturerDO.class);
        lecturerMapper.insert(lecturer);
        return lecturer.getId();
    }

    @Override
    public void updateLecturer(LmsLecturerSaveReqVO updateReqVO) {
        // 1.1 校验存在
        validateLecturerExists(updateReqVO.getId());
        // 1.2 校验用户存在且未绑定其他讲师
        validateLecturerUser(updateReqVO.getId(), updateReqVO.getUserId());

        // 2. 更新讲师
        LmsLecturerDO updateObj = BeanUtils.toBean(updateReqVO, LmsLecturerDO.class);
        lecturerMapper.updateForSave(updateObj);
    }

    @Override
    public void updateLecturerStatus(Long id, Integer status) {
        // 1. 校验存在；不校验关联用户，避免用户停用后无法停用讲师
        validateLecturerExists(id);

        // 2. 更新状态
        LmsLecturerDO updateObj = new LmsLecturerDO().setId(id).setStatus(status);
        lecturerMapper.updateById(updateObj);
    }

    @VisibleForTesting
    void validateLecturerUser(Long id, Long userId) {
        if (userId == null) {
            return;
        }
        adminUserApi.validateUser(userId);
        List<LmsLecturerDO> lecturers = lecturerMapper.selectListByUserId(userId);
        LmsLecturerDO lecturer = findFirst(lecturers, item -> ObjUtil.notEqual(item.getId(), id));
        if (lecturer != null) {
            throw exception(LECTURER_USER_DUPLICATE, lecturer.getName());
        }
    }

    @Override
    public void deleteLecturer(Long id) {
        // 1.1 校验存在
        validateLecturerExists(id);
        // 1.2 校验没有被课程、排课使用
        if (courseService.getCourseCountByLecturerId(id) > 0) {
            throw exception(LECTURER_USED_BY_COURSE);
        }
        if (planScheduleService.getScheduleCountByLecturerId(id) > 0) {
            throw exception(LECTURER_USED_BY_SCHEDULE);
        }

        // 2. 删除讲师
        lecturerMapper.deleteById(id);
    }

    @VisibleForTesting
    LmsLecturerDO validateLecturerExists(Long id) {
        LmsLecturerDO lecturer = id == null ? null : lecturerMapper.selectById(id);
        if (lecturer == null) {
            throw exception(LECTURER_NOT_EXISTS);
        }
        return lecturer;
    }

    @Override
    public void validateLecturerList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        Map<Long, LmsLecturerDO> lecturerMap = getLecturerMap(ids);
        ids.forEach(id -> {
            LmsLecturerDO lecturer = lecturerMap.get(id);
            if (lecturer == null) {
                throw exception(LECTURER_NOT_EXISTS);
            }
            if (CommonStatusEnum.isDisable(lecturer.getStatus())) {
                throw exception(LECTURER_DISABLED, lecturer.getName());
            }
        });
    }

    @Override
    public LmsLecturerDO getLecturer(Long id) {
        return lecturerMapper.selectById(id);
    }

    @Override
    public List<LmsLecturerDO> getLecturerListByUserId(Long userId) {
        return lecturerMapper.selectListByUserId(userId);
    }

    @Override
    public PageResult<LmsLecturerDO> getLecturerPage(LmsLecturerPageReqVO pageReqVO) {
        return lecturerMapper.selectPage(pageReqVO);
    }

    @Override
    public List<LmsLecturerDO> getLecturerListByStatus(Integer status) {
        return lecturerMapper.selectListByStatus(status);
    }

    @Override
    public List<LmsLecturerDO> getLecturerList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return lecturerMapper.selectByIds(ids);
    }

    @Override
    public Map<Long, Integer> getCourseCountMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        List<LmsCourseDO> courses = courseService.getCourseListByLecturerIds(ids);
        List<Long> lecturerIds = convertListByFlatMap(courses, LmsCourseDO::getLecturerIds,
                courseLecturerIds -> courseLecturerIds.stream().filter(ids::contains)); // 课程可有多位讲师，只统计传入的讲师
        return convertCountMap(lecturerIds);
    }

    @Override
    public PageResult<LmsLecturerDO> getCatalogLecturerPage(LmsPortalLecturerPageReqVO pageReqVO) {
        return lecturerMapper.selectPageByEnabled(pageReqVO);
    }

    @Override
    public LmsLecturerDO validateCatalogLecturer(Long id) {
        LmsLecturerDO lecturer = validateLecturerExists(id);
        if (CommonStatusEnum.isDisable(lecturer.getStatus())) {
            throw exception(LECTURER_DISABLED, lecturer.getName());
        }
        return lecturer;
    }

    @Override
    public Map<Long, Integer> getCatalogCourseCountMap(Collection<Long> ids, Long userId) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        List<LmsCourseDO> courses = courseService.getCatalogCourseListByLecturerIds(ids, userId);
        List<Long> lecturerIds = convertListByFlatMap(courses, LmsCourseDO::getLecturerIds,
                courseLecturerIds -> courseLecturerIds.stream().filter(ids::contains)); // 课程可有多位讲师，只统计传入的讲师
        return convertCountMap(lecturerIds);
    }

}
