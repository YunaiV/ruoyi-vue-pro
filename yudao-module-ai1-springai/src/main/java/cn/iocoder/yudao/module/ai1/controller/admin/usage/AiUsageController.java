package cn.iocoder.yudao.module.ai1.controller.admin.usage;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageDetailRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageMyRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageTrendRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.usage.AiUsageService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * 管理后台 - AI 用量分析 Controller
 *
 * @author 芋道源码
 */
@Tag(name = "管理后台 - AI 用量分析")
@RestController
@RequestMapping("/ai1/usage")
@Validated
public class AiUsageController {

    @Resource
    private AiUsageService usageService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/summary")
    @Operation(summary = "获得用量汇总", description = "消息数查会话消息，其余指标查对话请求日志；筛选条件为时间、Agent、模型、用户")
    @PreAuthorize("@ss.hasPermission('ai1:usage:query')")
    public CommonResult<AiUsageSummaryRespVO> getUsageSummary(@Valid AiUsageReqVO reqVO) {
        return success(usageService.getUsageSummary(reqVO));
    }

    @GetMapping("/trend")
    @Operation(summary = "获得用量趋势", description = "默认按日，可通过 granularity=hour 按小时；没有数据的时间点计数补 0，时间点超过 1000 个时只返回有数据的时间点")
    @PreAuthorize("@ss.hasPermission('ai1:usage:query')")
    public CommonResult<List<AiUsageTrendRespVO>> getUsageTrendList(@Valid AiUsageReqVO reqVO) {
        return success(usageService.getUsageTrendList(reqVO));
    }

    @GetMapping("/page")
    @Operation(summary = "获得用量明细分页", description = "dimension：user 用户、agent、model、date")
    @PreAuthorize("@ss.hasPermission('ai1:usage:query')")
    public CommonResult<PageResult<AiUsageDetailRespVO>> getUsageDetailPage(@Valid AiUsageReqVO reqVO) {
        PageResult<AiUsageDetailRespVO> pageResult = usageService.getUsageDetailPage(reqVO);
        return success(new PageResult<>(buildUsageDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/summary-my")
    @Operation(summary = "获得【我的】使用概览",
            description = "只统计当前登录用户（及当前租户），不接受用户编号、不需要用量分析权限；复用用量分析的汇总、趋势、按 Agent 明细")
    @Parameter(name = "days", description = "统计天数，含今天", example = "7")
    public CommonResult<AiUsageMyRespVO> getUsageMy(@RequestParam(value = "days", defaultValue = "7") Integer days) {
        return success(usageService.getUsageMy(getLoginUserId(), days));
    }

    /**
     * 构建用量明细列表：拼接用户昵称、Agent 名称、模型名称；对象已删除时为空
     *
     * @param list 用量明细列表
     * @return 用量明细列表
     */
    private List<AiUsageDetailRespVO> buildUsageDetailList(List<AiUsageDetailRespVO> list) {
        if (CollUtil.isEmpty(list)) {
            return list;
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiUsageDetailRespVO::getUserId));
        Map<Long, AiAgentDO> agentMap = convertMap(agentService.getAgentList(
                convertSet(list, AiUsageDetailRespVO::getAgentId)), AiAgentDO::getId);
        Map<Long, AiModelDO> modelMap = convertMap(modelService.getModelList(
                convertSet(list, AiUsageDetailRespVO::getModelId)), AiModelDO::getId);
        list.forEach(item -> {
            MapUtils.findAndThen(userMap, item.getUserId(), user -> item.setUserNickname(user.getNickname()));
            MapUtils.findAndThen(agentMap, item.getAgentId(), agent -> item.setAgentName(agent.getName()));
            MapUtils.findAndThen(modelMap, item.getModelId(), model -> item.setModelName(model.getName()));
        });
        return list;
    }

}
