package cn.iocoder.yudao.module.exam.controller.admin.home;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeTodoRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeTrendRespVO;
import cn.iocoder.yudao.module.exam.service.home.ExamHomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 考试首页")
@RestController
@RequestMapping("/exam/home")
@Validated
public class ExamHomeController {

    @Resource
    private ExamHomeService homeService;

    @GetMapping("/get-summary")
    @Operation(summary = "查询首页汇总")
    @PreAuthorize("@ss.hasPermission('exam:home:query')")
    public CommonResult<ExamHomeSummaryRespVO> getHomeSummary() {
        return success(homeService.getHomeSummary(getLoginUserId()));
    }

    @GetMapping("/get-trend")
    @Operation(summary = "查询近 30 天的参考人次与及格率")
    @PreAuthorize("@ss.hasPermission('exam:home:query')")
    public CommonResult<List<ExamHomeTrendRespVO>> getHomeTrend() {
        return success(homeService.getHomeTrend());
    }

    @GetMapping("/get-todo")
    @Operation(summary = "查询首页待办")
    @PreAuthorize("@ss.hasPermission('exam:home:query')")
    public CommonResult<ExamHomeTodoRespVO> getHomeTodo() {
        return success(homeService.getHomeTodo(getLoginUserId()));
    }

}
