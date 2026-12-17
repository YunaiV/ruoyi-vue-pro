package cn.iocoder.yudao.module.ai1.tool.custom;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 内置工具示例：查询当前时间，Bean 名称 currentTimeToolFunction
 *
 * 入参 timezone 可选，例如 Asia/Shanghai；不传时使用服务器时区
 *
 * @author 芋道源码
 */
@Component("currentTimeToolFunction")
public class AiCurrentTimeToolFunction implements AiCustomToolFunction {

    @Override
    public Object execute(Map<String, Object> arguments) {
        // 1. 解析时区：不合法时使用服务器时区
        ZoneId zoneId = ZoneId.systemDefault();
        String timezone = MapUtil.getStr(arguments, "timezone");
        if (StrUtil.isNotBlank(timezone)) {
            try {
                zoneId = ZoneId.of(timezone);
            } catch (DateTimeException ignored) {
            }
        }
        // 2. 返回当前时间
        ZonedDateTime now = ZonedDateTime.now(zoneId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("time", now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        result.put("timezone", zoneId.getId());
        result.put("dayOfWeek", now.getDayOfWeek().name());
        return result;
    }

}
