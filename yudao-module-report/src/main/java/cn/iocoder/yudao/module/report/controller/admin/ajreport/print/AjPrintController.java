package cn.iocoder.yudao.module.report.controller.admin.ajreport.print;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo.AjDataSetCodeRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo.AjPrintSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.print.AjPrintDO;
import cn.iocoder.yudao.module.report.service.ajreport.print.AjPrintService;
import com.alibaba.fastjson2.JSONObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - AJ 打印模板")
@RestController
@RequestMapping("/report/aj/print")
@Validated
public class AjPrintController {

    @Resource
    private AjPrintService printService;

    @PostMapping("/create")
    @Operation(summary = "创建打印模板")
    @PreAuthorize("@ss.hasPermission('report:aj:print:design')")
    public CommonResult<Long> createPrint(@Valid @RequestBody AjPrintSaveReqVO createReqVO) {
        return success(printService.createPrint(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改打印模板", description = "必须带版本号；返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:print:design')")
    public CommonResult<Integer> updatePrint(@Valid @RequestBody AjPrintSaveReqVO updateReqVO) {
        return success(printService.updatePrint(updateReqVO));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除打印模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:print:design')")
    public CommonResult<Boolean> deletePrint(@RequestParam("id") Long id) {
        printService.deletePrint(id);
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制打印模板", description = "内容同源，使用新编码、新名称")
    @PreAuthorize("@ss.hasPermission('report:aj:print:design')")
    public CommonResult<Long> copyPrint(@Valid @RequestBody AjPrintCopyReqVO copyReqVO) {
        return success(printService.copyPrint(copyReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得打印模板")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:print:query', 'report:aj:print:design')")
    public CommonResult<AjPrintRespVO> getPrint(@RequestParam("id") Long id) {
        AjPrintDO print = printService.getPrint(id);
        return success(BeanUtils.toBean(print, AjPrintRespVO.class));
    }

    @GetMapping("/get-by-code")
    @Operation(summary = "按编码获得打印模板", description = "业务页打印用：登录即可，同租户按编码精确匹配")
    @Parameter(name = "code", description = "模板编码", required = true, example = "wm_barcode_label")
    public CommonResult<AjPrintRespVO> getPrintByCode(@RequestParam("code") String code) {
        AjPrintDO print = printService.getPrintByCode(code);
        return success(BeanUtils.toBean(print, AjPrintRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得打印模板分页")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:print:query', 'report:aj:print:design')")
    public CommonResult<PageResult<AjPrintRespVO>> getPrintPage(@Valid AjPrintPageReqVO pageReqVO) {
        PageResult<AjPrintDO> pageResult = printService.getPrintPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AjPrintRespVO.class));
    }

    @GetMapping("/get-data-set")
    @Operation(summary = "获得打印模板关联的数据集", description = "最少披露：字段、查询参数，不含 query、脚本；未关联、数据集已删除时返回空")
    @Parameter(name = "id", description = "模板编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:print:query', 'report:aj:print:design')")
    public CommonResult<AjDataSetCodeRespVO> getPrintDataSet(@RequestParam("id") Long id) {
        return success(printService.getPrintDataSet(id));
    }

    @PostMapping("/data")
    @Operation(summary = "按打印模板关联的数据集取数", description = "后台预览、打印用：数据集取自库里保存的模板，"
            + "查询参数只取该数据集声明过的；返回已经过数据转换的数据行")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:print:query', 'report:aj:print:design')")
    public CommonResult<List<JSONObject>> getPrintData(@Valid @RequestBody AjPrintDataReqVO reqVO) {
        return success(printService.getPrintData(reqVO));
    }

}
