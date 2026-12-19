package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CodegenEngine} 的前端目录回归测试：多词的模块名、业务名生成短横线目录
 *
 * @author 芋道源码
 */
public class CodegenEngineFrontPathTest extends CodegenEngineAbstractTest {

    @Test
    public void testToFrontKebabCase() {
        // 全小写：用表名、类名找回单词边界，数字跟随前一个单词
        assertEquals("api-access-log", CodegenEngine.toFrontKebabCase("apiaccesslog",
                "api_access_log", "ApiAccessLog", "InfraApiAccessLog"));
        assertEquals("demo03-student", CodegenEngine.toFrontKebabCase("demo03student",
                "demo03_student", "Demo03Student"));
        assertEquals("oauth2-client", CodegenEngine.toFrontKebabCase("oauth2client", null, "OAuth2Client"));
        // 全小写：找不回边界时保持原值，不按字母机械拆分
        assertEquals("demo", CodegenEngine.toFrontKebabCase("demo", "student", "Student"));
        assertEquals("infra", CodegenEngine.toFrontKebabCase("infra"));
        assertEquals("demo03", CodegenEngine.toFrontKebabCase("demo03", "demo03_student"));
        // 驼峰、下划线、短横线：按原有单词拆分
        assertEquals("api-access-log", CodegenEngine.toFrontKebabCase("apiAccessLog"));
        assertEquals("api-access-log", CodegenEngine.toFrontKebabCase("api_access_log"));
        assertEquals("api-access-log", CodegenEngine.toFrontKebabCase("api-access-log"));
        assertEquals("api-access-log", CodegenEngine.toFrontKebabCase("APIAccessLog"));
        assertEquals("oauth2-client", CodegenEngine.toFrontKebabCase("OAuth2Client"));
        assertEquals("demo03-student", CodegenEngine.toFrontKebabCase("demo03Student"));
        assertEquals("student-grade", CodegenEngine.toFrontKebabCase("studentGrade", "demo03_student"));
        assertNull(CodegenEngine.toFrontKebabCase(null));
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {"VUE3_ELEMENT_PLUS",
            "VUE3_VBEN5_ANTD_SCHEMA", "VUE3_VBEN5_ANTD_GENERAL",
            "VUE3_VBEN5_ANTDV_NEXT_SCHEMA", "VUE3_VBEN5_ANTDV_NEXT_GENERAL",
            "VUE3_VBEN5_EP_SCHEMA", "VUE3_VBEN5_EP_GENERAL", "VUE3_ADMIN_UNIAPP_WOT"})
    public void testExecute_multiWordFrontPath(CodegenFrontTypeEnum frontType) {
        for (CodegenTemplateTypeEnum templateType : Arrays.asList(CodegenTemplateTypeEnum.ONE,
                CodegenTemplateTypeEnum.MASTER_NORMAL, CodegenTemplateTypeEnum.MASTER_ERP)) {
            // 调用：业务名按默认规则由表名 infra_demo03_student 得到 demo03student
            Map<String, String> result = executeMultiWord(frontType, templateType);
            String message = frontType + "/" + templateType;
            exportResult(result, templateType.name().toLowerCase() + "_" + frontType.name());
            result.forEach((path, content) -> assertFalse(content.contains("$frontModuleName")
                    || content.contains("$frontBusinessName") || content.contains("${front"), message + "：" + path + " 存在未解析的变量"));

            // 断言：前端文件都在短横线目录下，不再出现无分隔的业务名
            String frontRoot = getFrontRoot(frontType);
            String pageDir = frontType == CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT
                    ? frontRoot + "pages-infra/demo03-student/" : frontRoot + "views/infra/demo03-student/";
            assertTrue(result.containsKey(frontRoot + "api/infra/demo03-student/index.ts"), message);
            assertTrue(result.containsKey(pageDir + "index.vue"), message);
            result.forEach((path, content) -> {
                if (!path.startsWith(frontRoot)) {
                    return;
                }
                assertTrue(path.startsWith(pageDir) || path.startsWith(frontRoot + "api/infra/demo03-student/"),
                        message + "：" + path);
                assertFalse(path.contains("demo03student"), message + "：" + path);
                assertFalse(content.contains("/demo03student"), message + "：" + path + " 仍引用无分隔的目录");
                // 接口 URL、权限标识保持后端的类名短横线写法，不受前端目录影响
                assertFalse(content.contains("/infra/demo03student"), message + "：" + path);
                assertFalse(content.contains("infra:demo03student:create"), message + "：" + path);
            });
            String api = result.get(frontRoot + "api/infra/demo03-student/index.ts");
            assertTrue(api.contains("/infra/demo03-student/"), message);
            String index = result.get(pageDir + "index.vue");
            if (frontType == CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT) {
                assertTrue(index.contains("from '@/api/infra/demo03-student'"), message);
                assertTrue(index.contains("/pages-infra/demo03-student/form/index"), message);
                assertTrue(result.containsKey(pageDir + "form/index.vue"), message);
                assertTrue(result.containsKey(pageDir + "detail/index.vue"), message);
                if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
                    assertTrue(result.containsKey(pageDir + "student-contact/form/index.vue"), message);
                    assertTrue(result.get(pageDir + "detail/index.vue")
                            .contains("/pages-infra/demo03-student/student-contact/form/index"), message);
                }
            } else if (frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS) {
                assertTrue(index.contains("from '@/api/infra/demo03-student'"), message);
                assertTrue(index.contains("from './modules/form.vue'"), message);
                assertTrue(result.containsKey(pageDir + "modules/form.vue"), message);
                assertVue3SubFiles(result, pageDir, templateType, message);
            } else {
                assertTrue(index.contains("from '#/api/infra/demo03-student'"), message);
                assertTrue(result.containsKey(pageDir + "modules/form.vue"), message);
                if (templateType != CodegenTemplateTypeEnum.ONE) {
                    assertTrue(result.containsKey(pageDir + "modules/student-contact-form.vue"), message);
                }
            }

            // 断言：Java 包名、接口 URL、权限标识、菜单路由不变，菜单的 component 指向短横线目录
            assertTrue(result.containsKey("yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/"
                    + "dal/dataobject/demo03student/InfraDemo03StudentDO.java"), message);
            String controller = result.get("yudao-module-infra/src/main/java/cn/iocoder/yudao/module/infra/"
                    + "controller/admin/demo03student/InfraDemo03StudentController.java");
            assertNotNull(controller, message);
            assertTrue(controller.contains("package cn.iocoder.yudao.module.infra.controller.admin.demo03student;"), message);
            assertTrue(controller.contains("@RequestMapping(\"/infra/demo03-student\")"), message);
            assertTrue(controller.contains("@PreAuthorize(\"@ss.hasPermission('infra:demo03-student:create')\")"), message);
            String sql = result.get("sql/sql.sql");
            assertTrue(sql.contains("'demo03-student', '', 'infra/demo03-student/index', 0, 'InfraDemo03Student'"), message);
            assertFalse(sql.contains("infra/demo03student"), message);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CodegenFrontTypeEnum.class, names = {"VUE2_ELEMENT_UI"})
    public void testExecute_multiWordFrontPath_legacy(CodegenFrontTypeEnum frontType) {
        // 调用
        Map<String, String> result = executeMultiWord(frontType, CodegenTemplateTypeEnum.ONE);
        // 断言：旧的 Vue2 模板保持原有目录，菜单的 component 与其一致
        assertTrue(result.containsKey("yudao-ui-admin-vue2/src/views/infra/demo03student/index.vue"));
        assertTrue(result.containsKey("yudao-ui-admin-vue2/src/api/infra/demo03student/index.js"));
        assertTrue(result.get("sql/sql.sql").contains("'infra/demo03student/index'"));
    }

