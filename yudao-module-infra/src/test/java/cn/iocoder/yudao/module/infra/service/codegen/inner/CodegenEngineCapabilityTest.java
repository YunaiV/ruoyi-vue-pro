package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenVOTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.SpringBootVersion;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CodegenHelper} 能力特征的矩阵测试
 *
 * 本类和快照在所有项目中保持一致。每个项目都渲染 Spring Boot 2.X、3.X、4.X × Boot、Cloud 的全部组合，所以改动模板时，
 * 在任意一个项目运行，就能发现其它项目的问题。生成的代码能否在当前项目编译、运行，由 {@link CodegenEngineCollectionTest} 验证
 *
 * @author 芋道源码
 */
public class CodegenEngineCapabilityTest extends CodegenEngineAbstractTest {

    /**
     * 识别结果和当前项目的实际依赖一致。断言使用的依据，都和识别逻辑不同，避免自己证明自己
     */
    @Test
    public void testDetect() throws Exception {
        // 调用
        CodegenHelper codegenHelper = new CodegenHelper();
        System.out.println("[codegen-capability] Spring Boot " + SpringBootVersion.getVersion() + "，JDK "
                + System.getProperty("java.version") + "，识别为 " + codegenHelper.getProfile() + "，cloud = " + codegenHelper.isCloud());
        // 断言：和 Spring Boot 的大版本一致
        assertEquals("BOOT" + StrUtil.subBefore(SpringBootVersion.getVersion(), '.', false), codegenHelper.getProfile().name());
        // 断言：注解的包名，和项目代码实际使用的一致
        Annotation resource = CodegenEngine.class.getDeclaredField("codegenProperties").getAnnotations()[0];
        assertEquals(codegenHelper.getAnnotationPackage() + ".annotation.Resource", resource.annotationType().getName());
        // 断言：JSON 类型处理器，可以使用项目的 ObjectMapper
        Class<?> typeHandlerClass = Class.forName(codegenHelper.getJacksonTypeHandlerClassName());
        assertTrue(typeHandlerClass.getMethod("getObjectMapper").getReturnType().isInstance(JsonUtils.getObjectMapper()));
        // 断言：和当前模块的目录结构一致
        String modulePath = FileUtil.getAbsolutePath("application-unit-test.yaml").split("/target")[0];
        assertEquals(modulePath.endsWith("-server"), codegenHelper.isCloud());
        assertEquals(!codegenHelper.isCloud(), codegenHelper.isBoot());
    }

    /**
     * 同一份快照，按能力特征转换后，和生成结果一致
     */
    @ParameterizedTest
    @MethodSource("snapshotArguments")
    public void testExecute_snapshot(CodegenHelper.Profile profile, boolean cloud,
                                     CodegenTemplateTypeEnum templateType, boolean importEnable, String path) {
        // 准备参数
        CodegenHelper codegenHelper = new CodegenHelper(profile, cloud);
        codegenProperties.setImportEnable(importEnable);
        useCodegenHelper(codegenHelper);

        // 调用
        Map<String, String> result = execute(templateType, false);
        // 断言
        assertResult(result, path, codegenHelper);
    }

    static Stream<Arguments> snapshotArguments() {
        List<Arguments> arguments = new ArrayList<>();
        for (CodegenHelper.Profile profile : CodegenHelper.Profile.values()) {
            for (boolean cloud : new boolean[]{false, true}) {
                arguments.add(Arguments.of(profile, cloud, CodegenTemplateTypeEnum.ONE, false, "/vue3_one"));
                arguments.add(Arguments.of(profile, cloud, CodegenTemplateTypeEnum.ONE, true, "/vue3_one_importEnable"));
                arguments.add(Arguments.of(profile, cloud, CodegenTemplateTypeEnum.TREE, false, "/vue3_tree"));
                arguments.add(Arguments.of(profile, cloud, CodegenTemplateTypeEnum.MASTER_NORMAL, false, "/vue3_master_normal"));
                arguments.add(Arguments.of(profile, cloud, CodegenTemplateTypeEnum.MASTER_ERP, false, "/vue3_master_erp"));
                arguments.add(Arguments.of(profile, cloud, CodegenTemplateTypeEnum.MASTER_INNER, false, "/vue3_master_inner"));
            }
        }
        return arguments.stream();
    }

