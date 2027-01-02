package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.json.databind.NumberSerializer;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenSceneEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenVOTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.google.common.collect.ImmutableSet;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext.HierarchyMode;
import org.springframework.test.context.TestContextManager;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CodegenEngine} 的集合（多选 checkbox）字段测试
 *
 * 集合字段使用 JSON 数组存储：javaType 保留元素类型，生成 List&lt;T&gt;，通过 MyBatis Plus 的 JSON 类型处理器转换。包括：
 * 1. 后端、前端：断言生成的代码
 * 2. 运行时：将真实生成的 DO、Mapper、VO 代码动态编译，基于 H2 + MyBatis Plus 验证 JSON 数组的保存、读取、更新、查询，
 * 以及基于真实 Excel 文件的导入、导出
 * 3. 运行时：将真实生成的 DO、Mapper、VO、Service 及其 ServiceImplTest 动态编译，基于 BaseDbUnitTest 的 H2 执行生成的单测方法
 *
 * @author 芋道源码
 */
public class CodegenEngineCollectionTest extends CodegenEngineAbstractTest {

    private static final String JAVA_SOURCE_ROOT = "/src/main/java/";

    private static final String JUNIT_RUNNER_CLASS = "cn.iocoder.yudao.codegen.runtime.GeneratedTestRunner";

    /**
     * 执行生成单测的 JUnit 运行器
     *
     * 当前模块仅在测试运行期依赖 junit-jupiter-engine（junit-jupiter 的 runtime 依赖），所以与生成代码一起动态编译：
     * 直接使用 JupiterTestEngine 发现、执行测试类，返回每个用例「方法名 状态」，失败时附带异常堆栈。
     * 源码放在测试资源中，通过反射兼容各版本的 JUnit Platform。
     */
    private static final String JUNIT_RUNNER_SOURCE = ResourceUtil.readUtf8Str("codegen/runtime/GeneratedTestRunner.java.txt");

    /**
     * 超过 JavaScript 安全整数范围的 Long，序列化为字符串
     */
    private static final long BIG_LONG = 9007199254740993L;

    @TempDir
    Path tempDir;

    @Test
    public void testExecute_backend_vo() {
        // 准备参数
        CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = buildCollectionColumns(getColumnList("student"));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        assertNoUnresolvedReference(result);
        exportResult(result, "backend_vo");
        // 断言：DO 开启 autoResultMap，集合字段使用 JacksonTypeHandler + List<T>
        String doContent = findFile(result, "/InfraStudentDO.java");
        assertTrue(doContent.contains("import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;"));
        assertTrue(doContent.contains("@TableName(value = \"infra_student\", autoResultMap = true)"));
        assertTrue(doContent.contains("@TableField(typeHandler = JacksonTypeHandler.class)\n    private List<String> tags;"));
        assertTrue(doContent.contains("private List<Integer> levels;"));
        assertTrue(doContent.contains("private List<Long> refIds;"));
        assertTrue(doContent.contains("private List<Long> scores;"));
        assertTrue(doContent.contains("private Integer sex;"));
        assertDOLombokAnnotations(doContent, "InfraStudentDO");
        // 断言：SaveReqVO 必填集合使用 @NotEmpty；仅展示的集合字段不在表单中
        String saveReqVO = findFile(result, "/InfraStudentSaveReqVO.java");
        assertTrue(saveReqVO.contains("@NotEmpty(message = \"标签不能为空\")\n    private List<String> tags;"));
        assertFalse(saveReqVO.contains("等级不能为空"));
        assertFalse(saveReqVO.contains("scores"));
        // 断言：RespVO 的 Excel 转换器：设置字典使用 MultiDictConvert；未设置字典使用 JsonConvert（仅导出）
        String respVO = findFile(result, "/InfraStudentRespVO.java");
        assertTrue(respVO.contains("@ExcelProperty(value = \"标签\", converter = MultiDictConvert.class)\n"
                + "    @DictFormat(\"system_user_sex\")"));
        assertTrue(respVO.contains("@ExcelProperty(value = \"分数\", converter = JsonConvert.class)\n"
                + "    private List<Long> scores;"));
        // 断言：PageReqVO 的筛选值为单个元素
        String pageReqVO = findFile(result, "/InfraStudentPageReqVO.java");
        assertTrue(pageReqVO.contains("private String tags;"));
        assertTrue(pageReqVO.contains("private Long refIds;"));
        // 断言：Mapper 的查询条件：= 为包含该元素；!= 为空或不包含该元素
        String mapper = findFile(result, "/InfraStudentMapper.java");
        assertTrue(mapper.contains(
                "                .and(ObjectUtil.isNotEmpty(reqVO.getTags()), jsonArrayContains(InfraStudentDO::getTags, reqVO.getTags()))\n"
                + "                .and(ObjectUtil.isNotEmpty(reqVO.getLevels()), jsonArrayContains(InfraStudentDO::getLevels, reqVO.getLevels()))\n"
                + "                .and(ObjectUtil.isNotEmpty(reqVO.getRefIds()), w -> w.isNull(InfraStudentDO::getRefIds)\n"
                + "                        .or().not(jsonArrayContains(InfraStudentDO::getRefIds, reqVO.getRefIds())))\n"
                + "                .orderByDesc(InfraStudentDO::getId));"), mapper);
        assertTrue(mapper.contains("    static Consumer<LambdaQueryWrapper<InfraStudentDO>> jsonArrayContains("
                + "SFunction<InfraStudentDO, ?> column, Object value) {"));
        assertTrue(mapper.contains(".likeIfPresent(InfraStudentDO::getName, reqVO.getName())"));
        // 断言：H2 建表使用 varchar
        String h2 = findFile(result, "sql/h2.sql");
        assertTrue(h2.contains("\"tags\" varchar NOT NULL,"));
        assertTrue(h2.contains("\"ref_ids\" varchar,"));
    }

    @Test
    public void testExecute_backend_pageTimeRange() {
        // 准备参数：样例含单日期（birthday）、时间范围（createTime），再补充一个时间范围、一个数值范围
        CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = new ArrayList<>(getColumnList("student"));
        columns.add(buildScalarColumn("audit_time", "auditTime", "LocalDateTime", "datetime", "审核时间")
                .setListOperation(true).setListOperationCondition("BETWEEN"));
        columns.add(buildScalarColumn("score", "score", "Integer", "input", "分数")
                .setListOperation(true).setListOperationCondition("BETWEEN"));

        // 调用：包含两个时间范围
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言：仅时间范围校验起止两项，可选范围允许不传，校验注解只导入一次
        String pageReqVO = findFile(result, "/InfraStudentPageReqVO.java");
        assertTrue(pageReqVO.contains("private LocalDateTime[] createTime;"), pageReqVO);
        assertTrue(pageReqVO.contains("private LocalDateTime[] auditTime;"), pageReqVO);
        assertTrue(pageReqVO.contains("@Size(min = 2, max = 2, message = \"创建时间范围格式不正确\")"), pageReqVO);
        assertTrue(pageReqVO.contains("@Size(min = 2, max = 2, message = \"审核时间范围格式不正确\")"), pageReqVO);
        assertEquals(2, StrUtil.count(pageReqVO, "@Size("), pageReqVO);
        assertEquals(2, StrUtil.count(pageReqVO, "@DateTimeFormat("), pageReqVO);
        assertEquals(1, StrUtil.count(pageReqVO, "import jakarta.validation.constraints."), pageReqVO);
        assertFalse(pageReqVO.contains("@NotNull"), pageReqVO);

        // 调用：时间范围不参与查询，只剩单日期、数值范围
        columns.stream().filter(column -> StrUtil.equalsAny(column.getJavaField(), "createTime", "auditTime"))
                .forEach(column -> column.setListOperation(false));
        result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言：单日期、数值范围正常生成，不带时间范围的注解和导入
        pageReqVO = findFile(result, "/InfraStudentPageReqVO.java");
        assertTrue(pageReqVO.contains("import java.time.LocalDateTime;"), pageReqVO);
        assertTrue(pageReqVO.contains("private LocalDateTime birthday;"), pageReqVO);
        assertTrue(pageReqVO.contains("private Integer[] score;"), pageReqVO);
        assertFalse(pageReqVO.contains("LocalDateTime[]"), pageReqVO);
        assertFalse(pageReqVO.contains("@Size"), pageReqVO);
        assertFalse(pageReqVO.contains("import jakarta.validation.constraints."), pageReqVO);
        assertFalse(pageReqVO.contains("DateTimeFormat"), pageReqVO);
    }

