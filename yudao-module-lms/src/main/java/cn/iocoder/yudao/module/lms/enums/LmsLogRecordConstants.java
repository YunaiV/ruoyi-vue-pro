package cn.iocoder.yudao.module.lms.enums;

/**
 * LMS 操作日志枚举
 * 目的：统一管理，也减少 Service 里各种“复杂”字符串
 *
 * @author 芋道源码
 */
public interface LmsLogRecordConstants {

    // ======================= LMS_COURSE_ATTACHMENT 课程附件 =======================

    String LMS_COURSE_ATTACHMENT_TYPE = "LMS 课程附件";
    String LMS_COURSE_ATTACHMENT_DOWNLOAD_SUB_TYPE = "下载课程附件";
    String LMS_COURSE_ATTACHMENT_DOWNLOAD_SUCCESS = "下载了课程【{{#courseName}}】的附件【{{#fileName}}】";

}
