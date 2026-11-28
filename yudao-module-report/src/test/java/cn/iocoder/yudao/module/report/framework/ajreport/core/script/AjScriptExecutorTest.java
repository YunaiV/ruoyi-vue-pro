package cn.iocoder.yudao.module.report.framework.ajreport.core.script;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_SCRIPT_EXECUTE_ERROR;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjScriptExecutor} 的单元测试：真实执行 Nashorn、Groovy，语义对齐 AJ-Report
 *
 * @author 芋道源码
 */
public class AjScriptExecutorTest {

    private final AjScriptExecutor executor = new AjScriptExecutor();

    private static List<JSONObject> rows(String json) {
        return new ArrayList<>(JSON.parseArray(json, JSONObject.class));
    }

    private static AjScriptExecutor.VerificationParam verificationParam(String sampleItem) {
        AjScriptExecutor.VerificationParam param = new AjScriptExecutor.VerificationParam();
        param.setSetCode("set1");
        param.setParamName("orderNo");
        param.setParamDesc("订单号");
        param.setParamType("String");
        param.setSampleItem(sampleItem);
        param.setRequiredFlag(1);
        param.setValidationRules("rule");
        param.setOrderNum(3);
        return param;
    }

    private static void assertScriptError(Runnable runnable) {
        ServiceException ex = assertThrows(ServiceException.class, runnable::run);
        assertEquals(AJ_SCRIPT_EXECUTE_ERROR.getCode(), ex.getCode());
    }

    // ========== JS 数据转换 ==========

    @Test
    public void testTransformJs_returnInputList() {
        // 准备参数
        List<JSONObject> data = rows("[{\"a\":1},{\"a\":2}]");

        // 调用
        // 同源默认模板：直接返回入参（Java List），原样使用
        List<JSONObject> result = executor.transformJs("function dataTransform(data){\n\treturn data;\n}", data);

        // 断言：返回的就是入参对象本身
        assertSame(data, result);
    }

    @Test
    public void testTransformJs_javaObjectInput() {
        // 准备参数
        // 同源：入参是 Java 的 List<JSONObject>，可以调用 Java 方法、按 Map 读写字段
        String script = "function dataTransform(data){"
                + " for (var i = 0; i < data.size(); i++) { var row = data.get(i); row.put('b', row.get('a') * 10); row.c = 'x' + i; }"
                + " return data; }";

        // 调用
        List<JSONObject> result = executor.transformJs(script, rows("[{\"a\":1},{\"a\":2}]"));

        // 断言：每一行都被脚本改写
        assertEquals(2, result.size());
        assertEquals(20, result.get(1).getIntValue("b"));
        assertEquals("x1", result.get(1).getString("c"));
    }

    @Test
    public void testTransformJs_javaTypeAllowed() {
        // 准备参数
        // 同源：可以访问 Java（Java.type），只禁止黑名单里的类
        String script = "function dataTransform(data){"
                + " var ArrayList = Java.type('java.util.ArrayList'); var JSONObject = Java.type('com.alibaba.fastjson.JSONObject');"
                + " var list = new ArrayList(); var row = new JSONObject(); row.put('n', data.size()); list.add(row); return list; }";

        // 调用
        List<JSONObject> result = executor.transformJs(script, rows("[{\"a\":1},{\"a\":2},{\"a\":3}]"));

        // 断言：脚本通过 Java.type 创建的对象被正确返回
        assertEquals(1, result.size());
        assertEquals(3, result.get(0).getIntValue("n"));
    }

    @Test
    public void testTransformJs_jsArrayReturned() {
        // 准备参数
        // 同源：JS 数组返回给 Java 是 {"0":{...}} 这样的对象，按顺序取各个值作为数据行
        String script = "function dataTransform(data){ var r = []; for (var i = 0; i < data.size(); i++) {"
                + " r.push({name: data.get(i).name, v: i}); } return r; }";

        // 调用
        List<JSONObject> result = executor.transformJs(script, rows("[{\"name\":\"a\"},{\"name\":\"b\"}]"));

        // 断言：JS 数组转成数据行，顺序与取值正确
        assertEquals(2, result.size());
        assertEquals("a", result.get(0).getString("name"));
        assertEquals("b", result.get(1).getString("name"));
        assertEquals(1, result.get(1).getIntValue("v"));
    }

