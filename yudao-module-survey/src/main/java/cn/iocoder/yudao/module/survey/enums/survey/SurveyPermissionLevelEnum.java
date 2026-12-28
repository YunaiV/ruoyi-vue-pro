package cn.iocoder.yudao.module.survey.enums.survey;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷权限级别枚举
 *
 * 权限逐级包含：OWNER 包含 WRITE，WRITE 包含 READ。协作者只能是 READ 或 WRITE
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyPermissionLevelEnum implements ArrayValuable<Integer> {

    /**
     * 问卷负责人、租户管理员与超级管理员；在 WRITE 之上，还可以管理协作者、转交、删除与恢复问卷
     */
    OWNER(1, "负责人"),
    /**
     * 查看问卷、答卷与统计
     */
    READ(2, "只读"),
    /**
     * 在 READ 之上，还可以设计、发布与投放问卷，以及作废、恢复答卷
     */
    WRITE(3, "读写");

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

    public static boolean isOwner(Integer level) {
        return OWNER.level.equals(level);
    }

    public static boolean canWrite(Integer level) {
        return ObjectUtils.equalsAny(level, OWNER.level, WRITE.level);
    }

    public static boolean canRead(Integer level) {
        return ObjectUtils.equalsAny(level, OWNER.level, WRITE.level, READ.level);
    }

}
