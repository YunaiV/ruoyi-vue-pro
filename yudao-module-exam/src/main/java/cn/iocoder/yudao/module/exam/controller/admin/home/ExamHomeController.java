package cn.iocoder.yudao.module.exam.controller.admin.home;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.service.home.ExamHomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 考试首页")
@RestController
@RequestMapping("/exam/home")
@Validated
public class ExamHomeController {

    @Resource
    private ExamHomeService homeService;

    @GetMapping("/get")
    @Operation(summary = "查询首页数据", description = "包含指标、近 30 天趋势与待办")
    @PreAuthorize("@ss.hasPermission('exam:home:query')")
    public CommonResult<ExamHomeRespVO> getHome() {
        return success(homeService.getHome(getLoginUserId()));
    }

}
