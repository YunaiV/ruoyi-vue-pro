package cn.iocoder.yudao.module.iot.framework.tdengine.core;

import cn.iocoder.yudao.module.iot.dal.dataobject.thingmodel.model.ThingModelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * TDengine 表字段
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TDengineTableField {

    /**
     * 字段名 - TDengine 默认 ts 字段，默认会被 TDengine 创建
     */
    public static final String FIELD_TS = "ts";

    /**
     * 字段类型：8 位整数
     */
    public static final String TYPE_TINYINT = "TINYINT";
    /**
     * 字段类型：32 位整数
     */
    public static final String TYPE_INT = "INT";
    /**
     * 字段类型：单精度浮点
     */
    public static final String TYPE_FLOAT = "FLOAT";
    /**
     * 字段类型：双精度浮点
     */
    public static final String TYPE_DOUBLE = "DOUBLE";
    /**
     * 字段类型：布尔
     */
    public static final String TYPE_BOOL = "BOOL";
    /**
     * 字段类型：Unicode 字符串
     */
    public static final String TYPE_NCHAR = "NCHAR";
    /**
     * 字段类型：变长字符串
     */
    public static final String TYPE_VARCHAR = "VARCHAR";
    /**
     * 字段类型：时间戳
     */
    public static final String TYPE_TIMESTAMP = "TIMESTAMP";

    /**
     * 字段长度 - VARCHAR 默认长度，与 STRUCT、ARRAY 等 JSON 属性的长度上限保持一致
     */
    public static final int LENGTH_VARCHAR = ThingModelProperty.LENGTH_JSON;

    /**
     * 注释 - TAG 字段
     */
    public static final String NOTE_TAG = "TAG";

    /**
     * 字段名
     */
    private String field;

    /**
     * 字段类型
     */
    private String type;

    /**
     * 字段长度
     */
    private Integer length;

    /**
     * 注释
     */
    private String note;

    public TDengineTableField(String field, String type) {
        this.field = field;
        this.type = type;
    }

}
