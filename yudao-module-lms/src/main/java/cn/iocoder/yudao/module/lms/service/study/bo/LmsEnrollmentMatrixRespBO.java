package cn.iocoder.yudao.module.lms.service.study.bo;

import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 部门学员 × 课程学习进度矩阵 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsEnrollmentMatrixRespBO {

    /**
     * 展示的课程列表，即矩阵的列，按展示顺序排列
     */
    private List<LmsCourseDO> courses;
    /**
     * 当前页的学员行列表
     */
    private List<Row> list;
    /**
     * 符合条件的学员总数
     */
    private Long total;

    /**
     * 学员行
     */
    @Data
    public static class Row {

        /**
         * 学员用户编号
         */
        private Long userId;
        /**
         * 学员昵称
         */
        private String nickname;
        /**
         * 学员所在的部门编号；没有部门时为空
         */
        private Long deptId;
        /**
         * 已选展示课程数，不含退课与试学
         */
        private Integer enrolledCourseCount;
        /**
         * 已完成展示课程数
         */
        private Integer finishedCourseCount;
        /**
         * 已选展示课程的平均进度百分比，保留 2 位小数向下取整；未选任何展示课程时为 0
         */
        private BigDecimal avgProgress;
        /**
         * 选课 Map，KEY 为课程编号；同一课程有多条选课时取进度最优的一条，未选课的课程不放入
         */
        private Map<Long, LmsEnrollmentDO> enrollmentMap;

    }

}
