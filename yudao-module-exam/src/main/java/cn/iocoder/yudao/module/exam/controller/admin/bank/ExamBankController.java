package cn.iocoder.yudao.module.exam.controller.admin.bank;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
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

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - EXAM 考试题库")
@RestController
@RequestMapping("/exam/bank")
@Validated
public class ExamBankController {

    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamCategoryService categoryService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamBankDocumentService bankDocumentService;

    @Resource
    private DeptApi deptApi;

    @PostMapping("/create")
    @Operation(summary = "新增题库")
    @PreAuthorize("@ss.hasPermission('exam:bank:create')")
    public CommonResult<Long> createBank(@Valid @RequestBody ExamBankSaveReqVO createReqVO) {
        return success(bankService.createBank(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新题库")
    @PreAuthorize("@ss.hasPermission('exam:bank:update')")
    public CommonResult<Boolean> updateBank(@Valid @RequestBody ExamBankSaveReqVO updateReqVO) {
        bankService.updateBank(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除题库")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:bank:delete')")
    public CommonResult<Boolean> deleteBank(@RequestParam("id") Long id) {
        bankService.deleteBank(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询题库")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:bank:query')")
    public CommonResult<ExamBankRespVO> getBank(@RequestParam("id") Long id) {
        ExamBankDO bank = bankService.getBank(id);
        return success(buildBank(bank));
    }

    @GetMapping("/page")
    @Operation(summary = "查询题库分页")
    @PreAuthorize("@ss.hasPermission('exam:bank:query')")
    public CommonResult<PageResult<ExamBankRespVO>> getBankPage(@Valid ExamBankPageReqVO pageReqVO) {
        PageResult<ExamBankDO> pageResult = bankService.getBankPage(pageReqVO);
        return success(new PageResult<>(buildBankList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询题库精简列表", description = "默认返回启用与停用的题库，主要用于前端下拉")
    @Parameter(name = "status", description = "状态，参见 CommonStatusEnum 枚举；不传时返回启用与停用的题库",
            example = "0")
    public CommonResult<List<ExamBankRespVO>> getSimpleBankList(
            @RequestParam(value = "status", required = false) @InEnum(CommonStatusEnum.class) Integer status) {
        List<ExamBankDO> list = bankService.getSimpleBankList(status);
        Map<Long, Long> countMap = questionService.getEnableQuestionCountMapByBankIds(
                convertList(list, ExamBankDO::getId));
        return success(convertList(list, bank -> new ExamBankRespVO().setId(bank.getId()).setName(bank.getName())
                .setCategoryId(bank.getCategoryId()).setPracticeEnabled(bank.getPracticeEnabled())
                .setQuestionCount(countMap.getOrDefault(bank.getId(), 0L)).setStatus(bank.getStatus())));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出题库 Excel")
    @PreAuthorize("@ss.hasPermission('exam:bank:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportBankExcel(@Valid ExamBankPageReqVO pageReqVO, HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ExamBankDO> list = bankService.getBankPage(pageReqVO).getList();
        ExcelUtils.write(response, "题库.xls", "数据", ExamBankRespVO.class, buildBankList(list));
    }

    // ========== VO 拼装 ==========

    /**
     * 拼接单个题库的分类名称、归属部门名称、启用试题数与参考资料数
     *
     * @param bank 题库
     * @return 题库响应；题库为空时返回 null
     */
    private ExamBankRespVO buildBank(ExamBankDO bank) {
        if (bank == null) {
            return null;
        }
        return buildBankList(Collections.singletonList(bank)).get(0);
    }

    /**
     * 拼接题库列表的分类名称、归属部门名称、启用试题数与参考资料数
     *
     * @param list 题库列表
     * @return 题库响应列表
     */
    private List<ExamBankRespVO> buildBankList(List<ExamBankDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ExamCategoryDO> categoryMap = categoryService.getCategoryMap(
                convertSet(list, ExamBankDO::getCategoryId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(list, ExamBankDO::getDeptId));
        List<Long> bankIds = convertList(list, ExamBankDO::getId);
        Map<Long, Long> countMap = questionService.getEnableQuestionCountMapByBankIds(bankIds);
        Map<Long, Long> documentCountMap = bankDocumentService.getDocumentCountMapByBankIds(bankIds);
        return BeanUtils.toBean(list, ExamBankRespVO.class, bank -> {
            MapUtils.findAndThen(categoryMap, bank.getCategoryId(),
                    category -> bank.setCategoryName(category.getName()));
            MapUtils.findAndThen(deptMap, bank.getDeptId(), dept -> bank.setDeptName(dept.getName()));
            bank.setQuestionCount(countMap.getOrDefault(bank.getId(), 0L))
                    .setDocumentCount(documentCountMap.getOrDefault(bank.getId(), 0L));
        });
    }

}
