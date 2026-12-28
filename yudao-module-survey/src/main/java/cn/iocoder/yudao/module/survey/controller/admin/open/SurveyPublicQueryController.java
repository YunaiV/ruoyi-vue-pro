package cn.iocoder.yudao.module.survey.controller.admin.open;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.*;
import cn.iocoder.yudao.module.survey.service.open.SurveyPublicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;

// TODO @AI：是不是一些查询，返回的结果可以去掉复核的操作？而是多个结果组合下？类似 SurveyPublicQueryResultRespVO 拆成 2 个会更好？总之，public 几个接口不太合理；建议可以先和我讨论下优化方案；
@Tag(name = "管理后台 - 问卷公开查询")
@RestController
@RequestMapping("/survey/public-query")
@Validated
public class SurveyPublicQueryController {

    @Resource
    private SurveyPublicService publicService;

    // TODO @AI：是不是可以用什么 get 之类的？
    @GetMapping("/get")
    @Operation(summary = "查询公开查询页")
    @Parameter(name = "queryCode", description = "查询码", required = true, example = "aB3dE6gH_a1b2c3d4e5")
    @PermitAll
    @TenantIgnore
    @ApiAccessLog(enable = false)
    public CommonResult<SurveyPublicQueryRespVO> getPublicQuery(@RequestParam("queryCode") String queryCode) {
        return success(publicService.getPublicQuery(queryCode));
    }

    // TODO @AI：是不是可以用什么 get 之类的？
    @PostMapping("/query")
    @Operation(summary = "按条件查询答卷")
    @PermitAll
    @TenantIgnore
    @ApiAccessLog(enable = false, sanitizeKeys = {"conditions"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<SurveyPublicQueryResultRespVO> queryAnswerList(@Valid @RequestBody SurveyPublicQueryReqVO reqVO) {
        return success(publicService.getPublicQueryAnswerList(reqVO, getClientIP()));
    }

    @PutMapping("/update")
    @Operation(summary = "修改查询到的答卷")
    @PermitAll
    @TenantIgnore
    @ApiAccessLog(enable = false, sanitizeKeys = {"conditions", "answers"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<Boolean> updateAnswer(@Valid @RequestBody SurveyPublicQueryUpdateReqVO reqVO) {
        publicService.updatePublicQueryAnswer(reqVO, getClientIP());
        return success(true);
    }

}
