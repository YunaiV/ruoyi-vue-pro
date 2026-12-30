package cn.iocoder.yudao.module.tms.service.md.partyuser;

import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * TMS 协同账号绑定 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsPartyUserService {

    /**
     * 绑定协同账号
     *
     * @param bindReqVO 绑定信息
     * @return 绑定编号
     */
    Long bindPartyUser(@Valid TmsPartyUserBindReqVO bindReqVO);

    /**
     * 更新绑定状态；停用后不能访问门户
     *
     * @param id 编号
     * @param status 状态
     */
    void updatePartyUserStatus(Long id, Integer status);

    /**
     * 解绑协同账号，不影响系统账号
     *
     * @param id 编号
     */
    void unbindPartyUser(Long id);

    /**
     * 删除协同方的全部账号绑定
     *
     * @param partyType 协同方类型
     * @param partyId 协同方编号
     */
    void deletePartyUserListByParty(Integer partyType, Long partyId);

    /**
     * 获得协同方的绑定列表
     *
     * @param partyType 协同方类型
     * @param partyIds 协同方编号数组
     * @return 绑定列表
     */
    List<TmsPartyUserDO> getPartyUserList(Integer partyType, Collection<Long> partyIds);

    /**
     * 获得协同方的绑定 Map
     *
     * @param partyType 协同方类型
     * @param partyIds 协同方编号数组
     * @return 绑定 Map，key 为协同方编号
     */
    default Map<Long, TmsPartyUserDO> getPartyUserMapByPartyIds(Integer partyType, Collection<Long> partyIds) {
        return convertMap(getPartyUserList(partyType, partyIds), TmsPartyUserDO::getPartyId);
    }

    /**
     * 获得协同方的绑定数量
     *
     * @param partyType 协同方类型
     * @param partyId 协同方编号
     * @return 绑定数量
     */
    default long getPartyUserCount(Integer partyType, Long partyId) {
        return getPartyUserList(partyType, Collections.singleton(partyId)).size();
    }

    /**
     * 获得系统账号的绑定，包含已停用的绑定
     *
     * @param userId 系统用户编号
     * @return 绑定
     */
    TmsPartyUserDO getPartyUserByUserId(Long userId);

    /**
     * 校验系统账号存在指定类型的有效绑定
     *
     * @param userId 系统用户编号
     * @param partyType 协同方类型
     * @return 绑定
     */
    TmsPartyUserDO validateEnabledPartyUser(Long userId, Integer partyType);

}
