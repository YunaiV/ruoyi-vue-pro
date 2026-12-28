package cn.iocoder.yudao.module.exam.controller.admin.exam;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.service.exam.ExamCorrectionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 试题勘误")
@RestController
@RequestMapping("/exam/correction")
@Validated
public class ExamCorrectionController {

    @Resource
    private ExamCorrectionService correctionService;

    @PostMapping("/create")
    @Operation(summary = "执行勘误", description = "对已交卷的答卷重新判分")
    @PreAuthorize("@ss.hasPermission('exam:examination:correct')")
    public CommonResult<ExamCorrectionResultRespVO> createCorrection(
            @Valid @RequestBody ExamCorrectionSaveReqVO reqVO) {
        return success(correctionService.createCorrection(reqVO, getLoginUserId()));
    }

}