    /**
     * 集合字段的类型处理器，以及注解的包名，随能力特征变化。快照没有集合字段，所以单独断言
     */
    @ParameterizedTest
    @MethodSource("collectionArguments")
    public void testExecute_collection(CodegenHelper.Profile profile, boolean cloud, CodegenVOTypeEnum voType) {
        // 准备参数
        codegenProperties.setVoType(voType.getType()).setImportEnable(true);
        useCodegenHelper(new CodegenHelper(profile, cloud));

        // 调用
        Map<String, String> result = execute(CodegenTemplateTypeEnum.MASTER_NORMAL, true);
        // 断言：主表、子表的 DO，使用对应版本的类型处理器
        String typeHandler = profile == CodegenHelper.Profile.BOOT4 ? "Jackson3TypeHandler" : "JacksonTypeHandler";
        for (String className : Arrays.asList("InfraStudentDO", "InfraStudentContactDO")) {
            String content = findJavaFile(result, className);
            assertEquals(1, StrUtil.count(content, "import com.baomidou.mybatisplus.extension.handlers." + typeHandler + ";"), content);
            assertTrue(content.contains("@TableField(typeHandler = " + typeHandler + ".class)\n    private List<String> memo;"), content);
        }
        // 断言：集合查询条件分支使用对应版本的处理器名称，并保持 JDK 8 兼容写法
        String mapperContent = findJavaFile(result, "InfraStudentMapper");
        assertTrue(mapperContent.contains("通过 " + typeHandler + " 存储为 JSON 数组字符串"), mapperContent);
        assertTrue(mapperContent.contains("    static Consumer<LambdaQueryWrapper<InfraStudentDO>> jsonArrayContains"), mapperContent);
        assertFalse(mapperContent.contains("private static Consumer<LambdaQueryWrapper<InfraStudentDO>> jsonArrayContains"), mapperContent);
        // 断言：只使用对应版本的注解包名，且没有未解析的能力变量
        String otherPackage = profile == CodegenHelper.Profile.BOOT2 ? "import jakarta." : "import javax.";
        result.forEach((path, content) -> {
            assertFalse(content.contains(otherPackage), path);
            assertFalse(content.contains("codegenHelper"), path);
        });
    }

    static Stream<Arguments> collectionArguments() {
        List<Arguments> arguments = new ArrayList<>();
        for (CodegenHelper.Profile profile : CodegenHelper.Profile.values()) {
            for (boolean cloud : new boolean[]{false, true}) {
                for (CodegenVOTypeEnum voType : CodegenVOTypeEnum.values()) {
                    arguments.add(Arguments.of(profile, cloud, voType));
                }
            }
        }
        return arguments.stream();
    }

    private Map<String, String> execute(CodegenTemplateTypeEnum templateType, boolean collection) {
        // 普通表、树表
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        CodegenTableDO table = getTable(tree ? "category" : "student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType()).setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList(tree ? "category" : "student");
        if (collection) {
            setMemoCollection(columns);
        }
        if (tree || templateType == CodegenTemplateTypeEnum.ONE) {
            return codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        }
        // 主子表
        CodegenTableDO contactTable = getTable("contact").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        if (collection) {
            setMemoCollection(contactColumns);
        }
        CodegenTableDO teacherTable = getTable("teacher").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()).setSubJoinColumnId(200L).setSubJoinMany(false);
        return codegenEngine.execute(DbType.MYSQL, table, columns,
                ListUtil.of(contactTable, teacherTable), ListUtil.of(contactColumns, getColumnList("teacher")));
    }

    /**
     * 把简介字段改成集合（多选）字段
     */
    private static void setMemoCollection(List<CodegenColumnDO> columns) {
        columns.stream().filter(column -> "memo".equals(column.getJavaField()))
                .forEach(column -> column.setJavaType("String").setHtmlType("checkbox")
                        .setListOperation(true).setListOperationCondition("="));
    }

    private static String findJavaFile(Map<String, String> result, String className) {
        return result.entrySet().stream().filter(entry -> entry.getKey().endsWith("/" + className + ".java"))
                .findFirst().orElseThrow(() -> new AssertionError("缺少生成文件：" + className)).getValue();
    }

}
