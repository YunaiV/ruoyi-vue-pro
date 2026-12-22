package cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourcePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceTestReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo.AjDataSourceTypeRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.datasource.AjDataSourceService;
import com.fasterxml.jackson.core.type.TypeReference;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_API_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_AUTH;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_BODY;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_CONNECT_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DATABASE;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_DRIVER_NAME;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_HEADER;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_HOST;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_JDBC_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_METHOD;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_PASSWORD;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_PORT;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_DATA_SOURCE_CONFIG_INVALID;

@Tag(name = "管理后台 - AJ 数据源")
@RestController
@RequestMapping("/report/aj/data-source")
@Validated
public class AjDataSourceController {

    @Resource
    private AjDataSourceService dataSourceService;

    @PostMapping("/create")
    @Operation(summary = "新增 AJ 数据源")
    @PreAuthorize("@ss.hasPermission('report:aj:data-source:create')")
    @ApiAccessLog(sanitizeKeys = "config")
    public CommonResult<Long> createDataSource(@Valid @RequestBody AjDataSourceSaveReqVO createReqVO) {
        return success(dataSourceService.createDataSource(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 AJ 数据源")
    @PreAuthorize("@ss.hasPermission('report:aj:data-source:update')")
    @ApiAccessLog(sanitizeKeys = "config")
    public CommonResult<Boolean> updateDataSource(@Valid @RequestBody AjDataSourceSaveReqVO updateReqVO) {
        dataSourceService.updateDataSource(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AJ 数据源")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:data-source:delete')")
    public CommonResult<Boolean> deleteDataSource(@RequestParam("id") Long id) {
        dataSourceService.deleteDataSource(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除 AJ 数据源")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:data-source:delete')")
    public CommonResult<Boolean> deleteDataSourceList(@RequestParam("ids") List<Long> ids) {
        dataSourceService.deleteDataSourceList(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询 AJ 数据源")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:data-source:query')")
    public CommonResult<AjDataSourceRespVO> getDataSource(@RequestParam("id") Long id) {
        AjDataSourceDO dataSource = dataSourceService.getDataSource(id);
        if (dataSource == null) {
            return success(null);
        }
        // 解析库里的连接配置原文：保持键的顺序；为空时按空对象处理
        Map<String, Object> config = StrUtil.isBlank(dataSource.getConfig()) ? new LinkedHashMap<>()
                : JsonUtils.parseObjectQuietly(dataSource.getConfig(), new TypeReference<LinkedHashMap<String, Object>>() {});
        if (config == null) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "已保存的连接配置无法解析");
        }
        // 口令一律置空（修改时重新输入）；HTTP 类的请求头、请求体原样返回（编辑需要），没有时返回空串
        if (config.containsKey(CONFIG_KEY_PASSWORD)) {
            config.put(CONFIG_KEY_PASSWORD, "");
        }
        AjDataSourceTypeEnum type = AjDataSourceTypeEnum.of(dataSource.getType());
        if (type != null && type.isHttp()) {
            config.put(CONFIG_KEY_HEADER, StrUtil.nullToEmpty(MapUtil.getStr(config, CONFIG_KEY_HEADER)));
            config.put(CONFIG_KEY_BODY, StrUtil.nullToEmpty(MapUtil.getStr(config, CONFIG_KEY_BODY)));
            // 第三方鉴权的请求头、请求体放账号、密钥，同口令一律置空（修改时重新输入）
            Object auth = config.get(CONFIG_KEY_AUTH);
            if (auth instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> authConfig = (Map<String, Object>) auth;
                authConfig.put(CONFIG_KEY_HEADER, "");
                authConfig.put(CONFIG_KEY_BODY, "");
            }
        }
        AjDataSourceRespVO respVO = BeanUtils.toBean(dataSource, AjDataSourceRespVO.class);
        respVO.setConfig(JsonUtils.toJsonString(config));
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "查询 AJ 数据源分页")
    @PreAuthorize("@ss.hasPermission('report:aj:data-source:query')")
    public CommonResult<PageResult<AjDataSourceRespVO>> getDataSourcePage(@Validated AjDataSourcePageReqVO pageReqVO) {
        PageResult<AjDataSourceDO> pageResult = dataSourceService.getDataSourcePage(pageReqVO);
        PageResult<AjDataSourceRespVO> result = BeanUtils.toBean(pageResult, AjDataSourceRespVO.class);
        result.getList().forEach(item -> item.setConfig(null)); // 分页不返回连接配置
        return success(result);
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询 AJ 数据源精简列表", description = "只包含开启、且类型可用的数据源，主要用于数据集的下拉选项")
    public CommonResult<List<AjDataSourceRespVO>> getSimpleDataSourceList() {
        List<String> types = convertList(dataSourceService.getDataSourceTypeList(), item -> item.getKey().getType());
        List<AjDataSourceDO> list = dataSourceService.getDataSourceList(CommonStatusEnum.ENABLE.getStatus(), types);
        // 只返回编码、名称、类型：登录即可访问，不能带出连接配置等字段
        return success(convertList(list, dataSource -> new AjDataSourceRespVO()
                .setCode(dataSource.getCode()).setName(dataSource.getName()).setType(dataSource.getType())));
    }

    @PostMapping("/test-connection")
    @Operation(summary = "测试 AJ 数据源连接")
    @PreAuthorize("@ss.hasPermission('report:aj:data-source:query')")
    @ApiAccessLog(sanitizeKeys = "config")
    public CommonResult<Boolean> testConnection(@Valid @RequestBody AjDataSourceTestReqVO reqVO) {
        dataSourceService.testDataSourceConnection(reqVO);
        return success(true);
    }

    @GetMapping("/type-list")
    @Operation(summary = "查询 AJ 数据源类型的连接表单字段", description = "主要用于数据源的新增、修改表单；类型名称、排序、启用取宿主字典")
    public CommonResult<List<AjDataSourceTypeRespVO>> getDataSourceTypeList() {
        return success(convertList(Arrays.asList(AjDataSourceTypeEnum.values()), type -> new AjDataSourceTypeRespVO(type.getType(),
                convertList(type.getFormItems(), item -> {
                    // 表单控件：口令用密码框，地址、请求头、请求体用多行文本
                    String name = item.getLabel();
                    boolean password = CONFIG_KEY_PASSWORD.equals(name);
                    boolean textarea = CONFIG_KEY_HEADER.equals(name) || CONFIG_KEY_BODY.equals(name)
                            || CONFIG_KEY_JDBC_URL.equals(name) || CONFIG_KEY_API_URL.equals(name)
                            || CONFIG_KEY_CONNECT_URL.equals(name);
                    boolean required = CONFIG_KEY_DRIVER_NAME.equals(name) || CONFIG_KEY_JDBC_URL.equals(name)
                            || CONFIG_KEY_API_URL.equals(name) || CONFIG_KEY_METHOD.equals(name)
                            || CONFIG_KEY_CONNECT_URL.equals(name) || CONFIG_KEY_HOST.equals(name) || CONFIG_KEY_PORT.equals(name)
                            || (CONFIG_KEY_DATABASE.equals(name) && type.isMongodb()); // Redis 的库编号可空，按 0
                    // 口令不给默认值：源字典里的默认口令只作示例，不预填
                    String defaultValue = password ? "" : item.getValue();
                    String inputType = password ? "password" : (textarea ? "textarea" : "text");
                    return new AjDataSourceTypeRespVO.Field(name, item.getLabelValue(), required, defaultValue, inputType, defaultValue);
                }))));
    }

}
