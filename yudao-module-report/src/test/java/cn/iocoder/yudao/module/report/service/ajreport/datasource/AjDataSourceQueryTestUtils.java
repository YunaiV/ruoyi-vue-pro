package cn.iocoder.yudao.module.report.service.ajreport.datasource;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.mockito.Mockito;

import java.util.EnumMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.when;

/**
 * 取数链路测试的工具类：AjDataSourceService 为 Mock 时，按真实规则把取数路由到执行器
 *
 * 执行器可以是真实实例，也可以是 {@link #mockExecutor} 创建的 Mock：后者按 family 路由、取数分页按真实方法执行，
 * 只有建立连接、发请求的低层方法是 Mock，用例照常对它们打桩、校验
 *
 * @author 芋道源码
 */
public class AjDataSourceQueryTestUtils {

    /**
     * 创建执行器的 Mock：用配置调用构造方法（取数分页读取 max-rows），getFamily、取数按真实方法执行
     */
    public static <T extends AjDataSourceExecutor> T mockExecutor(Class<T> clazz, AjReportProperties properties) {
        T executor = Mockito.mock(clazz, Mockito.withSettings().useConstructor(properties));
        stubExecutor(executor);
        return executor;
    }

    /**
     * 执行器的 Mock 重置后，重新让 getFamily、取数按真实方法执行
     */
    public static void stubExecutor(AjDataSourceExecutor executor) {
        doCallRealMethod().when(executor).getFamily();
        doCallRealMethod().when(executor).query(nullable(Long.class), any(AjDataSourceTypeEnum.class),
                any(JSONObject.class), any(AjDataSourceQuery.class));
    }

    /**
     * 让 Mock 的 AjDataSourceService 按真实规则取数：按数据源类型的 family 交给执行器，连接配置取数据源的 config；
     * 不校验字典（由 AjDataSourceServiceImplTest 覆盖）
     */
    public static void routeQuery(AjDataSourceService dataSourceService, AjDataSourceExecutor... executors) {
        Map<AjDataSourceTypeEnum.Family, AjDataSourceExecutor> executorMap = new EnumMap<>(AjDataSourceTypeEnum.Family.class);
        for (AjDataSourceExecutor executor : executors) {
            executorMap.put(executor.getFamily(), executor);
            if (Mockito.mockingDetails(executor).isMock()) { // 上面调用了 getFamily：清掉，不影响用例校验执行器的调用
                Mockito.clearInvocations(executor);
            }
        }
        when(dataSourceService.query(any(AjDataSourceDO.class), any(AjDataSourceQuery.class))).thenAnswer(invocation -> {
            AjDataSourceDO dataSource = invocation.getArgument(0);
            AjDataSourceTypeEnum type = AjDataSourceTypeEnum.of(dataSource.getType());
            JSONObject config = JSON.parseObject(StrUtil.blankToDefault(dataSource.getConfig(), "{}"));
            return executorMap.get(type.getFamily()).query(dataSource.getId(), type, config, invocation.getArgument(1));
        });
        when(dataSourceService.query(any(AjDataSourceTypeEnum.class), any(JSONObject.class), any(AjDataSourceQuery.class)))
                .thenAnswer(invocation -> {
                    AjDataSourceTypeEnum type = invocation.getArgument(0);
                    return executorMap.get(type.getFamily()).query(null, type, invocation.getArgument(1), invocation.getArgument(2));
                });
    }

}
