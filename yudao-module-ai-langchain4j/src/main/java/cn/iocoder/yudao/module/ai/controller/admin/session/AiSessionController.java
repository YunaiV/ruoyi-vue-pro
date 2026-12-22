package cn.iocoder.yudao.module.ai.controller.admin.session;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.workspace.AiSessionWorkspacePathsReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.session.vo.workspace.AiSessionWorkspaceRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 会话")
@RestController
@RequestMapping("/ai/session")
@Validated
public class AiSessionController {

    @Resource
    private AiSessionService sessionService;
    @Resource
    private AiSessionMessageService sessionMessageService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;

    @Resource
    private AdminUserApi adminUserApi;

    // ==================== 我的 ====================

    @PostMapping("/create-my")
    @Operation(summary = "创建【我的】会话", description = "可一并保存选择的模型、联网搜索、思考档位")
    public CommonResult<Long> createSessionMy(@Valid @RequestBody AiSessionCreateMyReqVO createReqVO) {
        return success(sessionService.createSessionMy(getLoginUserId(), createReqVO));
    }

    @PutMapping("/update-my")
    @Operation(summary = "修改【我的】会话", description = "修改标题、置顶、联网搜索、思考档位；字段为空时不修改")
    public CommonResult<Boolean> updateSessionMy(@Valid @RequestBody AiSessionUpdateMyReqVO updateReqVO) {
        sessionService.updateSessionMy(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PutMapping("/update-model-my")
    @Operation(summary = "切换【我的】会话模型", description = "modelId 为空时恢复 Agent 默认模型；思考档位恢复为模型默认")
    public CommonResult<Boolean> updateSessionModelMy(@Valid @RequestBody AiSessionUpdateModelReqVO updateReqVO) {
        sessionService.updateSessionModelMy(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】会话", description = "连带删除消息")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<Boolean> deleteSessionMy(@RequestParam("id") Long id) {
        sessionService.deleteSessionMy(getLoginUserId(), id);
        return success(true);
    }

    @GetMapping("/get-my")
    @Operation(summary = "获得【我的】会话")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiSessionRespVO> getSessionMy(@RequestParam("id") Long id) {
        AiSessionDO session = sessionService.validateSessionMy(getLoginUserId(), id);
        return success(CollectionUtils.findFirst(buildSessionList(Collections.singletonList(session)), item -> true));
    }

    @GetMapping("/my-list")
    @Operation(summary = "获得【我的】会话列表", description = "置顶在前，其余按最近活跃时间倒序；agentId 为空时返回全部")
    @Parameter(name = "agentId", description = "Agent 编号", example = "1")
    public CommonResult<List<AiSessionRespVO>> getSessionMyList(@RequestParam(value = "agentId", required = false) Long agentId) {
        List<AiSessionDO> list = sessionService.getSessionListByUserId(getLoginUserId(), agentId);
        return success(buildSessionList(list));
    }

    // ==================== 我的：工作空间 ====================

    @GetMapping("/workspace/get-my")
    @Operation(summary = "获得【我的】会话的工作空间", description = "会话在沙箱里的工作目录：是否可用、文件与目录；会话还没有使用过沙箱时返回不可用、空列表")
    @Parameter(name = "sessionId", description = "会话编号", required = true, example = "1024")
    public CommonResult<AiSessionWorkspaceRespVO> getSessionWorkspaceMy(@RequestParam("sessionId") Long sessionId) {
        return success(sessionService.getSessionWorkspaceMy(getLoginUserId(), sessionId));
    }

    @PostMapping("/workspace/upload-my")
    @Operation(summary = "上传文件到【我的】会话的工作空间", description = "同名文件覆盖；unzip 为 true 时把 ZIP 解压到目标目录。"
            + "会话还没有使用过沙箱时，按智能体的沙箱配置分配实例")
    @Parameter(name = "sessionId", description = "会话编号", required = true, example = "1024")
    @Parameter(name = "directory", description = "目标目录，相对会话工作目录；为空表示根目录", example = "data")
    @Parameter(name = "unzip", description = "是否解压 ZIP", example = "false")
    public CommonResult<Boolean> uploadSessionWorkspaceFileMy(@RequestParam("sessionId") Long sessionId,
                                                              @RequestParam(value = "directory", required = false) String directory,
                                                              @RequestParam(value = "unzip", required = false) Boolean unzip,
                                                              @RequestParam("file") MultipartFile file) {
        sessionService.uploadSessionWorkspaceFileMy(getLoginUserId(), sessionId, directory, file,
                Boolean.TRUE.equals(unzip));
        return success(true);
    }

    @DeleteMapping("/workspace/delete-my")
    @Operation(summary = "删除【我的】会话工作空间里的文件、目录", description = "目录连同其下的内容一起删除；已不存在的跳过")
    public CommonResult<Boolean> deleteSessionWorkspaceFileListMy(@Valid @RequestBody AiSessionWorkspacePathsReqVO reqVO) {
        sessionService.deleteSessionWorkspaceFileListMy(getLoginUserId(), reqVO.getSessionId(), reqVO.getPaths());
        return success(true);
    }

    @DeleteMapping("/workspace/clear-my")
    @Operation(summary = "清空【我的】会话的工作空间")
    @Parameter(name = "sessionId", description = "会话编号", required = true, example = "1024")
    public CommonResult<Boolean> clearSessionWorkspaceMy(@RequestParam("sessionId") Long sessionId) {
        sessionService.clearSessionWorkspaceMy(getLoginUserId(), sessionId);
        return success(true);
    }

    @GetMapping("/workspace/download-my")
    @Operation(summary = "下载【我的】会话工作空间里的一个文件", description = "也用于预览")
    @Parameter(name = "sessionId", description = "会话编号", required = true, example = "1024")
    @Parameter(name = "path", description = "相对会话工作目录的路径", required = true, example = "output/report.md")
    public void downloadSessionWorkspaceFileMy(@RequestParam("sessionId") Long sessionId,
                                               @RequestParam("path") String path,
                                               HttpServletResponse response) throws IOException {
        Path file = sessionService.getSessionWorkspaceFileMy(getLoginUserId(), sessionId, path);
        response.setContentLengthLong(Files.size(file));
        Files.copy(file, ServletUtils.getAttachmentOutputStream(response, file.getFileName().toString(),
                MediaType.APPLICATION_OCTET_STREAM_VALUE));
    }

    @PostMapping("/workspace/download-zip-my")
    @Operation(summary = "打包下载【我的】会话工作空间里的文件、目录", description = "路径为空时打包全部")
    public void downloadSessionWorkspaceZipMy(@Valid @RequestBody AiSessionWorkspacePathsReqVO reqVO,
                                              HttpServletResponse response) throws IOException {
        try {
            String fileName = StrUtil.format("workspace-{}.zip", reqVO.getSessionId());
            OutputStream outputStream = ServletUtils.getAttachmentOutputStream(response, fileName,
                    MediaType.APPLICATION_OCTET_STREAM_VALUE);
            sessionService.writeSessionWorkspaceZipMy(getLoginUserId(), reqVO.getSessionId(), reqVO.getPaths(), outputStream);
        } catch (ServiceException e) {
            // 会话、路径不正确时还没有开始输出：去掉附件的响应头，按普通的错误响应返回
            if (!response.isCommitted()) {
                response.reset();
            }
            throw e;
        }
    }

    // ==================== 管理 ====================

    @GetMapping("/page")
    @Operation(summary = "获得会话分页", description = "管理端查看全部用户的会话")
    @PreAuthorize("@ss.hasPermission('ai:session:query')")
    public CommonResult<PageResult<AiSessionRespVO>> getSessionPage(@Validated AiSessionPageReqVO pageReqVO) {
        PageResult<AiSessionDO> pageResult = sessionService.getSessionPage(pageReqVO);
        List<AiSessionRespVO> list = buildSessionList(pageResult.getList());
        Map<Long, Long> messageCountMap = sessionMessageService.getSessionMessageCountMap(convertSet(list, AiSessionRespVO::getId));
        list.forEach(session -> session.setMessageCount(messageCountMap.get(session.getId())));
        return success(new PageResult<>(list, pageResult.getTotal()));
    }

    private List<AiSessionRespVO> buildSessionList(List<AiSessionDO> list) {
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, AiAgentDO> agentMap = agentService.getAgentMap(convertSet(list, AiSessionDO::getAgentId));
        Map<Long, AiModelDO> modelMap = modelService.getModelMap(convertSet(list, AiSessionDO::getModelId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiSessionDO::getUserId));
        return BeanUtils.toBean(list, AiSessionRespVO.class, respVO -> {
            MapUtils.findAndThen(agentMap, respVO.getAgentId(), agent ->
                    respVO.setAgentName(agent.getName()).setAgentAvatar(agent.getAvatar()));
            MapUtils.findAndThen(modelMap, respVO.getModelId(), model -> respVO.setModelName(model.getName()));
            MapUtils.findAndThen(userMap, respVO.getUserId(), user -> respVO.setUserNickname(user.getNickname()));
        });
    }

}
