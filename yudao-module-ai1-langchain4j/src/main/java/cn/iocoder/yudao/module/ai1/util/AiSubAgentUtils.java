package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
     *
     * 标签与 ZCode 后台终态通知的 task-notification 一致；以 user 角色送入模型（与 DSH 的完成通知一致），
     * 对话中途的 system 消息各供应商支持不一。只在送入模型时按通知分块重新渲染，库里不存这段文本
     */
    private static final String NOTICE_PREFIX = "<task-notification>\n以下是系统通知，不是用户发言：此前通过 call_agent 在后台运行的子 Agent 已结束。"
            + "请结合结果继续当前任务；与当前任务无关时简要告知即可。\n";
    /**
     * 通知消息的结尾，与 {@link #NOTICE_PREFIX} 成对
     */
    private static final String NOTICE_SUFFIX = "\n</task-notification>";
    /**
     * 通知分块编号的前缀
     */
    private static final String NOTICE_PART_ID_PREFIX = "notice-";
    /**
     * 通知消息中每个子 Agent 结果的格式：子 Agent 名称、子会话编号、结束状态、任务、结果
     */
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
    public static List<AiSessionMessageDO.Part> mergeNoticeParts(List<AiSessionMessageDO.Part> savedParts,
                                                                 List<AiSessionMessageDO.Part> parts) {
        // 1. 数据库中的通知都已在本次分块中：原样返回
        List<AiSessionMessageDO.Part> merged = new ArrayList<>(CollUtil.emptyIfNull(parts));
        Set<String> partIds = convertSet(merged, AiSessionMessageDO.Part::getId);
        List<AiSessionMessageDO.Part> savedNotices = convertList(CollUtil.emptyIfNull(savedParts), part -> part,
                part -> AiSessionMessagePartTypeEnum.isNotice(part.getType()) && part.getId() != null);
        if (CollUtil.allMatch(savedNotices, part -> partIds.contains(part.getId()))) {
            return parts;
        }
        // 2. 从后往前补：每个缺少的通知插到它之后第一个已有通知之前，没有时接在末尾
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

    /**
     * 获得分块在列表中的下标
     *
     * @param parts  分块列表
     * @param partId 分块编号
     * @return 下标；不存在时为列表长度，即接在末尾
     */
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
        List<String> items = convertList(notices, AiSubAgentUtils::buildNoticeItemText);
        return NOTICE_PREFIX + String.join("", items) + NOTICE_SUFFIX;
    }

    /**
     * 组装单个子 Agent 结果的通知文本
     *
     * @param notice 通知
     * @return 通知文本
     */
    private static String buildNoticeItemText(AiSessionMessageDO.Notice notice) {
        // 结束状态按枚举的名称（完成、失败、已停止）；未知时按失败
        AiSessionMessageStatusEnum status = ObjUtil.defaultIfNull(AiSessionMessageStatusEnum.valueOf(notice.getStatus()),
                AiSessionMessageStatusEnum.FAILED);
        // 任务、结果为空时输出空串：StrUtil.format 会把 null 输出为 "null"
        return StrUtil.format(NOTICE_ITEM_FORMAT, notice.getAgentName(), notice.getSessionId(), status.getName(),
                StrUtil.nullToEmpty(notice.getDescription()), StrUtil.nullToEmpty(notice.getText()));
    }

    /**
     * 是否为通知消息：回放历史时用于区分通知与用户提问
     *
     * @param message 消息
     * @return 是否为通知消息
     */
    public static boolean isNoticeMessage(ChatMessage message) {
        return message instanceof UserMessage && ((UserMessage) message).hasSingleText()
                && StrUtil.startWith(((UserMessage) message).singleText(), NOTICE_PREFIX);
    }

    /**
     * 组装发给模型的通知消息：模型协议里没有通知角色，以带固定说明的 user 消息承载，与摘要的回放方式一致
     *
     * @param notices 通知列表
     * @return 通知消息；没有通知时返回 null
     */
    public static UserMessage buildNoticeMessage(List<AiSessionMessageDO.Notice> notices) {
        String text = buildNoticeText(notices);
        return text != null ? UserMessage.from(text) : null;
    }

}
