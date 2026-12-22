package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetParamVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetSaveReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetTestReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetTestRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset.AjDataSetDO;
import cn.iocoder.yudao.module.report.service.ajreport.dataset.AjDataSetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - AJ 数据集")
@RestController
@RequestMapping("/report/aj/data-set")
@Validated
public class AjDataSetController {

    @Resource
    private AjDataSetService dataSetService;

    @PostMapping("/create")
    @Operation(summary = "新增 AJ 数据集", description = "含 JS/Groovy 脚本时另需 report:aj:data-set:script")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:create')")
    public CommonResult<Long> createDataSet(@Valid @RequestBody AjDataSetSaveReqVO createReqVO) {
        return success(dataSetService.createDataSet(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 AJ 数据集", description = "脚本有变化时另需 report:aj:data-set:script")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:update')")
    public CommonResult<Boolean> updateDataSet(@Valid @RequestBody AjDataSetSaveReqVO updateReqVO) {
        dataSetService.updateDataSet(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AJ 数据集", description = "逻辑删除，连带逻辑删除查询参数、数据转换")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:delete')")
    public CommonResult<Boolean> deleteDataSet(@RequestParam("id") Long id) {
        dataSetService.deleteDataSet(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除 AJ 数据集")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:delete')")
    public CommonResult<Boolean> deleteDataSetList(@RequestParam("ids") List<Long> ids) {
        dataSetService.deleteDataSetList(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询 AJ 数据集详情", description = "连同查询参数、数据转换一起返回")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:query')")
    public CommonResult<AjDataSetRespVO> getDataSet(@RequestParam("id") Long id) {
        return success(dataSetService.getDataSetDetail(id));
    }

    @GetMapping("/page")
    @Operation(summary = "查询 AJ 数据集分页")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:query')")
    public CommonResult<PageResult<AjDataSetRespVO>> getDataSetPage(@Validated AjDataSetPageReqVO pageReqVO) {
        PageResult<AjDataSetDO> pageResult = dataSetService.getDataSetPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AjDataSetRespVO.class));
    }

    @PostMapping("/copy")
    @Operation(summary = "复制 AJ 数据集", description = "连同查询参数、数据转换；被复制的数据集含脚本时另需 report:aj:data-set:script")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:copy')")
    public CommonResult<Long> copyDataSet(@Valid @RequestBody AjDataSetCopyReqVO copyReqVO) {
        return success(dataSetService.copyDataSet(copyReqVO));
    }

    @PostMapping("/test")
    @Operation(summary = "测试预览 AJ 数据集", description = "请求里出现 JS/Groovy 转换或 JS 校验规则时另需 report:aj:data-set:script；"
            + "例外：带编号、有 report:aj:data-set:update 权限，且提交的脚本与库里一致时不需要")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:data-set:create', 'report:aj:data-set:update')")
    public CommonResult<AjDataSetTestRespVO> testDataSet(@Valid @RequestBody AjDataSetTestReqVO testReqVO) {
        return success(dataSetService.testDataSet(testReqVO));
    }

    @GetMapping("/export")
    @Operation(summary = "导出 AJ 数据集", description = "返回 JSON 文件流，格式同大屏 ZIP 里的 dataset.json：数据集连同查询参数、数据转换，不含数据源的连接配置")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:query')")
    public void exportDataSet(@RequestParam("ids") List<Long> ids, HttpServletResponse response) throws IOException {
        byte[] content = JsonUtils.toJsonByte(dataSetService.exportDataSetList(ids));
        ServletUtils.writeAttachment(response, "dataset.json", content);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "导入 AJ 数据集", description = "文件格式同导出；已存在同编码的跳过；含 JS/Groovy 脚本时另需 report:aj:data-set:script")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:create')")
    public CommonResult<AjDataSetImportRespVO> importDataSet(@RequestParam("file") MultipartFile file) throws IOException {
        return success(dataSetService.importDataSetList(file.getBytes()));
    }

    @PostMapping("/verify-param")
    @Operation(summary = "校验 AJ 数据集查询参数", description = "执行 JS 校验规则，返回布尔或替换后的字符串")
    @PreAuthorize("@ss.hasPermission('report:aj:data-set:script')")
    public CommonResult<Object> verifyDataSetParam(@Valid @RequestBody AjDataSetParamVerifyReqVO verifyReqVO) {
        return success(dataSetService.verifyDataSetParam(verifyReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询 AJ 数据集精简列表", description = "只包含开启的数据集；登录即可")
    public CommonResult<List<AjDataSetRespVO>> getSimpleDataSetList() {
        List<AjDataSetDO> list = dataSetService.getDataSetListByStatus(CommonStatusEnum.ENABLE.getStatus());
        // 只返回编号、编码、名称、描述、类型：登录即可访问，不能带出查询内容、结果样例等字段
        return success(convertList(list, dataSet -> new AjDataSetRespVO().setId(dataSet.getId())
                .setCode(dataSet.getCode()).setName(dataSet.getName())
                .setDescription(dataSet.getDescription()).setType(dataSet.getType())));
    }

    @GetMapping("/get-by-code")
    @Operation(summary = "按编码查询 AJ 数据集（最少披露）", description = "大屏、Excel、Word、PDF、打印模板设计器绑定数据集使用；"
            + "数据集查询、大屏设计、数据报表（Excel、Word、PDF）设计、打印模板设计权限任一即可；不返回 query、sourceCode、脚本、sampleResult")
    @Parameter(name = "setCode", description = "数据集编码", required = true, example = "order_list")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:data-set:query', 'report:aj:dashboard:design', 'report:aj:document:design', 'report:aj:print:design')")
    public CommonResult<AjDataSetCodeRespVO> getDataSetByCode(@RequestParam("setCode") String setCode) {
        return success(dataSetService.getDataSetByCode(setCode));
    }

}
