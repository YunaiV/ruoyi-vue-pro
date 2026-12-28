package cn.iocoder.yudao.module.lms.controller.admin.lecturer;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerUpdateStatusReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - LMS 讲师")
@RestController
@RequestMapping("/lms/lecturer")
@Validated
public class LmsLecturerController {

    @Resource
    private LmsLecturerService lecturerService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询讲师分页")
    @PreAuthorize("@ss.hasPermission('lms:lecturer:query')")
    public CommonResult<PageResult<LmsLecturerRespVO>> getLecturerPage(@Valid LmsLecturerPageReqVO pageReqVO) {
        PageResult<LmsLecturerDO> pageResult = lecturerService.getLecturerPage(pageReqVO);
        return success(new PageResult<>(buildLecturerList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询讲师精简列表", description = "默认包含启用和停用的讲师，可按状态筛选，主要用于前端的下拉选项")
    @Parameter(name = "status", description = "状态，参见 CommonStatusEnum 枚举，不传时返回全部", example = "0")
    public CommonResult<List<LmsLecturerRespVO>> getSimpleLecturerList(
            @RequestParam(value = "status", required = false) @InEnum(CommonStatusEnum.class) Integer status) {
        List<LmsLecturerDO> list = lecturerService.getLecturerListByStatus(status);
        // 登录即可访问，不返回联系电话、后台用户编号
        return success(convertList(list, lecturer -> new LmsLecturerRespVO().setId(lecturer.getId())
                .setName(lecturer.getName()).setPosition(lecturer.getPosition())
                .setAvatar(lecturer.getAvatar()).setStatus(lecturer.getStatus())));
    }

    @GetMapping("/get")
    @Operation(summary = "查询讲师")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:lecturer:query')")
    public CommonResult<LmsLecturerRespVO> getLecturer(@RequestParam("id") Long id) {
        LmsLecturerDO lecturer = lecturerService.getLecturer(id);
        return success(buildLecturer(lecturer));
    }

    @PostMapping("/create")
    @Operation(summary = "新增讲师")
    @PreAuthorize("@ss.hasPermission('lms:lecturer:create')")
    public CommonResult<Long> createLecturer(@Valid @RequestBody LmsLecturerSaveReqVO createReqVO) {
        return success(lecturerService.createLecturer(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新讲师")
    @PreAuthorize("@ss.hasPermission('lms:lecturer:update')")
    public CommonResult<Boolean> updateLecturer(@Valid @RequestBody LmsLecturerSaveReqVO updateReqVO) {
        lecturerService.updateLecturer(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新讲师状态")
    @PreAuthorize("@ss.hasPermission('lms:lecturer:update')")
    public CommonResult<Boolean> updateLecturerStatus(@Valid @RequestBody LmsLecturerUpdateStatusReqVO reqVO) {
        lecturerService.updateLecturerStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除讲师")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:lecturer:delete')")
    public CommonResult<Boolean> deleteLecturer(@RequestParam("id") Long id) {
        lecturerService.deleteLecturer(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private LmsLecturerRespVO buildLecturer(LmsLecturerDO lecturer) {
        if (lecturer == null) {
            return null;
        }
        return buildLecturerList(Collections.singletonList(lecturer)).get(0);
    }

    private List<LmsLecturerRespVO> buildLecturerList(List<LmsLecturerDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询用户与关联课程数
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, LmsLecturerDO::getUserId));
        Map<Long, Integer> courseCountMap = lecturerService.getCourseCountMap(convertSet(list, LmsLecturerDO::getId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsLecturerRespVO.class, lecturer -> {
            MapUtils.findAndThen(userMap, lecturer.getUserId(), user -> lecturer.setUserNickname(user.getNickname()));
            lecturer.setCourseCount(courseCountMap.getOrDefault(lecturer.getId(), 0));
        });
    }

}
