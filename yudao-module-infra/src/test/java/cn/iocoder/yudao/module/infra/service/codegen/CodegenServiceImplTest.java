package cn.iocoder.yudao.module.infra.service.codegen;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.CodegenCreateListReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.CodegenUpdateReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.column.CodegenColumnSaveReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.table.CodegenTablePageReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.codegen.vo.table.DatabaseTableRespVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.codegen.CodegenTableDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.db.DataSourceConfigDO;
import cn.iocoder.yudao.module.infra.dal.mysql.codegen.CodegenColumnMapper;
import cn.iocoder.yudao.module.infra.dal.mysql.codegen.CodegenTableMapper;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenColumnHtmlTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenColumnListConditionEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenFrontTypeEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenSceneEnum;
import cn.iocoder.yudao.module.infra.enums.codegen.CodegenTemplateTypeEnum;
import cn.iocoder.yudao.module.infra.framework.codegen.config.CodegenProperties;
import cn.iocoder.yudao.module.infra.service.codegen.inner.CodegenBuilder;
import cn.iocoder.yudao.module.infra.service.codegen.inner.CodegenEngine;
import cn.iocoder.yudao.module.infra.service.db.DataSourceConfigService;
import cn.iocoder.yudao.module.infra.service.db.DatabaseTableService;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.generator.config.po.TableField;
import com.baomidou.mybatisplus.generator.config.po.TableInfo;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.*;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link CodegenServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(CodegenServiceImpl.class)
public class CodegenServiceImplTest extends BaseDbUnitTest {

    @Resource
    private CodegenServiceImpl codegenService;

    @Resource
    private CodegenTableMapper codegenTableMapper;
    @Resource
    private CodegenColumnMapper codegenColumnMapper;

    @MockitoBean
    private DatabaseTableService databaseTableService;
    @MockitoBean
    private DataSourceConfigService dataSourceConfigService;

    @MockitoBean
    private CodegenBuilder codegenBuilder;
    @MockitoBean
    private CodegenEngine codegenEngine;

    @MockitoBean
    private CodegenProperties codegenProperties;

    @Test
    public void testCreateCodegenList() {
        // 准备参数
        String author = randomString();
        CodegenCreateListReqVO reqVO = randomPojo(CodegenCreateListReqVO.class,
                o -> o.setDataSourceConfigId(1L).setTableNames(Collections.singletonList("t_yunai")));
        // mock 方法（TableInfo）
        TableInfo tableInfo = mock(TableInfo.class);
        when(databaseTableService.getTable(eq(1L), eq("t_yunai")))
                .thenReturn(tableInfo);
        when(tableInfo.getComment()).thenReturn("芋艿");
        // mock 方法（TableInfo fields）
        TableField field01 = mock(TableField.class);
        when(field01.getComment()).thenReturn("主键");
        TableField field02 = mock(TableField.class);
        when(field02.getComment()).thenReturn("名字");
        List<TableField> fields = Arrays.asList(field01, field02);
        when(tableInfo.getFields()).thenReturn(fields);
        // mock 方法（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class);
        when(codegenBuilder.buildTable(same(tableInfo))).thenReturn(table);
        // mock 方法（CodegenColumnDO）
        List<CodegenColumnDO> columns = randomPojoList(CodegenColumnDO.class);
        when(codegenBuilder.buildColumns(eq(table.getId()), same(fields)))
                .thenReturn(columns);
        // mock 方法（CodegenProperties）
        when(codegenProperties.getFrontType()).thenReturn(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType());

        // 调用
        List<Long> result = codegenService.createCodegenList(author, reqVO);
        // 断言
        assertEquals(1, result.size());
        // 断言（CodegenTableDO）
        CodegenTableDO dbTable = codegenTableMapper.selectList().get(0);
        assertPojoEquals(table, dbTable);
        assertEquals(1L, dbTable.getDataSourceConfigId());
        assertEquals(CodegenSceneEnum.ADMIN.getScene(), dbTable.getScene());
        assertEquals(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType(), dbTable.getFrontType());
        assertEquals(author, dbTable.getAuthor());
        // 断言（CodegenColumnDO）
        List<CodegenColumnDO> dbColumns = codegenColumnMapper.selectList();
        assertEquals(columns.size(), dbColumns.size());
        Map<Long, CodegenColumnDO> dbColumnMap = convertMap(dbColumns, CodegenColumnDO::getId);
        assertTrue(dbColumnMap.get(columns.get(0).getId()).getPrimaryKey());
        columns.forEach(column -> assertPojoEquals(column, dbColumnMap.get(column.getId())));
    }