    @Test
    public void testTransformJs_nestedArraysAndObjects_serializedAsJson() {
        // 准备参数：返回 JS 数组，第一行原样返回入参的 Java 行，第二行是带混合嵌套数组、对象的 JS 对象（上游跟进 UP-23）
        List<JSONObject> data = rows("[{\"id\":1,\"keep\":[1,2],\"o\":{\"q\":\"w\"}}]");
        JSONObject first = data.get(0);
        String script = "function dataTransform(data){ return [data[0], {name: 'a', n: 1, f: 1.5, tags: ['x', 'y'],"
                + " items: [{sku: 'p1', qty: 2}, [3, [4]]], meta: {level: 1, path: [1, {z: true}]},"
                + " empty: [], obj: {}, nul: null, und: undefined, holes: [1, null, undefined]}]; }";

        // 调用
        List<JSONObject> result = executor.transformJs(script, data);

        // 断言：原样返回的行仍是入参对象，字段不变
        assertEquals(2, result.size());
        assertSame(first, result.get(0));
        assertEquals(JSON.parseObject("{\"id\":1,\"keep\":[1,2],\"o\":{\"q\":\"w\"}}"),
                JSON.parseObject(JsonUtils.toJsonString(result.get(0))));
        // 断言：行内的 JS 数组、对象逐层转成 JSONArray、JSONObject；普通字段、null 不变，undefined 为 null
        JSONObject row = result.get(1);
        assertEquals(JSONArray.class, row.get("tags").getClass());
        assertEquals("[\"x\",\"y\"]", row.getString("tags"));
        assertEquals(JSONObject.class, row.getJSONObject("meta").getClass());
        assertEquals(JSONArray.class, row.getJSONArray("items").get(1).getClass());
        assertTrue(row.containsKey("nul") && row.get("nul") == null);
        assertTrue(row.containsKey("und") && row.get("und") == null);
        // 断言：接口的 Jackson 序列化（JsonUtils，忽略 null 值的字段）与 fastjson 得到同样的 JSON 数组、对象
        String expected = "{\"name\":\"a\",\"n\":1,\"f\":1.5,\"tags\":[\"x\",\"y\"],"
                + "\"items\":[{\"sku\":\"p1\",\"qty\":2},[3,[4]]],\"meta\":{\"level\":1,\"path\":[1,{\"z\":true}]},"
                + "\"empty\":[],\"obj\":{},\"holes\":[1,null,null]}";
        assertEquals(expected, JsonUtils.toJsonString(row));
        assertEquals(expected, JSON.toJSONString(row));
    }

    @Test
    public void testTransformJs_sparseArrayByLengthAndSlot() {
        // 准备参数：真正的稀疏数组（a[3] 赋值留下 1、2 两个空位，字面量 [, x] 的空位），数组上另加属性 note，末尾显式 undefined、null
        String script = "function dataTransform(data){ var a = [1]; a[3] = 'x'; a.note = 'private';"
                + " var b = [, {k: 1}]; var c = [null, undefined]; c.length = 4;"
                + " return [{a: a, b: b, c: c, n: a.length}]; }";

        // 调用
        JSONObject row = executor.transformJs(script, rows("[]")).get(0);

        // 断言：按 length 逐个下标输出，空位、null、undefined 为 null，顺序不变；附加属性 note 不作为元素
        assertEquals("[1,null,null,\"x\"]", JsonUtils.toJsonString(row.get("a")));
        assertEquals("[null,{\"k\":1}]", JsonUtils.toJsonString(row.get("b")));
        assertEquals("[null,null,null,null]", JsonUtils.toJsonString(row.get("c")));
        assertEquals(4, row.getIntValue("n"));
        assertEquals("[1,null,null,\"x\"]", JSON.toJSONString(row.get("a"), SerializerFeature.WriteMapNullValue));

        // 调用，并断言异常：只设 length、没有元素的稀疏数组，length 超出 Java 的 int 范围（JS 允许到 2^32 - 1），报脚本错误，不截断
        for (String length : new String[]{"2147483648", "4294967295"}) {
            ServiceException ex = assertThrows(ServiceException.class, () -> executor.transformJs("function dataTransform(data){"
                    + " var a = []; a.length = " + length + "; return [{a: a}]; }", rows("[]")));
            assertEquals(AJ_SCRIPT_EXECUTE_ERROR.getCode(), ex.getCode());
            assertTrue(ex.getMessage().contains("数组长度 " + length + " 超出范围"), ex.getMessage());
        }
    }

