package cn.iocoder.yudao.module.exam.controller.admin.exam;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamQuestionOptionStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamRankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;
import cn.iocoder.yudao.module.exam.service.exam.ExamStatisticsService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - EXAM 考情统计")
@RestController
@RequestMapping("/exam/statistics")
@Validated
public class ExamStatisticsController {

    @Resource
    private ExamStatisticsService statisticsService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/get-summary")
    @Operation(summary = "查询考情统计汇总")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<ExamStatisticsRespVO> getStatisticsSummary(@RequestParam("examinationId") Long examinationId) {
        ExamStatisticsRespVO respVO = statisticsService.getExamStatistics(examinationId);
        fillDeptName(respVO.getDepts());
        return success(respVO);
    }

    @GetMapping("/get-question-option-stat")
    @Operation(summary = "查询单题的选项分布")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<ExamQuestionOptionStatRespVO> getQuestionOptionStat(
            @RequestParam("examinationId") Long examinationId, @RequestParam("questionId") Long questionId) {
        return success(statisticsService.getQuestionOptionStat(examinationId, questionId));
    }

    @GetMapping("/get-rank-list")
    @Operation(summary = "查询考试的成绩排名")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<ExamRankRespVO> getRankList(@RequestParam("examinationId") Long examinationId) {
        ExamRankRespVO respVO = statisticsService.getExamRank(examinationId);
        fillRankUser(respVO.getList());
        return success(respVO);
    }

    // ========== VO 拼装 ==========

    /**
     * 填充排名列表的考生姓名与部门名称；用户或部门已删除时留空
     */
    private void fillRankUser(List<ExamRankRespVO.Item> items) {
        if (CollUtil.isEmpty(items)) {
            return;
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(items, ExamRankRespVO.Item::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        items.forEach(item -> MapUtils.findAndThen(userMap, item.getUserId(), user -> {
            item.setNickname(user.getNickname());
            MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> item.setDeptName(dept.getName()));
        }));
    }

    /**
     * 填充部门统计的部门名称；部门已删除、考生没有部门时留空
     */
    private void fillDeptName(List<ExamStatisticsRespVO.Dept> depts) {
        if (CollUtil.isEmpty(depts)) {
            return;
        }
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(depts, ExamStatisticsRespVO.Dept::getDeptId));
        depts.forEach(dept -> MapUtils.findAndThen(deptMap, dept.getDeptId(),
                deptDTO -> dept.setDeptName(deptDTO.getName())));
    }

}