    @Test
    public void testValidateTableInfo() {
        // 情况一
        assertServiceException(() -> codegenService.validateTableInfo(null),
                CODEGEN_IMPORT_TABLE_NULL);
        // 情况二
        TableInfo tableInfo = mock(TableInfo.class);
        assertServiceException(() -> codegenService.validateTableInfo(tableInfo),
                CODEGEN_TABLE_INFO_TABLE_COMMENT_IS_NULL);
        // 情况三
        when(tableInfo.getComment()).thenReturn("芋艿");
        assertServiceException(() -> codegenService.validateTableInfo(tableInfo),
                CODEGEN_IMPORT_COLUMNS_NULL);
        // 情况四
        TableField field = mock(TableField.class);
        when(field.getName()).thenReturn("name");
        when(tableInfo.getFields()).thenReturn(Collections.singletonList(field));
        assertServiceException(() -> codegenService.validateTableInfo(tableInfo),
                CODEGEN_TABLE_INFO_COLUMN_COMMENT_IS_NULL, field.getName());
    }

    @Test
    public void testUpdateCodegen_notExists() {
        // 准备参数
        CodegenUpdateReqVO updateReqVO = randomPojo(CodegenUpdateReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> codegenService.updateCodegen(updateReqVO),
                CODEGEN_TABLE_NOT_EXISTS);
    }

    @Test
    public void testUpdateCodegen_sub_masterNotExists() {
        // mock 数据
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table);
        // 准备参数
        CodegenUpdateReqVO updateReqVO = randomPojo(CodegenUpdateReqVO.class,
                o -> o.getTable().setId(table.getId())
                        .setTemplateType(CodegenTemplateTypeEnum.SUB.getType()));

