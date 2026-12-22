package cn.iocoder.yudao.module.iot.framework.iotdb.core.annotation;

import com.baomidou.dynamic.datasource.annotation.DS;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * IoTDB 数据源
 *
 * 对应 spring.datasource.dynamic.datasource.iotdb 条目
 *
 * @author 芋道源码
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@DS("iotdb")
public @interface IoTDBDS {
}
