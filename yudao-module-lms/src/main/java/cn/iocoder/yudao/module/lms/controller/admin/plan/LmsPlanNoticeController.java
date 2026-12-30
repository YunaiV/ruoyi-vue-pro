package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticeRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticeSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticeUpdateTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanNoticeDO;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanNoticeService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 培训计划公告")
@RestController
@RequestMapping("/lms/plan/notice")
@Validated
public class LmsPlanNoticeController {

    @Resource
    private LmsPlanNoticeService planNoticeService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询培训计划公告分页")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<PageResult<LmsPlanNoticeRespVO>> getPlanNoticePage(@Valid LmsPlanNoticePageReqVO pageReqVO) {
        PageResult<LmsPlanNoticeDO> pageResult = planNoticeService.getPlanNoticePage(pageReqVO);
        return success(new PageResult<>(buildPlanNoticeList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/create")
    @Operation(summary = "发布培训计划公告")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Long> createPlanNotice(@Valid @RequestBody LmsPlanNoticeSaveReqVO createReqVO) {
        return success(planNoticeService.createPlanNotice(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "修改培训计划公告")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> updatePlanNotice(@Valid @RequestBody LmsPlanNoticeSaveReqVO updateReqVO) {
        planNoticeService.updatePlanNotice(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-top")
    @Operation(summary = "置顶或取消置顶培训计划公告")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> updatePlanNoticeTop(@Valid @RequestBody LmsPlanNoticeUpdateTopReqVO updateReqVO) {
        planNoticeService.updatePlanNoticeTop(updateReqVO.getId(), updateReqVO.getTop());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除培训计划公告")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> deletePlanNotice(@RequestParam("id") Long id) {
        planNoticeService.deletePlanNotice(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPlanNoticeRespVO> buildPlanNoticeList(List<LmsPlanNoticeDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询发布人
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, LmsPlanNoticeDO::getPublisherUserId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsPlanNoticeRespVO.class, notice ->
                MapUtils.findAndThen(userMap, notice.getPublisherUserId(), user -> notice.setPublisherUserNickname(user.getNickname())));
    }

}
