package cn.iocoder.yudao.module.survey.controller.admin.share;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryUpdateReqVO;
import cn.iocoder.yudao.module.survey.service.share.SurveyShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;

// TODO @AI：融合掉，会不会更合理噢？
@Tag(name = "匿名访问 - SURVEY 问卷分享查询")
@RestController
@RequestMapping("/survey/share/query")
@Validated
@PermitAll
@TenantIgnore
@ApiAccessLog(enable = false)
public class SurveyShareQueryController {

    @Resource
    private SurveyShareService shareService;

    @GetMapping("/get")
    @Operation(summary = "查询公开查询页")
    @Parameter(name = "queryCode", description = "查询码", required = true, example = "aB3dE6gH_a1b2c3d4e5")
    public CommonResult<SurveyShareQueryRespVO> getQuery(@RequestParam("queryCode") String queryCode) {
        return success(shareService.getQuery(queryCode));
    }

    @PostMapping("/answer-list")
    @Operation(summary = "按条件查询答卷列表")
    public CommonResult<List<SurveyShareQueryAnswerRespVO>> getQueryAnswerList(
            @Valid @RequestBody SurveyShareQueryReqVO reqVO) {
        return success(shareService.getQueryAnswerList(reqVO, getClientIP()));
    }

    @PostMapping("/get-answer")
    @Operation(summary = "查询待修改的答卷详情")
    public CommonResult<SurveyShareQueryAnswerDetailRespVO> getQueryAnswer(
            @Valid @RequestBody SurveyShareQueryAnswerReqVO reqVO) {
        return success(shareService.getQueryAnswer(reqVO, getClientIP()));
    }

    @PutMapping("/update-answer")
    @Operation(summary = "修改查询到的答卷")
    public CommonResult<Boolean> updateQueryAnswer(@Valid @RequestBody SurveyShareQueryUpdateReqVO reqVO) {
        shareService.updateQueryAnswer(reqVO, getClientIP());
        return success(true);
    }

}
