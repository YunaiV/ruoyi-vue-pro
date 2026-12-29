package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心课程答疑")
@RestController
@RequestMapping("/lms/portal/qa")
@Validated
public class LmsPortalQaController {

    @Resource
    private LmsCourseQaService courseQaService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询课程答疑分页", description = "不包含已隐藏的提问")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<PageResult<LmsCourseQaRespVO>> getQaPage(@Valid LmsPortalQaPageReqVO pageReqVO) {
        PageResult<LmsCourseQaDO> pageResult = courseQaService.getPortalQaPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildQaList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/create")
    @Operation(summary = "新增提问或追问")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Long> createQuestion(@Valid @RequestBody LmsPortalQaCreateReqVO createReqVO) {
        return success(courseQaService.createQuestion(createReqVO, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除本人未被回复的提问")
    @Parameter(name = "id", description = "提问编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> deleteQuestion(@RequestParam("id") Long id) {
        courseQaService.deleteQuestion(id, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsCourseQaRespVO> buildQaList(List<LmsCourseQaDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询回复与发布人
        List<LmsCourseQaDO> replies = courseQaService.getQaListByParentIds(convertSet(list, LmsCourseQaDO::getId));
        Map<Long, List<LmsCourseQaDO>> replyMap = convertMultiMap(replies, LmsCourseQaDO::getParentId);
        Set<Long> userIds = convertSet(list, LmsCourseQaDO::getUserId);
        userIds.addAll(convertSet(replies, LmsCourseQaDO::getUserId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        // 2. 拼接数据
        return convertList(list, question -> buildQa(question, userMap)
                .setReplies(convertList(replyMap.get(question.getId()), reply -> buildQa(reply, userMap))));
    }

    private static LmsCourseQaRespVO buildQa(LmsCourseQaDO qa, Map<Long, AdminUserRespDTO> userMap) {
        return BeanUtils.toBean(qa, LmsCourseQaRespVO.class, respVO ->
                MapUtils.findAndThen(userMap, qa.getUserId(), user -> respVO.setNickname(user.getNickname())));
    }

}
