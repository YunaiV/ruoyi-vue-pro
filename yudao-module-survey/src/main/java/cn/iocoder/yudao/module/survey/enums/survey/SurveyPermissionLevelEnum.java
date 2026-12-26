package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷权限级别枚举
 *
 * WRITE 与 READ 互不包含：能编辑问卷不代表能查看答卷
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyPermissionLevelEnum implements ArrayValuable<Integer> {

    /**
     * 同时具备 WRITE 与 READ，并可配置数据外发、作废答卷；不含转交、管理协作者、删除问卷
     */
    ADMIN(1, "全部权限"),
    /**
     * 设计、发布、基础投放
     */
    WRITE(2, "编辑"),
    /**
     * 查看、统计、导出答卷
     */
    READ(3, "查看数据");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(SurveyPermissionLevelEnum::getLevel).toArray(Integer[]::new);

    /**
     * 级别
     */
    private final Integer level;
    /**
     * 级别名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean canEdit(Integer level) {
        return ObjectUtils.equalsAny(level, ADMIN.level, WRITE.level);
    }

    public static boolean canViewData(Integer level) {
        return ObjectUtils.equalsAny(level, ADMIN.level, READ.level);
    }

}
