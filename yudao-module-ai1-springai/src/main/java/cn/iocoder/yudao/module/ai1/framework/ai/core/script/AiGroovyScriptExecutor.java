package cn.iocoder.yudao.module.ai1.framework.ai.core.script;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import groovy.lang.GroovyClassLoader;
import jakarta.annotation.Resource;
import org.codehaus.groovy.control.CompilationFailedException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SCRIPT_COMPILE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SCRIPT_GROOVY_DISABLED;

// TODO @AI：新建子包；
/**
 * AI Groovy 脚本执行器：由 GroovyClassLoader 加载一个类（Groovy 兼容绝大多数 Java 语法），按源码摘要缓存编译结果
 *
 * 与宿主同一个 JVM、没有隔离，只在平台开启 yudao.ai1.custom-tool.java-enabled 后可用；编译、创建实例前都会校验
 *
 * @author 芋道源码
 */
@Component
public class AiGroovyScriptExecutor {

    /**
     * 编译缓存的上限：超出时清空，下次使用时重新编译
     */
    private static final int CLASS_CACHE_MAX_SIZE = 500;

    /**
     * 编译缓存：源码摘要 → 类
     */
    private final Map<String, Class<?>> classCache = new ConcurrentHashMap<>();

    @Resource
    private YudaoAiProperties aiProperties;

    /**
     * 校验平台已开启 Groovy 脚本
     */
    public void validateEnabled() {
        // TODO @AI：不要考虑空的情况；
        if (!Boolean.TRUE.equals(aiProperties.getCustomTool().getJavaEnabled())) {
            throw exception(SCRIPT_GROOVY_DISABLED);
        }
    }

    /**
     * 编译脚本：平台未开启时拒绝；按源码摘要缓存
     *
     * @param code 脚本代码
     * @return 类
     */
    public Class<?> compile(String code) {
        validateEnabled();
        String key = DigestUtil.sha256Hex(code);
        Class<?> clazz = classCache.get(key);
        if (clazz != null) {
            return clazz;
        }
        // 每个脚本一个 ClassLoader：脚本变更后旧类随 ClassLoader 一起回收
        try (GroovyClassLoader loader = new GroovyClassLoader(AiGroovyScriptExecutor.class.getClassLoader())) {
            clazz = loader.parseClass(code);
        } catch (CompilationFailedException e) {
            throw exception(SCRIPT_COMPILE_FAIL, StrUtil.maxLength(e.getMessage(), 500));
        } catch (IOException e) {
            throw exception(SCRIPT_COMPILE_FAIL, e.getMessage());
        }
        if (classCache.size() >= CLASS_CACHE_MAX_SIZE) {
            classCache.clear();
        }
        classCache.put(key, clazz);
        return clazz;
    }

    /**
     * 编译脚本并创建实例：平台未开启时拒绝
     *
     * @param code 脚本代码
     * @return 实例
     */
    public Object newInstance(String code) {
        Class<?> clazz = compile(code);
        try {
            return clazz.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw exception(SCRIPT_COMPILE_FAIL, "脚本的类需要有 public 的无参构造方法");
        }
    }

}
