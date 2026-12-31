package cn.iocoder.yudao.module.ai.service.creation.music;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicConcatReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicExtendReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicGenerateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicLyricReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicLyricRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicPublicPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicUpdateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicUploadReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.music.AiMusicDO;

import java.util.List;

/**
 * AI 音乐 Service 接口
 *
 * @author xiaoxin
 */
public interface AiMusicService {

    /**
     * 生成音乐（灵感模式、自定义模式）
     *
     * @param userId 用户编号
     * @param reqVO 生成请求
     * @return 音乐编号
     */
    Long generateMusic(Long userId, AiMusicGenerateReqVO reqVO);

    /**
     * 续写音乐
     *
     * @param userId 用户编号
     * @param reqVO 续写请求
     * @return 音乐编号
     */
    Long extendMusic(Long userId, AiMusicExtendReqVO reqVO);

    /**
     * 拼接音乐：把续写作品与原曲拼接为完整歌曲
     *
     * @param userId 用户编号
     * @param reqVO 拼接请求
     * @return 音乐编号
     */
    Long concatMusic(Long userId, AiMusicConcatReqVO reqVO);

    /**
     * 上传音乐
     *
     * @param userId 用户编号
     * @param reqVO 上传请求
     * @return 音乐编号
     */
    Long uploadMusic(Long userId, AiMusicUploadReqVO reqVO);

    /**
     * 生成歌词
     *
     * @param userId 用户编号
     * @param reqVO 生成请求
     * @return 歌曲名称与歌词
     */
    AiMusicLyricRespVO generateLyric(Long userId, AiMusicLyricReqVO reqVO);

    /**
     * 查询【我的】音乐分页
     *
     * @param userId 用户编号
     * @param pageReqVO 分页查询
     * @return 音乐分页
     */
    PageResult<AiMusicDO> getMusicMyPage(Long userId, PageParam pageReqVO);

    /**
     * 查询公开的音乐分页
     *
     * @param pageReqVO 分页查询
     * @return 音乐分页
     */
    PageResult<AiMusicDO> getMusicPublicPage(AiMusicPublicPageReqVO pageReqVO);

    /**
     * 查询音乐详情：本人，或已公开的
     *
     * @param id 编号
     * @param userId 用户编号
     * @return 音乐
     */
    AiMusicDO getMusicDetail(Long id, Long userId);

    /**
     * 更新【我的】音乐
     *
     * @param updateReqVO 更新信息
     * @param userId 用户编号
     */
    void updateMusicMy(AiMusicUpdateMyReqVO updateReqVO, Long userId);

    /**
     * 删除【我的】音乐
     *
     * @param id 编号
     * @param userId 用户编号
     */
    void deleteMusicMy(Long id, Long userId);

    /**
     * 记录音乐播放：播放次数 +1
     *
     * @param id 编号
     * @param userId 用户编号
     */
    void playMusic(Long id, Long userId);

    /**
     * 查询音乐分页
     *
     * @param pageReqVO 分页查询
     * @return 音乐分页
     */
    PageResult<AiMusicDO> getMusicPage(AiMusicPageReqVO pageReqVO);

    /**
     * 查询音乐
     *
     * @param id 编号
     * @return 音乐
     */
    AiMusicDO getMusic(Long id);

    /**
     * 查询同一次中转任务的音乐列表：生成成功后拆分为每首一行，共享 provider_id、task_id
     *
     * @param providerId 提交时绑定的模型供应商编号
     * @param taskId 中转任务编号
     * @return 音乐列表，按编号升序
     */
    List<AiMusicDO> getMusicListByTask(Long providerId, String taskId);

    /**
     * 更新音乐
     *
     * @param updateReqVO 更新信息
     */
    void updateMusic(AiMusicUpdateReqVO updateReqVO);

    /**
     * 删除音乐
     *
     * @param id 编号
     */
    void deleteMusic(Long id);

    /**
     * 同步音乐：查询中转进度、转存文件、超时处理
     *
     * @return 处理的数量
     */
    int syncMusic();

}
