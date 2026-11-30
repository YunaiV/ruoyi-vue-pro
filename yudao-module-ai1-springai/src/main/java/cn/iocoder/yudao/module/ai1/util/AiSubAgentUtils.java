package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * AI 子 Agent 的工具类：子会话结果的文本、后台通知的组装
 *
 * @author 芋道源码
 */
public class AiSubAgentUtils {

    /**
     * 通知消息的固定说明：通知由系统生成，不是用户发言
     */
    // TODO @AI：zcode 是 system reminder 还是 system notice？
    private static final String NOTICE_PREFIX = "<system-notice>\n以下是系统通知，不是用户发言：此前通过 call_agent 在后台运行的子 Agent 已结束。"
            + "请结合结果继续当前任务；与当前任务无关时简要告知即可。\n";
    // TODO @AI：变量注释；
    private static final String NOTICE_SUFFIX = "\n</system-notice>";
    /**
     * 通知分块编号的前缀
     */
    private static final String NOTICE_PART_ID_PREFIX = "notice-";
    // TODO @AI：变量注释；
    private static final String NOTICE_ITEM_FORMAT = "\n<task agent=\"{}\" session=\"{}\" status=\"{}\">\n任务：{}\n结果：\n{}\n</task>";

    /**
     * 获得子会话的结果文本：正文按上限截断；没有正文时给出明确说明
     *
     * @param message   子会话的 assistant 消息
     * @param maxLength 最大长度
     * @return 结果文本
     */
    public static String buildResultText(AiSessionMessageDO message, int maxLength) {
        String text = message != null ? AiSessionUtils.getText(message.getParts()) : null;
        if (StrUtil.isBlank(text)) {
            return "（子 Agent 没有返回正文）";
        }
        return AiSessionUtils.truncate(text, maxLength);
    }

    /**
     * 获得结束状态的说明
     *
     * @param status 子会话 assistant 消息的状态
     * @return 说明：完成、失败、已停止
     */
    // TODO @AI：是不是 AiSessionMessageStatusEnum 里面就翻译掉呀？
    public static String getStatusName(Integer status) {
        if (AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(status)) {
            return "完成";
        }
        if (AiSessionMessageStatusEnum.STOPPED.getStatus().equals(status)) {
            return "已停止";
        }
        return "失败";
    }

    /**
     * 获得通知分块的编号：按子会话的 assistant 消息编号固定，数据库与结果流中的同一条通知编号一致，按它去重、合并
     *
     * @param notice 通知
     * @return 分块编号
     */
    public static String getNoticePartId(AiSessionMessageDO.Notice notice) {
        return NOTICE_PART_ID_PREFIX + notice.getMessageId();
    }

    /**
     * 构建通知分块
     *
     * @param notice 通知
     * @return 通知分块
     */
    public static AiSessionMessageDO.Part buildNoticePart(AiSessionMessageDO.Notice notice) {
        return AiSessionMessageDO.Part.builder().id(getNoticePartId(notice))
                .type(AiSessionMessagePartTypeEnum.NOTICE.getType()).notice(notice).build();
    }

    /**
     * 合并通知分块：已持久化、但本次分块中没有的通知，按数据库中的原顺序补回
     *
     * 通知在读取时就与「已通知」一起落库；回填、中断收尾按缓冲或结果流整份写入分块时，结果流可能缺少已落库的通知，
     * 缺少的通常是最后几个没来得及下发的。按分块编号去重：缺少的通知排在数据库中它之后、本次分块中已有的第一个通知之前；
     * 之后没有已有的通知时，接在本次分块的末尾
     *
     * @param savedParts 数据库中的分块
     * @param parts      本次写入的分块
     * @return 合并后的分块
     */
    // TODO @AI：方法内注释；
    public static List<AiSessionMessageDO.Part> mergeNoticeParts(List<AiSessionMessageDO.Part> savedParts,
                                                                 List<AiSessionMessageDO.Part> parts) {
        List<AiSessionMessageDO.Part> merged = new ArrayList<>(CollUtil.emptyIfNull(parts));
        Set<String> partIds = convertSet(merged, AiSessionMessageDO.Part::getId);
        List<AiSessionMessageDO.Part> savedNotices = convertList(CollUtil.emptyIfNull(savedParts), part -> part,
                part -> AiSessionMessagePartTypeEnum.isNotice(part.getType()) && part.getId() != null);
        if (CollUtil.allMatch(savedNotices, part -> partIds.contains(part.getId()))) {
            return parts;
        }
        // 从后往前补：每个缺少的通知插到它之后第一个已有通知之前，没有时接在末尾
        int insertIndex = merged.size();
        for (int i = savedNotices.size() - 1; i >= 0; i--) {
            AiSessionMessageDO.Part notice = savedNotices.get(i);
            if (partIds.contains(notice.getId())) {
                insertIndex = indexOf(merged, notice.getId());
                continue;
            }
            merged.add(insertIndex, notice);
        }
        return merged;
    }

    // TODO @AI：方法注释；
    private static int indexOf(List<AiSessionMessageDO.Part> parts, String partId) {
        for (int i = 0; i < parts.size(); i++) {
            if (partId.equals(parts.get(i).getId())) {
                return i;
            }
        }
        return parts.size();
    }

    /**
     * 组装发给模型的通知文本：固定说明 + 每个子 Agent 的结果
     *
     * @param notices 通知列表
     * @return 通知文本；没有通知时返回 null
     */
    public static String buildNoticeText(List<AiSessionMessageDO.Notice> notices) {
        if (CollUtil.isEmpty(notices)) {
            return null;
        }
        // TODO @AI：CoolectioNuTILS 啥，可以简化下这个么？
        return notices.stream().map(notice -> StrUtil.format(NOTICE_ITEM_FORMAT, notice.getAgentName(),
                        notice.getSessionId(), getStatusName(notice.getStatus()), StrUtil.nullToEmpty(notice.getDescription()),
                        StrUtil.nullToEmpty(notice.getText())))
                .collect(Collectors.joining("", NOTICE_PREFIX, NOTICE_SUFFIX));
    }

    /**
     * 是否为通知消息：回放历史时用于区分通知与用户提问
     *
     * @param message 消息
     * @return 是否为通知消息
     */
    public static boolean isNoticeMessage(Message message) {
        return message instanceof UserMessage && StrUtil.startWith(message.getText(), NOTICE_PREFIX);
    }

    /**
     * 组装发给模型的通知消息：模型协议里没有通知角色，以带固定说明的 user 消息承载，与摘要的回放方式一致
     *
     * @param notices 通知列表
     * @return 通知消息；没有通知时返回 null
     */
    public static UserMessage buildNoticeMessage(List<AiSessionMessageDO.Notice> notices) {
        String text = buildNoticeText(notices);
        return text != null ? new UserMessage(text) : null;
    }

}
