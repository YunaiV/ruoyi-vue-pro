package cn.iocoder.yudao.module.lms.service.lecturer;

import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.service.BaseLmsServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.LECTURER_USED_BY_COURSE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link LmsLecturerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class LmsLecturerServiceImplTest extends BaseLmsServiceTest {

    @Resource
    private LmsLecturerService lecturerService;

    @Test
    public void testDeleteLecturer_success() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();
        Long otherId = createLecturer(OTHER_TEACHER_ID).getId();
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(otherId)));

        // 调用
        lecturerService.deleteLecturer(id);
        // 断言：只删除指定的讲师
        assertNull(lecturerMapper.selectById(id));
        assertNotNull(lecturerMapper.selectById(otherId));
    }

    @Test
    public void testDeleteLecturer_usedByCourse() {
        // mock 数据：非主讲的讲师
        Long id = createLecturer(TEACHER_ID).getId();
        Long mainLecturerId = createLecturer(OTHER_TEACHER_ID).getId();
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(mainLecturerId, id)));

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.deleteLecturer(id), LECTURER_USED_BY_COURSE);
    }

    @Test
    public void testGetCourseCountMap() {
        // mock 数据
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(1L, 2L)));
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(3L, 1L)));
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(11L)));

        // 调用
        Map<Long, Integer> courseCountMap = lecturerService.getCourseCountMap(Arrays.asList(1L, 2L, 4L));
        // 断言：只统计指定的讲师，没有课程的讲师不返回
        assertEquals(2, courseCountMap.size());
        assertEquals(2, courseCountMap.get(1L));
        assertEquals(1, courseCountMap.get(2L));
    }

}
