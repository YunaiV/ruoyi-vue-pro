package cn.iocoder.yudao.module.report.framework.ajreport.core.script;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.alibaba.fastjson.JSONObject;
import groovy.lang.GroovyClassLoader;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.script.Invocable;
import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_SCRIPT_EXECUTE_ERROR;

/**
 * AJ-Report 数据集脚本执行器，移植自 AJ-Report 的 JsEngineUtil、JsTransformServiceImpl、GroovyTransformServiceImpl
 *
 * 1. 与源一致，脚本在本进程执行，不限执行时间、内存，也不做沙箱隔离：
 *    有脚本权限（report:aj-data-set:script）的用户，等同于能在服务器上执行任意代码
 * 2. JS：Nashorn，可以访问 Java（Java.type 等），只按源的黑名单禁止 java.lang.ProcessBuilder、java.lang.Runtime、
 *    java.lang.ProcessImpl（ClassFilter + 脚本文本里去掉这三个类名）；入参是 Java 对象：
 *    数据转换 dataTransform(data) 的 data 是 List&lt;JSONObject&gt;，参数校验 verification(data) 的 data 是 {@link VerificationParam}
 * 3. Nashorn 按反射创建，兼容 JDK 8、17、21：优先使用独立的 org.openjdk.nashorn（nashorn-core，JDK 11+），
 *    不可用时回退 JDK 8 自带的 jdk.nashorn
 * 4. Groovy：编译脚本，实例实现 {@link AjGroovyHandler} 时调用 transform，否则原样返回数据；
 *    源脚本里的旧接口 com.anjiplus...IGroovyHandler 在编译前替换成 {@link AjGroovyHandler}，旧脚本不用修改
 *
 * 与源的差异：
 * 1. JS 每次执行使用新的全局作用域（源的线程内引擎会残留上一个脚本定义的函数、变量） TODO @AI：需要对齐么？
 * 2. Groovy 编译结果按脚本文本缓存，最多 {@link #GROOVY_CACHE_SIZE} 个（源用一个共享的 GroovyClassLoader 不断编译） TODO @AI：需要对齐么？
 * 3. 失败统一抛 {@code AJ_SCRIPT_EXECUTE_ERROR}（源：JS 为 EXECUTE_JS_ERROR，Groovy 编译失败抛未处理的异常） TODO @AI：需要对齐么？
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjScriptExecutor {

    /**
     * JS 禁止访问的类，同源 JsEngineUtil#blackList
     */
    static final Set<String> JS_BLACK_LIST = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "java.lang.ProcessBuilder", "java.lang.Runtime", "java.lang.ProcessImpl")));
    /**
     * Nashorn 的包名：独立的 nashorn-core（JDK 11+）优先，JDK 8 自带的兜底
     */
    private static final String[] NASHORN_PACKAGES = {"org.openjdk.nashorn.api.scripting", "jdk.nashorn.api.scripting"};

    // TODO @AI：旧的不用兼容，我们就搞新的；
    /**
     * 源脚本使用的旧接口
     */
    static final String OLD_GROOVY_HANDLER = "com.anjiplus.template.gaea.business.modules.datasettransform.service.IGroovyHandler";
    private static final String OLD_GROOVY_SERVICE_PACKAGE = "com.anjiplus.template.gaea.business.modules.datasettransform.service";
    private static final Pattern OLD_GROOVY_IMPORT = Pattern.compile(
            "import\\s+" + Pattern.quote(OLD_GROOVY_HANDLER) + "\\b(\\s+as\\s+\\w+)?");
    private static final Pattern OLD_GROOVY_NAME = Pattern.compile(Pattern.quote(OLD_GROOVY_HANDLER) + "\\b");
    private static final Pattern OLD_GROOVY_STAR_IMPORT = Pattern.compile(
            "import\\s+" + Pattern.quote(OLD_GROOVY_SERVICE_PACKAGE) + "\\s*\\.\\s*\\*");
    /**
     * Groovy 编译结果的缓存个数
     */
    static final int GROOVY_CACHE_SIZE = 256;
    /**
     * 错误信息的最大长度
     */
    private static final int MAX_ERROR_LENGTH = 300;

    /**
     * 同源：每个线程一个 JS 引擎
     */
    private final ThreadLocal<ScriptEngine> jsEngineHolder = ThreadLocal.withInitial(AjScriptExecutor::createJsEngine);
    /**
     * Groovy 编译结果，键为替换旧接口后的脚本文本；按访问顺序淘汰
     */
    private final Map<String, Class<?>> groovyClassCache = Collections.synchronizedMap(
            new LinkedHashMap<String, Class<?>>(16, 0.75f, true) {

                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Class<?>> eldest) {
                    return size() > GROOVY_CACHE_SIZE;
                }

            });

    /**
     * JS 参数校验的入参，字段同源 DataSetParamDto（脚本里按 data.sampleItem 等访问）
     */
    @Data
    @Accessors(chain = true)
    public static class VerificationParam {

        /**
         * 数据集编码
         */
        private String setCode;
        /**
         * 参数名
         */
        private String paramName;
        /**
         * 参数描述
         */
        private String paramDesc;
        /**
         * 参数类型
         */
        private String paramType;
        /**
         * 参数示例项，即参数值
         */
        private String sampleItem;
        /**
         * 是否必填：1 是，0 否
         */
        private Integer requiredFlag;
        /**
         * JS 校验规则
         */
        private String validationRules;
        /**
         * 排序
         */
        private Integer orderNum;

    }

    // ========== JS ==========

    /**
     * JS 参数校验，同源 JsEngineUtil#verification：调用脚本里的 verification(data)
     *
     * @param script JS 脚本
     * @param param  参数，字段同源 DataSetParamDto
     * @return Boolean（校验是否通过）；其他返回值转成字符串（替换后的参数值）；没有返回值时为 null
     */
    public Object validateParam(String script, VerificationParam param) {
        try {
            Object result = invokeJs(script, "verification", param);
            return toVerificationResult(result);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.info("[validateParam][执行 JS 校验异常]", ex);
            throw exception(AJ_SCRIPT_EXECUTE_ERROR, brief(ex));
        }
    }

    /**
     * JS 数据转换，同源 JsTransformServiceImpl、JsEngineUtil#eval：调用脚本里的 dataTransform(data)
     */
    public List<JSONObject> transformJs(String script, List<JSONObject> data) {
        try {
            Object result = invokeJs(script, "dataTransform", data);
            return toRows(result);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.info("[transformJs][执行 JS 转换异常]", ex);
            throw exception(AJ_SCRIPT_EXECUTE_ERROR, brief(ex));
        }
    }

    // TODO @AI：方法注释；方法内注释；
    private Object invokeJs(String script, String function, Object arg) throws Exception {
        ScriptEngine engine = jsEngineHolder.get();
        // 新的全局作用域：上一个脚本定义的函数、变量不会带到这次执行
        engine.setBindings(engine.createBindings(), ScriptContext.ENGINE_SCOPE);
        engine.eval(filter(script));
        return ((Invocable) engine).invokeFunction(function, arg);
    }

    // TODO @AI：方法注释；方法内注释；
    /**
     * 同源 JsEngineUtil#filter：把黑名单里的类名从脚本文本中去掉
     */
    static String filter(String script) {
        String text = StrUtil.nullToEmpty(script);
        for (String className : JS_BLACK_LIST) {
            text = text.replace(className, "");
        }
        return text;
    }

    // TODO @AI：方法注释；方法内注释；
    /**
     * 同源：布尔原样返回；其他值由 Jackson convertValue 转成字符串（字符串、数字可以，对象报错）
     */
    static Object toVerificationResult(Object result) {
        if (result == null || isUndefined(result)) {
            return null;
        }
        if (result instanceof Boolean) {
            return result;
        }
        if (result instanceof Map || result instanceof List) {
            throw new IllegalArgumentException("verification 只能返回 true/false 或字符串");
        }
        return String.valueOf(result);
    }

    // TODO @AI：方法注释；方法内注释；
    /**
     * 同源：返回 List（例如直接返回入参）原样使用；JS 数组返回给 Java 是 {"0":{...}} 这样的对象，按顺序取各个值作为数据行
     *
     * 与源的差异：每一行统一转成 JSONObject（源原样保留 JS 对象，后续的字典转换会类型转换失败）
     */
    @SuppressWarnings("unchecked")
    static List<JSONObject> toRows(Object result) {
        Iterable<?> values;
        if (result instanceof List) {
            List<?> list = (List<?>) result;
            if (list.stream().allMatch(JSONObject.class::isInstance)) {
                return (List<JSONObject>) list;
            }
            values = list;
        } else if (result instanceof Map) {
            values = ((Map<?, ?>) result).values();
        } else {
            throw new IllegalArgumentException("dataTransform 必须返回数组");
        }
        List<JSONObject> rows = new ArrayList<>();
        for (Object value : values) {
            if (value instanceof JSONObject) {
                rows.add((JSONObject) value);
            } else if (value instanceof Map) {
                JSONObject row = new JSONObject(true);
                row.putAll((Map<String, Object>) value);
                rows.add(row);
            } else {
                throw new IllegalArgumentException("dataTransform 返回的每一行必须是对象");
            }
        }
        return rows;
    }

    private static boolean isUndefined(Object value) {
        return value.getClass().getName().endsWith(".Undefined");
    }

    // TODO @AI：方法注释；方法内注释；
    /**
     * 创建 Nashorn 引擎，带源的 ClassFilter 黑名单。按反射创建，不在编译期绑定某一个 Nashorn
     */
    static ScriptEngine createJsEngine() {
        for (String pkg : NASHORN_PACKAGES) {
            Class<?> factoryClass;
            Class<?> filterClass;
            try {
                factoryClass = Class.forName(pkg + ".NashornScriptEngineFactory");
                filterClass = Class.forName(pkg + ".ClassFilter");
            } catch (ClassNotFoundException | LinkageError ex) {
                // JDK 8 加载不了为 JDK 11 编译的 org.openjdk.nashorn；JDK 15+ 没有 jdk.nashorn
                continue;
            }
            try {
                Object classFilter = Proxy.newProxyInstance(filterClass.getClassLoader(), new Class<?>[]{filterClass},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "exposeToScripts":
                                    return isExposedToScripts(String.valueOf(args[0]));
                                case "equals":
                                    return proxy == args[0];
                                case "hashCode":
                                    return System.identityHashCode(proxy);
                                case "toString":
                                    return "AjJsClassFilter";
                                default:
                                    throw new UnsupportedOperationException(method.getName());
                            }
                        });
                Object factory = factoryClass.getDeclaredConstructor().newInstance();
                return (ScriptEngine) factoryClass.getMethod("getScriptEngine", filterClass).invoke(factory, classFilter);
            } catch (ReflectiveOperationException | LinkageError ex) {
                log.warn("[createJsEngine][{} 创建 Nashorn 引擎失败]", pkg, ex);
            }
        }
        throw exception(AJ_SCRIPT_EXECUTE_ERROR, "当前 JDK 没有可用的 Nashorn JavaScript 引擎");
    }

    /**
     * 同源 JsEngineUtil 的 ClassFilter：黑名单里的类不暴露给脚本
     */
    static boolean isExposedToScripts(String className) {
        return !JS_BLACK_LIST.contains(className);
    }

    // ========== Groovy ==========

    /**
     * Groovy 数据转换，同源 GroovyTransformServiceImpl：脚本定义实现 IGroovyHandler 的类；不是处理器时原样返回数据
     */
    // TODO @AI：方法注释；方法内注释；
    public List<JSONObject> transformGroovy(String script, List<JSONObject> data) {
        try {
            Class<?> clazz = parseGroovyClass(script);
            if (clazz == null) {
                return data;
            }
            Object instance = clazz.getDeclaredConstructor().newInstance();
            if (!(instance instanceof AjGroovyHandler)) {
                log.warn("[transformGroovy][脚本类 {} 没有实现 IGroovyHandler，原样返回数据]", clazz.getName());
                return data;
            }
            return ((AjGroovyHandler) instance).transform(data);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.info("[transformGroovy][执行 Groovy 转换异常]", ex);
            throw exception(AJ_SCRIPT_EXECUTE_ERROR, brief(ex));
        }
    }

    // TODO @AI：方法注释；方法内注释；
    private Class<?> parseGroovyClass(String script) {
        String source = rewriteGroovy(script);
        Class<?> clazz = groovyClassCache.get(source);
        if (clazz != null) {
            return clazz;
        }
        // 每段脚本一个类加载器：缓存淘汰后，编译出的类可以被回收
        GroovyClassLoader loader = new GroovyClassLoader(AjScriptExecutor.class.getClassLoader());
        clazz = loader.parseClass(source);
        if (clazz != null) {
            groovyClassCache.put(source, clazz);
        }
        return clazz;
    }

    /**
     * 编译前把源的旧接口替换成 {@link AjGroovyHandler}，保持行号不变：
     * 1. 单类导入：改成别名导入，脚本里写的简单类名 IGroovyHandler 仍然有效；脚本自己写了别名（as X）的，保留该别名
     * 2. 旧包的星号导入：改成 IGroovyHandler 的别名导入（旧包里脚本能用的只有这个接口）
     * 3. 其余位置的全限定名：直接替换
     */
    // TODO @AI：方法注释；方法内注释；
    static String rewriteGroovy(String script) {
        String handler = AjGroovyHandler.class.getName();
        Matcher matcher = OLD_GROOVY_IMPORT.matcher(StrUtil.nullToEmpty(script));
        StringBuffer buffer = new StringBuffer(); // JDK 8 的 Matcher#appendReplacement 只接受 StringBuffer
        while (matcher.find()) {
            String alias = matcher.group(1) != null ? matcher.group(1) : " as IGroovyHandler";
            matcher.appendReplacement(buffer, Matcher.quoteReplacement("import " + handler + alias));
        }
        matcher.appendTail(buffer);
        String text = OLD_GROOVY_STAR_IMPORT.matcher(buffer.toString())
                .replaceAll(Matcher.quoteReplacement("import " + handler + " as IGroovyHandler"));
        return OLD_GROOVY_NAME.matcher(text).replaceAll(Matcher.quoteReplacement(handler));
    }

    /**
     * 错误信息：取最内层异常的消息，去掉换行并限长
     */
    // TODO @AI：方法注释；方法内注释；
    static String brief(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (StrUtil.isBlank(message)) {
            message = root.getClass().getSimpleName();
        }
        return StrUtil.maxLength(message.replaceAll("\\s+", " ").trim(), MAX_ERROR_LENGTH);
    }

}
