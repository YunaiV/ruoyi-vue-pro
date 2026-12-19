package cn.iocoder.yudao.module.im.service.group;

import cn.iocoder.yudao.module.im.controller.admin.group.vo.member.ImGroupMemberUpdateReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.group.ImGroupMemberDO;
import jakarta.validation.Valid;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 群成员 Service 接口
 *
 * @author 芋道源码
 */
public interface ImGroupMemberService {

    /**
     * 查询群成员
     *
     * @param id 编号
     * @return 群成员
     */
    ImGroupMemberDO getGroupMember(Long id);

    /**
     * 查询群成员
     *
     * @param groupId 群编号
     * @param userId  用户编号
     * @return 群成员
     */
    ImGroupMemberDO getGroupMember(Long groupId, Long userId);

    /**
     * 查询群内指定用户的群成员列表（含已退群）
     *
     * @param groupId 群编号
     * @param userIds 用户编号集合
     * @return 群成员列表
     */
    List<ImGroupMemberDO> getGroupMemberList(Long groupId, Collection<Long> userIds);

    /**
     * 查询群的成员列表（含已退群）
     *
     * @param groupId 群编号
     * @return 群成员列表
     */
    List<ImGroupMemberDO> getGroupMemberListByGroupId(Long groupId);

    /**
     * 查询群的有效成员列表（仅 ENABLE 状态）
     *
     * @param groupId 群编号
     * @return 有效群成员列表
     */
    List<ImGroupMemberDO> getActiveGroupMemberListByGroupId(Long groupId);

    /**
     * 查询群的有效群主和管理员列表
     * <p>
     * 用于审批通知定向推送
     *
     * @param groupId 群编号
     * @return 群主 / 管理员的成员记录列表（查询没有指定排序，不保证顺序）
     */
    List<ImGroupMemberDO> getGroupMemberListByOwnerAndAdmin(Long groupId);

    /**
     * 查询群有效成员的用户编号列表（仅 ENABLE 状态）
     * <p>
     * 相比 {@link #getActiveGroupMemberListByGroupId(Long)}，只返回 userId，结果体积小，并带有 Redis 缓存。
     * 适用于"群消息推送目标"等只需要 userId 的场景；
     * 需要 joinTime/quitTime/status 等字段做历史消息可见性判断时，仍应使用完整列表方法。
     *
     * @param groupId 群编号
     * @return 有效群成员 userId 列表
     */
    List<Long> getActiveGroupMemberUserIdsByGroupId(Long groupId);

    /**
     * 查询用户所在的所有群的有效成员记录（仅 ENABLE 状态）
     *
     * @param userId 用户编号
     * @return 有效群成员记录列表
     */
    List<ImGroupMemberDO> getActiveGroupMemberListByUserId(Long userId);

    /**
     * 查询用户曾经加入的所有群成员记录（含已退群）
     *
     * @param userId 用户编号
     * @return 群成员记录列表
     */
    List<ImGroupMemberDO> getGroupMemberListByUserId(Long userId);

    /**
     * 添加群成员（入群），角色默认 MEMBER
     *
     * @param groupId 群编号
     * @param userId  用户编号
     * @return 群成员记录
     */
    @SuppressWarnings("UnusedReturnValue")
    ImGroupMemberDO addGroupMember(Long groupId, Long userId);

    /**
     * 添加群成员（入群），并指定角色
     * <p>
     * 重置旧成员行也会强制重置 role，避免离群期间残留管理员身份被复用。
     *
     * @param groupId 群编号
     * @param userId  用户编号
     * @param role    成员角色，见 {@link cn.iocoder.yudao.module.im.enums.group.ImGroupMemberRoleEnum}
     * @return 群成员记录
     */
    @SuppressWarnings("UnusedReturnValue")
    ImGroupMemberDO addGroupMember(Long groupId, Long userId, Integer role);

