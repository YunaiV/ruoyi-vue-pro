package cn.iocoder.yudao.module.crm.service.permission;

import cn.iocoder.yudao.module.crm.controller.admin.permission.vo.CrmPermissionSaveReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.permission.vo.CrmPermissionUpdateReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionTransferReqBO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * CRM 数据权限 Service 接口
 *
 * @author HUIHUI
 */
public interface CrmPermissionService {

    /**
     * 新增数据权限，可同时新增至该客户下的联系人、商机、合同
     *
     * @param reqVO  新增信息
     * @param userId 操作人的用户编号
     */
    void createPermission(CrmPermissionSaveReqVO reqVO, Long userId);

    /**
     * 新增数据权限
     *
     * @param createReqBO 新增信息
     * @return 编号
     */
    Long createPermission(@Valid CrmPermissionCreateReqBO createReqBO);

    /**
     * 批量新增数据权限
     *
     * @param createReqBOs 新增信息数组
     */
    void createPermissionList(@Valid List<CrmPermissionCreateReqBO> createReqBOs);

    /**
     * 更新数据权限
     *
     * @param updateReqVO 更新信息
     */
    void updatePermission(CrmPermissionUpdateReqVO updateReqVO);

    /**
     * 转移数据权限的负责人
     *
     * @param transferReqBO 转移信息
     */
    void transferPermission(@Valid CrmPermissionTransferReqBO transferReqBO);

    /**
     * 删除指定数据、指定权限级别的数据权限
     *
     * @param bizType 数据类型，关联 {@link CrmBizTypeEnum}
     * @param bizId   数据编号，关联 {@link CrmBizTypeEnum} 对应模块 DO#getId()
     * @param level   数据权限级别，关联 {@link CrmPermissionLevelEnum}
     */
    void deletePermissionByBizAndLevel(Integer bizType, Long bizId, Integer level);

    /**
     * 删除指定数据的数据权限
     *
     * @param bizType 数据类型，关联 {@link CrmBizTypeEnum}
     * @param bizId   数据编号，关联 {@link CrmBizTypeEnum} 对应模块 DO#getId()
     */
    void deletePermissionByBiz(Integer bizType, Long bizId);

    /**
     * 批量删除数据权限
     *
     * @param ids    数据权限编号数组
     * @param userId 操作人的用户编号
     */
    void deletePermissionList(Collection<Long> ids, Long userId);

    /**
     * 删除自己的数据权限
     *
     * @param id     数据权限编号
     * @param userId 用户编号，即数据权限所属的用户
     */
    void deleteSelfPermission(Long id, Long userId);

    /**
     * 查询指定数据的数据权限列表
     *
     * @param bizType 数据类型，关联 {@link CrmBizTypeEnum}
     * @param bizId   数据编号，关联 {@link CrmBizTypeEnum} 对应模块 DO#getId()
     * @return 数据权限列表
     */
    List<CrmPermissionDO> getPermissionListByBiz(Integer bizType, Long bizId);

    /**
     * 查询指定数据编号数组的数据权限列表
     *
     * @param bizType 数据类型，关联 {@link CrmBizTypeEnum}
     * @param bizIds  数据编号数组，关联 {@link CrmBizTypeEnum} 对应模块 DO#getId()
     * @return 数据权限列表
     */
    List<CrmPermissionDO> getPermissionListByBiz(Integer bizType, Collection<Long> bizIds);

    /**
     * 查询指定用户在指定数据类型下的数据权限列表
     *
     * @param bizType 数据类型，关联 {@link CrmBizTypeEnum}
     * @param userId  用户编号
     * @return 数据权限列表
     */
    List<CrmPermissionDO> getPermissionListByBizTypeAndUserId(Integer bizType, Long userId);

    /**
     * 判断用户在指定数据上是否拥有指定级别的数据权限
     *
     * 级别按相等匹配，不会向下兼容，例如负责人不等于读写权限
     *
     * @param bizType 数据类型，关联 {@link CrmBizTypeEnum}
     * @param bizId   数据编号，关联 {@link CrmBizTypeEnum} 对应模块 DO#getId()
     * @param userId  用户编号
     * @param level   权限级别
     * @return 是否拥有
     */
    boolean hasPermission(Integer bizType, Long bizId, Long userId, CrmPermissionLevelEnum level);

}
