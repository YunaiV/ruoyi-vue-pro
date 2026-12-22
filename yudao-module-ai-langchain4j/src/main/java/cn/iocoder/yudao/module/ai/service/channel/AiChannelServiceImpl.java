package cn.iocoder.yudao.module.ai.service.channel;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.channel.vo.AiChannelCheckRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.channel.vo.AiChannelPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.channel.vo.AiChannelSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.AiChannelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.config.AiChannelConfig;
import cn.iocoder.yudao.module.ai.dal.mysql.channel.AiChannelMapper;
import cn.iocoder.yudao.module.ai.service.channel.sender.AiChannelSendResult;
import cn.iocoder.yudao.module.ai.service.channel.sender.AiChannelSender;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 消息渠道 Service 实现类
 *
 * 1. 渠道属于创建它的用户，只用于推送；控制台只能查询、启停
 * 2. 凭证配置整体提交、保存，只在所属用户查看详情时返回
 * 3. 检测由用户主动触发，结果只返回、不保存
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiChannelServiceImpl implements AiChannelService {

    @Resource
    private AiChannelMapper channelMapper;

    @Resource
    private List<AiChannelSender> channelSenders;

    @Override
    public Long createChannelMy(AiChannelSaveReqVO createReqVO, Long userId) {
        // 1. 校验
        validateChannelNameUnique(null, userId, createReqVO.getName());
        AiChannelConfig config = buildChannelConfig(validateChannelSenderExists(createReqVO.getType()), createReqVO.getConfig());

        // 2. 插入：config 不能按同名字段复制，使用按渠道类型解析后的配置
        AiChannelDO channel = new AiChannelDO().setName(createReqVO.getName()).setType(createReqVO.getType())
                .setConfig(config).setStatus(createReqVO.getStatus())
                .setUserId(userId).setRemark(createReqVO.getRemark());
        channelMapper.insert(channel);
        return channel.getId();
    }

    @Override
    public void updateChannelMy(AiChannelSaveReqVO updateReqVO, Long userId) {
        // 1. 校验：渠道类型创建后不能修改
        AiChannelDO channel = validateChannelOwner(updateReqVO.getId(), userId);
        if (ObjUtil.notEqual(channel.getType(), updateReqVO.getType())) {
            throw exception(CHANNEL_CONFIG_INVALID, "渠道类型创建后不能修改");
        }
        validateChannelNameUnique(channel.getId(), userId, updateReqVO.getName());
        AiChannelConfig config = buildChannelConfig(validateChannelSenderExists(channel.getType()), updateReqVO.getConfig());

        // 2. 更新：config 不能按同名字段复制，使用按渠道类型解析后的配置
        AiChannelDO updateObj = new AiChannelDO().setId(channel.getId()).setName(updateReqVO.getName())
                .setConfig(config).setStatus(updateReqVO.getStatus()).setRemark(updateReqVO.getRemark());
        channelMapper.updateForSave(updateObj);
    }

    @Override
    public void updateChannelStatusMy(Long id, Integer status, Long userId) {
        // 1. 校验
        validateChannelOwner(id, userId);

        // 2. 更新状态
        channelMapper.updateById(new AiChannelDO().setId(id).setStatus(status));
    }

    @Override
    public void deleteChannelMy(Long id, Long userId) {
        // 1. 校验
        validateChannelOwner(id, userId);

        // 2. 删除
        channelMapper.deleteById(id);
    }

    @Override
    public void updateChannelStatus(Long id, Integer status) {
        // 1. 校验
        validateChannelExists(id);

        // 2. 更新状态
        channelMapper.updateById(new AiChannelDO().setId(id).setStatus(status));
    }

    /**
     * 校验消息渠道存在
     *
     * @param id 渠道编号
     * @return 消息渠道
     */
    @VisibleForTesting
    AiChannelDO validateChannelExists(Long id) {
        AiChannelDO channel = id != null ? channelMapper.selectById(id) : null;
        if (channel == null) {
            throw exception(CHANNEL_NOT_EXISTS);
        }
        return channel;
    }

    /**
     * 校验消息渠道存在，且属于该用户
     *
     * @param id     渠道编号
     * @param userId 用户编号
     * @return 消息渠道
     */
    @VisibleForTesting
    AiChannelDO validateChannelOwner(Long id, Long userId) {
        AiChannelDO channel = validateChannelExists(id);
        if (ObjUtil.notEqual(channel.getUserId(), userId)) {
            throw exception(CHANNEL_NOT_OWNER);
        }
        return channel;
    }

    /**
     * 校验渠道名称在该用户下唯一
     *
     * @param id     渠道编号；新建时为空
     * @param userId 用户编号
     * @param name   渠道名称
     */
    @VisibleForTesting
    void validateChannelNameUnique(Long id, Long userId, String name) {
        AiChannelDO channel = channelMapper.selectByUserIdAndName(userId, name);
        if (channel != null && ObjUtil.notEqual(channel.getId(), id)) {
            throw exception(CHANNEL_NAME_DUPLICATE, name);
        }
    }

    /**
     * 获得渠道类型对应的发送器
     *
     * @param type 渠道类型
     * @return 发送器；不支持的类型返回 null
     */
    private AiChannelSender getChannelSender(Integer type) {
        return findFirst(channelSenders, sender -> ObjUtil.equal(sender.getType(), type));
    }

    /**
     * 校验渠道类型有对应的发送器
     *
     * @param type 渠道类型
     * @return 发送器
     */
    @VisibleForTesting
    AiChannelSender validateChannelSenderExists(Integer type) {
        AiChannelSender sender = getChannelSender(type);
        if (sender == null) {
            throw exception(CHANNEL_CONFIG_INVALID, "不支持的渠道类型");
        }
        return sender;
    }

    /**
     * 校验渠道已保存的凭证配置与渠道类型对应
     *
     * @param channel 渠道
     * @return 发送器
     */
    @VisibleForTesting
    AiChannelSender validateChannelSenderAndConfig(AiChannelDO channel) {
        AiChannelSender sender = validateChannelSenderExists(channel.getType());
        if (!sender.getConfigClass().isInstance(channel.getConfig())) {
            throw exception(CHANNEL_CONFIG_INVALID, "凭证配置与渠道类型不匹配");
        }
        return sender;
    }

    /**
     * 按渠道类型解析并校验提交的凭证配置
     *
     * 配置类由渠道类型对应的发送器决定，不读取客户端传入的类型信息（例如说 @class），不认识的字段直接忽略
     *
     * @param sender 渠道类型对应的发送器
     * @param config 提交的凭证配置
     * @return 整理后的凭证配置
     */
    private static AiChannelConfig buildChannelConfig(AiChannelSender sender, Map<String, Object> config) {
        return sender.buildConfig(JsonUtils.parseObject2(JsonUtils.toJsonString(config), sender.getConfigClass()));
    }

    @Override
    public AiChannelDO getChannel(Long id) {
        return channelMapper.selectById(id);
    }

    @Override
    public List<AiChannelDO> getChannelList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return channelMapper.selectByIds(ids);
    }

    @Override
    public PageResult<AiChannelDO> getChannelPage(AiChannelPageReqVO pageReqVO) {
        return channelMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiChannelDO> getUsableChannelList(Long userId) {
        return channelMapper.selectListByUserIdAndStatus(userId, CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    public AiChannelCheckRespVO checkChannelMy(Long id, Long userId) {
        // 1. 校验
        AiChannelDO channel = validateChannelOwner(id, userId);

        // 2. 检测，不保存
        AiChannelSendResult result = validateChannelSenderAndConfig(channel).check(channel.getName(), channel.getConfig());
        return BeanUtils.toBean(result, AiChannelCheckRespVO.class);
    }

    @Override
    public AiChannelCheckRespVO testChannel(AiChannelSaveReqVO reqVO, Long userId) {
        // 1. 校验：编辑时校验归属，渠道类型不能修改
        if (reqVO.getId() != null) {
            AiChannelDO channel = validateChannelOwner(reqVO.getId(), userId);
            if (ObjUtil.notEqual(channel.getType(), reqVO.getType())) {
                throw exception(CHANNEL_CONFIG_INVALID, "渠道类型创建后不能修改");
            }
        }
        AiChannelSender sender = validateChannelSenderExists(reqVO.getType());
        AiChannelConfig config = buildChannelConfig(sender, reqVO.getConfig());

        // 2. 检测，不保存
        return BeanUtils.toBean(sender.check(reqVO.getName(), config), AiChannelCheckRespVO.class);
    }

    @Override
    public AiChannelDO validateChannelUsable(Long id, Long userId) {
        AiChannelDO channel = validateChannelOwner(id, userId);
        if (CommonStatusEnum.isDisable(channel.getStatus())) {
            throw exception(CHANNEL_DISABLE, channel.getName());
        }
        return channel;
    }

    @Override
    public void sendChannelMessage(Long id, Long userId, String title, String content) {
        // 1. 校验：属于该用户，且已启用
        AiChannelDO channel = validateChannelUsable(id, userId);

        // 2. 推送
        AiChannelSendResult result = validateChannelSenderAndConfig(channel).send(channel.getConfig(), title, content);
        if (!result.isSuccess()) {
            log.warn("[sendChannelMessage][渠道({}) 名称({}) 推送失败，原因({})]", id, channel.getName(), result.getMessage());
            throw exception(CHANNEL_SEND_FAIL, channel.getName(), result.getMessage());
        }
    }

}
