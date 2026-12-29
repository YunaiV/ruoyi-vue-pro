package cn.iocoder.yudao.module.exam.enums;

/**
 * EXAM 权限标识常量
 *
 * 只收录业务代码中动态校验的权限标识，与菜单配置的权限标识保持一致；接口上的 {@code @PreAuthorize} 仍直接书写权限标识
 *
 * @author HUIHUI
 */
public interface ExamPermissionConstants {

    /**
     * 考试查询：首页据此返回考试概览
     */
    String EXAMINATION_QUERY = "exam:examination:query";

    /**
     * 阅卷查询全部：没有时，只能处理本人负责的考试
     */
    String MARK_QUERY_ALL = "exam:mark:query-all";

}
