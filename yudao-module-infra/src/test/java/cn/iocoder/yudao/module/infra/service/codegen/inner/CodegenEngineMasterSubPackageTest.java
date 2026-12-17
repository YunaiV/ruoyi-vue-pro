package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CodegenEngine} 的主子表包名测试
 *
 * 子表的 DO、Mapper 统一生成在主表的 module/businessName 下，所以子表的 package、以及其它类对它们的 import，
 * 也需要基于主表，即使子表配置了不同的 moduleName、businessName
 *
 * @author 芋道源码
 */
public class CodegenEngineMasterSubPackageTest extends CodegenEngineAbstractTest {

    private static final Pattern JAVA_FILE_PATTERN = Pattern.compile("src/(?:main|test)/java/(.+)\\.java$");
    private static final Pattern PACKAGE_PATTERN = Pattern.compile("^package ([\\w.]+);", Pattern.MULTILINE);
    private static final Pattern SUB_IMPORT_PATTERN = Pattern.compile(
            "^import (cn\\.iocoder\\.yudao\\.module\\.[\\w.]+\\.(?:InfraStudentContact|InfraStudentTeacher)(?:DO|Mapper));",
            Pattern.MULTILINE);

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = {"MASTER_NORMAL", "MASTER_ERP", "MASTER_INNER"})
    public void testExecute_subTableDifferentModuleAndBusiness(CodegenTemplateTypeEnum templateType) {
        // 准备参数（主表：infra / demo）
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备参数（子表：与主表不同的 moduleName、businessName）
        CodegenTableDO contactTable = getTable("contact").setModuleName("crm").setBusinessName("contact")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        CodegenTableDO teacherTable = getTable("teacher").setModuleName("erp").setBusinessName("teacher")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns,
                Arrays.asList(contactTable, teacherTable), Arrays.asList(contactColumns, teacherColumns));

        // 断言：子表 DO、Mapper 仍生成在主表的 module/businessName 下
        String javaRoot = "yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/";
        for (String path : Arrays.asList("dal/dataobject/demo/InfraStudentContactDO.java",
                "dal/dataobject/demo/InfraStudentTeacherDO.java",
                "dal/mysql/demo/InfraStudentContactMapper.java",
                "dal/mysql/demo/InfraStudentTeacherMapper.java")) {
            assertTrue(result.containsKey(javaRoot + path), path + "：未生成在主表目录下");
        }
        // 断言：每个 Java 文件的 package 与生成路径一致
        Map<String, String> generatedClasses = new HashMap<>();
        result.forEach((filePath, content) -> {
            Matcher fileMatcher = JAVA_FILE_PATTERN.matcher(filePath);
            if (!fileMatcher.find()
                    || filePath.endsWith("_手动操作.java")) { // 例如说 ErrorCodeConstants_手动操作.java，是供复制的片段，没有 package
                return;
            }
            String className = fileMatcher.group(1).replace('/', '.');
            Matcher packageMatcher = PACKAGE_PATTERN.matcher(content);
            assertTrue(packageMatcher.find(), filePath + "：缺少 package");
            assertEquals(className.substring(0, className.lastIndexOf('.')), packageMatcher.group(1),
                    filePath + "：package 与生成路径不一致");
            generatedClasses.put(className.substring(className.lastIndexOf('.') + 1), className);
        });
        // 断言：对子表 DO、Mapper 的 import，均指向实际生成的类
        int importCount = 0;
        for (Map.Entry<String, String> entry : result.entrySet()) {
            Matcher importMatcher = SUB_IMPORT_PATTERN.matcher(entry.getValue());
            while (importMatcher.find()) {
                String importClass = importMatcher.group(1);
                String simpleName = importClass.substring(importClass.lastIndexOf('.') + 1);
                assertEquals(generatedClasses.get(simpleName), importClass,
                        entry.getKey() + "：import 子表类与生成路径不一致");
                importCount++;
            }
        }
        assertTrue(importCount > 0, "未匹配到子表类的 import");
    }

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = {"MASTER_NORMAL", "MASTER_ERP", "MASTER_INNER"})
    public void testExecute_subTableWording(CodegenTemplateTypeEnum templateType) {
        // 准备参数：一对多联系人、一对一班主任
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(templateType.getType());
        CodegenTableDO contactTable = getTable("contact")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacherTable = getTable("teacher")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setSubJoinColumnId(200L).setSubJoinMany(false);

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contactTable, teacherTable),
                Arrays.asList(getColumnList("contact"), getColumnList("teacher")));

        // 断言：Controller、Service 不用等号横幅分段子表，动作统一为查询、新增、更新、删除
        String controller = findJavaFile(result, "InfraStudentController");
        String service = findJavaFile(result, "InfraStudentService");
        String serviceImpl = findJavaFile(result, "InfraStudentServiceImpl");
        for (String content : Arrays.asList(controller, service, serviceImpl)) {
            assertFalse(content.contains("// ===================="), "子表不使用等号横幅");
            assertFalse(content.contains("获得"), "查询动作统一写「查询」");
        }
        assertFalse(controller.contains("summary = \"创建"), "新增动作统一写「新增」");
        assertFalse(service.contains("* 创建"), "新增动作统一写「新增」");
        assertTrue(controller.contains("@Operation(summary = \"新增学生\")"));
        assertTrue(controller.contains("@Operation(summary = \"查询学生\")"));
        assertTrue(controller.contains("@Operation(summary = \"查询学生分页\")"));
        assertTrue(service.contains("* 新增学生\n"));
        assertTrue(service.contains("* 查询学生\n"));
        assertTrue(service.contains("* 查询学生分页\n"));
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            // ERP：子表分页查询，单独新增、更新、删除
            assertTrue(controller.contains("@Operation(summary = \"查询学生联系人分页\")"));
            assertTrue(controller.contains("@Operation(summary = \"新增学生联系人\")"));
            assertTrue(controller.contains("@Operation(summary = \"查询学生联系人\")"));
            assertTrue(service.contains("* 查询学生联系人分页\n"));
            assertTrue(service.contains("* 新增学生联系人\n"));
        } else {
            // 普通、内嵌：一对多查询列表，一对一查询单条
            assertTrue(controller.contains("@Operation(summary = \"查询学生联系人列表\")"));
            assertTrue(controller.contains("@Operation(summary = \"查询学生班主任\")"));
            assertTrue(service.contains("* 查询学生联系人列表\n"));
            assertTrue(service.contains("* 查询学生班主任\n"));
        }
        // 断言：接口路径和权限不随用词调整而变化
        assertTrue(controller.contains("@GetMapping(\"/get\")"));
        assertTrue(controller.contains("@PreAuthorize(\"@ss.hasPermission('infra:student:query')\")"));
    }

    private static String findJavaFile(Map<String, String> result, String className) {
        return result.entrySet().stream().filter(entry -> entry.getKey().endsWith("/" + className + ".java"))
                .findFirst().orElseThrow(() -> new AssertionError("缺少生成文件：" + className)).getValue();
    }

}