    @Test
    public void testTransformJs_nestedObjectOwnEnumerableKeysOnly() {
        // 准备参数：嵌套对象以 {inherited} 为原型，自身有 own、值为 undefined 的 und，另有不可枚举的 hidden
        String script = "function dataTransform(data){ var proto = {inherited: 'p'}; var o = Object.create(proto);"
                + " o.own = 2; o.und = undefined; Object.defineProperty(o, 'hidden', {value: 3, enumerable: false});"
                + " return [{o: o, list: [o]}]; }";

        // 调用
        JSONObject row = executor.transformJs(script, rows("[]")).get(0);

        // 断言：只有自身的可枚举属性，原型上的 inherited、不可枚举的 hidden 不混入；undefined 为 null
        JSONObject o = row.getJSONObject("o");
        assertEquals(Arrays.asList("own", "und"), new ArrayList<>(o.keySet()));
        assertEquals(2, o.getIntValue("own"));
        assertNull(o.get("und"));
        assertEquals("[{\"own\":2}]", JsonUtils.toJsonString(row.get("list")));
    }

    @Test
    public void testTransformJs_jsValuesWrittenIntoJavaRows() {
        // 准备参数：直接返回入参（Java List），脚本往 Java 行里写入 JS 数组、对象，另一行不动
        List<JSONObject> data = rows("[{\"id\":1},{\"id\":2,\"keep\":[1,2]}]");
        JSONArray keep = data.get(1).getJSONArray("keep");
        String script = "function dataTransform(data){ data[0].tags = ['x']; data[0].obj = {k: [1, {z: 2}]};"
                + " data[0].s = 'v'; return data; }";

        // 调用
        List<JSONObject> result = executor.transformJs(script, data);

        // 断言：仍是入参列表；写入的 JS 值转成 JSON 数组、对象，字符串与另一行原样保留
        assertSame(data, result);
        assertEquals("[\"x\"]", JsonUtils.toJsonString(result.get(0).get("tags")));
        assertEquals("{\"k\":[1,{\"z\":2}]}", JsonUtils.toJsonString(result.get(0).get("obj")));
        assertEquals("v", result.get(0).getString("s"));
        assertSame(keep, result.get(1).get("keep"));
    }

    @Test
    public void testTransformJs_arrayPushedIntoRowByLengthLoop() {
        // 准备参数：上游 I8Z72F 原帖脚本，按 data.length 遍历入参，给每行的 value 赋一个 push 出来的 JS 数组
        List<JSONObject> data = rows("[{\"create_time\":\"2023-05-05\",\"sum_nums\":25}]");
        String script = "function dataTransform(data){\n"
                + "\tfor(var i = 0;i<data.length;i++){\n"
                + "\t\t//自定义脚本内容\n"
                + "\t\t//var obj = eval(data[i]);\n"
                + "\t\tvar obj = data[i];\n"
                + "\t\tvar arr = [];\n"
                + "\t\tarr.push(1);\n"
                + "\t\tarr.push(2);\n"
                + "\t\tobj.value =  arr;\n"
                + "\n"
                + "\t}\n"
                + "\treturn data;\n"
                + "}";

        // 调用
        List<JSONObject> result = executor.transformJs(script, data);

        // 断言：value 是数组 [1,2]，不是原帖的 {"0":1,"1":2}；其余字段不变
        assertEquals(1, result.size());
        JSONObject row = result.get(0);
        assertEquals(JSONArray.class, row.get("value").getClass());
        assertEquals("[1,2]", JsonUtils.toJsonString(row.get("value")));
        assertEquals(JSON.parseObject("{\"create_time\":\"2023-05-05\",\"sum_nums\":25,\"value\":[1,2]}"),
                JSON.parseObject(JsonUtils.toJsonString(row)));
    }

