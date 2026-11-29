package cn.iocoder.yudao.module.report.framework.ajreport.core.script;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import groovy.lang.GroovyClassLoader;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.script.Invocable;
import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import java.lang.reflect.Method;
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
 *    有脚本权限（report:aj:data-set:script）的用户，等同于能在服务器上执行任意代码
 * 2. JS：Nashorn，可以访问 Java（Java.type 等），只按源的黑名单禁止 java.lang.ProcessBuilder、java.lang.Runtime、
 *    java.lang.ProcessImpl（ClassFilter + 脚本文本里去掉这三个类名）；入参是 Java 对象：
 *    数据转换 dataTransform(data) 的 data 是 List&lt;JSONObject&gt;，参数校验 verification(data) 的 data 是 {@link VerificationParam}
 * 3. Nashorn 按反射创建，兼容 JDK 8、17、21：优先使用独立的 org.openjdk.nashorn（nashorn-core，JDK 11+），
 *    不可用时回退 JDK 8 自带的 jdk.nashorn
 * 4. Groovy：编译脚本，实例实现 {@link AjGroovyHandler} 时调用 transform，否则原样返回数据；
 *    源脚本里的旧接口 com.anjiplus...IGroovyHandler 在编译前替换成 {@link AjGroovyHandler}，旧脚本不用修改
 * 5. 前置处理（参考 AJ-Report Pro 的 before 阶段，源没有）：复用 JS、Groovy 数据转换的入口改写查询参数，见 {@link #transformParams}
 *
 * 与源的差异：
 * 1. JS 每次执行使用新的全局作用域（源的 JsEngineUtil 每个线程复用一个引擎，上一个脚本定义的函数、变量会留下）
 *    为什么不对齐？同一线程先后执行不同数据集的脚本，源会把上一个脚本的同名函数、全局变量带到下一个，结果取决于执行顺序
 * 2. Groovy 编译结果按脚本文本缓存，最多 {@link #GROOVY_CACHE_SIZE} 个（源用一个共享的 GroovyClassLoader，每次取数都重新编译）
 *    为什么不对齐？缓存只省掉同一脚本的重复编译，转换结果与源相同
 * 3. 失败统一抛 {@code AJ_SCRIPT_EXECUTE_ERROR}（源：JS 失败为 EXECUTE_JS_ERROR，Groovy 运行失败为 EXECUTE_GROOVY_ERROR，
 *    Groovy 编译失败抛编译异常，由全局异常处理返回 code 500）
 *    为什么不对齐？统一成业务错误码，前端按同一种提示展示脚本错误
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

    /**
     * 源脚本使用的旧接口
     *
     * 前端新建 Groovy 转换的模板已改用 {@link AjGroovyHandler}；旧接口继续兼容（保留下面的替换），
     * 从 AJ-Report 导入的、此前保存的旧脚本不用修改就能执行
     */
    static final String OLD_GROOVY_HANDLER = "com.anjiplus.template.gaea.business.modules.datasettransform.service.IGroovyHandler";
    /**
     * 源脚本旧接口所在的包，用于识别通配导入
     */
    private static final String OLD_GROOVY_SERVICE_PACKAGE = "com.anjiplus.template.gaea.business.modules.datasettransform.service";
    /**
     * 旧接口的单类导入（可带 as 别名）
     */
    private static final Pattern OLD_GROOVY_IMPORT = Pattern.compile(
            "import\\s+" + Pattern.quote(OLD_GROOVY_HANDLER) + "\\b(\\s+as\\s+\\w+)?");
    /**
     * 脚本正文里旧接口的全限定名
     */
    private static final Pattern OLD_GROOVY_NAME = Pattern.compile(Pattern.quote(OLD_GROOVY_HANDLER) + "\\b");
    /**
     * 旧接口所在包的通配导入
     */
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
     * 前置处理返回的参数值不是简单值时的标记，见 {@link #toParamValue(Object)}
     */
    private static final Object INVALID_PARAM_VALUE = new Object();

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

    /**
     * 执行 JS 脚本，再调用其中定义的函数
     *
     * @param script   脚本
     * @param function 函数名：verification 或 dataTransform
     * @param arg      函数的唯一入参
     * @return 函数返回值，Nashorn 的原始对象
     */
    private Object invokeJs(String script, String function, Object arg) throws Exception {
        // 1. 取当前线程的引擎，换上新的全局作用域：上一个脚本定义的函数、变量不会带到这次执行
        ScriptEngine engine = jsEngineHolder.get();
        engine.setBindings(engine.createBindings(), ScriptContext.ENGINE_SCOPE);
        // 2. 去掉黑名单类名后执行脚本，定义出函数
        engine.eval(filter(script));
        // 3. 调用函数
        return ((Invocable) engine).invokeFunction(function, arg);
    }

    /**
     * 同源 JsEngineUtil#filter：把黑名单里的类名从脚本文本中去掉
     *
     * 只是第一道防线，Java.type 拼接类名等写法绕得过去；真正拦截靠引擎的 ClassFilter，见 {@link #isExposedToScripts(String)}
     *
     * @param script 脚本，可为 null
     * @return 去掉黑名单类名后的脚本
     */
    static String filter(String script) {
        String text = StrUtil.nullToEmpty(script);
        for (String className : JS_BLACK_LIST) {
            text = text.replace(className, "");
        }
        return text;
    }

    /**
     * 转换 verification 的返回值。同源：布尔原样返回；其他值由 Jackson convertValue 转成字符串（字符串、数字可以，对象报错）
     *
     * @param result 脚本返回值
     * @return Boolean、String；没有返回值（null、undefined）时为 null
     */
    static Object toVerificationResult(Object result) {
        // 1. 没有返回值
        if (result == null || isUndefined(result)) {
            return null;
        }
        // 2. 布尔：校验是否通过
        if (result instanceof Boolean) {
            return result;
        }
        // 3. 其他：转成字符串，作为替换后的参数值；对象、数组不能转（源由 Jackson 报错）
        if (result instanceof Map || result instanceof List) {
            throw new IllegalArgumentException("verification 只能返回 true/false 或字符串");
        }
        return String.valueOf(result);
    }

    /**
     * 转换 dataTransform 的返回值。同源：返回 List（例如直接返回入参）原样使用；
     * JS 数组返回给 Java 是 {"0":{...}} 这样的对象，按顺序取各个值作为数据行
     *
     * 与源的差异：
     * 1. 每一行统一转成 JSONObject（源原样保留 JS 对象，后续的字典转换会类型转换失败）
     * 2. 行内字段的 JS 数组、对象逐层转成 JSONArray、JSONObject，见 {@link #toJavaValue}（上游跟进 UP-23）
     *
     * @param result 脚本返回值
     * @return 数据行
     */
    @SuppressWarnings("unchecked")
    static List<JSONObject> toRows(Object result) {
        // 1. 取出各行：Java 的 List 直接用（每行都已是 JSONObject 时原样返回）；JS 数组按顺序取值
        Iterable<?> values;
        if (result instanceof List) {
            List<?> list = (List<?>) result;
            if (list.stream().allMatch(JSONObject.class::isInstance)) {
                list.forEach(row -> convertJsFields((JSONObject) row));
                return (List<JSONObject>) list;
            }
            values = list;
        } else if (result instanceof Map) {
            values = ((Map<?, ?>) result).values();
        } else {
            throw new IllegalArgumentException("dataTransform 必须返回数组");
        }
        // 2. 每一行转成 JSONObject，保持字段顺序；不是对象的行报错
        List<JSONObject> rows = new ArrayList<>();
        for (Object value : values) {
            if (value instanceof JSONObject) {
                rows.add(convertJsFields((JSONObject) value));
            } else if (value instanceof Map) {
                JSONObject row = new JSONObject(true);
                ((Map<?, ?>) value).forEach((key, fieldValue) -> row.put(String.valueOf(key), toJavaValue(fieldValue)));
                rows.add(row);
            } else {
                throw new IllegalArgumentException("dataTransform 返回的每一行必须是对象");
            }
        }
        return rows;
    }

    /**
     * 把 Java 数据行里脚本写入的 JS 数组、对象原地转成 JSONArray、JSONObject，见 {@link #toJavaValue}；其他字段不动
     *
     * @param row 数据行
     * @return 同一行
     */
    private static JSONObject convertJsFields(JSONObject row) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (isScriptObject(entry.getValue())) {
                entry.setValue(toJavaValue(entry.getValue()));
            }
        }
        return row;
    }

    /**
     * 脚本返回的值转成 Java 值（上游跟进 UP-23），逐层转换：
     * 1. JS 数组转成 JSONArray：同 JSON.stringify，按 length 取下标 0 到 length - 1（ScriptObjectMirror#getSlot），
     *    空位、null、undefined 为 null；数组上另加的属性（如 a.note）不是元素，不输出；length 超过 Java 的 int 范围时报脚本错误
     * 2. JS 对象转成 JSONObject：只取自身的可枚举属性（ScriptObjectMirror#getOwnKeys(false)），保持顺序，不含原型链上的属性
     * 3. JS 的 undefined 为 null；字符串、数字、布尔、null，以及 Java 对象原样返回
     * ScriptObjectMirror 的方法按反射调用，同时兼容 JDK 8 自带的 jdk.nashorn 与独立的 org.openjdk.nashorn
     *
     * 与源的差异：源原样保留 Nashorn 的 JS 对象，行内的数组被序列化成 {"0":..,"1":..} 这样的对象，取字符串是 [object Array]
     *
     * @param value 脚本返回的值
     * @return Java 值
     */
    static Object toJavaValue(Object value) {
        if (value != null && isUndefined(value)) {
            return null;
        }
        if (!isScriptObject(value)) {
            return value;
        }
        Map<?, ?> scriptObject = (Map<?, ?>) value;
        try {
            // 1. JS 数组：按 length 逐个下标取值；length 由脚本决定（稀疏数组可以很大），不按它预分配，超出 Java 数组下标范围时报错
            if (isJsArray(value)) {
                long length = ((Number) scriptObject.get("length")).longValue();
                if (length > Integer.MAX_VALUE) {
                    throw new IllegalArgumentException("dataTransform 返回的数组长度 " + length + " 超出范围");
                }
                Method getSlot = value.getClass().getMethod("getSlot", int.class);
                JSONArray array = new JSONArray();
                for (int i = 0; i < length; i++) {
                    array.add(toJavaValue(getSlot.invoke(value, i)));
                }
                return array;
            }
            // 2. JS 对象：自身的可枚举属性；Map#get 已把 undefined 转成 null
            String[] keys = (String[]) value.getClass().getMethod("getOwnKeys", boolean.class).invoke(value, false);
            JSONObject object = new JSONObject(true);
            for (String key : keys) {
                object.put(key, toJavaValue(scriptObject.get(key)));
            }
            return object;
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("读取脚本返回的 JS 对象失败", ex);
        }
    }

    private static boolean isUndefined(Object value) {
        return value.getClass().getName().endsWith(".Undefined");
    }

    /**
     * 创建 Nashorn 引擎，带源的 ClassFilter 黑名单。按反射创建，不在编译期绑定某一个 Nashorn
     *
     * @return 引擎；当前 JDK 两种 Nashorn 都没有时抛出 AJ_SCRIPT_EXECUTE_ERROR
     */
    static ScriptEngine createJsEngine() {
        for (String pkg : NASHORN_PACKAGES) {
            // 1. 加载工厂和 ClassFilter 接口，加载不了换下一个包
            Class<?> factoryClass;
            Class<?> filterClass;
            try {
                factoryClass = Class.forName(pkg + ".NashornScriptEngineFactory");
                filterClass = Class.forName(pkg + ".ClassFilter");
            } catch (ClassNotFoundException | LinkageError ex) {
                // JDK 8 加载不了为 JDK 11 编译的 org.openjdk.nashorn；JDK 15+ 没有 jdk.nashorn
                continue;
            }
            // 2. 用动态代理实现 ClassFilter（接口在运行时才确定），再用工厂创建带过滤器的引擎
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
     *
     * @param script Groovy 脚本，数据转换类型 javaBean 的转换脚本
     * @param data   上一步的数据行
     * @return 转换后的数据行
     */
    public List<JSONObject> transformGroovy(String script, List<JSONObject> data) {
        try {
            // 1. 编译脚本（有缓存）；脚本里没有类时原样返回
            Class<?> clazz = parseGroovyClass(script);
            if (clazz == null) {
                return data;
            }
            // 2. 每次新建实例，脚本类里的字段不会在两次取数之间共享；没有实现处理器接口时原样返回
            Object instance = clazz.getDeclaredConstructor().newInstance();
            if (!(instance instanceof AjGroovyHandler)) {
                log.warn("[transformGroovy][脚本类 {} 没有实现 IGroovyHandler，原样返回数据]", clazz.getName());
                return data;
            }
            // 3. 调用 transform
            return ((AjGroovyHandler) instance).transform(data);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.info("[transformGroovy][执行 Groovy 转换异常]", ex);
            throw exception(AJ_SCRIPT_EXECUTE_ERROR, brief(ex));
        }
    }

    // ========== 前置处理 ==========

    /**
     * 前置处理：查询前用 js、javaBean 脚本改写查询参数。复用数据转换的入口（JS 的 dataTransform(data)、
     * Groovy 的 {@link AjGroovyHandler#transform}），不新增脚本写法：data 只有一行，即查询参数；
     * 返回的第一行作为改写后的全部查询参数，没有返回行时参数不变
     *
     * 参数值只接受 null、字符串、数字、布尔，或由它们组成的数组（用于 in 列表）；对象等复杂值报错，
     * 不把复杂对象带进 SQL 绑定、HTTP 文本替换
     *
     * @param groovy 是否 Groovy（javaBean）脚本，否则为 JS
     * @param script 脚本
     * @param params 查询参数，不会被修改
     * @return 改写后的查询参数
     */
    public Map<String, Object> transformParams(boolean groovy, String script, Map<String, Object> params) {
        // 1. 参数作为唯一的一行交给脚本
        JSONObject input = new JSONObject(true);
        input.putAll(params);
        List<JSONObject> data = new ArrayList<>();
        data.add(input);
        List<JSONObject> rows = groovy ? transformGroovy(script, data) : transformJs(script, data);
        if (rows == null || rows.isEmpty() || rows.get(0) == null) {
            return new LinkedHashMap<>(params);
        }
        // 2. 第一行即改写后的参数，逐个转成简单值
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : rows.get(0).entrySet()) {
            Object value = toParamValue(entry.getValue());
            if (value == INVALID_PARAM_VALUE) {
                throw exception(AJ_SCRIPT_EXECUTE_ERROR, "前置处理返回的参数 " + entry.getKey() + " 只能是字符串、数字、布尔或它们的数组");
            }
            result.put(entry.getKey(), value);
        }
        return result;
    }

    /**
     * 前置处理返回的参数值转成简单值：JS 的 undefined 为 null，JS 数组（Nashorn 以 Map 返回）、Java 数组（含 Groovy 的 int[]
     * 等基本类型数组）、集合转成 List；数组只取一层，元素是数组、对象的不支持
     *
     * @return 简单值或简单值的 List；不支持的值返回 {@link #INVALID_PARAM_VALUE}
     */
    static Object toParamValue(Object value) {
        // 1. 简单值
        Object simpleValue = toSimpleValue(value);
        if (simpleValue != INVALID_PARAM_VALUE) {
            return simpleValue;
        }
        // 2. 数组：元素只能是简单值
        Iterable<?> items = null;
        if (value instanceof Iterable) {
            items = (Iterable<?>) value;
        } else if (ArrayUtil.isArray(value)) {
            items = Arrays.asList(ArrayUtil.wrap(value));
        } else if (value instanceof Map && isJsArray(value)) {
            items = ((Map<?, ?>) value).values();
        }
        if (items == null) {
            return INVALID_PARAM_VALUE;
        }
        List<Object> list = new ArrayList<>();
        for (Object item : items) {
            Object itemValue = toSimpleValue(item);
            if (itemValue == INVALID_PARAM_VALUE) {
                return INVALID_PARAM_VALUE;
            }
            list.add(itemValue);
        }
        return list;
    }

    /**
     * 简单值：null（含 JS 的 undefined）、字符串、数字、布尔；其他返回 {@link #INVALID_PARAM_VALUE}
     */
    private static Object toSimpleValue(Object value) {
        if (value == null || isUndefined(value)) {
            return null;
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof CharSequence) {
            return value.toString();
        }
        return INVALID_PARAM_VALUE;
    }

    /**
     * 是否 Nashorn 的 JS 对象（ScriptObjectMirror，含 JS 数组）；按类名判断，不依赖具体的 Nashorn 包
     */
    private static boolean isScriptObject(Object value) {
        return value instanceof Map && value.getClass().getName().endsWith(".ScriptObjectMirror");
    }

    /**
     * 是否 Nashorn 的 JS 数组（ScriptObjectMirror#isArray）；按反射调用，不依赖具体的 Nashorn 包
     */
    private static boolean isJsArray(Object value) {
        if (!isScriptObject(value)) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(value.getClass().getMethod("isArray").invoke(value));
        } catch (ReflectiveOperationException ex) {
            return false;
        }
    }

    /**
     * 编译 Groovy 脚本，按替换旧接口后的脚本文本缓存编译结果
     *
     * @param script 脚本
     * @return 脚本里的类；脚本里没有类时为 null
     */
    private Class<?> parseGroovyClass(String script) {
        // 1. 替换旧接口后查缓存
        String source = rewriteGroovy(script);
        Class<?> clazz = groovyClassCache.get(source);
        if (clazz != null) {
            return clazz;
        }
        // 2. 编译并放入缓存：每段脚本一个类加载器，缓存淘汰后编译出的类可以被回收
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
     *
     * @param script 脚本，可为 null
     * @return 替换后的脚本
     */
    static String rewriteGroovy(String script) {
        // 1. 单类导入
        String handler = AjGroovyHandler.class.getName();
        Matcher matcher = OLD_GROOVY_IMPORT.matcher(StrUtil.nullToEmpty(script));
        StringBuffer buffer = new StringBuffer(); // JDK 8 的 Matcher#appendReplacement 只接受 StringBuffer
        while (matcher.find()) {
            String alias = matcher.group(1) != null ? matcher.group(1) : " as IGroovyHandler";
            matcher.appendReplacement(buffer, Matcher.quoteReplacement("import " + handler + alias));
        }
        matcher.appendTail(buffer);
        // 2. 星号导入
        String text = OLD_GROOVY_STAR_IMPORT.matcher(buffer.toString())
                .replaceAll(Matcher.quoteReplacement("import " + handler + " as IGroovyHandler"));
        // 3. 其余位置的全限定名
        return OLD_GROOVY_NAME.matcher(text).replaceAll(Matcher.quoteReplacement(handler));
    }

    /**
     * 错误信息：取最内层异常的消息，去掉换行并限长，不带堆栈
     *
     * @param ex 异常
     * @return 错误信息；最内层异常没有消息时为它的类名
     */
    static String brief(Throwable ex) {
        // 1. 找最内层异常：脚本引擎会层层包装，最外层的消息往往只是「执行失败」
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        // 2. 去掉换行并限长，适合放进错误提示
        String message = root.getMessage();
        if (StrUtil.isBlank(message)) {
            message = root.getClass().getSimpleName();
        }
        return StrUtil.maxLength(message.replaceAll("\\s+", " ").trim(), MAX_ERROR_LENGTH);
    }

}
