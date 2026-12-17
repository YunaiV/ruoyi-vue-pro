package cn.iocoder.yudao.module.infra.service.codegen.inner;

import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.DbType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CodegenEngine} 的 Vue3 + Vben5 + AntD + Schema 单元测试
 *
 * @author 芋道源码
 */
public class CodegenEngineVben5AntdSchemaTest extends CodegenEngineAbstractTest {

    private static final Integer FRONT_TYPE = CodegenFrontTypeEnum.VUE3_VBEN5_ANTD_SCHEMA.getType();

    @Test
    public void testExecute_one() {
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(FRONT_TYPE)
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        assertResult(result, "/vben5_antd_schema_one");
    }

    @Test
    public void testExecute_one_importEnable() {
        // 开启 import 开关
        codegenProperties.setImportEnable(true);
        codegenEngine.initGlobalBindingMap();
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(FRONT_TYPE)
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType());
        List<CodegenColumnDO> columns = getColumnList("student");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        assertResult(result, "/vben5_antd_schema_one_importEnable");
    }

    @Test
    public void testExecute_tree() {
        // 准备参数
        CodegenTableDO table = getTable("category")
                .setFrontType(FRONT_TYPE)
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType());
        List<CodegenColumnDO> columns = getColumnList("category");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
        // 断言
        assertResult(result, "/vben5_antd_schema_tree");
    }

    @Test
    public void testExecute_tree_customColumn() {
        // 调用：名称、上级字段分别为 title、superiorId
        Map<String, String> result = executeCustomTree(FRONT_TYPE);
        // 断言
        assertCustomTreeSchemaData(result);
    }

    @Test
    public void testExecute_master_normal() {
        testExecute_master(CodegenTemplateTypeEnum.MASTER_NORMAL, "/vben5_antd_schema_master_normal");
    }

    @Test
    public void testExecute_master_erp() {
        testExecute_master(CodegenTemplateTypeEnum.MASTER_ERP, "/vben5_antd_schema_master_erp");
    }

    @Test
    public void testExecute_master_inner() {
        testExecute_master(CodegenTemplateTypeEnum.MASTER_INNER, "/vben5_antd_schema_master_inner");
    }

    private void testExecute_master(CodegenTemplateTypeEnum templateType, String path) {
        // 准备参数
        CodegenTableDO table = getTable("student")
                .setFrontType(FRONT_TYPE)
                .setTemplateType(templateType.getType());
        List<CodegenColumnDO> columns = getColumnList("student");
        // 准备参数（子表）
        CodegenTableDO contactTable = getTable("contact")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(FRONT_TYPE)
                .setSubJoinColumnId(100L).setSubJoinMany(true);
        List<CodegenColumnDO> contactColumns = getColumnList("contact");
        // 准备参数（班主任）
        CodegenTableDO teacherTable = getTable("teacher")
                .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                .setFrontType(FRONT_TYPE)
                .setSubJoinColumnId(200L).setSubJoinMany(false);
        List<CodegenColumnDO> teacherColumns = getColumnList("teacher");

        // 调用
        Map<String, String> result = codegenEngine.execute(DbType.MYSQL, table, columns,
                Arrays.asList(contactTable, teacherTable), Arrays.asList(contactColumns, teacherColumns));
        // 断言
        assertResult(result, path);
    }

    /**
     * 执行名称、上级字段为非常规命名的树表，用于检查模板读取树表元数据，而不是写死 name、parentId
     */
    private Map<String, String> executeCustomTree(Integer frontType) {
        CodegenTableDO table = getTable("category")
                .setFrontType(frontType)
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
        return codegenEngine.execute(DbType.MYSQL, table, columns, null, null);
    }

    private static void assertCustomTreeSchemaData(Map<String, String> result) {
        String path = "yudao-ui-admin-vben/src/views/infra/demo/data.ts";
        String data = result.get(path);
        assertNotNull(data, path + "：未生成 data.ts");
        // 虚拟根节点的名称属性、handleTree 的上级字段来自树表元数据，且只对根节点做类型断言
        assertTrue(data.contains("data.unshift({ id: 0, title: '顶级分类' } as InfraCategoryRespVO);"),
                path + "：虚拟根节点应使用名称字段 title\n" + data);
        assertTrue(data.contains("handleTree(data, 'id', 'superiorId')"),
                path + "：handleTree 应使用上级字段 superiorId\n" + data);
        assertTrue(data.contains("labelField: 'title'"), path + "：labelField 应使用名称字段 title\n" + data);
        assertFalse(data.contains("Partial<InfraCategoryRespVO>[]"), path + "：不应把整个列表放宽为 Partial\n" + data);
    }

}
