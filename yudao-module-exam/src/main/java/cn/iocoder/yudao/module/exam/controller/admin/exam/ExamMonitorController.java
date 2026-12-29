package cn.iocoder.yudao.module.exam.controller.admin.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamAnswerEventRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorExtendReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorViolateReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorWarnReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamStatisticsService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 在考监控")
@RestController
@RequestMapping("/exam/monitor")
@Validated
public class ExamMonitorController {

    @Resource
    private ExamStatisticsService statisticsService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamCandidateService candidateService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/get-summary")
    @Operation(summary = "查询在考监控汇总")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<ExamMonitorSummaryRespVO> getMonitorSummary(@RequestParam("examinationId") Long examinationId) {
        return success(statisticsService.getMonitorSummary(examinationId));
    }

    @GetMapping("/answer-page")
    @Operation(summary = "查询在考监控的答卷分页")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<PageResult<ExamMonitorAnswerRespVO>> getMonitorAnswerPage(
            @Valid ExamMonitorAnswerPageReqVO pageReqVO) {
        PageResult<ExamAnswerDO> pageResult = answerService.getMonitorAnswerPage(pageReqVO);
        return success(buildMonitorAnswerPage(pageResult));
    }

    @GetMapping("/event-list")
    @Operation(summary = "查询答卷的事件列表")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<List<ExamAnswerEventRespVO>> getAnswerEventList(@RequestParam("answerId") Long answerId) {
        List<ExamAnswerEventDO> events = answerService.getAnswerEventList(answerId);
        if (CollUtil.isEmpty(events)) {
            return success(Collections.emptyList());
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(events, ExamAnswerEventDO::getOperatorUserId));
        return success(BeanUtils.toBean(events, ExamAnswerEventRespVO.class, event ->
                MapUtils.findAndThen(userMap, event.getOperatorUserId(),
                        user -> event.setOperatorUserName(user.getNickname()))));
    }

    @PostMapping("/warn")
    @Operation(summary = "发送监考警告")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<Boolean> warnAnswer(@Valid @RequestBody ExamMonitorWarnReqVO reqVO) {
        answerService.warnAnswer(reqVO.getAnswerId(), reqVO.getMessage(), getLoginUserId());
        return success(true);
    }

    @PutMapping("/extend")
    @Operation(summary = "监考补时")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<Boolean> extendAnswer(@Valid @RequestBody ExamMonitorExtendReqVO reqVO) {
        answerService.extendAnswer(reqVO.getAnswerId(), reqVO.getMinutes(), reqVO.getReason(), getLoginUserId());
        return success(true);
    }

    @PutMapping("/force-submit")
    @Operation(summary = "监考强制收卷")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<Boolean> forceSubmitAnswer(@RequestParam("answerId") Long answerId) {
        answerService.forceSubmitAnswer(answerId, getLoginUserId());
        return success(true);
    }

    @PutMapping("/violate")
    @Operation(summary = "违纪作废")
    @PreAuthorize("@ss.hasPermission('exam:examination:monitor')")
    public CommonResult<Boolean> violateAnswer(@Valid @RequestBody ExamMonitorViolateReqVO reqVO) {
        answerService.violateAnswer(reqVO.getAnswerId(), reqVO.getReason(), getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    /**
     * 拼装在考监控的答卷分页：补充考生姓名、部门、个人加时、已答题数与是否在线
     *
     * @param pageResult 答卷分页
     * @return 在考监控的答卷分页
     */
    private PageResult<ExamMonitorAnswerRespVO> buildMonitorAnswerPage(PageResult<ExamAnswerDO> pageResult) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        // 1. 查询考生、用户与部门，以及已答题数
        List<ExamAnswerDO> answers = pageResult.getList();
        Map<Long, ExamCandidateDO> candidateMap = candidateService.getCandidateMap(
                convertSet(answers, ExamAnswerDO::getCandidateId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(answers, ExamAnswerDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        Map<Long, Long> answeredCountMap = answerService.getAnsweredCountMap(convertSet(answers, ExamAnswerDO::getId));

        // 2. 拼装 VO
        LocalDateTime now = LocalDateTime.now();
        return BeanUtils.toBean(pageResult, ExamMonitorAnswerRespVO.class, answer -> {
            MapUtils.findAndThen(candidateMap, answer.getCandidateId(), candidate -> {
                answer.setExtraMinutes(candidate.getExtraMinutes());
                MapUtils.findAndThen(userMap, candidate.getUserId(), user -> {
                    answer.setNickname(user.getNickname());
                    MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> answer.setDeptName(dept.getName()));
                });
            });
            answer.setAnsweredCount(answeredCountMap.getOrDefault(answer.getId(), 0L))
                    .setOnline(ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.ANSWERING.getStatus())
                            && ExamAnswerUtils.isOnline(answer.getLastHeartbeatTime(), now));
        });
    }

}
