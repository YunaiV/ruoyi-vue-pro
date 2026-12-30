package cn.iocoder.yudao.module.exam.controller.admin.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAddReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateImportExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateImportRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - EXAM 考试考生")
@RestController
@RequestMapping("/exam/candidate")
@Validated
public class ExamCandidateController {

    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamAnswerService answerService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询考生分页")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<PageResult<ExamCandidateRespVO>> getCandidatePage(@Valid ExamCandidatePageReqVO pageReqVO) {
        PageResult<ExamCandidateDO> pageResult = candidateService.getCandidatePage(pageReqVO);
        return success(new PageResult<>(buildCandidateList(pageReqVO.getExaminationId(), pageResult.getList()),
                pageResult.getTotal()));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出考生成绩 Excel")
    @PreAuthorize("@ss.hasPermission('exam:examination:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportCandidateExcel(@Valid ExamCandidatePageReqVO pageReqVO,
                                     HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ExamCandidateDO> list = candidateService.getCandidatePage(pageReqVO).getList();
        ExcelUtils.write(response, "考生成绩.xls", "数据", ExamCandidateRespVO.class,
                buildCandidateList(pageReqVO.getExaminationId(), list));
    }

    @PostMapping("/add")
    @Operation(summary = "追加考生", description = "返回实际追加的人数")
    @PreAuthorize("@ss.hasPermission('exam:examination:update')")
    public CommonResult<Integer> addCandidateList(@Valid @RequestBody ExamCandidateAddReqVO addReqVO) {
        return success(candidateService.addCandidateList(addReqVO));
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "下载考生导入模板")
    @PreAuthorize("@ss.hasPermission('exam:examination:update')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        // 手动创建导出 demo
        List<ExamCandidateImportExcelVO> list = Arrays.asList(
                new ExamCandidateImportExcelVO().setUsername("zhangsan").setMobile("15601691300").setNickname("张三"),
                new ExamCandidateImportExcelVO().setUsername("lisi").setMobile("15601701300").setNickname("李四"));
        // 输出
        ExcelUtils.write(response, "考生导入模板.xls", "考生名单", ExamCandidateImportExcelVO.class, list);
    }

    @PostMapping("/import")
    @Operation(summary = "导入考生", description = "按登录账号或手机号匹配启用的用户")
    @Parameter(name = "file", description = "Excel 文件", required = true)
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:update')")
    public CommonResult<ExamCandidateImportRespVO> importExcel(
            @RequestParam("file") MultipartFile file,
            @RequestParam("examinationId") Long examinationId) throws IOException {
        List<ExamCandidateImportExcelVO> list = ExcelUtils.read(file, ExamCandidateImportExcelVO.class);
        return success(candidateService.importCandidateList(examinationId, list));
    }

    @PostMapping("/sync")
    @Operation(summary = "同步考生名单", description = "按参考范围只增加新用户，返回增加的人数")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:update')")
    public CommonResult<Integer> syncCandidateList(@RequestParam("examinationId") Long examinationId) {
        return success(candidateService.syncCandidateList(examinationId));
    }

    @PutMapping("/adjust")
    @Operation(summary = "调整考生的时间与次数")
    @PreAuthorize("@ss.hasPermission('exam:examination:update')")
    public CommonResult<Boolean> adjustCandidateList(@Valid @RequestBody ExamCandidateAdjustReqVO adjustReqVO) {
        candidateService.adjustCandidateList(adjustReqVO);
        return success(true);
    }

    @PutMapping("/remove")
    @Operation(summary = "移出考生", description = "只支持未开考的考生")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "reason", description = "原因", required = true, example = "已离职")
    @PreAuthorize("@ss.hasPermission('exam:examination:update')")
    public CommonResult<Boolean> removeCandidate(@RequestParam("id") Long id,
                                                 @RequestParam("reason") @NotBlank(message = "移出原因不能为空")
                                                 @Size(max = 255, message = "移出原因长度不能超过 255 个字符") String reason) {
        candidateService.removeCandidate(id, reason);
        return success(true);
    }

    @PutMapping("/cancel-violation")
    @Operation(summary = "解除违纪")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<Boolean> cancelCandidateViolation(@RequestParam("id") Long id) {
        candidateService.cancelCandidateViolation(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<ExamCandidateRespVO> buildCandidateList(Long examinationId, List<ExamCandidateDO> list) {
        ExamExaminationDO exam = examService.validateExamExists(examinationId);
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, List<ExamAnswerDO>> answerMap = answerService.getAnswerListMapByCandidateIds(
                convertSet(list, ExamCandidateDO::getId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, ExamCandidateDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        return convertList(list, candidate -> {
            ExamCandidateRespVO respVO = BeanUtils.toBean(candidate, ExamCandidateRespVO.class);
            MapUtils.findAndThen(userMap, candidate.getUserId(), user -> {
                respVO.setNickname(user.getNickname()).setDeptId(user.getDeptId());
                MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            });
            respVO.setTotalAttempts(ObjUtil.equal(exam.getMaxAttempts(), ExamExaminationDO.UNLIMITED)
                    ? ExamExaminationDO.UNLIMITED : exam.getMaxAttempts() + candidate.getExtraAttempts());
            ExamAnswerDO answer = CollUtil.getLast(answerMap.get(candidate.getId()));
            if (answer != null) {
                respVO.setLastAnswerId(answer.getId()).setLastAnswerStatus(answer.getStatus())
                        .setLastAnswerScorePublished(ExamAnswerUtils.isScoreVisible(exam, answer))
                        .setSwitchCount(answer.getSwitchCount());
            }
            return respVO;
        });
    }

}