    private Map<String, String> executeMultiWord(CodegenFrontTypeEnum frontType, CodegenTemplateTypeEnum templateType) {
        // 准备参数（主表）：表名、类名为多词且带数字，业务名为默认的全小写
        CodegenTableDO table = getTable("student").setFrontType(frontType.getType())
                .setTemplateType(templateType.getType())
                .setTableName("infra_demo03_student").setBusinessName("demo03student")
                .setClassName("InfraDemo03Student");
        if (templateType == CodegenTemplateTypeEnum.ONE) {
            return codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        }
        // 准备参数（子表）
        CodegenTableDO contactTable = getTable("contact").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        CodegenTableDO teacherTable = getTable("teacher").setFrontType(frontType.getType())
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setSubJoinColumnId(200L).setSubJoinMany(false);
        return codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contactTable, teacherTable),
                Arrays.asList(getColumnList("contact"), getColumnList("teacher")));
    }

    private static void assertVue3SubFiles(Map<String, String> result, String pageDir,
                                           CodegenTemplateTypeEnum templateType, String message) {
        if (templateType == CodegenTemplateTypeEnum.ONE) {
            return;
        }
        // 页面私有的子表组件放 modules/，文件名用子表类名的短横线写法
        assertTrue(result.containsKey(pageDir + "modules/student-contact-form.vue"), message);
        assertTrue(result.containsKey(pageDir + "modules/student-teacher-form.vue"), message);
        result.keySet().forEach(path -> assertFalse(path.contains("/components/"), message + "：" + path));
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            assertTrue(result.containsKey(pageDir + "modules/student-contact-list.vue"), message);
            assertTrue(result.get(pageDir + "index.vue")
                    .contains("import StudentContactList from './modules/student-contact-list.vue'"), message);
            assertTrue(result.get(pageDir + "modules/student-contact-list.vue")
                    .contains("import StudentContactForm from './student-contact-form.vue'"), message);
        } else {
            assertTrue(result.get(pageDir + "modules/form.vue")
                    .contains("import StudentContactForm from './student-contact-form.vue'"), message);
        }
    }

    /**
     * 导出生成结果，命令行加 {@code -Dcodegen.frontPathOutput=/path/to/dir} 启用，供查看多词目录的实际生成结果
     *
     * @param result 生成结果
     * @param name   导出目录名
     */
    private void exportResult(Map<String, String> result, String name) {
        String outputPath = System.getProperty("codegen.frontPathOutput");
        if (outputPath != null && !outputPath.trim().isEmpty()) {
            writeResult(result, outputPath + "/" + name);
        }
    }

    private static String getFrontRoot(CodegenFrontTypeEnum frontType) {
        if (frontType == CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS) {
            return "yudao-ui-admin-vue3/src/";
        }
        if (frontType == CodegenFrontTypeEnum.VUE3_ADMIN_UNIAPP_WOT) {
            return "yudao-ui-admin-uniapp/src/";
        }
        return "yudao-ui-admin-vben/src/";
    }

}
