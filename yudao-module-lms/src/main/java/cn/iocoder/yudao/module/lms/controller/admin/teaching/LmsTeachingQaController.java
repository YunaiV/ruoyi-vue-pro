package cn.iocoder.yudao.module.lms.controller.admin.teaching;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaHideReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaReplyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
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

@Tag(name = "管理后台 - LMS 学员答疑")
@RestController
@RequestMapping("/lms/teaching/qa")
@Validated
public class LmsTeachingQaController {

    @Resource
    private LmsCourseQaService courseQaService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询学员答疑分页", description = "默认只查询本人课程")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:query')")
    public CommonResult<PageResult<LmsCourseQaRespVO>> getQaPage(@Valid LmsTeachingQaPageReqVO pageReqVO) {
        PageResult<LmsCourseQaDO> pageResult = courseQaService.getTeachingQaPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildQaList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/reply")
    @Operation(summary = "回复提问")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:reply')")
    public CommonResult<Long> replyQuestion(@Valid @RequestBody LmsTeachingQaReplyReqVO replyReqVO) {
        return success(courseQaService.replyQuestion(replyReqVO, getLoginUserId()));
    }

    @PutMapping("/update-top")
    @Operation(summary = "置顶或取消置顶提问")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:manage')")
    public CommonResult<Boolean> updateQuestionTop(@Valid @RequestBody LmsTeachingQaTopReqVO topReqVO) {
        courseQaService.updateQuestionTop(topReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-hidden")
    @Operation(summary = "隐藏或恢复提问")
    @PreAuthorize("@ss.hasPermission('lms:teaching-qa:hide')")
    public CommonResult<Boolean> updateQuestionHidden(@Valid @RequestBody LmsTeachingQaHideReqVO hideReqVO) {
        courseQaService.updateQuestionHidden(hideReqVO, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsCourseQaRespVO> buildQaList(List<LmsCourseQaDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1.1 查询课程与课时
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsCourseQaDO::getCourseId));
        Map<Long, LmsCourseLessonDO> lessonMap = courseLessonService.getLessonMap(convertSet(list, LmsCourseQaDO::getLessonId));
        // 1.2 查询回复与发布人
        List<LmsCourseQaDO> replies = courseQaService.getQaListByParentIds(convertSet(list, LmsCourseQaDO::getId));
        Map<Long, List<LmsCourseQaDO>> replyMap = convertMultiMap(replies, LmsCourseQaDO::getParentId);
        Set<Long> userIds = convertSet(list, LmsCourseQaDO::getUserId);
        userIds.addAll(convertSet(replies, LmsCourseQaDO::getUserId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);

        // 2. 拼接数据
        return convertList(list, question -> {
            LmsCourseQaRespVO respVO = buildQa(question, userMap)
                    .setReplies(convertList(replyMap.get(question.getId()), reply -> buildQa(reply, userMap)));
            MapUtils.findAndThen(courseMap, question.getCourseId(), course -> respVO.setCourseName(course.getName()));
            MapUtils.findAndThen(lessonMap, question.getLessonId(), lesson -> respVO.setLessonName(lesson.getName()));
            return respVO;
        });
    }

    private static LmsCourseQaRespVO buildQa(LmsCourseQaDO qa, Map<Long, AdminUserRespDTO> userMap) {
        return BeanUtils.toBean(qa, LmsCourseQaRespVO.class, respVO ->
                MapUtils.findAndThen(userMap, qa.getUserId(), user -> respVO.setNickname(user.getNickname())));
    }

}
