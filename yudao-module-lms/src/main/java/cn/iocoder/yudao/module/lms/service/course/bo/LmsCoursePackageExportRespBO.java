package cn.iocoder.yudao.module.lms.service.course.bo;

import lombok.Data;

/**
 * 课程包导出 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsCoursePackageExportRespBO {

    /**
     * 文件名，格式为 课程名.zip，已去除换行与路径分隔符
     */
    private String fileName;
    /**
     * ZIP 文件内容
     */
    private byte[] content;

}