    @Test
    public void testTransformJs_blackListedClassesDenied() {
        // 调用，并断言异常：黑名单类（含字符串拼接的类名）无法访问
        // 同源 ClassFilter：Runtime、ProcessBuilder 不能访问；脚本文本里的类名也会被去掉
        assertScriptError(() -> executor.transformJs("function dataTransform(data){"
                + " var R = Java.type('java.lang.Run' + 'time'); return data; }", rows("[]")));
        assertScriptError(() -> executor.transformJs("function dataTransform(data){"
                + " var P = Java.type('java.lang.ProcessBuilder'); return data; }", rows("[]")));
        // 断言：脚本文本中的黑名单类名被过滤掉
        assertEquals("var P = Java.type('');", AjScriptExecutor.filter("var P = Java.type('java.lang.ProcessBuilder');"));
    }

    @Test
    public void testTransformJs_freshGlobalEachCall() {
        // 调用：先执行一个定义了全局变量 leaked 的脚本
        executor.transformJs("var leaked = 1; function dataTransform(data){ return data; }", rows("[]"));

        // 上一个脚本的函数、变量不会残留：没有定义 dataTransform 时报错，而不是调用到上一个脚本的函数
        assertScriptError(() -> executor.transformJs("var x = 1;", rows("[]")));
        // 调用：再执行读取 leaked 的脚本
        List<JSONObject> result = executor.transformJs("function dataTransform(data){"
                + " data.get(0).put('t', typeof leaked); return data; }", rows("[{}]"));
        // 断言：上一个脚本的全局变量没有残留
        assertEquals("undefined", result.get(0).getString("t"));
    }

    @Test
    public void testTransformJs_errors() {
        // 调用，并断言异常：脚本抛错、语法错误、返回值无法转成数据行，均报脚本执行错误
        assertScriptError(() -> executor.transformJs("function dataTransform(data){ throw new Error('boom'); }", rows("[]")));
        assertScriptError(() -> executor.transformJs("function dataTransform(data { ", rows("[]")));
        assertScriptError(() -> executor.transformJs("function dataTransform(data){ return 1; }", rows("[]")));
        assertScriptError(() -> executor.transformJs("function dataTransform(data){ return [1, 2]; }", rows("[]")));
    }

    @Test
    public void testTransformJs_processImplDenied() {
        // 同源黑名单的第三个类：ClassFilter 拒绝，脚本文本里的类名也会被去掉
        // 断言：三个黑名单类不暴露给脚本，普通类放行
        assertFalse(AjScriptExecutor.isExposedToScripts("java.lang.ProcessImpl"));
        assertFalse(AjScriptExecutor.isExposedToScripts("java.lang.Runtime"));
        assertFalse(AjScriptExecutor.isExposedToScripts("java.lang.ProcessBuilder"));
        assertTrue(AjScriptExecutor.isExposedToScripts("java.util.ArrayList"));
        // 断言：脚本文本中的类名被过滤掉
        assertEquals("Java.type('')", AjScriptExecutor.filter("Java.type('java.lang.ProcessImpl')"));
        // 调用，并断言异常：访问 ProcessImpl 被拒绝（字符串拼接与直接书写两种写法）
        assertScriptError(() -> executor.transformJs("function dataTransform(data){"
                + " Java.type('java.lang.Process' + 'Impl'); return data; }", rows("[]")));
        assertScriptError(() -> executor.transformJs("function dataTransform(data){"
                + " Java.type('java.lang.ProcessImpl'); return data; }", rows("[]")));
    }

    @Test
    public void testCreateJsEngine_selectedByReflection() {
        // JDK 11+ 且类路径有 nashorn-core 时用独立的 org.openjdk.nashorn；JDK 8 的回退路径见 jdk8-check 的冒烟记录
        // 调用
        javax.script.ScriptEngine engine = AjScriptExecutor.createJsEngine();
        // 断言：使用独立的 org.openjdk.nashorn 引擎
        assertEquals("org.openjdk.nashorn.api.scripting.NashornScriptEngine", engine.getClass().getName());
    }

