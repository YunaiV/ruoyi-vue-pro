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
        String form = result.get(root + "modules/form.vue");
        // 断言：列表页的同职责入口与样本一致，不再使用对象式 API
        assertTrue(index.contains("async function handleRefresh() {"));
        assertTrue(index.contains(tree
                ? "function handleForm(id?: number, parentId?: number) {\n  return formRef.value?.open(id, parentId)\n}"
                : "function handleForm(id?: number) {\n  return formRef.value?.open(id)\n}"));
        assertTrue(index.contains("@click=\"handleForm()\""));
        assertTrue(index.contains("@click=\"handleForm(scope.row.id)\""));
        assertTrue(index.contains("async function handleReset() {"));
        assertTrue(index.contains("onMounted(handleRefresh)"));
        result.forEach((path, content) -> {
            if (path.startsWith("yudao-ui-admin-vue3/")) {
                assertFalse(content.contains("Api."), path + "：不再使用对象式 API");
                assertFalse(content.contains("openForm"), path + "：新增和编辑入口统一为 handleForm");
                assertFalse(content.contains("getList()"), path + "：刷新入口统一为 handleRefresh");
                assertFalse(content.contains("dateFormatter"), path + "：表格日期时间列统一用 dateTimeColumnFormatter");
            }
        });
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP || templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            // 子列表的日期时间列同样用 dateTimeColumnFormatter
            String contactList = result.get(root + "modules/student-contact-list.vue");
            assertTrue(contactList.contains("import { dateTimeColumnFormatter } from '@/utils/date'"));
            assertTrue(contactList.contains(":formatter=\"dateTimeColumnFormatter\""));
        }
        if (tree) {
            // 树表：展开或折叠全部逐行切换，不用 v-if 重建表格；没有分页参数
            assertTrue(index.contains("@click=\"handleToggleExpandAll\""));
            // 没有日期时间列时不导入 dateTimeColumnFormatter
            assertFalse(index.contains("dateTimeColumnFormatter"));
            assertTrue(index.contains("/** 展开或折叠全部分类 */"));
            assertTrue(index.contains("import type { FormInstance, TableInstance } from 'element-plus'"));
            assertTrue(index.contains("import { eachTree, handleTree } from '@/utils/tree'"));
            assertTrue(index.contains("    tableRef.value?.toggleRowExpansion(row, isExpandAll.value)"));
            assertTrue(index.contains("      ref=\"tableRef\"\n"));
            assertTrue(index.contains(":default-expand-all=\"isExpandAll\""));
            assertFalse(index.contains("refreshTable"));
            assertFalse(index.contains("nextTick"));
            // 树表：新增下级沿用 create 权限和同一表单，上级编号作为独立参数传入
            assertTrue(index.contains("@click=\"handleForm(undefined, scope.row.id)\"\n"
                    + "            v-hasPermi=\"['infra:category:create']\"\n          >\n            新增下级"));
            assertTrue(form.contains("async function open(id?: number, parentId?: number) {"));
            assertTrue(form.contains("  } else if (parentId !== undefined) {\n"
                    + "    // 新增下级时，预设上级分类\n    formData.value.parentId = parentId\n  }"));
            assertTrue(index.contains("list.value = handleTree(data, 'id', 'parentId')"));
            assertTrue(index.contains("reactive<InfraCategoryListReqVO>({"));
            assertFalse(index.contains("pageNo"));
            assertFalse(index.contains("toggleExpandAll ="));
            assertTrue(form.contains("const data = await getCategoryList()"));
        } else {
            assertTrue(index.contains("reactive<InfraStudentPageReqVO>({"));
            assertTrue(index.contains("const data = await getStudentPage(queryParams)"));
            // 表格日期时间列用 dateTimeColumnFormatter
            assertTrue(index.contains("import { dateTimeColumnFormatter } from '@/utils/date'"));
            assertTrue(index.contains(":formatter=\"dateTimeColumnFormatter\""));
            // 日期字段默认 Date，el-date-picker 的 v-model 接受 Date；不使用 Element Plus 不接受的 Dayjs
            String api = result.get("yudao-ui-admin-vue3/src/api/infra/demo/index.ts");
            assertTrue(api.contains("  birthday: Date // 出生日期"));
            assertTrue(api.contains("  createTime?: Date // 创建时间"));
            assertFalse(api.contains("string | number"));
            assertFalse(api.contains("Dayjs"));
        }

        // 断言：表单按入口编号加载，按已加载的编号选择新增或更新
        boolean subForm = templateType == CodegenTemplateTypeEnum.MASTER_NORMAL
                || templateType == CodegenTemplateTypeEnum.MASTER_INNER;
        if (!tree) {
            assertTrue(form.contains("async function open(id?: number) {"));
            assertFalse(index.contains("新增下级"));
        }
        if (subForm) {
            // 主表与子表在同一个加载边界内，子表加载结束前不能保存
            assertTrue(form.contains("    formData.value.id = id\n    formLoading.value = true\n    try {\n"
                    + "      await nextTick()\n      const [data] = await Promise.all([\n        getStudent(id),\n"
                    + "        studentContactFormRef.value!.load(id),\n        studentTeacherFormRef.value!.load(id)\n      ])\n"
                    + "      if (!data) {\n"));
        } else {
            assertTrue(form.contains("    formData.value.id = id\n    formLoading.value = true\n    try {\n      const data = await get"));
        }
        // 详情查无记录时先提示再关闭弹窗，不回填空表单
        assertTrue(form.contains("      if (!data) {\n        message.warning('记录不存在或已删除')\n"
                + "        dialogVisible.value = false\n        return\n      }\n      formData.value = data\n"), form);
        assertTrue(form.contains("dialogVisible.value = false\n      throw error"));
        // 字段校验失败或表单实例缺失时中止提交，其它异常继续抛出
        assertTrue(form.contains("  // 校验表单\n  const valid = await formRef.value?.validate(() => undefined)\n"
                + "  if (!valid) {\n    return\n  }\n"));
        assertFalse(form.contains("formRef.value!.validate("));
        assertTrue(form.contains("    if (data.id) {\n      await update"));
        assertTrue(form.contains(":title=\"title\""));
        assertFalse(form.contains("formType"));
        assertFalse(form.contains("dialogTitle"));
        assertTrue(form.contains("const emit = defineEmits<{ success: [] }>()"));

        // 断言：主子表的本地行增删和独立保存的子表各自命名
        if (subForm) {
            String contactForm = result.get(root + "modules/student-contact-form.vue");
            assertTrue(contactForm.contains("/** 添加学生联系人 */\nfunction handleAdd() {"));
            assertTrue(contactForm.contains("/** 移除学生联系人 */\nfunction handleRemove(index: number) {"));
            assertTrue(contactForm.contains("@click=\"handleRemove($index)\""));
            assertTrue(contactForm.contains("async function load(studentId: number) {"));
            assertTrue(contactForm.contains("formData.value = await getStudentContactListByStudentId(studentId)"));
            // 子表承诺返回 boolean，表单未挂载时按 false 拦截
            assertTrue(contactForm.contains("async function validate() {\n"
                    + "  return (await formRef.value?.validate(() => undefined)) ?? false\n}"));
            assertTrue(contactForm.contains("defineExpose({ load, validate, getData })"));
            assertFalse(contactForm.contains("defineProps"));
            String teacherForm = result.get(root + "modules/student-teacher-form.vue");
            assertTrue(teacherForm.contains("const data = await getStudentTeacherByStudentId(studentId)\n"
                    + "    // 未维护学生班主任时保留空表单\n    if (!data) {\n      return\n    }\n    formData.value = data"));
            assertTrue(form.contains("if (!(await studentContactFormRef.value?.validate())) {\n"
                    + "    subTabsName.value = 'studentContact'\n    return\n  }"));
            assertTrue(form.contains("<StudentContactForm ref=\"studentContactFormRef\" />"));
            assertTrue(form.contains("data.studentContacts = studentContactFormRef.value!.getData()"));
            assertTrue(form.contains("data.studentTeacher = studentTeacherFormRef.value!.getData()"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            // 主表 current-change(null) 归一化为未选中，子表按可选的关联编号绑定
            assertTrue(index.contains("const currentRow = ref<InfraStudentRespVO>()"));
            assertTrue(index.contains("function handleCurrentChange(row: InfraStudentRespVO | null) {\n"
                    + "  currentRow.value = row ?? undefined\n}"));
            assertTrue(index.contains("<StudentContactList :student-id=\"currentRow?.id\" />"));
            assertFalse(index.contains("currentRow.value = {}"));
            String contactList = result.get(root + "modules/student-contact-list.vue");
            assertTrue(contactList.contains("studentId?: number // 学生编号，未选中学生时为空"));
            assertTrue(contactList.contains("return formRef.value?.open(id, props.studentId)"));
            assertTrue(contactList.contains("const studentId = props.studentId\n  if (!studentId) {\n    return\n  }"));
            assertTrue(contactList.contains("const data = await getStudentContactPage({ ...queryParams, studentId })"));
            assertTrue(contactList.contains("    if (!studentId) {\n      list.value = []\n      total.value = 0\n      return\n    }"));
            assertTrue(contactList.contains("await deleteStudentContact(id)"));
            String contactForm = result.get(root + "modules/student-contact-form.vue");
            assertTrue(contactForm.contains("async function open(id: number | undefined, studentId: number) {"));
            assertTrue(contactForm.contains("'新增'}学生联系人`)"));
            assertTrue(contactForm.contains("await updateStudentContact(data)"));
            assertTrue(contactForm.contains("      const data = await getStudentContact(id)\n      if (!data) {\n"
                    + "        message.warning('记录不存在或已删除')\n        dialogVisible.value = false\n        return\n      }\n"
                    + "      formData.value = data\n"), contactForm);
            assertTrue(contactForm.contains("const valid = await formRef.value?.validate(() => undefined)\n"
                    + "  if (!valid) {\n    return\n  }\n"));
            String api = result.get("yudao-ui-admin-vue3/src/api/infra/demo/index.ts");
            assertTrue(api.contains("getStudentContactPage = async (params: PageParam & { studentId: number })"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            String contactList = result.get(root + "modules/student-contact-list.vue");
            assertTrue(contactList.contains("studentId?: number // 学生编号（主表的关联字段）"));
            assertTrue(contactList.contains("const studentId = props.studentId\n  if (!studentId) {\n    return\n  }"));
            assertTrue(contactList.contains("list.value = await getStudentContactListByStudentId(studentId)"));
            String teacherList = result.get(root + "modules/student-teacher-list.vue");
            // 一对一刷新时替换列表，不追加旧数据
            assertTrue(teacherList.contains("const data = await getStudentTeacherByStudentId(studentId)\n"
                    + "    list.value = data ? [data] : []"));
            assertFalse(teacherList.contains(".push("));
            String api = result.get("yudao-ui-admin-vue3/src/api/infra/demo/index.ts");
            assertTrue(api.contains("request.get<StudentTeacher | null>"));
        }
    }

    @ParameterizedTest
    @EnumSource(value = CodegenTemplateTypeEnum.class, names = {"MASTER_NORMAL", "MASTER_ERP", "MASTER_INNER"})
    public void testExecute_vue3_stringSubJoinColumn(CodegenTemplateTypeEnum templateType) {
        // 准备参数：子表的关联字段为字符串
        CodegenTableDO table = getTable("student")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(templateType.getType());
        CodegenTableDO contactTable = getTable("contact")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        contactColumns.stream().filter(column -> Long.valueOf(100L).equals(column.getId()))
                .forEach(column -> column.setJavaType("String"));

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, getColumnList("student"),
                Arrays.asList(contactTable), Arrays.asList(contactColumns));
        // 断言：前端关联编号的类型取自子表关联字段
        String api = result.get("yudao-ui-admin-vue3/src/api/infra/demo/index.ts");
        String root = "yudao-ui-admin-vue3/src/views/infra/demo/modules/";
        if (templateType == CodegenTemplateTypeEnum.MASTER_ERP) {
            assertTrue(api.contains("getStudentContactPage = async (params: PageParam & { studentId: string })"));
            assertTrue(result.get(root + "student-contact-list.vue").contains("studentId?: string"));
            assertTrue(result.get(root + "student-contact-form.vue")
                    .contains("async function open(id: number | undefined, studentId: string) {"));
        } else {
            assertTrue(api.contains("getStudentContactListByStudentId = async (studentId: string)"));
            assertTrue(result.get(root + "student-contact-form.vue").contains("async function load(studentId: string) {"));
        }
        if (templateType == CodegenTemplateTypeEnum.MASTER_INNER) {
            assertTrue(result.get(root + "student-contact-list.vue").contains("studentId?: string"));
        }
    }

    @Test
    public void testExecute_vue3_tree_customParentColumn() {
        // 准备参数：名称、上级字段分别为 title、superiorId
        CodegenTableDO table = getTable("category")
                .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType())
                .setTreeNameColumnId(31L).setTreeParentColumnId(32L);
        List<CodegenColumnDO> columns = getColumnList("category");
        columns.forEach(column -> {
            if (Long.valueOf(11L).equals(column.getId())) {
                column.setId(31L);
                column.setJavaField("title");
            } else if (Long.valueOf(22L).equals(column.getId())) {
                column.setId(32L);
                column.setJavaField("superiorId");
            }
        });

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言：新增下级的上级编号按树表元数据的上级字段命名和回填
        String root = "yudao-ui-admin-vue3/src/views/infra/demo/";
        String index = result.get(root + "index.vue");
        String form = result.get(root + "modules/form.vue");
        assertTrue(index.contains("function handleForm(id?: number, superiorId?: number) {\n"
                + "  return formRef.value?.open(id, superiorId)\n}"));
        assertTrue(index.contains("@click=\"handleForm(undefined, scope.row.id)\""));
        assertTrue(index.contains("list.value = handleTree(data, 'id', 'superiorId')"));
        assertTrue(form.contains("async function open(id?: number, superiorId?: number) {"));
        assertTrue(form.contains("  } else if (superiorId !== undefined) {\n"
                + "    // 新增下级时，预设上级分类\n    formData.value.superiorId = superiorId\n  }"));
        assertFalse(form.contains("parentId"));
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
