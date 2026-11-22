package cn.iocoder.yudao.module.report.enums.ajreport.dataset;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

// TODO @AI：枚举类，不用写单测；DONE：删除 AjDataSetTypeEnumTest，同类的 AjDataSetTransformTypeEnumTest 一并删除；TODO 原在 AjDataSetTypeEnumTest 上，随测试删除移到本枚举。AjDataSourceTypeDictSeedTest 校验初始化 SQL 与枚举一致，不是枚举单测，保留
/**
 * AJ-Report 数据集类型
 *
 * 取值与 AJ-Report 源的字典 SET_TYPE 一致，导入导出的原版定义可以直接使用
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AjDataSetTypeEnum implements ArrayValuable<String> {

    /**
     * SQL：query 为查询 SQL，通过数据源取数
     */
    SQL("sql", "SQL"),
    /**
     * HTTP：query 为请求信息 JSON，不需要数据源
     */
    HTTP("http", "HTTP");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AjDataSetTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    public static AjDataSetTypeEnum of(String type) {
        return Arrays.stream(values()).filter(item -> item.type.equals(type)).findFirst().orElse(null);
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
