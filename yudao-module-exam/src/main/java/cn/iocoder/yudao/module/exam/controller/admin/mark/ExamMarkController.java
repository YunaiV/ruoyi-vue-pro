package cn.iocoder.yudao.module.exam.controller.admin.mark;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkRecordRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.framework.system.ExamSystemAdapter;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkRecordService;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkService;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 阅卷")
@RestController
@RequestMapping("/exam/mark")
@Validated
public class ExamMarkController {

    /**
     * 查看全部答卷的权限标识；没有时，只能处理自己负责的考试
     */
    private static final String PERMISSION_QUERY_ALL = "exam:mark:query-all";

    @Resource
    private ExamMarkService markService;
    @Resource
    private ExamMarkRecordService markRecordService;

    @Resource
    private ExamSystemAdapter systemAdapter;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @GetMapping("/exam-simple-list")
    @Operation(summary = "查询可以阅卷的考试精简列表")
    @PreAuthorize("@ss.hasPermission('exam:mark:query')")
    public CommonResult<List<ExamExaminationRespVO>> getMarkExamSimpleList() {
        return success(convertList(markService.getMarkExamList(getLoginUserId(), isQueryAll()),
                exam -> new ExamExaminationRespVO().setId(exam.getId()).setName(exam.getName())));
    }

    @GetMapping("/answer-page")
    @Operation(summary = "查询阅卷的答卷分页")
    @PreAuthorize("@ss.hasPermission('exam:mark:query')")
    public CommonResult<PageResult<ExamMarkAnswerRespVO>> getMarkAnswerPage(@Valid ExamMarkPageReqVO pageReqVO) {
        return success(markService.getMarkAnswerPage(pageReqVO, getLoginUserId(), isQueryAll()));
    }

    @GetMapping("/get-detail")
    @Operation(summary = "查询阅卷的答卷详情")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:mark:query')")
    public CommonResult<ExamAnswerDetailRespVO> getMarkAnswerDetail(@RequestParam("answerId") Long answerId) {
        return success(markService.getMarkAnswerDetail(answerId, getLoginUserId(), isQueryAll()));
    }

    @GetMapping("/get-answer-detail")
    @Operation(summary = "查询管理员的答卷详情")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<ExamAnswerDetailRespVO> getAnswerDetail(@RequestParam("id") Long id) {
        return success(markService.getAnswerDetail(id));
    }

    @PutMapping("/score")
    @Operation(summary = "单题打分")
    @PreAuthorize("@ss.hasPermission('exam:mark:score')")
    public CommonResult<Boolean> scoreQuestion(@Valid @RequestBody ExamMarkScoreReqVO scoreReqVO) {
        markService.scoreQuestion(scoreReqVO, getLoginUserId(), isQueryAll());
        return success(true);
    }

    @PutMapping("/finish")
    @Operation(summary = "完成阅卷")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:mark:score')")
    public CommonResult<Boolean> finishAnswer(@RequestParam("answerId") Long answerId) {
        markService.finishAnswer(answerId, getLoginUserId(), isQueryAll());
        return success(true);
    }

    @PutMapping("/adjust")
    @Operation(summary = "改分")
    @PreAuthorize("@ss.hasPermission('exam:mark:adjust')")
    public CommonResult<ExamMarkAdjustRespVO> adjustScore(@Valid @RequestBody ExamMarkAdjustReqVO adjustReqVO) {
        return success(markService.adjustScore(adjustReqVO, getLoginUserId()));
    }

    @GetMapping("/record-list")
    @Operation(summary = "查询答卷的阅卷流水列表")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<List<ExamMarkRecordRespVO>> getMarkRecordList(@RequestParam("answerId") Long answerId) {
        List<ExamMarkRecordDO> list = markRecordService.getMarkRecordListByAnswerId(answerId);
        Map<Long, AdminUserRespDTO> userMap = systemAdapter.getUserMap(
                convertSet(list, ExamMarkRecordDO::getOperatorUserId));
        return success(BeanUtils.toBean(list, ExamMarkRecordRespVO.class, record ->
                MapUtils.findAndThen(userMap, record.getOperatorUserId(),
                        user -> record.setOperatorUserName(user.getNickname()))));
    }

    private boolean isQueryAll() {
        return securityFrameworkService.hasPermission(PERMISSION_QUERY_ALL);
    }

}