    // ========== JS 参数校验 ==========

    @Test
    public void testValidateParam_fullParamObject() {
        // 准备参数
        // 同源：入参是参数对象，可以读 sampleItem、paramName 等字段
        String script = "function verification(data){ return data.paramName + ':' + data.sampleItem + ':' + data.setCode"
                + " + ':' + data.requiredFlag + ':' + data.orderNum + ':' + data.paramDesc + ':' + data.paramType; }";

        // 调用，并断言：脚本读到参数对象的各个字段
        assertEquals("orderNo:A1:set1:1:3:订单号:String", executor.validateParam(script, verificationParam("A1")));
    }

    @Test
    public void testValidateParam_scriptCanAssignProperty() {
        // 入参的 setter 是链式的（返回 this）：脚本里给属性赋值仍然生效，同源 DataSetParamDto 的写法
        // 准备参数
        AjScriptExecutor.VerificationParam param = verificationParam("a1");
        // 调用，并断言：脚本修改 sampleItem 后返回新值
        assertEquals("A1", executor.validateParam("function verification(data){ data.sampleItem = data.sampleItem.toUpperCase();"
                + " return data.sampleItem; }", param));
        // 断言：入参对象本身的属性也被修改
        assertEquals("A1", param.getSampleItem());
    }

    @Test
    public void testValidateParam_resultTypes() {
        // 调用，并断言：以下按返回值类型逐类验证
        // 布尔原样返回
        assertEquals(true, executor.validateParam("function verification(data){ return data.sampleItem == 'ok'; }",
                verificationParam("ok")));
        assertEquals(false, executor.validateParam("function verification(data){ return data.sampleItem == 'ok'; }",
                verificationParam("no")));
        // 字符串、数字转成字符串（同源 Jackson convertValue）
        assertEquals("2099-01-01 00:00:00", executor.validateParam(
                "function verification(data){ return \"2099-01-01 00:00:00\"; }", verificationParam("")));
        assertEquals("5", executor.validateParam("function verification(data){ return 5; }", verificationParam("")));
        // 可以访问 Java
        assertEquals("cba", executor.validateParam("function verification(data){"
                + " var SB = Java.type('java.lang.StringBuilder'); return new SB(data.sampleItem).reverse().toString(); }",
                verificationParam("abc")));
        // 没有返回值
        assertNull(executor.validateParam("function verification(data){ }", verificationParam("")));
        assertNull(executor.validateParam("function verification(data){ return null; }", verificationParam("")));
        // 对象：源 Jackson 转字符串失败
        assertScriptError(() -> executor.validateParam("function verification(data){ return {a: 1}; }", verificationParam("")));
        // 没有 verification 函数
        assertScriptError(() -> executor.validateParam("var a = 1;", verificationParam("")));
    }

    // ========== Groovy ==========

    private static final String GROOVY_OLD_PACKAGE = "package com;\n\n"
            + "import com.alibaba.fastjson.JSONObject;\n"
            + "import com.anjiplus.template.gaea.business.modules.datasettransform.service.IGroovyHandler;\n\n"
            + "import java.util.List;\n\n"
            + "public class DemoGroovyHandler implements IGroovyHandler {\n\n"
            + "    @Override\n"
            + "    public List<JSONObject> transform(List<JSONObject> data) {\n"
            + "        for (JSONObject row : data) { row.put(\"g\", row.getIntValue(\"a\") + 1); }\n"
            + "        return data;\n"
            + "    }\n"
            + "}";

    @Test
    public void testTransformGroovy_oldPackageScript() {
        // 同源模板：导入旧接口 com.anjiplus...IGroovyHandler，编译前替换成 AjGroovyHandler
        // 调用
        List<JSONObject> result = executor.transformGroovy(GROOVY_OLD_PACKAGE, rows("[{\"a\":1},{\"a\":5}]"));

        // 断言：旧包名脚本被改写后能编译执行
        assertEquals(2, result.get(0).getIntValue("g"));
        assertEquals(6, result.get(1).getIntValue("g"));
        // 再次执行命中编译缓存
        assertEquals(2, executor.transformGroovy(GROOVY_OLD_PACKAGE, rows("[{\"a\":1}]")).get(0).getIntValue("g"));
    }

