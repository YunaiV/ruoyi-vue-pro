package cn.iocoder.yudao.module.ai.controller.admin.skill;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.file.AiSkillFileContentReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.file.AiSkillFileCreateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.file.AiSkillFileMoveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.file.AiSkillFileRenameReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.file.AiSkillFileRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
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

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SKILL_FILE_NOT_EXISTS;

@Tag(name = "管理后台 - AI 技能文件")
@RestController
@RequestMapping("/ai/skill/file")
@Validated
public class AiSkillFileController {

    @Resource
    private AiSkillFileService skillFileService;
    @Resource
    private AiSkillService skillService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @GetMapping("/list")
    @Operation(summary = "查询技能文件列表", description = "平铺返回技能下的全部节点（包含文件内容）")
    @Parameter(name = "skillId", description = "技能编号", required = true, example = "1")
    public CommonResult<List<AiSkillFileRespVO>> getSkillFileList(@RequestParam("skillId") Long skillId) {
        validateSkillReadable(skillId);
        List<AiSkillFileDO> list = skillFileService.getSkillFileListBySkillId(skillId);
        return success(BeanUtils.toBean(list, AiSkillFileRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "查询技能文件", description = "包含文件内容")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiSkillFileRespVO> getSkillFile(@RequestParam("id") Long id) {
        AiSkillFileDO skillFile = skillFileService.getSkillFile(id);
        if (skillFile == null) {
            return success(null);
        }
        validateSkillReadable(skillFile.getSkillId());
        return success(BeanUtils.toBean(skillFile, AiSkillFileRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "新增技能目录或文件")
    @PreAuthorize("@ss.hasPermission('ai:skill:update')")
    public CommonResult<Long> createSkillFile(@Valid @RequestBody AiSkillFileCreateReqVO createReqVO) {
        validateSkillEditable(createReqVO.getSkillId());
        return success(skillFileService.createSkillFile(createReqVO));
    }

    @PutMapping("/rename")
    @Operation(summary = "重命名技能目录或文件")
    @PreAuthorize("@ss.hasPermission('ai:skill:update')")
    public CommonResult<Boolean> renameSkillFile(@Valid @RequestBody AiSkillFileRenameReqVO renameReqVO) {
        validateSkillFileEditable(renameReqVO.getId());
        skillFileService.renameSkillFile(renameReqVO);
        return success(true);
    }

    @PutMapping("/move")
    @Operation(summary = "移动技能目录或文件")
    @PreAuthorize("@ss.hasPermission('ai:skill:update')")
    public CommonResult<Boolean> moveSkillFile(@Valid @RequestBody AiSkillFileMoveReqVO moveReqVO) {
        validateSkillFileEditable(moveReqVO.getId());
        skillFileService.moveSkillFile(moveReqVO);
        return success(true);
    }

    @PutMapping("/update-content")
    @Operation(summary = "更新技能文件内容", description = "保存 SKILL.md 时校验头信息；头信息的 description 不回写技能简介")
    @PreAuthorize("@ss.hasPermission('ai:skill:update')")
    public CommonResult<Boolean> updateSkillFileContent(@Valid @RequestBody AiSkillFileContentReqVO contentReqVO) {
        validateSkillFileEditable(contentReqVO.getId());
        skillFileService.updateSkillFileContent(contentReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除技能目录或文件", description = "目录递归删除后代")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:skill:update')")
    public CommonResult<Boolean> deleteSkillFile(@RequestParam("id") Long id) {
        validateSkillFileEditable(id);
        skillFileService.deleteSkillFile(id);
        return success(true);
    }

    // ==================== 权限校验 ====================

    /**
     * 校验技能可读：本人的技能、同租户已公开且启用的技能；拥有发布权限的管理员可读全部
     */
    private void validateSkillReadable(Long skillId) {
        boolean publishPermission = securityFrameworkService.hasPermission(AiPermissionConstants.SKILL_PUBLISH);
        skillService.validateSkillReadable(skillId, getLoginUserId(), publishPermission);
    }

    /**
     * 校验技能可编辑：只有所有者可维护，公开后仍可编辑；管理员不能编辑他人的技能
     */
    private void validateSkillEditable(Long skillId) {
        skillService.validateSkillOwner(skillId, getLoginUserId());
    }

    private void validateSkillFileEditable(Long id) {
        AiSkillFileDO skillFile = skillFileService.getSkillFile(id);
        if (skillFile == null) {
            throw exception(SKILL_FILE_NOT_EXISTS);
        }
        validateSkillEditable(skillFile.getSkillId());
    }

}
