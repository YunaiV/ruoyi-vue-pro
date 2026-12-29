package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.credit.LmsPortalCreditSummaryRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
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

import java.math.BigDecimal;
import java.time.Year;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.getSumValue;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心我的学分")
@RestController
@RequestMapping("/lms/portal/credit")
@Validated
public class LmsPortalCreditController {

    @Resource
    private LmsCreditRecordService creditRecordService;
    @Resource
    private LmsCourseService courseService;

    @GetMapping("/get-summary")
    @Operation(summary = "获得我的年度学分与流水")
    @Parameter(name = "creditYear", description = "归属年度，为空时使用当前年度", example = "2026")
    @PreAuthorize("@ss.hasPermission('lms:portal-credit:query')")
    public CommonResult<LmsPortalCreditSummaryRespVO> getMyCreditSummary(
            @RequestParam(value = "creditYear", required = false) Integer creditYear) {
        // 1. 查询流水与课程
        Integer year = ObjUtil.defaultIfNull(creditYear, Year.now().getValue());
        List<LmsCreditRecordDO> records = creditRecordService.getCreditRecordList(getLoginUserId(), year);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(records, LmsCreditRecordDO::getCourseId));
        // 2. 拼接数据
        BigDecimal totalCredit = getSumValue(records, LmsCreditRecordDO::getCredit, BigDecimal::add, BigDecimal.ZERO);
        return success(new LmsPortalCreditSummaryRespVO().setCreditYear(year).setTotalCredit(totalCredit)
                .setRecords(BeanUtils.toBean(records, LmsCreditRecordRespVO.class, record ->
                        MapUtils.findAndThen(courseMap, record.getCourseId(), course -> record.setCourseName(course.getName())))));
    }

}
