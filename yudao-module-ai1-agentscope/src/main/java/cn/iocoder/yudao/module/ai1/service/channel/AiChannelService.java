package cn.iocoder.yudao.module.ai1.service.channel;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelCheckRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.channel.vo.AiChannelSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.AiChannelDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 消息渠道 Service 接口
 *
 * @author 芋道源码
 */
public interface AiChannelService {

    /**
     * 创建【我的】渠道
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createChannelMy(@Valid AiChannelSaveReqVO createReqVO, Long userId);

    /**
     * 更新【我的】渠道
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateChannelMy(@Valid AiChannelSaveReqVO updateReqVO, Long userId);

    /**
     * 更新【我的】渠道状态
     *
     * @param id     编号
     * @param status 状态
     * @param userId 用户编号
     */
    void updateChannelStatusMy(Long id, Integer status, Long userId);

    /**
     * 删除【我的】渠道
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteChannelMy(Long id, Long userId);

    /**
     * 更新渠道状态（控制台）
     *
     * @param id     编号
     * @param status 状态
     */
    void updateChannelStatus(Long id, Integer status);

    /**
     * 获得渠道
     *
     * @param id 编号
     * @return 渠道
     */
    AiChannelDO getChannel(Long id);

    /**
     * 获得渠道列表
     *
     * @param ids 编号集合
     * @return 渠道列表
     */
    List<AiChannelDO> getChannelList(Collection<Long> ids);

    /**
     * 获得渠道 Map
     *
     * @param ids 编号集合
     * @return 渠道 Map，key 为编号
     */
    default Map<Long, AiChannelDO> getChannelMap(Collection<Long> ids) {
        return convertMap(getChannelList(ids), AiChannelDO::getId);
    }

    /**
     * 获得渠道分页
     *
     * @param pageReqVO 分页查询
     * @return 渠道分页
     */
    PageResult<AiChannelDO> getChannelPage(AiChannelPageReqVO pageReqVO);

    /**
     * 获得用户可用的渠道列表：属于自己，且已启用
     *
     * @param userId 用户编号
     * @return 渠道列表
     */
    List<AiChannelDO> getUsableChannelList(Long userId);

    /**
     * 校验渠道可以被用户使用：属于自己，且已启用；用于定时任务选择通知渠道
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 渠道
     */
    AiChannelDO validateChannelUsable(Long id, Long userId);

    /**
     * 检测【我的】渠道的连接，不保存检测结果
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 检测结果
     */
    AiChannelCheckRespVO checkChannelMy(Long id, Long userId);

    /**
     * 按表单里的完整凭证配置检测连接，不保存
     *
     * @param reqVO  表单信息
     * @param userId 用户编号
     * @return 检测结果
     */
    AiChannelCheckRespVO testChannel(@Valid AiChannelSaveReqVO reqVO, Long userId);

    /**
     * 往渠道推送一条消息；渠道不存在、不属于该用户、已停用、推送失败时抛出业务异常
     *
     * @param id      编号
     * @param userId  用户编号
     * @param title   标题，可以为空
     * @param content 内容
     */
    void sendChannelMessage(Long id, Long userId, String title, String content);

}