    @Test
    public void testExecute_backend_do() {
        // 准备参数：DO 模式
        codegenProperties.setVoType(CodegenVOTypeEnum.DO.getType());
        codegenEngine.initGlobalBindingMap();
        CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = buildCollectionColumns(getColumnList("student"));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        assertNoUnresolvedReference(result);
        exportResult(result, "backend_do");
        // 断言：DO 同时承担 VO 的 Excel 注解
        String doContent = findFile(result, "/InfraStudentDO.java");
        assertTrue(doContent.contains("@ExcelProperty(value = \"标签\", converter = MultiDictConvert.class)\n"
                + "    @DictFormat(\"system_user_sex\") // TODO 代码优化：建议设置到对应的 DictTypeConstants 枚举类中\n"
                + "    @TableField(typeHandler = JacksonTypeHandler.class)\n"
                + "    private List<String> tags;"));
        assertTrue(doContent.contains("@ExcelProperty(value = \"分数\", converter = JsonConvert.class)\n"
                + "    @TableField(typeHandler = JacksonTypeHandler.class)\n"
                + "    private List<Long> scores;"));
        assertDOLombokAnnotations(doContent, "InfraStudentDO");
        // 断言：ServiceImpl 直接使用 DO 新增、修改，clean() 语句完整
        String serviceImpl = findFile(result, "/InfraStudentServiceImpl.java");
        assertTrue(serviceImpl.contains("        student.clean(); // 清理掉创建、更新时间等相关属性值\n"
                + "        studentMapper.insert(student);"), serviceImpl);
        assertTrue(serviceImpl.contains("        student.clean(); // 清理掉创建、更新时间等相关属性值\n"
                + "        studentMapper.updateById(student);"), serviceImpl);
        // 断言：ServiceImplTest 使用 DO 作为新增、修改的入参，且 Resource 只导入一次
        String serviceTest = findFile(result, "/InfraStudentServiceImplTest.java");
        assertTrue(serviceTest.contains("InfraStudentDO createReqVO = randomPojo(InfraStudentDO.class).setId(null);"), serviceTest);
        assertTrue(serviceTest.contains("InfraStudentDO updateReqVO = randomPojo(InfraStudentDO.class, o -> {"), serviceTest);
        assertTrue(serviceTest.contains("InfraStudentDO updateReqVO = randomPojo(InfraStudentDO.class);"), serviceTest);
        assertFalse(serviceTest.contains("SaveReqVO"), serviceTest);
        // 断言：ServiceImplTest 新增成功用例排除自动填充的时间，避免受数据库的时间精度影响
        assertTrue(serviceTest.contains("        assertPojoEquals(createReqVO, student, \"id\", \"createTime\", \"updateTime\");\n"), serviceTest);
        // 断言：ServiceImplTest 更新成功用例只排除被 clean() 清空的审计字段，并校验创建信息保持不变
        assertTrue(serviceTest.contains("        studentService.updateStudent(updateReqVO);\n"
                + "        // 断言：业务字段已更新（DO 模式下 Service 会 clean() 清空请求中的审计字段，由数据库维护）\n"
                + "        InfraStudentDO student = studentMapper.selectById(updateReqVO.getId());\n"
                + "        assertPojoEquals(updateReqVO, student, \"creator\", \"createTime\", \"updater\", \"updateTime\");\n"
                + "        // 断言：创建信息保持不变\n"
                + "        assertEquals(dbStudent.getCreator(), student.getCreator());\n"
                + "        assertEquals(dbStudent.getCreateTime(), student.getCreateTime());\n"
                + "    }"), serviceTest);
        assertFalse(serviceTest.contains("assertPojoEquals(updateReqVO, student);"), serviceTest);
        assertEquals(1, StrUtil.count(serviceTest, "import jakarta.annotation.Resource;"));
    }

