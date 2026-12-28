package cn.iocoder.yudao.module.tms.service.md.partyuser;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.partyuser.TmsPartyUserMapper;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * TMS 协同账号绑定 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsPartyUserServiceImpl implements TmsPartyUserService {

    @Resource
    private TmsPartyUserMapper partyUserMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsCustomerService customerService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsDriverService driverService;

    @Resource
    private AdminUserApi adminUserApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long bindPartyUser(TmsPartyUserBindReqVO bindReqVO) {
        // 1.1 校验协同方
        validateParty(bindReqVO);
        // 1.2 校验系统账号有效且未被绑定，已停用的绑定仍占用
        Long userId = bindReqVO.getUserId();
        adminUserApi.validateUser(userId);
        if (partyUserMapper.selectByUserId(userId) != null) {
            throw exception(PARTY_USER_USER_BOUND);
        }

        // 2. 优先恢复已解绑的相同绑定，否则插入
        TmsPartyUserDO partyUser = BeanUtils.toBean(bindReqVO, TmsPartyUserDO.class)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (partyUserMapper.updateDeletedToActive(partyUser, LocalDateTime.now(),
                loginUserId != null ? String.valueOf(loginUserId) : "") > 0) {
            return partyUserMapper.selectByUserId(userId).getId();
        }
        partyUserMapper.insert(partyUser);
        return partyUser.getId();
    }

    @VisibleForTesting
    void validateParty(TmsPartyUserBindReqVO bindReqVO) {
        // 情况一：货主，允许绑定多个账号
        if (TmsPartyTypeEnum.CUSTOMER.getType().equals(bindReqVO.getPartyType())) {
            customerService.validateCustomerEnabled(bindReqVO.getPartyId());
            return;
        }
        // 情况二：司机，最多绑定一个账号
        if (TmsPartyTypeEnum.DRIVER.getType().equals(bindReqVO.getPartyType())) {
            if (driverService.getDriver(bindReqVO.getPartyId()) == null) {
                throw exception(DRIVER_NOT_EXISTS);
            }
            if (getPartyUserCount(bindReqVO.getPartyType(), bindReqVO.getPartyId()) > 0) {
                throw exception(PARTY_USER_DRIVER_BOUND);
            }
            return;
        }
        // 情况三：其它类型不支持
        throw exception(PARTY_USER_TYPE_NOT_SUPPORT);
    }

    @Override
    public void updatePartyUserStatus(Long id, Integer status) {
        // 校验存在
        validatePartyUserExists(id);
        // 更新状态
        partyUserMapper.updateById(new TmsPartyUserDO().setId(id).setStatus(status));
    }

    @Override
    public void unbindPartyUser(Long id) {
        // 校验存在
        validatePartyUserExists(id);
        // 删除绑定
        partyUserMapper.deleteById(id);
    }

    @VisibleForTesting
    void validatePartyUserExists(Long id) {
        if (partyUserMapper.selectById(id) == null) {
            throw exception(PARTY_USER_NOT_EXISTS);
        }
    }

    @Override
    public List<TmsPartyUserDO> getPartyUserList(Integer partyType, Collection<Long> partyIds) {
        if (CollUtil.isEmpty(partyIds)) {
            return Collections.emptyList();
        }
        return partyUserMapper.selectListByParty(partyType, partyIds);
    }

    @Override
    public TmsPartyUserDO getPartyUserByUserId(Long userId) {
        return partyUserMapper.selectByUserId(userId);
    }

    @Override
    public TmsPartyUserDO validateEnabledPartyUser(Long userId, Integer partyType) {
        TmsPartyUserDO partyUser = partyUserMapper.selectByUserId(userId);
        if (partyUser == null || CommonStatusEnum.isDisable(partyUser.getStatus())
                || ObjUtil.notEqual(partyUser.getPartyType(), partyType)) {
            throw exception(PARTY_USER_NO_BINDING);
        }
        return partyUser;
    }

}
