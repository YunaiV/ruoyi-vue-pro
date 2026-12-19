package cn.iocoder.yudao.module.im.service.friend;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.im.controller.admin.friend.vo.request.ImFriendRequestApplyReqVO;
import cn.iocoder.yudao.module.im.controller.admin.manager.friend.vo.ImFriendRequestManagerPageReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.friend.ImFriendRequestDO;

import java.util.List;

/**
 * IM 好友申请 Service 接口
 *
 * @author 芋道源码
 */
public interface ImFriendRequestService {

    /**
     * 发起好友申请
     *
     * @param fromUserId 发起方用户编号
     * @param reqVO      申请请求
     * @return 申请记录；命中「静默恢复好友」时不产生申请，返回 null
     */
    ImFriendRequestDO applyFriend(Long fromUserId, ImFriendRequestApplyReqVO reqVO);

    /**
     * 同意好友申请
     *
     * @param userId    操作人用户编号
     * @param requestId 申请记录编号
     */
    void agreeFriendRequest(Long userId, Long requestId);

    /**
     * 拒绝好友申请
     *
     * @param userId        操作人用户编号
     * @param requestId     申请记录编号
     * @param handleContent 拒绝理由
     */
    void refuseFriendRequest(Long userId, Long requestId, String handleContent);

    /**
     * 查询用户的好友申请列表（含我发起的、别人加我的）；游标分页：传 maxId 拉更早一页
     *
     * @param userId 用户编号
     * @param maxId  当前列表最旧记录的编号；首页传 null
     * @param limit  单次拉取条数
     * @return 申请记录列表，按更新时间、编号倒序；游标记录不存在时返回空列表
     */
    List<ImFriendRequestDO> getMyFriendRequestList(Long userId, Long maxId, Integer limit);

    /**
     * 增量拉取用户的好友申请（重连 / 离线补偿：双向 OR，按 update_time + id 游标）
     *
     * @param userId         用户编号
     * @param lastUpdateTime 上次拉取到的最新更新时间（毫秒时间戳）；首次拉取传 null
     * @param lastId         上次拉取到的最后一条记录编号；首次拉取传 null
     * @param limit          单次拉取条数
     * @return 申请记录列表，按更新时间、编号正序
     */
    List<ImFriendRequestDO> pullFriendRequestList(Long userId, Long lastUpdateTime, Long lastId, Integer limit);

    /**
     * 查询好友申请；不做越权过滤，由调用方自行判断
     *
     * @param id 申请记录编号
     * @return 申请记录
     */
    ImFriendRequestDO getFriendRequest(Long id);

    // ==================== 管理后台 ====================

    /**
     * 查询好友申请分页
     *
     * @param reqVO 分页查询条件
     * @return 好友申请分页
     */
    PageResult<ImFriendRequestDO> getFriendRequestPage(ImFriendRequestManagerPageReqVO reqVO);

}
