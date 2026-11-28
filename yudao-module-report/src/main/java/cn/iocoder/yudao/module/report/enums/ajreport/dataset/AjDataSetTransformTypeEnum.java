package cn.iocoder.yudao.module.report.enums.ajreport.dataset;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AJ-Report 数据集的数据转换类型
 *
 * 取值与 AJ-Report 源的字典 TRANSFORM_TYPE 一致，导入导出的原版定义可以直接使用
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjDataSetTransformTypeEnum implements ArrayValuable<String> {

    /**
     * JS 脚本：同源在本进程用 Nashorn 执行 dataTransform(data)
     */
    JS("js", "js脚本", true),
    /**
     * Java 脚本：取值沿用源的 javaBean，同源在本进程按 Groovy 编译执行
     */
    GROOVY("javaBean", "java脚本", true),
    /**
     * 字典翻译：脚本内容是 {字段: {键: 显示值}} 的 JSON
     */
    DICT("dict", "字典翻译", false);

    /**
     * 全部类型值
     */
    public static final String[] ARRAYS = Arrays.stream(values()).map(AjDataSetTransformTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;
    /**
     * 是否为脚本：脚本类型非空时，新增、修改、复制需要脚本权限
     */
    private final boolean script;

    public static AjDataSetTransformTypeEnum of(String type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