        // 调用，并断言异常
        assertServiceException(() -> codegenService.updateCodegen(updateReqVO),
                CODEGEN_MASTER_TABLE_NOT_EXISTS, updateReqVO.getTable().getMasterTableId());
    }

    @Test
    public void testUpdateCodegen_sub_columnNotExists() {
        // mock 数据
        CodegenTableDO subTable = randomPojo(CodegenTableDO.class,
                o -> o.setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(subTable);
        // mock 数据（master）
        CodegenTableDO masterTable = randomPojo(CodegenTableDO.class,
                o -> o.setTemplateType(CodegenTemplateTypeEnum.MASTER_ERP.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(masterTable);
        // 准备参数
        CodegenUpdateReqVO updateReqVO = randomPojo(CodegenUpdateReqVO.class,
                o -> o.getTable().setId(subTable.getId())
                        .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                        .setMasterTableId(masterTable.getId()));

        // 调用，并断言异常
        assertServiceException(() -> codegenService.updateCodegen(updateReqVO),
                CODEGEN_SUB_COLUMN_NOT_EXISTS, updateReqVO.getTable().getSubJoinColumnId());
    }

    @Test
    public void testUpdateCodegen_tree_columnNotExists() {
        // mock 数据
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setTemplateType(CodegenTemplateTypeEnum.TREE.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table);
        CodegenColumnDO parentColumn = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(parentColumn);
        // mock 数据（其它表的字段）
        CodegenColumnDO otherColumn = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId() + 1));
        codegenColumnMapper.insert(otherColumn);
        // 准备参数（树表名称字段属于其它表，即使出现在提交的字段列表中，也不能通过）
        CodegenUpdateReqVO updateReqVO = randomPojo(CodegenUpdateReqVO.class,
                o -> o.getTable().setId(table.getId())
                        .setTemplateType(CodegenTemplateTypeEnum.TREE.getType())
                        .setTreeParentColumnId(parentColumn.getId())
                        .setTreeNameColumnId(otherColumn.getId()));
        updateReqVO.setColumns(Arrays.asList(
                randomPojo(CodegenColumnSaveReqVO.class, o -> o.setId(parentColumn.getId()).setTableId(table.getId())),
                randomPojo(CodegenColumnSaveReqVO.class, o -> o.setId(otherColumn.getId()).setTableId(table.getId()))));

        // 调用，并断言异常
        assertServiceException(() -> codegenService.updateCodegen(updateReqVO),
                CODEGEN_TREE_COLUMN_NOT_EXISTS, otherColumn.getId());
        // 断言：表定义、字段定义未被修改
        assertPojoEquals(table, codegenTableMapper.selectById(table.getId()));
        assertPojoEquals(parentColumn, codegenColumnMapper.selectById(parentColumn.getId()));
        assertPojoEquals(otherColumn, codegenColumnMapper.selectById(otherColumn.getId()));
    }

    @Test
    public void testUpdateCodegen_tree_success() {
        // mock 数据
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setTemplateType(CodegenTemplateTypeEnum.TREE.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table);
        CodegenColumnDO parentColumn = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(parentColumn);
        CodegenColumnDO nameColumn = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(nameColumn);
        // 准备参数（带 @Pattern、@InEnum 的字段随机生成为 null，需显式设置）
        CodegenUpdateReqVO updateReqVO = randomPojo(CodegenUpdateReqVO.class,
                o -> o.getTable().setId(table.getId())
                        .setTemplateType(CodegenTemplateTypeEnum.TREE.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                        .setModuleName("infra").setBusinessName("category").setClassName("InfraCategory")
                        .setTreeParentColumnId(parentColumn.getId())
                        .setTreeNameColumnId(nameColumn.getId()));
        CodegenColumnSaveReqVO nameColumnVO = randomPojo(CodegenColumnSaveReqVO.class,
                o -> o.setId(nameColumn.getId()).setTableId(table.getId())
                        .setListOperationCondition(CodegenColumnListConditionEnum.LIKE.getCondition())
                        .setHtmlType(CodegenColumnHtmlTypeEnum.INPUT.getType()));
        updateReqVO.setColumns(Collections.singletonList(nameColumnVO));

        // 调用
        codegenService.updateCodegen(updateReqVO);
        // 断言
        CodegenTableDO dbTable = codegenTableMapper.selectById(table.getId());
        assertPojoEquals(updateReqVO.getTable(), dbTable);
        assertEquals(parentColumn.getId(), dbTable.getTreeParentColumnId());
        assertEquals(nameColumn.getId(), dbTable.getTreeNameColumnId());
        assertPojoEquals(nameColumnVO, codegenColumnMapper.selectById(nameColumn.getId()));
    }

    @Test
    public void testUpdateCodegen_success() {
        // mock 数据
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setTemplateType(CodegenTemplateTypeEnum.ONE.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table);
        CodegenColumnDO column01 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(column01);
        CodegenColumnDO column02 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(column02);
        // 准备参数（带 @Pattern、@InEnum 的字段随机生成为 null，需显式设置）
        CodegenUpdateReqVO updateReqVO = randomPojo(CodegenUpdateReqVO.class,
                o -> o.getTable().setId(table.getId())
                        .setTemplateType(CodegenTemplateTypeEnum.ONE.getType())
                        .setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setFrontType(CodegenFrontTypeEnum.VUE3_ELEMENT_PLUS.getType())
                        .setModuleName("infra").setBusinessName("codegen").setClassName("CodegenTable"));
        CodegenColumnSaveReqVO columnVO01 = randomPojo(CodegenColumnSaveReqVO.class,
                o -> o.setId(column01.getId()).setTableId(table.getId())
                        .setListOperationCondition(CodegenColumnListConditionEnum.LIKE.getCondition())
                        .setHtmlType(CodegenColumnHtmlTypeEnum.INPUT.getType()));
        CodegenColumnSaveReqVO columnVO02 = randomPojo(CodegenColumnSaveReqVO.class,
                o -> o.setId(column02.getId()).setTableId(table.getId())
                        .setListOperationCondition(CodegenColumnListConditionEnum.EQ.getCondition())
                        .setHtmlType(CodegenColumnHtmlTypeEnum.SELECT.getType()));
        updateReqVO.setColumns(Arrays.asList(columnVO01, columnVO02));

        // 调用
        codegenService.updateCodegen(updateReqVO);
        // 断言
        CodegenTableDO dbTable = codegenTableMapper.selectById(table.getId());
        assertPojoEquals(updateReqVO.getTable(), dbTable);
        List<CodegenColumnDO> dbColumns = codegenColumnMapper.selectList();
        assertEquals(2, dbColumns.size());
        Map<Long, CodegenColumnDO> dbColumnMap = convertMap(dbColumns, CodegenColumnDO::getId);
        assertPojoEquals(columnVO01, dbColumnMap.get(columnVO01.getId()));
        assertPojoEquals(columnVO02, dbColumnMap.get(columnVO02.getId()));
    }

    @Test
    public void testSyncCodegenFromDB() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class, o -> o.setTableName("t_yunai")
                .setDataSourceConfigId(1L).setScene(CodegenSceneEnum.ADMIN.getScene())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO：id 保留不变、name 修改注释并后移、remark 已从数据库删除）
        CodegenColumnDO idColumn = buildSyncColumn(table.getId(), "id", "BIGINT", "编号", false, true, 1);
        codegenColumnMapper.insert(idColumn);
        CodegenColumnDO nameColumn = buildSyncColumn(table.getId(), "name", "VARCHAR", "名字", true, false, 2)
                .setJavaField("userName").setDictType("user_name"); // 用户修改过的配置
        codegenColumnMapper.insert(nameColumn);
        CodegenColumnDO remarkColumn = buildSyncColumn(table.getId(), "remark", "VARCHAR", "备注", true, false, 3);
        codegenColumnMapper.insert(remarkColumn);
        // 准备参数
        Long tableId = table.getId();
        // mock 方法（TableInfo：id、category、name 三个字段）
        TableInfo tableInfo = mock(TableInfo.class);
        when(databaseTableService.getTable(eq(1L), eq("t_yunai"))).thenReturn(tableInfo);
        when(tableInfo.getComment()).thenReturn("芋艿");
        when(tableInfo.isHavePrimaryKey()).thenReturn(true);
        List<TableField> fields = new ArrayList<>(Arrays.asList(mockTableField("编号"),
                mockTableField("分类"), mockTableField("姓名")));
        when(tableInfo.getFields()).thenReturn(fields);
        // mock 方法（按数据库全部字段构建，序号从 1 开始）
        CodegenColumnDO newIdColumn = buildSyncColumn(table.getId(), "id", "BIGINT", "编号", false, true, 1);
        CodegenColumnDO newCategoryColumn = buildSyncColumn(table.getId(), "category", "INTEGER", "分类", true, false, 2);
        CodegenColumnDO newNameColumn = buildSyncColumn(table.getId(), "name", "VARCHAR", "姓名", true, false, 3);
        when(codegenBuilder.buildColumns(eq(tableId), same(fields)))
                .thenReturn(Arrays.asList(newIdColumn, newCategoryColumn, newNameColumn));

        // 调用
        codegenService.syncCodegenFromDB(tableId);
        // 断言
        List<CodegenColumnDO> dbColumns = codegenColumnMapper.selectListByTableId(tableId);
        assertEquals(3, dbColumns.size());
        // 断言：全表顺序与数据库一致（selectListByTableId 按 ordinalPosition 升序）
        assertEquals(Arrays.asList("id", "category", "name"), convertList(dbColumns, CodegenColumnDO::getColumnName));
        assertEquals(Arrays.asList(1, 2, 3), convertList(dbColumns, CodegenColumnDO::getOrdinalPosition));
        Map<String, CodegenColumnDO> dbColumnMap = convertMap(dbColumns, CodegenColumnDO::getColumnName);
        // 断言：id 未变化，保持原记录
        assertPojoEquals(idColumn, dbColumnMap.get("id"));
        // 断言：name 保留编号和用户配置，只更新注释和顺序
        // （updater、updateTime 为 INSERT_UPDATE 自动填充的审计字段，updateById 时由框架重写，不属于业务状态）
        CodegenColumnDO dbNameColumn = dbColumnMap.get("name");
        assertPojoEquals(nameColumn, dbNameColumn, "columnComment", "ordinalPosition", "updater", "updateTime");
        assertEquals(nameColumn.getId(), dbNameColumn.getId());
        assertEquals("userName", dbNameColumn.getJavaField());
        assertEquals("user_name", dbNameColumn.getDictType());
        assertEquals("姓名", dbNameColumn.getColumnComment());
        assertEquals(3, dbNameColumn.getOrdinalPosition());
        // 断言：category 新增，remark 删除
        assertPojoEquals(newCategoryColumn, dbColumnMap.get("category"));
        assertNull(dbColumnMap.get("remark"));
    }

    @Test
    public void testSyncCodegenFromDB_noneChange() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class, o -> o.setTableName("t_yunai")
                .setDataSourceConfigId(1L).setScene(CodegenSceneEnum.ADMIN.getScene())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO：按导入时的序号，从 1 开始）
        CodegenColumnDO idColumn = buildSyncColumn(table.getId(), "id", "BIGINT", "编号", false, true, 1);
        codegenColumnMapper.insert(idColumn);
        CodegenColumnDO nameColumn = buildSyncColumn(table.getId(), "name", "VARCHAR", "名字", true, false, 2)
                .setJavaField("userName");
        codegenColumnMapper.insert(nameColumn);
        // 准备参数
        Long tableId = table.getId();
        // mock 方法（TableInfo）
        TableInfo tableInfo = mock(TableInfo.class);
        when(databaseTableService.getTable(eq(1L), eq("t_yunai"))).thenReturn(tableInfo);
        when(tableInfo.getComment()).thenReturn("芋艿");
        when(tableInfo.isHavePrimaryKey()).thenReturn(true);
        List<TableField> fields = new ArrayList<>(Arrays.asList(mockTableField("编号"), mockTableField("名字")));
        when(tableInfo.getFields()).thenReturn(fields);
        // mock 方法（构建结果与已有字段结构一致）
        when(codegenBuilder.buildColumns(eq(tableId), same(fields))).thenReturn(Arrays.asList(
                buildSyncColumn(tableId, "id", "BIGINT", "编号", false, true, 1),
                buildSyncColumn(tableId, "name", "VARCHAR", "名字", true, false, 2)));

        // 调用，并断言异常
        assertServiceException(() -> codegenService.syncCodegenFromDB(tableId), CODEGEN_SYNC_NONE_CHANGE);
        // 断言：字段保持原样
        List<CodegenColumnDO> dbColumns = codegenColumnMapper.selectListByTableId(tableId);
        assertEquals(2, dbColumns.size());
        assertPojoEquals(idColumn, dbColumns.get(0));
        assertPojoEquals(nameColumn, dbColumns.get(1));
    }

    @Test
    public void testSyncCodegenFromDB_dataTypeChangeKeepJavaType() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class, o -> o.setTableName("t_yunai")
                .setDataSourceConfigId(1L).setScene(CodegenSceneEnum.ADMIN.getScene())
                .setTemplateType(CodegenTemplateTypeEnum.ONE.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO：status 原为 TINYINT，用户手动把 Java 类型改为 Boolean）
        CodegenColumnDO idColumn = buildSyncColumn(table.getId(), "id", "BIGINT", "编号", false, true, 1)
                .setJavaType("Long");
        codegenColumnMapper.insert(idColumn);
        CodegenColumnDO statusColumn = buildSyncColumn(table.getId(), "status", "TINYINT", "状态", false, false, 2)
                .setJavaType("Boolean").setJavaField("enabled");
        codegenColumnMapper.insert(statusColumn);
        // 准备参数
        Long tableId = table.getId();
        // mock 方法（TableInfo）
        TableInfo tableInfo = mock(TableInfo.class);
        when(databaseTableService.getTable(eq(1L), eq("t_yunai"))).thenReturn(tableInfo);
        when(tableInfo.getComment()).thenReturn("芋艿");
        when(tableInfo.isHavePrimaryKey()).thenReturn(true);
        List<TableField> fields = new ArrayList<>(Arrays.asList(mockTableField("编号"), mockTableField("状态")));
        when(tableInfo.getFields()).thenReturn(fields);
        // mock 方法（数据库中 status 改为 SMALLINT，可为空，默认映射为 Integer）
        when(codegenBuilder.buildColumns(eq(tableId), same(fields))).thenReturn(Arrays.asList(
                buildSyncColumn(tableId, "id", "BIGINT", "编号", false, true, 1).setJavaType("Long"),
                buildSyncColumn(tableId, "status", "SMALLINT", "状态", true, false, 2).setJavaType("Integer")));

        // 调用
        codegenService.syncCodegenFromDB(tableId);
        // 断言：status 保留编号与用户配置的 Java 类型、属性名，仅更新数据库结构字段
        List<CodegenColumnDO> dbColumns = codegenColumnMapper.selectListByTableId(tableId);
        assertEquals(2, dbColumns.size());
        assertPojoEquals(idColumn, dbColumns.get(0));
        CodegenColumnDO dbStatusColumn = dbColumns.get(1);
        assertPojoEquals(statusColumn, dbStatusColumn, "dataType", "nullable", "updater", "updateTime");
        assertEquals(statusColumn.getId(), dbStatusColumn.getId());
        assertEquals("Boolean", dbStatusColumn.getJavaType());
        assertEquals("enabled", dbStatusColumn.getJavaField());
        assertEquals("SMALLINT", dbStatusColumn.getDataType());
        assertTrue(dbStatusColumn.getNullable());
    }

    @Test
    public void testSyncCodegenFromDB_deleteTreeColumn() {
        // mock 数据（CodegenTableDO、CodegenColumnDO：树表的父编号字段 parent_id 将被删除）
        CodegenTableDO table = randomPojo(CodegenTableDO.class, o -> o.setTableName("t_yunai")
                .setDataSourceConfigId(1L).setScene(CodegenSceneEnum.ADMIN.getScene())
                .setTemplateType(CodegenTemplateTypeEnum.TREE.getType()));
        codegenTableMapper.insert(table);
        CodegenColumnDO nameColumn = buildSyncColumn(table.getId(), "name", "VARCHAR", "名字", true, false, 1);
        codegenColumnMapper.insert(nameColumn);
        CodegenColumnDO parentColumn = buildSyncColumn(table.getId(), "parent_id", "BIGINT", "父编号", true, false, 2);
        codegenColumnMapper.insert(parentColumn);
        codegenTableMapper.updateById(new CodegenTableDO().setId(table.getId())
                .setTreeNameColumnId(nameColumn.getId()).setTreeParentColumnId(parentColumn.getId()));
        // 准备参数
        Long tableId = table.getId();
        // mock 方法（TableInfo：只剩 name，并新增 category）
        TableInfo tableInfo = mock(TableInfo.class);
        when(databaseTableService.getTable(eq(1L), eq("t_yunai"))).thenReturn(tableInfo);
        when(tableInfo.getComment()).thenReturn("芋艿");
        when(tableInfo.isHavePrimaryKey()).thenReturn(true);
        List<TableField> fields = new ArrayList<>(Arrays.asList(mockTableField("名字"), mockTableField("分类")));
        when(tableInfo.getFields()).thenReturn(fields);
        when(codegenBuilder.buildColumns(eq(tableId), same(fields))).thenReturn(Arrays.asList(
                buildSyncColumn(tableId, "name", "VARCHAR", "名字", true, false, 1),
                buildSyncColumn(tableId, "category", "INTEGER", "分类", true, false, 2)));

        // 调用，并断言异常
        assertServiceException(() -> codegenService.syncCodegenFromDB(tableId),
                CODEGEN_SYNC_DELETE_COLUMN_REFERENCED, "parent_id");
        // 断言：字段未被新增、删除
        List<CodegenColumnDO> dbColumns = codegenColumnMapper.selectListByTableId(tableId);
        assertEquals(2, dbColumns.size());
        assertPojoEquals(nameColumn, dbColumns.get(0));
        assertPojoEquals(parentColumn, dbColumns.get(1));
    }

    /**
     * 构建同步用例的字段，只固定数据库结构属性
     *
     * javaField 等用户配置保持随机，用于验证同步后是否被保留。id 置空，插入时由数据库分配。
     */
    private static CodegenColumnDO buildSyncColumn(Long tableId, String columnName, String dataType,
                                                   String columnComment, boolean nullable, boolean primaryKey,
                                                   int ordinalPosition) {
        return randomPojo(CodegenColumnDO.class, o -> o.setId(null).setTableId(tableId)
                .setColumnName(columnName).setDataType(dataType).setColumnComment(columnComment)
                .setNullable(nullable).setPrimaryKey(primaryKey).setOrdinalPosition(ordinalPosition));
    }

    /**
     * 模拟数据库字段，只设置注释，满足导入校验对字段注释非空的要求
     */
    private static TableField mockTableField(String comment) {
        TableField field = mock(TableField.class);
        when(field.getComment()).thenReturn(comment);
        return field;
    }

    @Test
    public void testDeleteCodegen_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> codegenService.deleteCodegen(randomLongId()),
                CODEGEN_TABLE_NOT_EXISTS);
    }

    @Test
    public void testDeleteCodegen_success() {
        // mock 数据
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table);
        CodegenColumnDO column = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(column);
        // 准备参数
        Long tableId = table.getId();

        // 调用
        codegenService.deleteCodegen(tableId);
        // 断言
        assertNull(codegenTableMapper.selectById(tableId));
        assertEquals(0, codegenColumnMapper.selectList().size());
    }

    @Test
    public void testDeleteCodegenList_success() {
        // mock 数据
        CodegenTableDO table01 = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table01);
        CodegenTableDO table02 = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table02);
        CodegenColumnDO column01 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table01.getId()));
        codegenColumnMapper.insert(column01);
        CodegenColumnDO column02 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table02.getId()));
        codegenColumnMapper.insert(column02);
        // mock 数据（不在删除范围内的表和字段）
        CodegenTableDO table03 = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table03);
        CodegenColumnDO column03 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table03.getId()));
        codegenColumnMapper.insert(column03);
        // 准备参数
        List<Long> tableIds = Arrays.asList(table01.getId(), table02.getId());

        // 调用
        codegenService.deleteCodegenList(tableIds);
        // 断言
        assertNull(codegenTableMapper.selectById(table01.getId()));
        assertNull(codegenTableMapper.selectById(table02.getId()));
        assertNotNull(codegenTableMapper.selectById(table03.getId()));
        List<CodegenColumnDO> columns = codegenColumnMapper.selectList();
        assertEquals(1, columns.size());
        assertPojoEquals(column03, columns.get(0));
    }

    @Test
    public void testGetCodegenTableListByDataSourceConfigId() {
        // mock 数据
        CodegenTableDO table01 = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table01);
        CodegenTableDO table02 = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(table02);
        // 准备参数
        Long dataSourceConfigId = table01.getDataSourceConfigId();

        // 调用
        List<CodegenTableDO> result = codegenService.getCodegenTableListByDataSourceConfigId(dataSourceConfigId);
        // 断言
        assertEquals(1, result.size());
        assertPojoEquals(table01, result.get(0));
    }

    @Test
    public void testGetCodegenTablePage() {
        // mock 数据
        CodegenTableDO tableDO = randomPojo(CodegenTableDO.class, o -> {
            o.setTableName("t_yunai");
            o.setTableComment("芋艿");
            o.setClassName("SystemYunai");
            o.setCreateTime(buildTime(2021, 3, 10));
        }).setScene(CodegenSceneEnum.ADMIN.getScene());
        codegenTableMapper.insert(tableDO);
        // 测试 tableName 不匹配
        codegenTableMapper.insert(cloneIgnoreId(tableDO, o -> o.setTableName(randomString())));
        // 测试 tableComment 不匹配
        codegenTableMapper.insert(cloneIgnoreId(tableDO, o -> o.setTableComment(randomString())));
        // 测试 className 不匹配
        codegenTableMapper.insert(cloneIgnoreId(tableDO, o -> o.setClassName(randomString())));
        // 测试 createTime 不匹配
        codegenTableMapper.insert(cloneIgnoreId(tableDO, o -> o.setCreateTime(buildTime(2021, 4, 10))));
        // 准备参数
        CodegenTablePageReqVO reqVO = new CodegenTablePageReqVO();
        reqVO.setTableName("yunai");
        reqVO.setTableComment("芋");
        reqVO.setClassName("Yunai");
        reqVO.setCreateTime(buildBetweenTime(2021, 3, 1, 2021, 3, 31));

        // 调用
        PageResult<CodegenTableDO> pageResult = codegenService.getCodegenTablePage(reqVO);
        // 断言：只查到了一条符合条件的
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(tableDO, pageResult.getList().get(0));
    }

    @Test
    public void testGetCodegenTable() {
        // mock 数据
        CodegenTableDO tableDO = randomPojo(CodegenTableDO.class, o -> o.setScene(CodegenSceneEnum.ADMIN.getScene()));
        codegenTableMapper.insert(tableDO);
        // 准备参数
        Long id = tableDO.getId();

        // 调用
        CodegenTableDO result = codegenService.getCodegenTable(id);
        // 断言
        assertPojoEquals(tableDO, result);
    }

    @Test
    public void testGetCodegenColumnListByTableId() {
        // mock 数据
        CodegenColumnDO column01 = randomPojo(CodegenColumnDO.class);
        codegenColumnMapper.insert(column01);
        CodegenColumnDO column02 = randomPojo(CodegenColumnDO.class);
        codegenColumnMapper.insert(column02);
        // 准备参数
        Long tableId = column01.getTableId();

        // 调用
        List<CodegenColumnDO> result = codegenService.getCodegenColumnListByTableId(tableId);
        // 断言
        assertEquals(1, result.size());
        assertPojoEquals(column01, result.get(0));
    }

    @Test
    public void testGenerateCodes_tableNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> codegenService.generateCodes(randomLongId()),
                CODEGEN_TABLE_NOT_EXISTS);
    }

    @Test
    public void testGenerateCodes_columnNotExists() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.MASTER_NORMAL.getType()));
        codegenTableMapper.insert(table);
        // 准备参数
        Long tableId = table.getId();

        // 调用，并断言异常
        assertServiceException(() -> codegenService.generateCodes(tableId),
                CODEGEN_COLUMN_NOT_EXISTS);
    }

    @Test
    public void testGenerateCodes_sub_tableNotExists() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.MASTER_NORMAL.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO）
        CodegenColumnDO column01 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(column01);
        // 准备参数
        Long tableId = table.getId();

        // 调用，并断言异常
        assertServiceException(() -> codegenService.generateCodes(tableId),
                CODEGEN_MASTER_GENERATION_FAIL_NO_SUB_TABLE);
    }

    @Test
    public void testGenerateCodes_sub_columnNotExists() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.MASTER_NORMAL.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO）
        CodegenColumnDO column01 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(column01);
        // mock 数据（sub CodegenTableDO）
        CodegenTableDO subTable = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                        .setMasterTableId(table.getId()));
        codegenTableMapper.insert(subTable);
        // 准备参数
        Long tableId = table.getId();

        // 调用，并断言异常
        assertServiceException(() -> codegenService.generateCodes(tableId),
                CODEGEN_SUB_COLUMN_NOT_EXISTS, subTable.getId());
    }

    @Test
    public void testGenerateCodes_tree_columnNotExists() {
        // mock 数据（CodegenTableDO：树表的父编号字段已不存在）
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.TREE.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO）
        CodegenColumnDO nameColumn = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId()));
        codegenColumnMapper.insert(nameColumn);
        Long missingColumnId = randomLongId();
        codegenTableMapper.updateById(new CodegenTableDO().setId(table.getId())
                .setTreeNameColumnId(nameColumn.getId()).setTreeParentColumnId(missingColumnId));
        // 准备参数
        Long tableId = table.getId();

        // 调用，并断言异常
        assertServiceException(() -> codegenService.generateCodes(tableId),
                CODEGEN_TREE_COLUMN_NOT_EXISTS, missingColumnId);
        // 断言：未执行生成
        verify(codegenEngine, never()).execute(any(), any(), any(), any(), any());
    }

    @Test
    public void testGenerateCodes_one_success() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.ONE.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO）
        CodegenColumnDO column01 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId())
                .setOrdinalPosition(1));
        codegenColumnMapper.insert(column01);
        CodegenColumnDO column02 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId())
                .setOrdinalPosition(2));
        codegenColumnMapper.insert(column02);
        // mock 方法（DataSourceConfigDO）
        when(dataSourceConfigService.getDataSourceConfig(eq(table.getDataSourceConfigId())))
                .thenReturn(randomPojo(DataSourceConfigDO.class, o -> o.setUrl("jdbc:mysql://")));
        // mock 方法（执行生成）
        Map<String, String> codes = MapUtil.of(randomString(), randomString());
        when(codegenEngine.execute(eq(DbType.MYSQL), eq(table), argThat(columns -> {
            assertEquals(2, columns.size());
            assertEquals(column01, columns.get(0));
            assertEquals(column02, columns.get(1));
            return true;
        }), isNull(), isNull())).thenReturn(codes);
        // 准备参数
        Long tableId = table.getId();

        // 调用
        Map<String, String> result = codegenService.generateCodes(tableId);
        // 断言
        assertSame(codes, result);
    }

    @Test
    public void testGenerateCodes_master_success() {
        // mock 数据（CodegenTableDO）
        CodegenTableDO table = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.MASTER_NORMAL.getType()));
        codegenTableMapper.insert(table);
        // mock 数据（CodegenColumnDO）
        CodegenColumnDO column01 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId())
                .setOrdinalPosition(1));
        codegenColumnMapper.insert(column01);
        CodegenColumnDO column02 = randomPojo(CodegenColumnDO.class, o -> o.setTableId(table.getId())
                .setOrdinalPosition(2));
        codegenColumnMapper.insert(column02);
        // mock 数据（sub CodegenTableDO）
        CodegenTableDO subTable = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTemplateType(CodegenTemplateTypeEnum.SUB.getType())
                        .setMasterTableId(table.getId())
                        .setSubJoinColumnId(1024L));
        codegenTableMapper.insert(subTable);
        // mock 数据（sub CodegenColumnDO）
        CodegenColumnDO subColumn01 = randomPojo(CodegenColumnDO.class, o -> o.setId(1024L).setTableId(subTable.getId()));
        codegenColumnMapper.insert(subColumn01);
        // mock 方法（DataSourceConfigDO）
        when(dataSourceConfigService.getDataSourceConfig(eq(table.getDataSourceConfigId())))
                .thenReturn(randomPojo(DataSourceConfigDO.class, o -> o.setUrl("jdbc:mysql://")));
        // mock 方法（执行生成）
        Map<String, String> codes = MapUtil.of(randomString(), randomString());
        when(codegenEngine.execute(eq(DbType.MYSQL), eq(table), argThat(columns -> {
            assertEquals(2, columns.size());
            assertEquals(column01, columns.get(0));
            assertEquals(column02, columns.get(1));
            return true;
        }), argThat(tables -> {
            assertEquals(1, tables.size());
            assertPojoEquals(subTable, tables.get(0));
            return true;
        }), argThat(columns -> {
            assertEquals(1, columns.size());
            assertEquals(1, columns.get(0).size());
            assertPojoEquals(subColumn01, columns.get(0).get(0));
            return true;
        }))).thenReturn(codes);
        // 准备参数
        Long tableId = table.getId();

        // 调用
        Map<String, String> result = codegenService.generateCodes(tableId);
        // 断言
        assertSame(codes, result);
    }

    @Test
    public void testGetDatabaseTableList() {
        // 准备参数
        Long dataSourceConfigId = randomLongId();
        String name = randomString();
        String comment = randomString();
        // mock 方法
        TableInfo tableInfo01 = mock(TableInfo.class);
        when(tableInfo01.getName()).thenReturn("t_yunai");
        when(tableInfo01.getComment()).thenReturn("芋艿");
        TableInfo tableInfo02 = mock(TableInfo.class);
        when(tableInfo02.getName()).thenReturn("t_yunai_02");
        when(tableInfo02.getComment()).thenReturn("芋艿_02");
        when(databaseTableService.getTableList(eq(dataSourceConfigId), eq(name), eq(comment)))
                .thenReturn(ListUtil.toList(tableInfo01, tableInfo02));
        // mock 数据
        CodegenTableDO tableDO = randomPojo(CodegenTableDO.class,
                o -> o.setScene(CodegenSceneEnum.ADMIN.getScene())
                        .setTableName("t_yunai_02")
                        .setDataSourceConfigId(dataSourceConfigId));
        codegenTableMapper.insert(tableDO);

        // 调用
        List<DatabaseTableRespVO> result = codegenService.getDatabaseTableList(dataSourceConfigId, name, comment);
        // 断言
        assertEquals(1, result.size());
        assertEquals("t_yunai", result.get(0).getName());
        assertEquals("芋艿", result.get(0).getComment());
    }

}