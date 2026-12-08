package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CodegenEngine} 的 Vue3 + Element Plus 单元测试
 *
 * @author 芋道源码
 */
public class CodegenEngineVue3Test extends CodegenEngineAbstractTest {

    @Test
    public void testExecute_vue3_one() {
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 生成测试文件
        //writeResult(result, resourcesPath + "/vue3_one");
        // 断言
        assertResult(result, "/vue3_one");
    }

    @Test
    public void testExecute_vue3_one_importEnable() {
        // 开启 import 开关
        codegenProperties.setImportEnable(true);
        codegenEngine.initGlobalBindingMap();
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        assertResult(result, "/vue3_one_importEnable");
    }

    @Test
    public void testExecute_vue3_tree() {
        // 准备参数
        CodegenTableDO table = getTable("category")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType());
        List<CodegenColumnDO> columns = getColumnList("category");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 生成测试文件
        //writeResult(result, resourcesPath + "/vue3_tree");
        // 断言
        assertResult(result, "/vue3_tree");
//        writeFile(result, "/Users/yunai/test/demo66.zip");
    }

    @Test
    public void testExecute_vue3_master_normal() {
        testExecute_vue3_master(CodegenTemplateTypeEnum.MASTER_NORMAL, "/vue3_master_normal");
    }

    @Test
    public void testExecute_vue3_master_erp() {
        testExecute_vue3_master(CodegenTemplateTypeEnum.MASTER_ERP, "/vue3_master_erp");
    }

    @Test
    public void testExecute_vue3_master_inner() {
        testExecute_vue3_master(CodegenTemplateTypeEnum.MASTER_INNER, "/vue3_master_inner");
    }

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = {"ONE", "TREE", "MASTER_NORMAL", "MASTER_ERP", "MASTER_INNER"})
    public void testExecute_vue3_pageEntries(CodegenTemplateTypeEnum templateType) {
        // 调用
        boolean tree = templateType == CodegenTemplateTypeEnum.TREE;
        Map<String, String> result;
        if (tree) {
            CodegenTableDO table = getTable("category").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                    .setTemplateType(templateType.getType());
            result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("category"), null, null);
        } else if (templateType == CodegenTemplateTypeEnum.ONE) {
            CodegenTableDO table = getTable("student").setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                    .setTemplateType(templateType.getType());
            result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"), null, null);
        } else {
            result = executeMaster(templateType);
        }
        String root = "yudao-ui-admin-vue3/src/views/infra/demo/";
        String index = result.get(root + "index.vue");
        String form = result.get(root + (tree ? "Category" : "Student") + "Form.vue");

        // 断言：列表页的同职责入口与样本一致，不再使用对象式 API
        assertTrue(index.contains("async function handleRefresh() {"));
        assertTrue(index.contains("function handleForm(id?: number) {\n  return formRef.value?.open(id)\n}"));
        assertTrue(index.contains("@click=\"handleForm()\""));
        assertTrue(index.contains("@click=\"handleForm(scope.row.id)\""));
        assertTrue(index.contains("async function handleReset() {"));
        assertTrue(index.contains("onMounted(handleRefresh)"));
        result.forEach((path, content) -> {
            if (path.startsWith("yudao-ui-admin-vue3/")) {
                assertFalse(content.contains("Api."), path + "：不再使用对象式 API");
                assertFalse(content.contains("openForm"), path + "：新增和编辑入口统一为 handleForm");
                assertFalse(content.contains("getList()"), path + "：刷新入口统一为 handleRefresh");
            }
        });
        if (tree) {
            // 树表：展开或折叠全部，仍按 v-if 重建表格；没有分页参数
            assertTrue(index.contains("@click=\"handleToggleExpandAll\""));
            assertTrue(index.contains("/** 展开或折叠全部分类 */"));
            assertTrue(index.contains("v-if=\"refreshTable\""));
            assertTrue(index.contains("list.value = handleTree(data, 'id', 'parentId')"));
            assertTrue(index.contains("reactive<InfraCategoryListReqVO>({"));
            assertFalse(index.contains("pageNo"));
            assertFalse(index.contains("toggleExpandAll ="));
            assertTrue(form.contains("const data = await getCategoryList()"));
        } else {
            assertTrue(index.contains("reactive<InfraStudentPageReqVO>({"));
            assertTrue(index.contains("const data = await getStudentPage(queryParams)"));
        }

        // 断言：表单按入口编号加载，按已加载的编号选择新增或更新
        assertTrue(form.contains("async function open(id?: number) {"));
        assertTrue(form.contains("    formData.value.id = id\n    formLoading.value = true\n    try {\n      formData.value = await get"));
        assertTrue(form.contains("dialogVisible.value = false\n      throw error"));
        assertTrue(form.contains("    if (data.id) {\n      await update"));
        assertTrue(form.contains(":title=\"title\""));
        assertFalse(form.contains("formType"));
        assertFalse(form.contains("dialogTitle"));
        assertTrue(form.contains("const emit = defineEmits<{ success: [] }>()"));

        // 断言：主子表的本地行增删和独立保存的子表各自命名
        if (templateType == CodegenTemplateTypeEnum.MASTER_NORMAL || templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            String contactForm = result.get(root + "components/StudentContactForm.vue");
            assertTrue(contactForm.contains("/** 添加学生联系人 */\nfunction handleAdd() {"));
            assertTrue(contactForm.contains("/** 移除学生联系人 */\nfunction handleRemove(index: number) {"));
            assertTrue(contactForm.contains("@click=\"handleRemove($index)\""));
            assertTrue(contactForm.contains("await getStudentContactListByStudentId(val)"));
            String teacherForm = result.get(root + "components/StudentTeacherForm.vue");
            assertTrue(teacherForm.contains("const data = await getStudentTeacherByStudentId(val)"));
            assertTrue(form.contains("await studentContactFormRef.value!.validate()"));
            assertTrue(form.contains("data.studentContacts = studentContactFormRef.value!.getData()"));
            assertTrue(form.contains("data.studentTeacher = studentTeacherFormRef.value!.getData()"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            String contactList = result.get(root + "components/StudentContactList.vue");
            assertTrue(contactList.contains("return formRef.value?.open(id, props.studentId)"));
            assertTrue(contactList.contains("const data = await getStudentContactPage(queryParams)"));
            assertTrue(contactList.contains("await deleteStudentContact(id)"));
            String contactForm = result.get(root + "components/StudentContactForm.vue");
            assertTrue(contactForm.contains("async function open(id: number | undefined, studentId: number) {"));
            assertTrue(contactForm.contains("'新增'}学生联系人`)"));
            assertTrue(contactForm.contains("await updateStudentContact(data)"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            String contactList = result.get(root + "components/StudentContactList.vue");
            assertTrue(contactList.contains("list.value = await getStudentContactListByStudentId(props.studentId)"));
        }
    }

    private void testExecute_vue3_master(CodegenTemplateTypeEnum templateType,
                                         String path) {
        // 调用
        Map<String, String> result = executeMaster(templateType);
        // 断言
        assertResult(result, path);
    }

    private Map<String, String> executeMaster(CodegenTemplateTypeEnum templateType) {
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备参数（子表）
        CodegenTableDO contactTable = getTable("contact")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        // 准备参数（班主任）
        CodegenTableDO teacherTable = getTable("teacher")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");

        // 调用
        return codegenEngine.execute(DbType.MYSQL, table, columns,
                Arrays.asList(contactTable, teacherTable), Arrays.asList(contactColumns, teacherColumns));
    }

}
