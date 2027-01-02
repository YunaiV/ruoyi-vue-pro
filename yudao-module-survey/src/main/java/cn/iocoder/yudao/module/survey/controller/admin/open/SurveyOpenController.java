package cn.iocoder.yudao.module.survey.controller.admin.open;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncFieldsRespVO;
import cn.iocoder.yudao.module.survey.service.share.SurveyShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;

@Tag(name = "开放接口 - SURVEY 数据同步")
@RestController
@RequestMapping("/survey/open")
@Validated
@PermitAll
@TenantIgnore
@ApiAccessLog(enable = false)
public class SurveyOpenController {

    @Resource
    private SurveyShareService shareService;

    @GetMapping("/sync/fields")
    @Operation(summary = "拉取题目字段", description = "供外部系统调用")
    @Parameters({
            @Parameter(name = "code", description = "问卷短码", required = true, example = "aB3dE6gH"),
            @Parameter(name = "apiKey", description = "密钥", required = true, example = "9f8e7d6c5b4a39281706f5e4d3c28a6f")
    })
    public CommonResult<SurveyOpenSyncFieldsRespVO> getSyncFields(@RequestParam("code") String code,
                                                                  @RequestParam("apiKey") String apiKey) {
        return success(shareService.getSyncFields(code, apiKey, getClientIP()));
    }

    @GetMapping("/sync/answers")
    @Operation(summary = "拉取答卷分页", description = "供外部系统调用；默认只返回有效答卷，支持按更新时间增量拉取")
    @Parameter(name = "apiKey", description = "密钥", required = true, example = "9f8e7d6c5b4a39281706f5e4d3c28a6f")
    public CommonResult<PageResult<SurveyOpenSyncAnswerRespVO>> getSyncAnswerPage(
            @Valid SurveyOpenSyncAnswerPageReqVO reqVO, @RequestParam("apiKey") String apiKey) {
        return success(shareService.getSyncAnswerPage(reqVO, apiKey, getClientIP()));
    }

}
