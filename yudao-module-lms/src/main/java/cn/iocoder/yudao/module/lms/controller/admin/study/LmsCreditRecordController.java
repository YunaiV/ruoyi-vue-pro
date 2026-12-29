package cn.iocoder.yudao.module.lms.controller.admin.study;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - LMS 学分")
@RestController
@RequestMapping("/lms/credit-record")
@Validated
public class LmsCreditRecordController {

    @Resource
    private LmsCreditRecordService creditRecordService;
    @Resource
    private LmsCourseService courseService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/summary-page")
    @Operation(summary = "查询年度学分汇总分页")
    @PreAuthorize("@ss.hasPermission('lms:credit-record:query')")
    public CommonResult<PageResult<LmsCreditSummaryRespVO>> getCreditSummaryPage(@Valid LmsCreditSummaryPageReqVO pageReqVO) {
        PageResult<LmsCreditRecordDO> pageResult = creditRecordService.getCreditSummaryPage(pageReqVO);
        return success(new PageResult<>(buildCreditSummaryList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/page")
    @Operation(summary = "查询学分流水分页")
    @PreAuthorize("@ss.hasPermission('lms:credit-record:query')")
    public CommonResult<PageResult<LmsCreditRecordRespVO>> getCreditRecordPage(@Valid LmsCreditRecordPageReqVO pageReqVO) {
        PageResult<LmsCreditRecordDO> pageResult = creditRecordService.getCreditRecordPage(pageReqVO);
        return success(new PageResult<>(buildCreditRecordList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/create")
    @Operation(summary = "调整学分")
    @PreAuthorize("@ss.hasPermission('lms:credit-record:create')")
    @Idempotent(timeout = 5, message = "正在调整中，请勿重复提交")
    public CommonResult<Long> createManualCreditRecord(@Valid @RequestBody LmsCreditRecordCreateReqVO createReqVO) {
        return success(creditRecordService.createManualCreditRecord(createReqVO));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出年度学分汇总 Excel")
    @PreAuthorize("@ss.hasPermission('lms:credit-record:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportCreditSummaryExcel(@Valid LmsCreditSummaryPageReqVO pageReqVO, HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<LmsCreditRecordDO> pageResult = creditRecordService.getCreditSummaryPage(pageReqVO);
        List<LmsCreditRecordDO> list = pageResult.getList();
        ExcelUtils.write(response, "年度学分汇总.xls", "数据", LmsCreditSummaryRespVO.class, buildCreditSummaryList(list));
    }

    // ========== VO 拼装 ==========

    private List<LmsCreditRecordRespVO> buildCreditRecordList(List<LmsCreditRecordDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程、用户与部门
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsCreditRecordDO::getCourseId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, LmsCreditRecordDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(list, LmsCreditRecordDO::getDeptId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsCreditRecordRespVO.class, record -> {
            MapUtils.findAndThen(courseMap, record.getCourseId(), course -> record.setCourseName(course.getName()));
            MapUtils.findAndThen(userMap, record.getUserId(), user -> record.setNickname(user.getNickname()));
            MapUtils.findAndThen(deptMap, record.getDeptId(), dept -> record.setDeptName(dept.getName()));
        });
    }

    private List<LmsCreditSummaryRespVO> buildCreditSummaryList(List<LmsCreditRecordDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询用户与用户当前所在的部门
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, LmsCreditRecordDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        // 2. 拼接数据
        return convertList(list, record -> {
            LmsCreditSummaryRespVO summary = new LmsCreditSummaryRespVO().setUserId(record.getUserId())
                    .setTotalCredit(record.getCredit());
            MapUtils.findAndThen(userMap, record.getUserId(), user -> {
                summary.setNickname(user.getNickname()).setDeptId(user.getDeptId());
                MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> summary.setDeptName(dept.getName()));
            });
            return summary;
        });
    }

}
