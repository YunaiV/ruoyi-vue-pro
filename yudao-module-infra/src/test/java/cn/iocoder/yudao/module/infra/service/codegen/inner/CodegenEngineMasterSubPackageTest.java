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

}