    @Test
    public void testTransformGroovy_inProcessJavaAccess() {
        // 同源：在本进程执行，可以使用 Java 类
        // 准备参数
        String script = "import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjGroovyHandler\n"
                + "import com.alibaba.fastjson.JSONObject\n"
                + "class H implements AjGroovyHandler {\n"
                + "  List<JSONObject> transform(List<JSONObject> data) {\n"
                + "    def row = new JSONObject(); row.put('n', data.size()); row.put('p', System.getProperty('java.version') != null)\n"
                + "    [row]\n"
                + "  }\n"
                + "}";

        // 调用
        List<JSONObject> result = executor.transformGroovy(script, rows("[{},{}]"));

        // 断言：脚本在本进程执行，能使用 Java 类
        assertEquals(1, result.size());
        assertEquals(2, result.get(0).getIntValue("n"));
        assertTrue(result.get(0).getBooleanValue("p"));
    }

    @Test
    public void testTransformGroovy_notHandler_returnsDataUnchanged() {
        // 准备参数
        List<JSONObject> data = rows("[{\"a\":1}]");

        // 调用，并断言：脚本不是处理器时原样返回入参
        assertSame(data, executor.transformGroovy("class NotHandler { def x = 1 }", data));
    }

    @Test
    public void testTransformGroovy_errors() {
        // 调用，并断言异常
        // 编译失败
        assertScriptError(() -> executor.transformGroovy("class Broken implements {", rows("[]")));
        // 执行失败
        assertScriptError(() -> executor.transformGroovy("import " + AjGroovyHandler.class.getName() + "\n"
                + "class Boom implements AjGroovyHandler { List transform(List d) { throw new IllegalStateException('boom') } }", rows("[]")));
    }

    @Test
    public void testRewriteGroovy() {
        // 准备参数
        String handler = AjGroovyHandler.class.getName();
        String old = AjScriptExecutor.OLD_GROOVY_HANDLER;
        // 调用，并断言：逐类验证旧接口导入、别名、星号导入、全限定名的改写规则
        // 单类导入：改成别名 IGroovyHandler
        assertEquals("import " + handler + " as IGroovyHandler\nclass A implements IGroovyHandler {}",
                AjScriptExecutor.rewriteGroovy("import " + old + "\nclass A implements IGroovyHandler {}"));
        // 用户自己的别名保留
        assertEquals("import " + handler + " as X;\nclass A implements X {}",
                AjScriptExecutor.rewriteGroovy("import " + old + " as X;\nclass A implements X {}"));
        // 星号导入
        assertEquals("import " + handler + " as IGroovyHandler",
                AjScriptExecutor.rewriteGroovy("import com.anjiplus.template.gaea.business.modules.datasettransform.service.*"));
        // 全限定名
        assertEquals("class A implements " + handler + " {}",
                AjScriptExecutor.rewriteGroovy("class A implements " + old + " {}"));
        // 只是前缀相同的其他类名不改
        assertEquals("import " + old + "X", AjScriptExecutor.rewriteGroovy("import " + old + "X"));
    }

    /**
     * 实现旧接口的处理器：每行写入 tag 字段
     */
    private static String oldHandlerClass(String header, String implementsName, String tag) {
        return header + "\n"
                + "import com.alibaba.fastjson.JSONObject\n"
                + "class Tag" + tag + "Handler implements " + implementsName + " {\n"
                + "  List<JSONObject> transform(List<JSONObject> data) {\n"
                + "    data.each { it.put('tag', '" + tag + "') }\n"
                + "    return data\n"
                + "  }\n"
                + "}";
    }

    @Test
    public void testTransformGroovy_oldInterfaceAlias_compiledAndExecuted() {
        // import ...IGroovyHandler as MyHandler：保留用户的别名，按别名实现接口
        // 准备参数
        String script = oldHandlerClass("import " + AjScriptExecutor.OLD_GROOVY_HANDLER + " as MyHandler", "MyHandler", "alias");

        // 调用
        List<JSONObject> result = executor.transformGroovy(script, rows("[{\"a\":1}]"));

        // 断言：按别名实现的处理器被编译并执行
        assertEquals("alias", result.get(0).getString("tag"));
    }