    /**
     * 添加群成员（入群），并指定角色 / 加入来源 / 邀请人
     * <p>
     * 重置旧成员行也会强制重置 role / addSource / inviterUserId，确保留痕反映「本次入群」事件
     *
     * @param groupId       群编号
     * @param userId        用户编号
     * @param role          成员角色
     * @param addSource     加入来源，见 {@link cn.iocoder.yudao.module.im.enums.group.ImGroupAddSourceEnum}
     * @param inviterUserId 邀请人用户编号；NULL 表示主动申请
     * @return 群成员记录
     */
    @SuppressWarnings("UnusedReturnValue")
    ImGroupMemberDO addGroupMember(Long groupId, Long userId, Integer role, Integer addSource, Long inviterUserId);

    /**
     * 批量添加群成员（入群）
     *
     * @param groupId 群编号
     * @param userIds 用户编号集合
     */
    void addGroupMemberList(Long groupId, Collection<Long> userIds);

    /**
     * 批量添加群成员（入群），统一携带加入来源 / 邀请人
     *
     * @param groupId       群编号
     * @param userIds       用户编号集合
     * @param addSource     加入来源
     * @param inviterUserId 邀请人用户编号；NULL 表示主动申请
     */
    void addGroupMemberList(Long groupId, Collection<Long> userIds, Integer addSource, Long inviterUserId);

    /**
     * 校验用户是否为群的有效成员
     *
     * @param groupId 群编号
     * @param userId  用户编号
     * @return 群成员记录
     */
    ImGroupMemberDO validateMemberInGroup(Long groupId, Long userId);

    /**
     * 批量校验用户都是该群的有效成员；任一缺失 / 禁用即抛 {@code GROUP_MEMBER_NOT_IN_GROUP}
     *
     * @param groupId 群编号
     * @param userIds 用户编号集合；为空直接返回
     */
    void validateMemberListInGroup(Long groupId, Collection<Long> userIds);

    /**
     * 更新群成员（群内昵称、群备注、免打扰等）
     * <p>
     * 内部会校验用户是否为群的有效成员
     *
     * @param userId      当前登录用户编号
     * @param updateReqVO 更新信息
     */
    void updateGroupMember(Long userId, @Valid ImGroupMemberUpdateReqVO updateReqVO);

    /**
     * 批量更新群成员角色
     *
     * @param groupId 群编号
     * @param userIds 用户编号集合
     * @param role    新角色，见 {@link cn.iocoder.yudao.module.im.enums.group.ImGroupMemberRoleEnum}
     * @return 影响行数；调用方据此判断目标成员是否都被更新
     */
    int updateGroupMemberListRoleByGroupIdAndUserIds(Long groupId, Collection<Long> userIds, Integer role);

    /**
     * 查询群内指定角色的有效成员数量
     *
     * @param groupId 群编号
     * @param role    成员角色
     * @return 数量
     */
    Long getGroupMemberCountByRole(Long groupId, Integer role);

    /**
     * 更新群成员为已退群（设置为 DISABLE 状态）
     * <p>
     * 用于退群、踢出场景
     *
     * @param groupId 群编号
     * @param userId  用户编号
     */
    void updateGroupMemberQuit(Long groupId, Long userId);

    /**
     * 批量更新群成员为已退群（设置为 DISABLE 状态）
     * <p>
     * 用于批量踢出场景
     *
     * @param groupId 群编号
     * @param userIds 用户编号集合
     */
    void updateGroupMemberListQuitByGroupIdAndUserIds(Long groupId, Collection<Long> userIds);

    /**
     * 更新群的全部成员为已退群（设置为 DISABLE 状态）
     * <p>
     * 用于群解散场景
     *
     * @param groupId 群编号
     */
    void updateGroupMemberListQuitByGroupId(Long groupId);

    /**
     * 查询群的有效成员数 Map
     *
     * @param groupIds 群编号集合
     * @return 群成员数 Map（key = 群编号）
     */
    Map<Long, Long> getActiveMemberCountMap(Collection<Long> groupIds);

    /**
     * 更新成员禁言到期时间
     *
     * @param groupId     群编号
     * @param userId      用户编号
     * @param muteEndTime 禁言到期时间；null 表示取消禁言
     */
    void updateGroupMemberMuteEndTime(Long groupId, Long userId, LocalDateTime muteEndTime);

}