    @ParameterizedTest
    @EnumSource(CodegenVOTypeEnum.class)
    public void testExecute_backend_tree_app(CodegenVOTypeEnum voType) {
        // 准备参数：用户 APP 场景的树表
        codegenProperties.setVoType(voType.getType());
        codegenEngine.initGlobalBindingMap();
        CodegenTableDO table = getTable("category").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType())
                .setScene(CodegenSceneEnum.APP.getScene());
        List<CodegenColumnDO> columns = getColumnList("category");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        assertNoUnresolvedReference(result);
        // 断言：导出使用绑定的 respVOClass（VO 模式带 App 前缀；DO 模式直接使用 DO）
        String respVOClass = voType == CodegenVOTypeEnum.VO ? "AppInfraCategoryRespVO" : "InfraCategoryDO";
        String controller = findFile(result, "/AppInfraCategoryController.java");
        assertTrue(controller.contains("ExcelUtils.write(response, \"分类.xls\", \"数据\", " + respVOClass + ".class,\n"
                + "                        BeanUtils.toBean(list, " + respVOClass + ".class));"), controller);
        assertFalse(controller.contains(" InfraCategoryRespVO.class"), controller);
        // 断言：树表 ServiceImpl 使用带前缀的真实 DO 类名
        String serviceImpl = findFile(result, "/InfraCategoryServiceImpl.java");
        assertTrue(serviceImpl.contains("InfraCategoryDO.PARENT_ID_ROOT.equals(parentId)"), serviceImpl);
        assertTrue(serviceImpl.contains("InfraCategoryDO parentCategory = categoryMapper.selectById(parentId);"), serviceImpl);
        assertFalse(serviceImpl.matches("(?s).*[^a-zA-Z]CategoryDO.*"), serviceImpl);
        // 断言：树表 ServiceImplTest 的新增、修改使用根节点作为父节点
        String serviceTest = findFile(result, "/InfraCategoryServiceImplTest.java");
        assertTrue(serviceTest.contains("createReqVO.setParentId(InfraCategoryDO.PARENT_ID_ROOT); // 父节点使用根节点"), serviceTest);
        assertTrue(serviceTest.contains("o.setParentId(InfraCategoryDO.PARENT_ID_ROOT); // 父节点使用根节点"), serviceTest);
    }

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = {"ONE", "TREE"})
    public void testExecute_backend_serviceTestLayout(CodegenTemplateTypeEnum templateType) {
        // 准备参数：作者使用代码生成器的配置
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        String tableName = tree ? "category" : "student";
        String name = tree ? "Category" : "Student";
        String var = tree ? "category" : "student";
        CodegenTableDO table = getTable(tableName).setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(templateType.getType()).setAuthor("测试作者");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList(tableName), null, null);
        assertNoUnresolvedReference(result);
        // 断言：作者沿用生成器配置
        String serviceTest = findFile(result, "/Infra" + name + "ServiceImplTest.java");
        assertTrue(serviceTest.contains(" * @author 测试作者\n"), serviceTest);
        // 断言：更新成功用例，准备 → 调用 → 断言，准备段内不空行
        assertTrue(serviceTest.contains("        // mock 数据\n"
                + "        Infra" + name + "DO db" + name + " = randomPojo(Infra" + name + "DO.class);\n"
                + "        " + var + "Mapper.insert(db" + name + ");\n"
                + "        // 准备参数\n"), serviceTest);
        assertTrue(serviceTest.contains("        // 调用\n"
                + "        " + var + "Service.update" + name + "(updateReqVO);\n"
                + "        // 断言\n"
                + "        Infra" + name + "DO " + var + " = " + var + "Mapper.selectById(updateReqVO.getId());\n"
                + "        assertPojoEquals(updateReqVO, " + var + ");\n"
                + "    }"), serviceTest);
        // 断言：删除成功用例回查记录已不存在
        assertTrue(serviceTest.contains("        Long id = db" + name + ".getId();\n"
                + "\n"
                + "        // 调用\n"
                + "        " + var + "Service.delete" + name + "(id);\n"
                + "        // 断言\n"
                + "        assertNull(" + var + "Mapper.selectById(id));\n"
                + "    }"), serviceTest);
        // 断言：异常用例准备结束后空一行，用全角逗号的「调用，并断言异常」
        assertTrue(serviceTest.contains("        Long id = randomLongId();\n"
                + "\n"
                + "        // 调用，并断言异常\n"
                + "        assertServiceException(() -> " + var + "Service.delete" + name + "(id), "
                + name.toUpperCase() + "_NOT_EXISTS);\n"), serviceTest);
        assertEquals(2, StrUtil.count(serviceTest, "// 调用，并断言异常\n"), serviceTest);
        for (String legacy : new String[]{"// 调用, 并断言异常", "@Sql", "校验是否更新正确", "校验数据不存在了",
                "获取最新的", "等会查询到", "// 测试 "}) {
            assertFalse(serviceTest.contains(legacy), "不再生成：" + legacy);
        }
        // 断言：方法体缩进统一为 4 的倍数（类注释的「 *」除外）
        assertFalse(Pattern.compile("(?m)^(?: {4})* {1,3}[^ *]").matcher(serviceTest).find(), serviceTest);
        // 断言：全部用例生成即可运行，没有 @Disabled、TODO，以及待手填的 null 查询值
        assertEquals(6, StrUtil.count(serviceTest, "    @Test\n    public void test"), serviceTest);
        assertEquals(6, StrUtil.count(serviceTest, "    public void test"), serviceTest);
        for (String placeholder : new String[]{"@Disabled", "import org.junit.jupiter.api.Disabled;", "TODO",
                "cloneIgnoreId", "buildBetweenTime", "不匹配", "reqVO.set"}) {
            assertFalse(serviceTest.contains(placeholder), "不再生成：" + placeholder);
        }
        assertFalse(Pattern.compile("\\.set(?!Id\\()\\w+\\(null\\)").matcher(serviceTest).find(), serviceTest);
        // 断言：查询用例插入一条记录，不设置查询条件，单表按分页、树表按列表，用主键断言唯一命中的记录
        if (tree) {
            assertFalse(serviceTest.contains("testGetCategoryPage"), serviceTest);
            // 样例的列表查询条件含模糊（name）
            String listReqVO = findFile(result, "/InfraCategoryListReqVO.java");
            assertTrue(listReqVO.contains("private String name;"), listReqVO);
            assertTrue(serviceTest.contains("    @Test\n"
                    + "    public void testGetCategoryList() {\n"
                    + "        // mock 数据\n"
                    + "        InfraCategoryDO dbCategory = randomPojo(InfraCategoryDO.class,\n"
                    + "                o -> o.setParentId(InfraCategoryDO.PARENT_ID_ROOT)); // 父节点使用根节点\n"
                    + "        categoryMapper.insert(dbCategory);\n"
                    + "        // 准备参数（不设置查询条件）\n"
                    + "        InfraCategoryListReqVO reqVO = new InfraCategoryListReqVO();\n"
                    + "\n"
                    + "        // 调用\n"
                    + "        List<InfraCategoryDO> list = categoryService.getCategoryList(reqVO);\n"
                    + "        // 断言\n"
                    + "        assertEquals(1, list.size());\n"
                    + "        assertEquals(dbCategory.getId(), list.get(0).getId());\n"
                    + "    }\n"), serviceTest);
            assertTrue(serviceTest.contains("        createReqVO.setParentId(InfraCategoryDO.PARENT_ID_ROOT); // 父节点使用根节点\n"
                    + "\n"
                    + "        // 调用\n"), serviceTest);
        } else {
            assertFalse(serviceTest.contains("testGetStudentList"), serviceTest);
            // 样例的分页查询条件含模糊（name）、日期（birthday）、时间区间（createTime）
            String pageReqVO = findFile(result, "/InfraStudentPageReqVO.java");
            assertTrue(pageReqVO.contains("private String name;"), pageReqVO);
            assertTrue(pageReqVO.contains("private LocalDateTime birthday;"), pageReqVO);
            assertTrue(pageReqVO.contains("private LocalDateTime[] createTime;"), pageReqVO);
            assertTrue(serviceTest.contains("    @Test\n"
                    + "    public void testGetStudentPage() {\n"
                    + "        // mock 数据\n"
                    + "        InfraStudentDO dbStudent = randomPojo(InfraStudentDO.class);\n"
                    + "        studentMapper.insert(dbStudent);\n"
                    + "        // 准备参数（不设置查询条件）\n"
                    + "        InfraStudentPageReqVO reqVO = new InfraStudentPageReqVO();\n"
                    + "\n"
                    + "        // 调用\n"
                    + "        PageResult<InfraStudentDO> pageResult = studentService.getStudentPage(reqVO);\n"
                    + "        // 断言\n"
                    + "        assertEquals(1, pageResult.getTotal());\n"
                    + "        assertEquals(1, pageResult.getList().size());\n"
                    + "        assertEquals(dbStudent.getId(), pageResult.getList().get(0).getId());\n"
                    + "    }\n"), serviceTest);
        }
    }

    @Test
    public void testExecute_backend_importEnable() {
        // 准备参数
        codegenProperties.setImportEnable(true);
        codegenEngine.initGlobalBindingMap();
        CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = buildCollectionColumns(getColumnList("student"));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        assertNoUnresolvedReference(result);
        exportResult(result, "backend_import");
        // 断言：设置字典的集合字段，使用 MultiDictConvert 双向转换
        String importVO = findFile(result, "/InfraStudentImportExcelVO.java");
        assertTrue(importVO.contains("import cn.iocoder.yudao.framework.excel.core.convert.MultiDictConvert;"));
        assertTrue(importVO.contains("@ExcelProperty(value = \"标签\", converter = MultiDictConvert.class)"));
        assertTrue(importVO.contains("private List<String> tags;"));
        assertTrue(importVO.contains("private List<Long> refIds;"));
        assertFalse(importVO.contains("scores"));
    }

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = {"MASTER_NORMAL", "MASTER_ERP", "MASTER_INNER"})
    public void testExecute_backend_subTable(CodegenTemplateTypeEnum templateType) {
        // 调用：主表无集合字段，子表有集合字段
        Map<String, String> result = generateSubTable(CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_GENERAL, templateType);
        // 断言：主表、子表分别判断 autoResultMap
        String studentDO = findFile(result, "/InfraStudentDO.java");
        assertTrue(studentDO.contains("@TableName(\"infra_student\")"));
        assertFalse(studentDO.contains("JacksonTypeHandler"));
        String contactDO = findFile(result, "/InfraStudentContactDO.java");
        assertTrue(contactDO.contains("@TableName(value = \"infra_student_contact\", autoResultMap = true)"));
        assertTrue(contactDO.contains("@TableField(typeHandler = JacksonTypeHandler.class)\n    private List<String> tags;"));
        assertTrue(contactDO.contains("@TableField(typeHandler = JacksonTypeHandler.class)\n    private List<Long> refIds;"));
        String teacherDO = findFile(result, "/InfraStudentTeacherDO.java");
        assertTrue(teacherDO.contains("@TableName(value = \"infra_student_teacher\", autoResultMap = true)"));
        assertTrue(teacherDO.contains("@TableField(typeHandler = JacksonTypeHandler.class)\n    private List<Integer> levels;"));
        // 断言：主表、子表的 DO 都不显式声明 callSuper
        assertDOLombokAnnotations(studentDO, "InfraStudentDO");
        assertDOLombokAnnotations(contactDO, "InfraStudentContactDO");
        assertDOLombokAnnotations(teacherDO, "InfraStudentTeacherDO");
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {"VUE3_VBEN2_ANTD_SCHEMA"}, mode = EnumSource.Mode.EXCLUDE)
    public void testExecute_frontend_one(CodegenFrontTypeEnum frontType) {
        // 准备参数
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = buildCollectionColumns(getColumnList("student"));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        assertNoUnresolvedReference(result);
        exportResult(result, "one_" + frontType.name());
        // 断言：回显时 null 归一化为空数组；Long 集合使用字符串，避免精度丢失
        switch (frontType) {
            case VUE2_ELEMENT_UI: {
                String form = findFile(result, "/StudentForm.vue");
                assertTrue(form.contains("res.data.tags = res.data.tags || [];"));
                break;
            }
            case VUE3_ELEMENT_PLUS: {
                String api = findFile(result, "/index.ts");
                assertTrue(api.contains(": string[] // 标签"));
                assertTrue(api.contains(": number[] // 等级"));
                assertTrue(api.contains(": (number | string)[] // 关联编号"));
                String form = findFile(result, "/demo/modules/form.vue");
                // 注意：tags 是最后一个必填规则，末尾逗号会被 prettyCode 去除
                assertTrue(form.contains("tags: [{ required: true, type: 'array', message: '标签不能为空', trigger: 'change' }]"));
                assertTrue(form.contains("formData.value.tags = formData.value.tags ?? []"));
                assertTrue(form.contains("formData.value.refIds = (formData.value.refIds ?? []).map(String)"));
                assertTrue(form.contains("getStringDictOptions(DICT_TYPE.SYSTEM_USER_SEX)"));
                assertFalse(form.contains("getStrDictOptions"));
                String index = findFile(result, "/demo/index.vue");
                assertTrue(index.contains("getStringDictOptions(DICT_TYPE.SYSTEM_USER_SEX)"));
                assertFalse(index.contains("getStrDictOptions"));
                break;
            }
            case VUE3_VBEN5_ANTD_SCHEMA:
            case VUE3_VBEN5_ANTDV_NEXT_SCHEMA:
            case VUE3_VBEN5_EP_SCHEMA: {
                String data = findFile(result, "/data.ts");
                assertTrue(data.contains("defaultValue: [],"));
                assertTrue(data.contains("getDictLabel(DICT_TYPE.SYSTEM_USER_SEX, value)"));
                // 固定类型的字典选项使用具名入口，未使用的入口不导入
                assertTrue(data.contains("getStringDictOptions(DICT_TYPE.SYSTEM_USER_SEX)"));
                assertFalse(data.contains("getDictOptions("));
                assertTrue(data.contains("from '@vben/hooks';"));
                Arrays.stream(data.split("\n")).filter(line -> line.contains("from '@vben/hooks'")).forEach(line -> {
                    for (String dictMethod : new String[]{"getBoolDictOptions", "getIntDictOptions", "getStringDictOptions"}) {
                        if (line.contains(dictMethod)) {
                            assertTrue(StrUtil.count(data, dictMethod) > 1, "未使用的导入：" + dictMethod);
                        }
                    }
                });
                String form = findFile(result, "/modules/form.vue");
                assertTrue(form.contains("tags ??= []"));
                assertTrue(form.contains("formData.value.refIds = (formData.value.refIds ?? []).map(String);"));
                break;
            }
            case VUE3_VBEN5_ANTD_GENERAL:
            case VUE3_VBEN5_ANTDV_NEXT_GENERAL:
            case VUE3_VBEN5_EP_GENERAL: {
                String form = findFile(result, "/modules/form.vue");
                assertTrue(form.contains("type: 'array'"));
                assertTrue(form.contains("formData.value.tags ??= [];"));
                assertTrue(form.contains("formData.value.refIds = (formData.value.refIds ?? []).map(String);"));
                String index = findFile(result, "/demo/index.vue");
                assertTrue(index.contains("v-for=\"item in row.tags || []\""));
                break;
            }
            case VUE3_ADMIN_UNIAPP_WOT: {
                String form = findFile(result, "/form/index.vue");
                assertTrue(form.contains("<wd-checkbox-group v-model=\"formData.tags\">"));
                assertTrue(form.contains("  tags: [],"));
                assertTrue(form.contains("formData.value.tags ??= []"));
                assertTrue(form.contains("formData.value.refIds = (formData.value.refIds ?? []).map(String)"));
                String detail = findFile(result, "/detail/index.vue");
                assertTrue(detail.contains(":value=\"detailData?.scores?.join('、')\""));
                break;
            }
            default:
                fail("未覆盖的前端类型：" + frontType);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {"VUE3_VBEN2_ANTD_SCHEMA"}, mode = EnumSource.Mode.EXCLUDE)
    public void testExecute_frontend_masterNormal(CodegenFrontTypeEnum frontType) {
        // 调用
        Map<String, String> result = generateSubTable(frontType, CodegenTemplateTypeEnum.MASTER_NORMAL);
        exportResult(result, "master_normal_" + frontType.name());
        // 断言：子表数据回显时，null 归一化为空数组；Long 集合转换为字符串
        switch (frontType) {
            case VUE2_ELEMENT_UI: {
                String contactForm = findFile(result, "/components/StudentContactForm.vue");
                assertTrue(contactForm.contains("row.tags = row.tags || [];"));
                break;
            }
            case VUE3_ELEMENT_PLUS: {
                String contactForm = findFile(result, "/modules/student-contact-form.vue");
                assertTrue(contactForm.contains("row.tags = row.tags ?? []"));
                assertTrue(contactForm.contains("row.refIds = (row.refIds ?? []).map(String)"));
                assertTrue(contactForm.contains("getStringDictOptions(DICT_TYPE.SYSTEM_USER_SEX)"));
                assertFalse(contactForm.contains("getStrDictOptions"));
                String teacherForm = findFile(result, "/modules/student-teacher-form.vue");
                assertTrue(teacherForm.contains("formData.value.levels = formData.value.levels ?? []"));
                break;
            }
            case VUE3_VBEN5_ANTD_GENERAL:
            case VUE3_VBEN5_ANTDV_NEXT_GENERAL:
            case VUE3_VBEN5_EP_GENERAL:
            case VUE3_VBEN5_ANTD_SCHEMA:
            case VUE3_VBEN5_ANTDV_NEXT_SCHEMA:
            case VUE3_VBEN5_EP_SCHEMA: {
                String contactForm = findFile(result, "/student-contact-form.vue");
                assertTrue(contactForm.contains("row.tags ??= [];"));
                assertTrue(contactForm.contains("row.refIds = (row.refIds ?? []).map(String);"));
                String teacherForm = findFile(result, "/student-teacher-form.vue");
                assertTrue(teacherForm.contains("levels ??= [];"));
                break;
            }
            case VUE3_ADMIN_UNIAPP_WOT: {
                String form = findFile(result, "/demo/form/index.vue");
                assertTrue(form.contains("<wd-checkbox-group v-model=\"item.tags\">"));
                assertTrue(form.contains("item.tags ??= []"));
                assertTrue(form.contains("item.refIds = (item.refIds ?? []).map(String)"));
                assertTrue(form.contains("(Array.isArray(value) && value.length === 0)"));
                String detail = findFile(result, "/demo/detail/index.vue");
                assertTrue(detail.contains("标签：<dict-tag :type=\"DICT_TYPE.SYSTEM_USER_SEX\" :value=\"item.tags\" />"));
                break;
            }
            default:
                fail("未覆盖的前端类型：" + frontType);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {"VUE3_VBEN2_ANTD_SCHEMA"}, mode = EnumSource.Mode.EXCLUDE)
    public void testExecute_frontend_masterErpAndInner(CodegenFrontTypeEnum frontType) {
        // 调用：ERP 模式，子表独立表单
        Map<String, String> erpResult = generateSubTable(frontType, CodegenTemplateTypeEnum.MASTER_ERP);
        exportResult(erpResult, "master_erp_" + frontType.name());
        // 断言
        if (frontType == CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT) {
            String contactForm = findFile(erpResult, "/student-contact/form/index.vue");
            assertTrue(contactForm.contains("<wd-checkbox-group v-model=\"formData.tags\">"));
            assertTrue(contactForm.contains("formData.value.tags ??= []"));
        } else if (frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS) {
            String contactForm = findFile(erpResult, "/modules/student-contact-form.vue");
            assertTrue(contactForm.contains("getStringDictOptions(DICT_TYPE.SYSTEM_USER_SEX)"));
            assertFalse(contactForm.contains("getStrDictOptions"));
        } else if (frontType.name().startsWith("VUE3_VBEN5")) {
            String contactForm = findFile(erpResult, "/student-contact-form.vue");
            assertTrue(contactForm.contains("tags ??= []"));
        }

        // 调用：内嵌模式，仅校验可以正常渲染
        exportResult(generateSubTable(frontType, CodegenTemplateTypeEnum.MASTER_INNER), "master_inner_" + frontType.name());
    }

    @ParameterizedTest
    @EnumSource(CodegenVOTypeEnum.class)
    public void testExecute_runtime_h2(CodegenVOTypeEnum voType) throws Exception {
        // 准备参数
        codegenProperties.setVoType(voType.getType()).setImportEnable(true);
        useCodegenHelper(CODEGEN_HELPER); // 需要在当前项目编译、运行
        CodegenTableDO table = new CodegenTableDO().setId(1L).setScene(CodegenSceneEnum.ADMIN.getScene())
                .setTableName("infra_codegen_collection").setTableComment("代码生成集合字段测试表")
                .setModuleName("infra").setBusinessName("collectiontest")
                .setClassName("InfraCodegenCollection").setClassComment("集合字段测试").setAuthor("芋道源码")
                .setFrontType(CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_GENERAL.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());

        // 调用：生成代码，并编译 DO、Mapper、VO
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, buildRuntimeColumns(), null, null);
        Map<String, String> sources = filterJavaSources(result);
        Path classesDir = compile(sources);
        String h2Sql = findFile(result, "sql/h2.sql");
        // 断言：加载编译出的类，核对生成的代码
        runWithClassLoader(classesDir, classLoader -> {
            Class<?> doClass = classLoader.loadClass(findClassName(sources, "/InfraCodegenCollectionDO.java"));
            Class<?> mapperClass = classLoader.loadClass(findClassName(sources, "/InfraCodegenCollectionMapper.java"));
            Class<?> pageReqVOClass = classLoader.loadClass(findClassName(sources, "/InfraCodegenCollectionPageReqVO.java"));
            if (voType == CodegenVOTypeEnum.VO) {
                assertSaveReqVOJson(classLoader.loadClass(findClassName(sources, "/InfraCodegenCollectionSaveReqVO.java")));
            }
            assertDOCallSuper(doClass);
            // 断言：数据库的保存、读取、查询、更新
            DataSource dataSource = createDataSource(voType.name().toLowerCase(), h2Sql);
            try (SqlSession sqlSession = createSqlSessionFactory(dataSource, mapperClass).openSession(true)) {
                @SuppressWarnings("unchecked")
                BaseMapperX<Object> mapper = (BaseMapperX<Object>) sqlSession.getMapper(mapperClass);
                assertCrudAndQuery(mapper, doClass, mapperClass.getMethod("selectPage", pageReqVOClass),
                        pageReqVOClass, dataSource);
            }
            // 断言：基于真实 Excel 文件的导入、导出
            Class<?> importExcelVOClass = classLoader.loadClass(findClassName(sources, "/InfraCodegenCollectionImportExcelVO.java"));
            Class<?> exportClass = voType == CodegenVOTypeEnum.VO
                    ? classLoader.loadClass(findClassName(sources, "/InfraCodegenCollectionRespVO.java")) : doClass;
            runWithDictData(() -> assertExcel(importExcelVOClass, exportClass));
        });
    }

    /**
     * 真实执行生成的 ServiceImplTest：编译生成的 DO、Mapper、VO、Service 与单测，用 JupiterTestEngine 运行，
     * 经 BaseDbUnitTest 启动 Spring 上下文，使用生成的 H2 建表、清理语句。
     *
     * 表包含典型的查询条件（模糊、等值、时间区间），生成的分页 / 列表用例不设置查询条件，应直接通过。
     * 执行结果写入 target/codegen-service-test-runtime 目录的日志。
     */
    @ParameterizedTest
    @CsvSource({"ONE, VO", "ONE, DO", "TREE, VO", "TREE, DO"})
    public void testExecute_runtime_serviceTest(CodegenTemplateTypeEnum templateType, CodegenVOTypeEnum voType) throws Exception {
        // 准备参数
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        codegenProperties.setVoType(voType.getType());
        useCodegenHelper(CODEGEN_HELPER); // 需要在当前项目编译、运行
        CodegenTableDO table = new CodegenTableDO().setId(1L).setScene(CodegenSceneEnum.ADMIN.getScene())
                .setTableName("codegen_sample").setTableComment("代码生成单测示例表")
                .setModuleName("codegen").setBusinessName("sample")
                .setClassName("CodegenSample").setClassComment("单测示例").setAuthor("芋道源码")
                .setFrontType(CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_GENERAL.getType())
                .setTemplateType(templateType.getType());
        if (tree) {
            table.setTreeParentColumnId(3L).setTreeNameColumnId(2L);
        }

        // 调用：生成代码，并编译 DO、Mapper、VO、Service、ErrorCodeConstants、ServiceImplTest
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, buildServiceTestColumns(tree), null, null);
        String serviceTest = findFile(result, "/CodegenSampleServiceImplTest.java");
        Map<String, String> sources = filterServiceTestSources(result);
        Path classesDir = compile(sources);
        // 与 BaseDbUnitTest 约定一致：sql/create_tables.sql 建表，sql/clean.sql 在每个用例后清理
        String h2Sql = findFile(result, "sql/h2.sql");
        Path sqlDir = Files.createDirectories(classesDir.resolve("sql"));
        FileUtil.writeUtf8String(h2Sql, sqlDir.resolve("create_tables.sql").toFile());
        FileUtil.writeUtf8String(Arrays.stream(h2Sql.split("\n"))
                .filter(line -> line.startsWith("DELETE FROM")).collect(Collectors.joining("\n")),
                sqlDir.resolve("clean.sql").toFile());
        // 运行：每个用例使用独立的 H2 内存库；Mapper 扫描范围使用生成器配置的 basePackage，覆盖生成的 Mapper
        String caseName = templateType.name().toLowerCase() + "_" + voType.name().toLowerCase();
        Map<String, String> properties = new HashMap<>();
        properties.put("spring.datasource.url", "jdbc:h2:mem:codegen_service_test_" + caseName
                + ";MODE=MYSQL;DATABASE_TO_UPPER=false;NON_KEYWORDS=value;");
        properties.put("yudao.info.base-package", codegenProperties.getBasePackage());
        List<String> results = new ArrayList<>();
        runWithClassLoader(classesDir, classLoader -> {
            Class<?> testClass = classLoader.loadClass(findClassName(sources, "/CodegenSampleServiceImplTest.java"));
            @SuppressWarnings("unchecked")
            BiFunction<Class<?>, Path, List<String>> runner = (BiFunction<Class<?>, Path, List<String>>) newInstance(
                    classLoader.loadClass(JUNIT_RUNNER_CLASS));
            Map<String, String> oldProperties = new HashMap<>();
            properties.forEach((key, value) -> {
                oldProperties.put(key, System.getProperty(key));
                System.setProperty(key, value);
            });
            try {
                results.addAll(runner.apply(testClass, Files.createDirectories(tempDir.resolve("junit"))));
            } finally {
                // 关闭并移出本次的 Spring 上下文：各用例的测试类同名，上下文缓存键相同，避免下个用例复用旧类加载器的上下文
                new TestContextManager(testClass).getTestContext().markApplicationContextDirty(HierarchyMode.EXHAUSTIVE);
                oldProperties.forEach((key, value) -> {
                    if (value != null) {
                        System.setProperty(key, value);
                    } else {
                        System.clearProperty(key);
                    }
                });
            }
        });
        writeServiceTestLog(caseName, results, serviceTest);
        // 断言：生成的全部用例真实执行并通过，没有跳过
        String queryMethod = tree ? "testGetSampleList()" : "testGetSamplePage()";
        List<String> expected = new ArrayList<>(Arrays.asList("testCreateSample_success() SUCCESSFUL",
                "testUpdateSample_success() SUCCESSFUL", "testUpdateSample_notExists() SUCCESSFUL",
                "testDeleteSample_success() SUCCESSFUL", "testDeleteSample_notExists() SUCCESSFUL",
                queryMethod + " SUCCESSFUL"));
        Collections.sort(expected);
        List<String> actual = new ArrayList<>(results);
        Collections.sort(actual);
        assertEquals(expected, actual, () -> String.join("\n", results));
    }

    /**
     * 导入、导出开关的四种组合下，生成的 Controller、Service、VO、DO 均能编译：
     * 关闭的一侧不残留未使用或缺失的 import，共用的 HttpServletResponse、IOException、ExcelUtils 只在实际引用时保留
     */
    @ParameterizedTest
    @CsvSource({
            "ONE, VO, false, false", "ONE, VO, true, false", "ONE, VO, false, true", "ONE, VO, true, true",
            "ONE, DO, false, false", "ONE, DO, true, false", "ONE, DO, false, true", "ONE, DO, true, true",
            "TREE, VO, false, false", "TREE, VO, true, false", "TREE, VO, false, true", "TREE, VO, true, true",
            "TREE, DO, false, false", "TREE, DO, true, false", "TREE, DO, false, true", "TREE, DO, true, true"})
    public void testExecute_compile_excelEnable(CodegenTemplateTypeEnum templateType, CodegenVOTypeEnum voType,
                                                boolean importEnable, boolean exportEnable) throws Exception {
        // 准备参数：status 带字典，覆盖导出的字典转换 import
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        codegenProperties.setVoType(voType.getType()).setImportEnable(importEnable).setExportEnable(exportEnable);
        useCodegenHelper(CODEGEN_HELPER); // 需要在当前项目编译、运行
        CodegenTableDO table = new CodegenTableDO().setId(1L).setScene(CodegenSceneEnum.ADMIN.getScene())
                .setTableName("codegen_sample").setTableComment("代码生成单测示例表")
                .setModuleName("codegen").setBusinessName("sample")
                .setClassName("CodegenSample").setClassComment("单测示例").setAuthor("芋道源码")
                .setFrontType(CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_GENERAL.getType())
                .setTemplateType(templateType.getType());
        if (tree) {
            table.setTreeParentColumnId(3L).setTreeNameColumnId(2L);
        }
        List<CodegenColumnDO> columns = buildServiceTestColumns(tree);
        columns.stream().filter(column -> "status".equals(column.getJavaField()))
                .forEach(column -> column.setDictType("common_status"));

        // 调用：生成代码，并编译 DO、Mapper、VO、Service、ServiceImplTest、Controller
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        Map<String, String> sources = filterServiceTestSources(result);
        result.forEach((path, content) -> {
            if (path.contains(JAVA_SOURCE_ROOT) && path.endsWith("Controller.java")) {
                sources.put(path, content);
            }
        });
        compile(sources);
        // 断言：Controller 按开关生成导入、导出接口
        String controller = findFile(result, "/CodegenSampleController.java");
        assertEquals(importEnable, controller.contains("@PostMapping(\"/import\")"));
        assertEquals(exportEnable, controller.contains("@GetMapping(\"/export-excel\")"));
        String excelSource = findFile(result, voType == CodegenVOTypeEnum.DO ? "/CodegenSampleDO.java" : "/CodegenSampleRespVO.java");
        assertEquals(exportEnable, excelSource.contains("@ExcelProperty("));
        assertEquals(exportEnable, excelSource.contains("@DictFormat(\"common_status\")"));
    }

    /**
     * 断言：JSON 数组的保存、读取，Mapper 生成的“包含该元素”“不包含该元素”查询，以及更新
     */
    private void assertCrudAndQuery(BaseMapperX<Object> mapper, Class<?> doClass, Method selectPage,
                                    Class<?> pageReqVOClass, DataSource dataSource) throws Exception {
        // 新增
        Object a = newDO(doClass, "a", ListUtil.of("1", "2"), ListUtil.of(1, 12), ListUtil.of(1L, BIG_LONG));
        Object b = newDO(doClass, "b", ListUtil.of("2"), Collections.emptyList(), null);
        Object c = newDO(doClass, "c", ListUtil.of("12"), null, ListUtil.of(2L));
        mapper.insert(a);
        mapper.insert(b);
        mapper.insert(c);
        Long idA = (Long) get(a, "id");
        Long idB = (Long) get(b, "id");

        // 断言：数据库存储为 JSON 数组字符串；null 存储为 NULL，[] 存储为 "[]"
        assertEquals("[\"1\",\"2\"]", selectRaw(dataSource, idA, "tags"));
        assertEquals("[1,\"" + BIG_LONG + "\"]", selectRaw(dataSource, idA, "ref_ids"));
        assertEquals("[]", selectRaw(dataSource, idB, "levels"));
        assertNull(selectRaw(dataSource, idB, "ref_ids"));
        // 断言：读取时转换为 List，元素类型正确，超过 JavaScript 安全整数的 Long 不丢失精度
        Object dbA = mapper.selectById(idA);
        assertEquals(ListUtil.of("1", "2"), get(dbA, "tags"));
        assertEquals(ListUtil.of(1, 12), get(dbA, "levels"));
        assertEquals(ListUtil.of(1L, BIG_LONG), get(dbA, "refIds"));
        assertEquals(Collections.emptyList(), get(mapper.selectById(idB), "levels"));

        // 断言：= 包含该元素，按元素边界匹配，"1" 不会匹配 "12"
        assertEquals(ImmutableSet.of("a"), selectNames(mapper, selectPage, pageReqVOClass, "tags", "1"));
        assertEquals(ImmutableSet.of("a", "b"), selectNames(mapper, selectPage, pageReqVOClass, "tags", "2"));
        assertEquals(ImmutableSet.of("c"), selectNames(mapper, selectPage, pageReqVOClass, "tags", "12"));
        assertEquals(ImmutableSet.of("a"), selectNames(mapper, selectPage, pageReqVOClass, "levels", 12));
        // 断言：!= 为空，或不包含该元素
        assertEquals(ImmutableSet.of("b", "c"), selectNames(mapper, selectPage, pageReqVOClass, "refIds", BIG_LONG));
        assertEquals(ImmutableSet.of("a", "b"), selectNames(mapper, selectPage, pageReqVOClass, "refIds", 2L));
        // 断言：未传筛选值时不过滤
        assertEquals(ImmutableSet.of("a", "b", "c"), selectNames(mapper, selectPage, pageReqVOClass, null, null));

        // 更新：清空为 []；null 不覆盖（MyBatis Plus 默认 NOT_NULL 更新策略）
        Object updateA = newInstance(doClass);
        set(updateA, "id", idA);
        set(updateA, "levels", Collections.emptyList());
        mapper.updateById(updateA);
        assertEquals("[]", selectRaw(dataSource, idA, "levels"));
        assertEquals("[1,\"" + BIG_LONG + "\"]", selectRaw(dataSource, idA, "ref_ids"));
    }

    /**
     * 断言：DO 省略显式的 callSuper 注解后，equals、hashCode、toString 仍然包含 BaseDO 的字段
     *
     * 依赖 lombok.config 的 callsuper=CALL 生效，只靠源码断言看不出来，所以用编译后的类验证。
     */
    private static void assertDOCallSuper(Class<?> doClass) throws Exception {
        Object a = newInstance(doClass);
        Object b = newInstance(doClass);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        // creator 是 BaseDO 的字段
        set(b, "creator", "1");
        assertNotEquals(a, b);
        assertTrue(b.toString().contains("super=BaseDO("), b.toString());
        assertTrue(b.toString().contains("creator=1"), b.toString());
    }

    /**
     * 断言：SaveReqVO 按 JSON 数组反序列化为对应元素类型的 List；必填集合使用 @NotEmpty
     */
    private static void assertSaveReqVOJson(Class<?> saveReqVOClass) throws Exception {
        Object reqVO = JsonUtils.parseObject("{\"name\":\"a\",\"tags\":[\"1\"],\"levels\":[1,2],\"refIds\":[\""
                + BIG_LONG + "\",3]}", saveReqVOClass);
        assertEquals(ListUtil.of("1"), get(reqVO, "tags"));
        assertEquals(ListUtil.of(1, 2), get(reqVO, "levels"));
        assertEquals(ListUtil.of(BIG_LONG, 3L), get(reqVO, "refIds"));
        assertTrue(hasConstraint(saveReqVOClass.getDeclaredField("tags"), "NotEmpty"));
    }

    /**
     * 断言：Excel 导入、导出
     *
     * 1. 设置字典：MultiDictConvert，Excel 中为“、”分隔的字典标签，导入后元素的值、类型不变
     * 2. 未设置字典：JsonConvert 导出 JSON 数组
     */
    private static void assertExcel(Class<?> importExcelVOClass, Class<?> exportClass) throws Exception {
        // 导入：写入真实的 Excel 文件后，按照项目的导入方式读取
        Object row = newInstance(importExcelVOClass);
        set(row, "name", "a");
        set(row, "tags", ListUtil.of("1", "2"));
        set(row, "levels", ListUtil.of(2));
        set(row, "refIds", ListUtil.of(1L, BIG_LONG));
        byte[] excel = writeExcel(importExcelVOClass, ListUtil.of(row));
        assertEquals("男、女", readExcelRows(excel).get(0).get("标签"));
        List<?> list = ExcelUtils.read(new MockMultipartFile("file", "import.xlsx", null, excel), importExcelVOClass);
        assertEquals(1, list.size());
        assertEquals(ListUtil.of("1", "2"), get(list.get(0), "tags"));
        assertEquals(ListUtil.of(2), get(list.get(0), "levels"));
        assertEquals(ListUtil.of(1L, BIG_LONG), get(list.get(0), "refIds"));

        // 导出
        Object export = newInstance(exportClass);
        set(export, "name", "a");
        set(export, "refIds", ListUtil.of(BIG_LONG));
        set(export, "scores", ListUtil.of(1L, BIG_LONG));
        Map<String, String> exportRow = readExcelRows(writeExcel(exportClass, ListUtil.of(export))).get(0);
        assertEquals("大号", exportRow.get("关联编号"));
        assertEquals("[1,\"" + BIG_LONG + "\"]", exportRow.get("分数"));
    }

    /**
     * 按一个筛选字段调用生成的分页查询，返回命中记录的 name 集合
     *
     * field 为 null 时不设置筛选条件。同时断言 total 与列表条数一致，确认分页计数也带上了该条件。
     */
    @SuppressWarnings("unchecked")
    private static Set<String> selectNames(BaseMapperX<Object> mapper, Method selectPage, Class<?> pageReqVOClass,
                                           String field, Object value) throws Exception {
        Object reqVO = newInstance(pageReqVOClass);
        if (field != null) {
            set(reqVO, field, value);
        }
        PageResult<Object> pageResult = (PageResult<Object>) selectPage.invoke(mapper, reqVO);
        Set<String> names = new LinkedHashSet<>();
        for (Object item : pageResult.getList()) {
            names.add((String) get(item, "name"));
        }
        assertEquals(names.size(), pageResult.getTotal().intValue());
        return names;
    }

    /**
     * 运行时的字段：
     *
     * 1. tags：String + 字典，必填，“=” 查询
     * 2. levels：Integer + 字典，非必填，“=” 查询
     * 3. refIds：Long + 字典，非必填，“!=” 查询
     * 4. scores：Long，未设置字典，仅列表展示（以及 Excel 导出）
     */
    private static List<CodegenColumnDO> buildRuntimeColumns() {
        List<CodegenColumnDO> columns = new ArrayList<>();
        columns.add(buildScalarColumn("id", "id", "Long", "input", "编号")
                .setPrimaryKey(true).setUpdateOperation(true).setListOperationResult(true));
        columns.add(buildScalarColumn("name", "name", "String", "input", "名字")
                .setNullable(false).setCreateOperation(true).setUpdateOperation(true)
                .setListOperation(true).setListOperationCondition("LIKE").setListOperationResult(true));
        columns.addAll(buildCollectionColumns(ListUtil.of()));
        // BaseDO 的字段：不会生成到 DO 中，但需要生成到 H2 建表语句中
        columns.add(buildScalarColumn("creator", "creator", "String", "input", "创建者"));
        columns.add(buildScalarColumn("create_time", "createTime", "LocalDateTime", "datetime", "创建时间")
                .setListOperation(true).setListOperationCondition("BETWEEN").setListOperationResult(true));
        columns.add(buildScalarColumn("updater", "updater", "String", "input", "更新者"));
        columns.add(buildScalarColumn("update_time", "updateTime", "LocalDateTime", "datetime", "更新时间"));
        columns.add(buildScalarColumn("deleted", "deleted", "Boolean", "radio", "是否删除"));
        return columns;
    }

    /**
     * 构建生成 ServiceImplTest 的运行时字段：
     *
     * 1. name：必填，“LIKE” 查询；树表的名字字段
     * 2. parentId：树表的父编号字段，“=” 查询
     * 3. status：“=” 查询
     * 4. createTime：“BETWEEN” 查询
     */
    private static List<CodegenColumnDO> buildServiceTestColumns(boolean tree) {
        List<CodegenColumnDO> columns = new ArrayList<>();
        columns.add(buildScalarColumn("id", "id", "Long", "input", "编号").setId(1L)
                .setPrimaryKey(true).setUpdateOperation(true).setListOperationResult(true));
        columns.add(buildScalarColumn("name", "name", "String", "input", "名字").setId(2L)
                .setNullable(false).setCreateOperation(true).setUpdateOperation(true)
                .setListOperation(true).setListOperationCondition("LIKE").setListOperationResult(true));
        if (tree) {
            columns.add(buildScalarColumn("parent_id", "parentId", "Long", "input", "父编号").setId(3L)
                    .setNullable(false).setCreateOperation(true).setUpdateOperation(true)
                    .setListOperation(true).setListOperationCondition("=").setListOperationResult(true));
        }
        columns.add(buildScalarColumn("status", "status", "Integer", "input", "状态").setId(4L)
                .setCreateOperation(true).setUpdateOperation(true)
                .setListOperation(true).setListOperationCondition("=").setListOperationResult(true));
        // BaseDO 的字段：不会生成到 DO 中，但需要生成到 H2 建表语句中
        columns.add(buildScalarColumn("creator", "creator", "String", "input", "创建者").setId(5L));
        columns.add(buildScalarColumn("create_time", "createTime", "LocalDateTime", "datetime", "创建时间").setId(6L)
                .setListOperation(true).setListOperationCondition("BETWEEN").setListOperationResult(true));
        columns.add(buildScalarColumn("updater", "updater", "String", "input", "更新者").setId(7L));
        columns.add(buildScalarColumn("update_time", "updateTime", "LocalDateTime", "datetime", "更新时间").setId(8L));
        columns.add(buildScalarColumn("deleted", "deleted", "Boolean", "radio", "是否删除").setId(9L));
        return columns;
    }

    /**
     * 构建普通字段，默认可空、无字典，且不参与新增、修改和列表
     *
     * 需要参与的操作由调用方链式开启。
     */
    private static CodegenColumnDO buildScalarColumn(String columnName, String javaField, String javaType,
                                                     String htmlType, String comment) {
        return new CodegenColumnDO().setColumnName(columnName).setColumnComment(comment)
                .setJavaField(javaField).setJavaType(javaType).setHtmlType(htmlType).setDictType("")
                .setPrimaryKey(false).setNullable(true)
                .setCreateOperation(false).setUpdateOperation(false)
                .setListOperation(false).setListOperationResult(false);
    }

    private static Object newDO(Class<?> doClass, String name, List<String> tags, List<Integer> levels,
                                List<Long> refIds) throws Exception {
        Object object = newInstance(doClass);
        set(object, "name", name);
        set(object, "tags", tags);
        set(object, "levels", levels);
        set(object, "refIds", refIds);
        return object;
    }

    /**
     * 获得需要编译的 Java 代码：DO、Mapper、VO
     */
    private static Map<String, String> filterJavaSources(Map<String, String> result) {
        return result.entrySet().stream()
                .filter(entry -> entry.getKey().endsWith(".java") && entry.getKey().contains(JAVA_SOURCE_ROOT))
                .filter(entry -> entry.getKey().contains("/dal/") || entry.getKey().contains("/vo/"))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    /**
     * 获得执行生成单测需要编译的 Java 代码：DO、Mapper、VO、Service、ServiceImplTest，
     * 以及按生成的「ErrorCodeConstants_手动操作」补齐编号的 ErrorCodeConstants、执行单测的 JUnit 运行器
     *
     * ServiceImplTest 位于 src/test/java，统一按 src/main/java 的相对路径编译。
     */
    private static Map<String, String> filterServiceTestSources(Map<String, String> result) {
        Map<String, String> sources = result.entrySet().stream()
                .filter(entry -> entry.getKey().endsWith(".java") && entry.getKey().contains(JAVA_SOURCE_ROOT))
                .filter(entry -> entry.getKey().contains("/dal/") || entry.getKey().contains("/vo/")
                        || entry.getKey().contains("/service/"))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
        result.forEach((path, content) -> {
            if (path.endsWith("ServiceImplTest.java")) {
                sources.put(path.replace("/src/test/java/", JAVA_SOURCE_ROOT), content);
            }
        });
        // ErrorCodeConstants：生成的是待手动复制的错误码，这里补齐编号
        String serviceImpl = findFile(result, "ServiceImpl.java");
        Matcher matcher = Pattern.compile("import static ([\\w.]+)\\.enums\\.ErrorCodeConstants\\.\\*;")
                .matcher(serviceImpl);
        assertTrue(matcher.find(), serviceImpl);
        String basePackage = matcher.group(1);
        List<String> errorCodes = Arrays.stream(findFile(result, "/ErrorCodeConstants_手动操作.java").split("\n"))
                .filter(line -> line.startsWith("ErrorCode ")).collect(Collectors.toList());
        StringBuilder errorCodeConstants = new StringBuilder("package " + basePackage + ".enums;\n\n"
                + "import cn.iocoder.yudao.framework.common.exception.ErrorCode;\n\npublic interface ErrorCodeConstants {\n\n");
        for (int i = 0; i < errorCodes.size(); i++) {
            errorCodeConstants.append("    ").append(errorCodes.get(i).replace("TODO 补充编号", String.valueOf(1_999_000_000 + i)))
                    .append("\n");
        }
        sources.put("runtime" + JAVA_SOURCE_ROOT + basePackage.replace('.', '/') + "/enums/ErrorCodeConstants.java",
                errorCodeConstants.append("\n}\n").toString());
        sources.put("runtime" + JAVA_SOURCE_ROOT + JUNIT_RUNNER_CLASS.replace('.', '/') + ".java", JUNIT_RUNNER_SOURCE);
        return sources;
    }

    /**
     * 写入生成单测的执行日志：每个用例的执行结果，以及生成的单测代码
     */
    private static void writeServiceTestLog(String caseName, List<String> results, String serviceTest) throws IOException {
        Path logFile = Files.createDirectories(Paths.get("target", "codegen-service-test-runtime"))
                .resolve(caseName + ".log").toAbsolutePath();
        StringBuilder log = new StringBuilder("# 生成的 ServiceImplTest 执行结果（" + caseName + "）\n");
        results.forEach(item -> log.append(item).append("\n"));
        log.append("\n# 生成的 ServiceImplTest 代码\n").append(serviceTest);
        FileUtil.writeUtf8String(log.toString(), logFile.toFile());
        results.forEach(item -> System.out.println("[codegen-service-test-runtime] " + caseName + " " + StrUtil.subBefore(item, "\n", false)));
        System.out.println("[codegen-service-test-runtime] " + caseName + " 日志：" + logFile);
    }

    /**
     * 把生成的 Java 代码编译到临时目录，返回 classes 目录
     *
     * 先写出源码和与项目一致的 lombok.config，再用当前 classpath 开启 Lombok 注解处理器编译。
     * 编译失败时断言信息里带上 javac 的输出。需要在 JDK 下运行。
     */
    private Path compile(Map<String, String> sources) throws IOException, InterruptedException {
        Path sourceDir = Files.createDirectories(tempDir.resolve("src"));
        Path classesDir = Files.createDirectories(tempDir.resolve("classes"));
        // 与项目根目录的 lombok.config 保持一致
        FileUtil.writeUtf8String("config.stopBubbling = true\n"
                + "lombok.tostring.callsuper=CALL\nlombok.equalsandhashcode.callsuper=CALL\nlombok.accessors.chain=true\n",
                sourceDir.resolve("lombok.config").toFile());
        String classpath = resolveClasspath();
        List<String> options = new ArrayList<>(Arrays.asList("-encoding", "UTF-8", "-nowarn", "-parameters",
                "-classpath", classpath, "-processorpath", classpath,
                "-processor", "lombok.launch.AnnotationProcessorHider$AnnotationProcessor",
                "-d", classesDir.toString()));
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            Path file = sourceDir.resolve(StrUtil.subAfter(entry.getKey(), JAVA_SOURCE_ROOT, false));
            FileUtil.writeUtf8String(entry.getValue(), file.toFile());
            options.add(file.toString());
        }
        compile(tempDir, options);
        return classesDir;
    }

    /**
     * 解析单测的 classpath
     *
     * Maven Surefire 可能使用 manifest-only jar 启动，所以需要展开 jar 中 Manifest 的 Class-Path
     */
    private static String resolveClasspath() {
        String classpath = System.getProperty("surefire.test.class.path");
        if (StrUtil.isBlank(classpath)) {
            classpath = System.getProperty("java.class.path");
        }
        Set<String> entries = new LinkedHashSet<>();
        for (String entry : classpath.split(File.pathSeparator)) {
            addClasspathEntry(entries, entry);
        }
        return String.join(File.pathSeparator, entries);
    }

    /**
     * 把 classpath 项加入 entries，已加入的跳过
     *
     * 是 jar 时递归展开 Manifest 里的本地 Class-Path，兼容 Surefire 的 manifest-only jar 启动方式。
     */
    private static void addClasspathEntry(Set<String> entries, String entry) {
        if (StrUtil.isBlank(entry) || !entries.add(entry)) {
            return;
        }
        File file = new File(entry);
        if (!file.isFile() || !entry.endsWith(".jar")) {
            return;
        }
        try (JarFile jarFile = new JarFile(file)) {
            Manifest manifest = jarFile.getManifest();
            String manifestClasspath = manifest != null ? manifest.getMainAttributes().getValue(Attributes.Name.CLASS_PATH) : null;
            if (StrUtil.isBlank(manifestClasspath)) {
                return;
            }
            for (String item : manifestClasspath.trim().split("\\s+")) {
                URI uri = file.toURI().resolve(item);
                if ("file".equals(uri.getScheme())) {
                    addClasspathEntry(entries, new File(uri).getPath());
                }
            }
        } catch (IOException | IllegalArgumentException ignored) {
            // 忽略无法解析的 classpath 项
        }
    }

    /**
     * 使用编译后的类执行回调：模拟 YudaoJacksonAutoConfiguration + YudaoMybatisAutoConfiguration，
     * Long 超过安全范围时序列化为字符串；执行结束后，还原 JsonUtils、类型处理器的 ObjectMapper
     *
     * 类加载器同时作为线程上下文类加载器，供 Spring 扫描生成的类、读取生成的 sql 脚本。
     */
    private static void runWithClassLoader(Path classesDir, RuntimeCallback callback) throws Exception {
        Object oldJsonUtilsMapper = JsonUtils.getObjectMapper();
        Object oldTypeHandlerMapper = getTypeHandlerObjectMapper();
        ClassLoader oldContextClassLoader = Thread.currentThread().getContextClassLoader();
        try (URLClassLoader classLoader = new GeneratedClassLoader(new URL[]{classesDir.toUri().toURL()},
                CodegenEngineCollectionTest.class.getClassLoader())) {
            Thread.currentThread().setContextClassLoader(classLoader);
            Object objectMapper = buildObjectMapper();
            setJsonUtilsObjectMapper(objectMapper);
            setTypeHandlerObjectMapper(objectMapper);
            callback.run(classLoader);
        } finally {
            setJsonUtilsObjectMapper(oldJsonUtilsMapper);
            setTypeHandlerObjectMapper(oldTypeHandlerMapper);
            Thread.currentThread().setContextClassLoader(oldContextClassLoader);
        }
    }

    /**
     * 使用测试字典数据执行回调；执行结束后，还原 DictFrameworkUtils 的字典 API，并清空缓存
     */
    private static void runWithDictData(ThrowingRunnable runnable) throws Exception {
        Field field = DictFrameworkUtils.class.getDeclaredField("dictDataApi");
        field.setAccessible(true);
        DictDataCommonApi oldDictDataApi = (DictDataCommonApi) field.get(null);
        List<DictDataRespDTO> dictDatas = ListUtil.of(
                new DictDataRespDTO().setDictType("system_user_sex").setValue("1").setLabel("男").setStatus(0),
                new DictDataRespDTO().setDictType("system_user_sex").setValue("2").setLabel("女").setStatus(0),
                new DictDataRespDTO().setDictType("system_user_sex").setValue(String.valueOf(BIG_LONG)).setLabel("大号").setStatus(0));
        DictFrameworkUtils.init(buildDictDataApi(dictDatas));
        DictFrameworkUtils.clearCache();
        try {
            runnable.run();
        } finally {
            DictFrameworkUtils.init(oldDictDataApi);
            DictFrameworkUtils.clearCache();
        }
    }

    /**
     * 按照项目的导出方式（{@link ExcelUtils#write}），生成真实的 Excel 文件
     */
    @SuppressWarnings("unchecked")
    private static byte[] writeExcel(Class<?> head, List<?> data) throws IOException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ExcelUtils.write(response, "codegen.xls", "数据", (Class<Object>) head, (List<Object>) data);
        return response.getContentAsByteArray();
    }

    /**
     * 读取 Excel 文件的单元格原文，按照表头转换为 Map
     */
    private static List<Map<String, String>> readExcelRows(byte[] excel) {
        List<Map<Integer, String>> rows = FesodSheet.read(new ByteArrayInputStream(excel)).sheet()
                .headRowNumber(0).doReadSync();
        Map<Integer, String> head = rows.get(0);
        List<Map<String, String>> result = new ArrayList<>();
        for (Map<Integer, String> row : rows.subList(1, rows.size())) {
            Map<String, String> item = new HashMap<>();
            head.forEach((index, name) -> item.put(name, row.get(index)));
            result.add(item);
        }
        return result;
    }

    /**
     * 创建 MySQL 模式的 H2 内存库，并执行生成的建表语句
     *
     * name 区分库名，避免不同用例共用一个库。
     */
    private static DataSource createDataSource(String name, String sql) throws Exception {
        String url = "jdbc:h2:mem:codegen_collection_" + name
                + ";MODE=MYSQL;DATABASE_TO_UPPER=false;NON_KEYWORDS=value;DB_CLOSE_DELAY=-1";
        UnpooledDataSource dataSource = new UnpooledDataSource("org.h2.Driver", url, "sa", "");
        // 执行建表语句（去除注释行）
        String statements = Arrays.stream(sql.split("\n")).filter(line -> !line.trim().startsWith("--"))
                .collect(Collectors.joining("\n"));
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (String item : statements.split(";")) {
                if (StrUtil.isNotBlank(item)) {
                    statement.execute(item);
                }
            }
        }
        return dataSource;
    }

    /**
     * 只注册生成的 Mapper，按项目配置组装 MyBatis Plus，包括主键策略、BaseDO 字段填充和 H2 分页
     */
    private static SqlSessionFactory createSqlSessionFactory(DataSource dataSource, Class<?> mapperClass) {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("codegen-collection-test", new JdbcTransactionFactory(), dataSource));
        // 与项目一致：MySQL 等数据库使用 AUTO 自增主键；BaseDO 字段自动填充
        GlobalConfig globalConfig = GlobalConfigUtils.defaults().setBanner(false)
                .setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO))
                .setMetaObjectHandler(new DefaultDBFieldHandler());
        GlobalConfigUtils.setGlobalConfig(configuration, globalConfig);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        configuration.addInterceptor(interceptor);
        configuration.addMapper(mapperClass);
        return new MybatisSqlSessionFactoryBuilder().build(configuration);
    }

    /**
     * 用 JDBC 读取某行某列的原始字符串，绕过 TypeHandler，用于断言集合字段在库里的 JSON 存储格式
     */
    private static String selectRaw(DataSource dataSource, Long id, String column) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT " + column + " FROM infra_codegen_collection WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    @FunctionalInterface
    private interface RuntimeCallback {

        void run(ClassLoader classLoader) throws Exception;

    }

    @FunctionalInterface
    private interface ThrowingRunnable {

        void run() throws Exception;

    }

    /**
     * 加载编译后的生成代码：sql/ 下的资源优先使用生成的脚本，覆盖当前模块 test/resources 下的同名脚本
     */
    private static class GeneratedClassLoader extends URLClassLoader {

        GeneratedClassLoader(URL[] urls, ClassLoader parent) {
            super(urls, parent);
        }

        @Override
        public URL getResource(String name) {
            URL url = name.startsWith("sql/") ? findResource(name) : null;
            return url != null ? url : super.getResource(name);
        }

    }

    private static String findClassName(Map<String, String> sources, String suffix) {
        String path = sources.keySet().stream().filter(key -> key.endsWith(suffix)).findFirst()
                .orElseThrow(() -> new AssertionError("缺少生成文件：" + suffix));
        return StrUtil.removeSuffix(StrUtil.subAfter(path, JAVA_SOURCE_ROOT, false), ".java").replace('/', '.');
    }

    private static Object newInstance(Class<?> clazz) throws Exception {
        return clazz.getDeclaredConstructor().newInstance();
    }

    private static void set(Object object, String field, Object value) throws Exception {
        String methodName = "set" + StrUtil.upperFirst(field);
        for (Method method : object.getClass().getMethods()) {
            if (method.getName().equals(methodName) && method.getParameterCount() == 1) {
                method.invoke(object, value);
                return;
            }
        }
        fail(object.getClass().getName() + " 缺少方法：" + methodName);
    }

    private static Object get(Object object, String field) throws Exception {
        return object.getClass().getMethod("get" + StrUtil.upperFirst(field)).invoke(object);
    }

    /**
     * 生成主子表：主表（学生）无集合字段；子表（联系人，一对多）、子表（班主任，一对一）有集合字段
     *
     * 1. 联系人 tags：String + 字典，必填，“!=” 查询
     * 2. 联系人 refIds：Long + 字典，非必填，“=” 查询
     * 3. 班主任 levels：Integer + 字典，必填
     */
    private Map<String, String> generateSubTable(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(templateType.getType());
        CodegenTableDO contact = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacher = getTable("teacher").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        contactColumns.add(buildColumn("tags", "tags", "String", "system_user_sex", "标签", false)
                .setListOperation(true).setListOperationCondition("!="));
        contactColumns.add(buildColumn("ref_ids", "refIds", "Long", "system_user_sex", "关联编号", true)
                .setListOperation(true).setListOperationCondition("="));
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");
        teacherColumns.add(buildColumn("levels", "levels", "Integer", "system_user_sex", "等级", false));
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contact, teacher), Arrays.asList(contactColumns, teacherColumns));
        assertNoUnresolvedReference(result);
        return result;
    }

    /**
     * 构建包含集合字段的字段列表：
     *
     * 1. tags：String + 字典，必填，“=” 查询
     * 2. levels：Integer + 字典，非必填，“=” 查询
     * 3. refIds：Long + 字典，非必填，“!=” 查询
     * 4. scores：Long，未设置字典，仅列表展示（以及 Excel 导出）
     */
    private static List<CodegenColumnDO> buildCollectionColumns(List<CodegenColumnDO> columns) {
        List<CodegenColumnDO> result = new ArrayList<>(columns);
        result.add(buildColumn("tags", "tags", "String", "system_user_sex", "标签", false)
                .setListOperation(true).setListOperationCondition("="));
        result.add(buildColumn("levels", "levels", "Integer", "system_user_sex", "等级", true)
                .setListOperation(true).setListOperationCondition("="));
        result.add(buildColumn("ref_ids", "refIds", "Long", "system_user_sex", "关联编号", true)
                .setListOperation(true).setListOperationCondition("!="));
        result.add(buildColumn("scores", "scores", "Long", "", "分数", true)
                .setCreateOperation(false).setUpdateOperation(false));
        return result;
    }

    private static CodegenColumnDO buildColumn(String columnName, String javaField, String javaType, String dictType,
                                               String comment, boolean nullable) {
        return new CodegenColumnDO().setColumnName(columnName).setDataType("VARCHAR")
                .setJavaField(javaField).setJavaType(javaType).setDictType(dictType)
                .setColumnComment(comment).setHtmlType("checkbox").setNullable(nullable).setPrimaryKey(false)
                .setCreateOperation(true).setUpdateOperation(true)
                .setListOperation(false).setListOperationResult(true);
    }

    /**
     * 【调试 / 验收使用】导出真实生成结果
     *
     * 命令行加 {@code -Dcodegen.collectionOutput=/path/to/dir} 启用，供前端项目的类型检查等真实验证使用
     *
     * @param result 生成结果
     * @param name   导出目录名
     */
    private void exportResult(Map<String, String> result, String name) {
        String outputPath = System.getProperty("codegen.collectionOutput");
        if (StrUtil.isNotBlank(outputPath)) {
            writeResult(result, outputPath + "/" + name);
        }
    }

    /**
     * 断言生成结果中，没有未解析的 Velocity 变量（例如说模板中拼写错误的 $codegenHelper）
     */
    private static void assertNoUnresolvedReference(Map<String, String> result) {
        result.forEach((path, content) -> {
            assertFalse(content.contains("codegenHelper"), path + "：存在未解析的 codegenHelper");
            assertFalse(content.contains("$dictMethod") || content.contains("$collectionDictMethod"),
                    path + "：存在未解析的字典方法");
            assertFalse(content.contains("$dictType") || content.contains("DICT_TYPE.null"),
                    path + "：存在未解析的字典类型");
        });
    }

    /**
     * 断言 DO 的 Lombok 注解：保留 @Data 和 BaseDO 继承，不显式声明 callSuper
     *
     * 根目录 lombok.config 已配置 callsuper=CALL，模板不再生成只声明 callSuper = true 的两个注解。
     */
    private static void assertDOLombokAnnotations(String doContent, String className) {
        assertTrue(doContent.contains("@Data\n@Builder\n@NoArgsConstructor\n@AllArgsConstructor\n"), doContent);
        assertTrue(doContent.contains("public class " + className + " extends BaseDO {"), doContent);
        assertFalse(doContent.contains("@EqualsAndHashCode"), doContent);
        assertFalse(doContent.contains("@ToString"), doContent);
    }

    private static String findFile(Map<String, String> result, String suffix) {
        return result.entrySet().stream().filter(entry -> entry.getKey().endsWith(suffix))
                .findFirst().orElseThrow(() -> new AssertionError("缺少生成文件：" + suffix)).getValue();
    }


    // 编译、运行生成代码的测试支持


    /**
     * 编译的超时时间，单位：秒
     */
    private static final int COMPILE_TIMEOUT_SECONDS = 120;

    /**
     * 当前项目的能力特征
     */
    static final CodegenHelper CODEGEN_HELPER = new CodegenHelper();

    /**
     * 调用 javac 编译代码
     *
     * 使用独立进程的原因：JDK 8 的进程内编译器会隔离 tools.jar，导致 Lombok 找不到 javac 的类型
     *
     * @param workDir 工作目录，存放参数文件、编译日志
     * @param options 编译参数，包括源文件
     */
    static void compile(Path workDir, List<String> options) throws IOException, InterruptedException {
        // JDK 8 的 java.home 指向 jre 子目录
        String javacName = File.separatorChar == '/' ? "javac" : "javac.exe";
        Path javaHome = Paths.get(System.getProperty("java.home"));
        Path javac = javaHome.resolve("bin").resolve(javacName);
        if (!Files.isRegularFile(javac)) {
            javac = javaHome.getParent().resolve("bin").resolve(javacName);
        }
        assertTrue(Files.isRegularFile(javac), "需要使用 JDK（而不是 JRE）运行该单测");
        // classpath 较长，通过参数文件传递，避免超过 Windows 的命令行长度限制
        Path argFile = workDir.resolve("javac.args");
        Files.write(argFile, options.stream().map(option -> '"' + option.replace("\\", "\\\\") + '"')
                .collect(Collectors.toList()), StandardCharsets.UTF_8);
        Path logFile = workDir.resolve("javac.log");
        Process process = new ProcessBuilder(javac.toString(), "@" + argFile)
                .redirectErrorStream(true).redirectOutput(logFile.toFile()).start();
        try {
            assertTrue(process.waitFor(COMPILE_TIMEOUT_SECONDS, TimeUnit.SECONDS), "编译生成代码超时");
            assertEquals(0, process.exitValue(), "生成代码编译失败：\n"
                    + new String(Files.readAllBytes(logFile), StandardCharsets.UTF_8));
        } finally {
            process.destroyForcibly();
        }
    }

    /**
     * 构建 ObjectMapper：在 JsonUtils 的基础上，Long 超过安全范围时序列化为字符串，和 YudaoJacksonAutoConfiguration 一致
     */
    static Object buildObjectMapper() throws ClassNotFoundException {
        Object objectMapper = JsonUtils.getObjectMapper();
        boolean jackson3 = objectMapper.getClass().getName().startsWith("tools.jackson.");
        Object module = ReflectUtil.newInstance(Class.forName((jackson3 ? "tools.jackson" : "com.fasterxml.jackson")
                + ".databind.module.SimpleModule"));
        Method addSerializer = Arrays.stream(module.getClass().getMethods())
                .filter(method -> method.getName().equals("addSerializer") && method.getParameterCount() == 2)
                .findFirst().orElseThrow(() -> new AssertionError("缺少 addSerializer 方法"));
        ReflectUtil.invoke(module, addSerializer, Long.class, NumberSerializer.INSTANCE);
        ReflectUtil.invoke(module, addSerializer, Long.TYPE, NumberSerializer.INSTANCE);
        // Jackson 3 的 ObjectMapper 不可变，需要通过 builder 重建
        if (jackson3) {
            Object builder = ReflectUtil.invoke(objectMapper, "rebuild");
            return ReflectUtil.invoke(ReflectUtil.<Object>invoke(builder, "addModule", module), "build");
        }
        return ReflectUtil.invoke(ReflectUtil.<Object>invoke(objectMapper, "copy"), "registerModule", module);
    }

    /**
     * 设置 JsonUtils 的 ObjectMapper
     */
    static void setJsonUtilsObjectMapper(Object objectMapper) {
        ReflectUtil.invokeStatic(ReflectUtil.getMethodByName(JsonUtils.class, "init"), objectMapper);
    }

    static Object getTypeHandlerObjectMapper() throws ClassNotFoundException {
        return ReflectUtil.invokeStatic(ReflectUtil.getMethodByName(getTypeHandlerClass(), "getObjectMapper"));
    }

    static void setTypeHandlerObjectMapper(Object objectMapper) throws ClassNotFoundException {
        ReflectUtil.invokeStatic(ReflectUtil.getMethodByName(getTypeHandlerClass(), "setObjectMapper"), objectMapper);
    }

    private static Class<?> getTypeHandlerClass() throws ClassNotFoundException {
        return Class.forName(CODEGEN_HELPER.getJacksonTypeHandlerClassName());
    }

    /**
     * 构建字典数据 API，返回固定的字典数据。Boot 直接返回列表，Cloud 返回 CommonResult
     */
    static DictDataCommonApi buildDictDataApi(List<DictDataRespDTO> dictDatas) {
        return (DictDataCommonApi) Proxy.newProxyInstance(DictDataCommonApi.class.getClassLoader(),
                new Class<?>[]{DictDataCommonApi.class}, (proxy, method, args) ->
                        method.getReturnType() == CommonResult.class ? CommonResult.success(dictDatas) : dictDatas);
    }

    /**
     * 判断是否有指定的校验注解
     *
     * @param element        类、字段等
     * @param simpleClassName 注解的类名，例如说 NotEmpty
     * @return 是否有
     */
    static boolean hasConstraint(AnnotatedElement element, String simpleClassName) {
        String className = CODEGEN_HELPER.getAnnotationPackage() + ".validation.constraints." + simpleClassName;
        return Arrays.stream(element.getAnnotations()).map(Annotation::annotationType)
                .anyMatch(annotationType -> annotationType.getName().equals(className));
    }
}
