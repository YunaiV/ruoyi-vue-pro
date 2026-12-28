package cn.iocoder.yudao.module.exam.controller.admin.paper;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.*;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - 考试试卷")
@RestController
@RequestMapping("/exam/paper")
@Validated
public class ExamPaperController {

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamCategoryService categoryService;
    @Resource
    private ExamExaminationService examService;

    @PostMapping("/create")
    @Operation(summary = "新增试卷")
    @PreAuthorize("@ss.hasPermission('exam:paper:create')")
    public CommonResult<Long> createPaper(@Valid @RequestBody ExamPaperSaveReqVO createReqVO) {
        return success(paperService.createPaper(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新试卷")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<Boolean> updatePaper(@Valid @RequestBody ExamPaperSaveReqVO updateReqVO) {
        paperService.updatePaper(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-compose")
    @Operation(summary = "更新试卷的大题、抽题规则与固定试题", description = "返回新的版本号")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<Integer> updatePaperCompose(@Valid @RequestBody ExamPaperComposeSaveReqVO updateReqVO) {
        return success(paperService.updatePaperCompose(updateReqVO));
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新试卷状态", description = "只支持已发布与已停用之间的切换")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<Boolean> updatePaperStatus(@Valid @RequestBody ExamPaperUpdateStatusReqVO reqVO) {
        paperService.updatePaperStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @PutMapping("/publish")
    @Operation(summary = "发布试卷", description = "发布后冻结试题快照，不能再修改")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "version", description = "乐观锁版本号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('exam:paper:publish')")
    public CommonResult<Boolean> publishPaper(@RequestParam("id") Long id, @RequestParam("version") Integer version) {
        paperService.publishPaper(id, version);
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制试卷", description = "复制成新的草稿，使用题库中最新的试题内容")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:copy')")
    public CommonResult<ExamPaperCopyRespVO> copyPaper(@RequestParam("id") Long id) {
        return success(paperService.copyPaper(id));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除试卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:delete')")
    public CommonResult<Boolean> deletePaper(@RequestParam("id") Long id) {
        paperService.deletePaper(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询试卷")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<ExamPaperRespVO> getPaper(@RequestParam("id") Long id) {
        ExamPaperDO paper = paperService.getPaper(id);
        return success(buildPaper(paper));
    }

    @GetMapping("/get-compose")
    @Operation(summary = "查询试卷的大题、抽题规则与固定试题")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<ExamPaperComposeRespVO> getPaperCompose(@RequestParam("id") Long id) {
        return success(paperService.getPaperCompose(id));
    }

    @GetMapping("/page")
    @Operation(summary = "查询试卷分页")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<PageResult<ExamPaperRespVO>> getPaperPage(@Valid ExamPaperPageReqVO pageReqVO) {
        PageResult<ExamPaperDO> pageResult = paperService.getPaperPage(pageReqVO);
        return success(new PageResult<>(buildPaperList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询试卷精简列表", description = "只包含已发布的试卷，主要用于前端下拉")
    public CommonResult<List<ExamPaperRespVO>> getSimplePaperList() {
        List<ExamPaperDO> list = paperService.getPublishedPaperList();
        return success(convertList(list, paper -> new ExamPaperRespVO().setId(paper.getId()).setName(paper.getName())
                .setTotalScore(paper.getTotalScore()).setObjectiveScore(paper.getObjectiveScore())
                .setQuestionCount(paper.getQuestionCount()).setSuggestMinutes(paper.getSuggestMinutes())));
    }

    @PostMapping("/get-rule-stock-list")
    @Operation(summary = "查询抽题规则的可用余量", description = "只用于提示，以发布时的校验为准")
    @PreAuthorize("@ss.hasPermission('exam:paper:update')")
    public CommonResult<List<ExamPaperRuleStockRespVO>> getPaperRuleStockList(
            @Valid @RequestBody ExamPaperRuleStockReqVO reqVO) {
        return success(paperService.getPaperRuleStockList(reqVO));
    }

    // TODO @AI：为什么是 string 噢？
    @GetMapping("/practice-bank-list")
    @Operation(summary = "查询试卷使用的、已开放刷题的题库列表", description = "用于发布前提示泄题风险")
    @Parameter(name = "id", description = "试卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<List<String>> getPracticeBankNameList(@RequestParam("id") Long id) {
        return success(convertList(paperService.getPracticeBankListByPaperId(id), ExamBankDO::getName));
    }

    @GetMapping("/get-preview")
    @Operation(summary = "查询试卷预览", description = "包含答案；随机大题按种子抽题")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "seed", description = "抽题种子，为空时随机生成", example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:paper:query')")
    public CommonResult<ExamPaperPreviewRespVO> getPaperPreview(
            @RequestParam("id") Long id, @RequestParam(value = "seed", required = false) Long seed) {
        return success(paperService.getPaperPreview(id, seed, true));
    }

    @GetMapping("/get-print")
    @Operation(summary = "查询试卷打印数据")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "seed", description = "抽题种子，为空时随机生成", example = "1024")
    @Parameter(name = "withAnswer", description = "是否包含答案与解析", required = true, example = "false")
    @PreAuthorize("@ss.hasPermission('exam:paper:print')")
    public CommonResult<ExamPaperPreviewRespVO> getPaperPrint(
            @RequestParam("id") Long id, @RequestParam(value = "seed", required = false) Long seed,
            @RequestParam("withAnswer") Boolean withAnswer) {
        return success(paperService.getPaperPreview(id, seed, withAnswer));
    }

    // ========== VO 拼装 ==========

    /**
     * 拼接单个试卷的分类名称与被考试使用的次数
     *
     * @param paper 试卷
     * @return 试卷响应；试卷为空时返回 null
     */
    private ExamPaperRespVO buildPaper(ExamPaperDO paper) {
        if (paper == null) {
            return null;
        }
        return buildPaperList(Collections.singletonList(paper)).get(0);
    }

    /**
     * 批量拼接试卷的分类名称与被考试使用的次数
     *
     * @param list 试卷列表
     * @return 试卷响应列表
     */
    private List<ExamPaperRespVO> buildPaperList(List<ExamPaperDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ExamCategoryDO> categoryMap = categoryService.getCategoryMap(
                convertSet(list, ExamPaperDO::getCategoryId));
        Map<Long, Long> examCountMap = examService.getExamCountMapByPaperIds(convertList(list, ExamPaperDO::getId));
        return BeanUtils.toBean(list, ExamPaperRespVO.class, paper -> {
            MapUtils.findAndThen(categoryMap, paper.getCategoryId(),
                    category -> paper.setCategoryName(category.getName()));
            paper.setExamCount(examCountMap.getOrDefault(paper.getId(), 0L));
        });
    }

}
