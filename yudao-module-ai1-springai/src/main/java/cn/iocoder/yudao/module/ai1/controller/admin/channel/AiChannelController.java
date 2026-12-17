package cn.iocoder.yudao.module.ai1.controller.admin.channel;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelCheckRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.AiChannelDO;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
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

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 消息渠道")
@RestController
@RequestMapping("/ai1/channel")
@Validated
public class AiChannelController {

    @Resource
    private AiChannelService channelService;

    @Resource
    private AdminUserApi adminUserApi;

    // ========== 我的渠道 ==========

    @GetMapping("/my-page")
    @Operation(summary = "获得【我的】消息渠道分页", description = "不返回凭证配置")
    public CommonResult<PageResult<AiChannelRespVO>> getChannelMyPage(@Validated AiChannelPageReqVO pageReqVO) {
        PageResult<AiChannelDO> pageResult = channelService.getChannelPage(pageReqVO.setUserId(getLoginUserId()));
        return success(new PageResult<>(convertList(pageResult.getList(), this::buildChannel), pageResult.getTotal()));
    }

    @PostMapping("/create-my")
    @Operation(summary = "创建【我的】消息渠道")
    @PreAuthorize("@ss.hasPermission('ai1:channel:create')")
    @ApiAccessLog(sanitizeKeys = "webhookUrl") // Webhook 地址带有令牌，不记录到访问日志；加签密钥、SMTP 密码已在默认敏感字段里
    public CommonResult<Long> createChannelMy(@Valid @RequestBody AiChannelSaveReqVO createReqVO) {
        return success(channelService.createChannelMy(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】消息渠道", description = "渠道类型不能修改；凭证配置整体提交")
    @PreAuthorize("@ss.hasPermission('ai1:channel:update')")
    @ApiAccessLog(sanitizeKeys = "webhookUrl") // Webhook 地址带有令牌，不记录到访问日志；加签密钥、SMTP 密码已在默认敏感字段里
    public CommonResult<Boolean> updateChannelMy(@Valid @RequestBody AiChannelSaveReqVO updateReqVO) {
        channelService.updateChannelMy(updateReqVO, getLoginUserId());
        return success(true);
    }

    // TODO @AI：开启停用，是不是不独立接口噢？目前都是独立接口么？工作流也是么？（先讨论）
    @PutMapping("/update-status-my")
    @Operation(summary = "启用、停用【我的】消息渠道")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "status", description = "状态", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:channel:update')")
    public CommonResult<Boolean> updateChannelStatusMy(@RequestParam("id") Long id,
                                                       @RequestParam("status") @InEnum(CommonStatusEnum.class) Integer status) {
        channelService.updateChannelStatusMy(id, status, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】消息渠道")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:channel:delete')")
    public CommonResult<Boolean> deleteChannelMy(@RequestParam("id") Long id) {
        channelService.deleteChannelMy(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get-my")
    @Operation(summary = "获得【我的】消息渠道", description = "返回完整的凭证配置，用于编辑")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiChannelRespVO> getChannelMy(@RequestParam("id") Long id) {
        AiChannelDO channel = channelService.getChannel(id);
        if (channel == null || !getLoginUserId().equals(channel.getUserId())) {
            return success(null);
        }
        return success(BeanUtils.toBean(channel, AiChannelRespVO.class));
    }

    @PostMapping("/check-my")
    @Operation(summary = "检测【我的】消息渠道的连接", description = "飞书、钉钉、企业微信会往群里发一条测试消息；邮件只做 SMTP 连接与认证。"
            + "检测结果只返回，不保存")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:channel:update')")
    public CommonResult<AiChannelCheckRespVO> checkChannelMy(@RequestParam("id") Long id) {
        return success(channelService.checkChannelMy(id, getLoginUserId()));
    }

    @PostMapping("/test")
    @Operation(summary = "按表单里的凭证配置检测连接", description = "用于新增、编辑弹窗，不保存；使用表单里的完整凭证配置")
    @PreAuthorize("@ss.hasPermission(#reqVO.id == null ? 'ai1:channel:create' : 'ai1:channel:update')")
    @ApiAccessLog(sanitizeKeys = "webhookUrl") // Webhook 地址带有令牌，不记录到访问日志；加签密钥、SMTP 密码已在默认敏感字段里
    public CommonResult<AiChannelCheckRespVO> testChannel(@Valid @RequestBody AiChannelSaveReqVO reqVO) {
        return success(channelService.testChannel(reqVO, getLoginUserId()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得可用消息渠道精简列表", description = "当前用户自己的、已启用的渠道；用于工作流渠道消息节点、定时任务选择推送渠道")
    public CommonResult<List<AiChannelRespVO>> getChannelSimpleList() {
        List<AiChannelDO> list = channelService.getUsableChannelList(getLoginUserId());
        return success(convertList(list, channel -> new AiChannelRespVO().setId(channel.getId())
                .setName(channel.getName()).setType(channel.getType())));
    }

    // ========== 渠道管理（控制台）：只保留查询与启用、停用 ==========

    @PutMapping("/update-status")
    @Operation(summary = "启用、停用消息渠道")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "status", description = "状态", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:channel:manage')")
    public CommonResult<Boolean> updateChannelStatus(@RequestParam("id") Long id,
                                                     @RequestParam("status") @InEnum(CommonStatusEnum.class) Integer status) {
        channelService.updateChannelStatus(id, status);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得消息渠道", description = "控制台查询：不返回凭证配置")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai1:channel:query')")
    public CommonResult<AiChannelRespVO> getChannel(@RequestParam("id") Long id) {
        AiChannelDO channel = channelService.getChannel(id);
        if (channel == null) {
            return success(null);
        }
        AiChannelRespVO respVO = buildChannel(channel);
        AdminUserRespDTO user = adminUserApi.getUser(channel.getUserId());
        return success(user != null ? respVO.setUserNickname(user.getNickname()) : respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "获得消息渠道分页", description = "控制台查询：不返回凭证配置")
    @PreAuthorize("@ss.hasPermission('ai1:channel:query')")
    public CommonResult<PageResult<AiChannelRespVO>> getChannelPage(@Validated AiChannelPageReqVO pageReqVO) {
        PageResult<AiChannelDO> pageResult = channelService.getChannelPage(pageReqVO);
        // 拼接所属用户
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(pageResult.getList(), AiChannelDO::getUserId));
        return success(new PageResult<>(convertList(pageResult.getList(), channel -> {
            AiChannelRespVO respVO = buildChannel(channel);
            MapUtils.findAndThen(userMap, channel.getUserId(), user -> respVO.setUserNickname(user.getNickname()));
            return respVO;
        }), pageResult.getTotal()));
    }

    // ========== 拼接 VO ==========

    /**
     * 拼接渠道：不返回凭证配置，避免列表、控制台查询暴露密钥
     */
    private AiChannelRespVO buildChannel(AiChannelDO channel) {
        return BeanUtils.toBean(channel, AiChannelRespVO.class).setConfig(null);
    }

}