    @Test
    public void testTransformGroovy_oldPackageStarImport_compiledAndExecuted() {
        // 准备参数
        String script = oldHandlerClass("import com.anjiplus.template.gaea.business.modules.datasettransform.service.*",
                "IGroovyHandler", "star");

        // 调用，并断言：星号导入的处理器被编译并执行
        assertEquals("star", executor.transformGroovy(script, rows("[{\"a\":1}]")).get(0).getString("tag"));
    }

    @Test
    public void testTransformGroovy_oldFullyQualifiedName_compiledAndExecuted() {
        // 不写 import，直接用旧接口的全限定名
        // 准备参数
        String script = oldHandlerClass("", AjScriptExecutor.OLD_GROOVY_HANDLER, "fqn");

        // 调用，并断言：全限定名的处理器被编译并执行
        assertEquals("fqn", executor.transformGroovy(script, rows("[{\"a\":1}]")).get(0).getString("tag"));
    }

    @Test
    public void testTransformGroovy_newInterface_compiledAndExecuted() {
        // 准备参数
        String script = oldHandlerClass("import " + AjGroovyHandler.class.getName(), "AjGroovyHandler", "ajhandler");

        // 调用，并断言：新接口的处理器被编译并执行
        assertEquals("ajhandler", executor.transformGroovy(script, rows("[{\"a\":1}]")).get(0).getString("tag"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testTransformGroovy_cacheHitAndEviction() {
        // 准备参数：通过反射取出脚本编译缓存
        Map<String, Class<?>> cache = (Map<String, Class<?>>) ReflectionTestUtils.getField(executor, "groovyClassCache");
        String first = "class Cached0 { }";
        // 调用：首次执行，编译并放入缓存
        executor.transformGroovy(first, rows("[]"));
        Class<?> firstClass = cache.get(first);
        // 断言：缓存中有该脚本编译出的类
        assertNotNull(firstClass);
        // 同一段脚本命中缓存，不重新编译
        executor.transformGroovy(first, rows("[]"));
        assertSame(firstClass, cache.get(first));

        // 写满之后再多一个：最久未用的被淘汰，缓存不超过上限
        for (int i = 1; i <= AjScriptExecutor.GROOVY_CACHE_SIZE; i++) {
            executor.transformGroovy("class Cached" + i + " { }", rows("[]"));
        }
        assertEquals(AjScriptExecutor.GROOVY_CACHE_SIZE, cache.size());
        assertFalse(cache.containsKey(first));
        // 被淘汰的脚本再次执行会重新编译出新的类
        executor.transformGroovy(first, rows("[]"));
        assertNotSame(firstClass, cache.get(first));
    }

    @Test
    public void testToRows_andBrief() {
        // 调用，并断言：toRows 按键顺序取出各行
        assertEquals(Arrays.asList("a", "b"), Arrays.asList(
                AjScriptExecutor.toRows(JSON.parseObject("{\"0\":{\"k\":\"a\"},\"1\":{\"k\":\"b\"}}")).get(0).getString("k"),
                AjScriptExecutor.toRows(JSON.parseObject("{\"0\":{\"k\":\"a\"},\"1\":{\"k\":\"b\"}}")).get(1).getString("k")));
        // 调用，并断言异常：入参不是 JSON 对象
        assertThrows(IllegalArgumentException.class, () -> AjScriptExecutor.toRows("x"));
        // 调用，并断言：brief 取最内层异常信息并去掉换行，无信息时取异常类名
        assertEquals("inner msg", AjScriptExecutor.brief(new RuntimeException("outer", new IllegalStateException("inner\n msg"))));
        assertEquals("IllegalStateException", AjScriptExecutor.brief(new IllegalStateException()));
    }

    // ========== 前置处理 ==========

    private static Map<String, Object> params(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    @Test
    public void testTransformParams_js() {
        // 准备参数：JS 改写一个参数、新增一个数组参数、删除一个参数；返回的第一行即全部参数
        String script = "function dataTransform(data) {\n"
                + "  var p = data[0];\n"
                + "  p.status = p.status + 'X'; p.ids = [1, '2']; p.removed = undefined;\n"
                + "  return data;\n"
                + "}";
        Map<String, Object> input = params("status", "A", "removed", "r");

        // 调用
        Map<String, Object> result = executor.transformParams(false, script, input);

        // 断言：JS 数组转成 List；undefined 为 null；入参不被修改
        assertEquals("AX", result.get("status"));
        assertEquals(Arrays.asList(1, "2"), result.get("ids"));
        assertNull(result.get("removed"));
        assertEquals("A", input.get("status"));
    }

    @Test
    public void testTransformParams_groovy() {
        // 准备参数：Groovy 处理器，入口同数据转换
        String script = "import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjGroovyHandler\n"
                + "import com.alibaba.fastjson.JSONObject\n"
                + "class P implements AjGroovyHandler {\n"
                + "  List<JSONObject> transform(List<JSONObject> data) { data[0].put('status', data[0].getString('status') + 'G'); data }\n"
                + "}";

        // 调用，并断言
        assertEquals("AG", executor.transformParams(true, script, params("status", "A")).get("status"));
    }

    @Test
    public void testTransformParams_groovyPrimitiveArray() {
        // 准备参数：Groovy 返回基本类型数组 int[]，同 Object[] 作为简单值的数组
        String script = "import cn.iocoder.yudao.module.report.framework.ajreport.core.script.AjGroovyHandler\n"
                + "import com.alibaba.fastjson.JSONObject\n"
                + "class P implements AjGroovyHandler {\n"
                + "  List<JSONObject> transform(List<JSONObject> data) {\n"
                + "    data[0].put('ids', [1, 2] as int[]); data[0].put('names', ['a', 'b'] as String[]); data\n"
                + "  }\n"
                + "}";

        // 调用
        Map<String, Object> result = executor.transformParams(true, script, params());

        // 断言
        assertEquals(Arrays.asList(1, 2), result.get("ids"));
        assertEquals(Arrays.asList("a", "b"), result.get("names"));
    }

    @Test
    public void testToParamValue_arrays() {
        // 调用，并断言：基本类型数组、Object[] 转成 List
        assertEquals(Arrays.asList(1L, 2L), AjScriptExecutor.toParamValue(new long[]{1L, 2L}));
        assertEquals(Arrays.asList(true, false), AjScriptExecutor.toParamValue(new boolean[]{true, false}));
        assertEquals(Arrays.asList("a", null), AjScriptExecutor.toParamValue(new Object[]{"a", null}));
        // 调用，并断言：嵌套数组（含基本类型数组的数组）、对象数组不是简单值的数组
        assertFalse(AjScriptExecutor.toParamValue(new int[][]{{1}}) instanceof List);
        assertFalse(AjScriptExecutor.toParamValue(new Object[]{new int[]{1}}) instanceof List);
        assertFalse(AjScriptExecutor.toParamValue(Collections.singletonList(Collections.singletonList(1))) instanceof List);
        assertFalse(AjScriptExecutor.toParamValue(new Object[]{new Object()}) instanceof List);
    }

    @Test
    public void testTransformParams_emptyResultKeepsParams() {
        // 调用，并断言：没有返回行时参数不变
        Map<String, Object> result = executor.transformParams(false, "function dataTransform(data) { return []; }",
                params("status", "A"));
        assertEquals(Collections.singletonMap("status", "A"), result);
    }

    @Test
    public void testTransformParams_complexValueRejected() {
        // 调用，并断言异常：对象、嵌套数组不是简单值
        ServiceException ex = assertThrows(ServiceException.class, () -> executor.transformParams(false,
                "function dataTransform(data) { data[0].o = {a: 1}; return data; }", params()));
        assertEquals(AJ_SCRIPT_EXECUTE_ERROR.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("o"));
        assertThrows(ServiceException.class, () -> executor.transformParams(false,
                "function dataTransform(data) { data[0].o = [[1]]; return data; }", params()));
    }

}
