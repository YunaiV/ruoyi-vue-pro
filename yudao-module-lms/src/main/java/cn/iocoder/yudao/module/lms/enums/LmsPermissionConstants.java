package cn.iocoder.yudao.module.lms.enums;

/**
 * LMS 权限标识常量，用于 Service 层的教学数据范围校验
 *
 * @author 芋道源码
 */
public interface LmsPermissionConstants {

    /**
     * 查看全部授课安排
     */
    String TEACHING_SCHEDULE_QUERY_ALL = "lms:teaching-schedule:query-all";
    /**
     * 查看全部作业
     */
    String TEACHING_HOMEWORK_QUERY_ALL = "lms:teaching-homework:query-all";
    /**
     * 查看全部答疑
     */
    String TEACHING_QA_QUERY_ALL = "lms:teaching-qa:query-all";

}
