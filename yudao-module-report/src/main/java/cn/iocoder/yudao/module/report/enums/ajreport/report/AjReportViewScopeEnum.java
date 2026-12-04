package cn.iocoder.yudao.module.report.enums.ajreport.report;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ 报表的可见范围
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjReportViewScopeEnum implements ArrayValuable<Integer> {

    /**
     * 全部：有功能域权限的用户都能看
     */
    ALL(0, "全部"),
    /**
     * 指定：只有创建人、指定的用户和角色、管理员能看
     */
    ASSIGN(1, "指定");

    /**
     * 全部范围值
     */
    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AjReportViewScopeEnum::getScope).toArray(Integer[]::new);

    /**
     * 范围
     */
    private final Integer scope;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
