package cn.iocoder.yudao.module.tms.controller.admin.md.partyuser;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserListReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserUpdateStatusReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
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

@Tag(name = "管理后台 - TMS 协同账号绑定")
@RestController
@RequestMapping("/tms/party-user")
@Validated
public class TmsPartyUserController {

    @Resource
    private TmsPartyUserService partyUserService;

    @Resource
    private AdminUserApi adminUserApi;

    @PostMapping("/bind")
    @Operation(summary = "绑定协同账号")
    @PreAuthorize("@ss.hasPermission('tms:party-user:bind')")
    public CommonResult<Long> bindPartyUser(@Valid @RequestBody TmsPartyUserBindReqVO bindReqVO) {
        return success(partyUserService.bindPartyUser(bindReqVO));
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新协同账号绑定状态")
    @PreAuthorize("@ss.hasPermission('tms:party-user:bind')")
    public CommonResult<Boolean> updatePartyUserStatus(@Valid @RequestBody TmsPartyUserUpdateStatusReqVO reqVO) {
        partyUserService.updatePartyUserStatus(reqVO.getId(), reqVO.getStatus());
        return success(true);
    }

    @DeleteMapping("/unbind")
    @Operation(summary = "解绑协同账号")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:party-user:bind')")
    public CommonResult<Boolean> unbindPartyUser(@RequestParam("id") Long id) {
        partyUserService.unbindPartyUser(id);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "查询协同账号绑定列表")
    @PreAuthorize("@ss.hasPermission('tms:party-user:query')")
    public CommonResult<List<TmsPartyUserRespVO>> getPartyUserList(@Valid TmsPartyUserListReqVO listReqVO) {
        List<TmsPartyUserDO> list = partyUserService.getPartyUserList(listReqVO.getPartyType(),
                Collections.singleton(listReqVO.getPartyId()));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, TmsPartyUserDO::getUserId));
        return success(BeanUtils.toBean(list, TmsPartyUserRespVO.class,
                vo -> MapUtils.findAndThen(userMap, vo.getUserId(), user -> vo.setUsername(user.getUsername())
                        .setNickname(user.getNickname()).setMobile(user.getMobile()).setUserStatus(user.getStatus()))));
    }

    @GetMapping("/my")
    @Operation(summary = "查询当前账号的协同方绑定", description = "没有有效绑定时返回空")
    public CommonResult<TmsPartyUserRespVO> getMyPartyUser() {
        TmsPartyUserDO partyUser = partyUserService.getPartyUserByUserId(getLoginUserId());
        if (partyUser == null || CommonStatusEnum.isDisable(partyUser.getStatus())) {
            return success(null);
        }
        return success(new TmsPartyUserRespVO().setId(partyUser.getId()).setPartyType(partyUser.getPartyType())
                .setPartyId(partyUser.getPartyId()));
    }

}
