package cn.iocoder.yudao.module.ai.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * AI 错误码枚举类
 * <p>
 * ai 系统，使用 1-040-000-000 段
 */
public interface ErrorCodeConstants {

    // ========== AI 模型供应商 1-040-000-000 ==========
    ErrorCode MODEL_PROVIDER_NOT_EXISTS = new ErrorCode(1_040_000_000, "模型供应商不存在");
    ErrorCode MODEL_PROVIDER_DISABLE = new ErrorCode(1_040_000_001, "模型供应商已禁用");
    ErrorCode API_CONFIG_PLACEHOLDER_NOT_RESOLVED = new ErrorCode(1_040_000_002, "AI 配置({})无法解析，请检查环境变量或配置项");
    ErrorCode MODEL_PROVIDER_HAS_MODEL = new ErrorCode(1_040_000_003, "供应商下存在模型，禁止删除");
    ErrorCode MODEL_PROVIDER_REMOTE_MODEL_LOAD_FAIL = new ErrorCode(1_040_000_004, "模型拉取失败：请检查供应商地址与 API 密钥");
    ErrorCode MODEL_PROVIDER_REMOTE_MODEL_EMPTY = new ErrorCode(1_040_000_005, "远程未返回可用模型");
    ErrorCode MODEL_PROVIDER_URL_EMPTY = new ErrorCode(1_040_000_006, "供应商未配置 API 地址，无法测试或拉取模型");
    ErrorCode MODEL_PROVIDER_HEADERS_INVALID = new ErrorCode(1_040_000_007, "请求 Header 不正确：名称不能为空或重复，合计不超过 2000 字符");
    ErrorCode MODEL_PROVIDER_HEADERS_NOT_SUPPORTED = new ErrorCode(1_040_000_009, "平台({})暂不支持自定义请求 Header，请清空供应商的请求 Header");
    ErrorCode MODEL_PROVIDER_URL_NOT_ALLOWED = new ErrorCode(1_040_000_011, "供应商地址不允许：{}");
    ErrorCode MODEL_PROVIDER_PLATFORM_REASONING_INCOMPATIBLE = new ErrorCode(1_040_000_012,
            "供应商下的模型({})的思考配置不适用于平台({})，请先调整或清空该模型的思考配置：{}");

    // ========== API 模型 1-040-001-000 ==========
    ErrorCode MODEL_NOT_EXISTS = new ErrorCode(1_040_001_000, "模型不存在!");
    ErrorCode MODEL_DISABLE = new ErrorCode(1_040_001_001, "模型({})已禁用!");
    ErrorCode MODEL_DEFAULT_NOT_EXISTS = new ErrorCode(1_040_001_002, "操作失败，找不到默认模型");
    ErrorCode MODEL_USE_TYPE_ERROR = new ErrorCode(1_040_001_003, "操作失败，该模型的模型类型不正确");
    ErrorCode MODEL_REASONING_NOT_CONFIGURED = new ErrorCode(1_040_001_004, "该模型未配置思考档位，请刷新页面后重试");
    ErrorCode MODEL_REASONING_LEVEL_NOT_SUPPORTED = new ErrorCode(1_040_001_005, "该模型不支持思考档位({})，请刷新页面后重试");
    ErrorCode MODEL_REASONING_PLATFORM_NOT_SUPPORTED = new ErrorCode(1_040_001_006, "平台({})暂不支持思考配置");
    ErrorCode MODEL_REASONING_PLATFORM_MISMATCH = new ErrorCode(1_040_001_007, "模型平台({})与 API 密钥平台({})不一致，无法使用思考配置");
    ErrorCode MODEL_REASONING_CONFIG_INVALID = new ErrorCode(1_040_001_009, "思考配置不正确：{}");
    ErrorCode MODEL_NOT_BELONG_PROVIDER = new ErrorCode(1_040_001_010, "模型不属于所选供应商");
    ErrorCode MODEL_TYPE_NOT_CHAT = new ErrorCode(1_040_001_011, "所选模型不是对话模型");
    ErrorCode MODEL_IMPORT_ALL_EXISTS = new ErrorCode(1_040_001_012, "所选模型均已导入，无需重复导入");
    ErrorCode MODEL_USED_BY_AGENT = new ErrorCode(1_040_001_013, "模型已被 Agent 使用，禁止删除");
    ErrorCode MODEL_TEST_FAIL = new ErrorCode(1_040_001_014, "模型验证失败：{}");
    ErrorCode MODEL_USED_BY_KNOWLEDGE = new ErrorCode(1_040_001_015, "模型已被知识库使用，禁止删除");
    ErrorCode MODEL_TYPE_UPDATE_NOT_ALLOWED = new ErrorCode(1_040_001_016, "模型类型不允许修改");
    ErrorCode MODEL_PLATFORM_NOT_MATCH_PROVIDER = new ErrorCode(1_040_001_018, "模型平台({})与所属供应商平台({})不一致");
    ErrorCode MODEL_CHAT_TOKEN_LIMIT_REQUIRED = new ErrorCode(1_040_001_019, "对话模型的上下文窗口、输出 Token 上限必须填写，且大于 0");
    ErrorCode MODEL_CHAT_TOKEN_LIMIT_EXCEED_CONTEXT = new ErrorCode(1_040_001_020, "对话模型的输出 Token 上限必须小于上下文窗口");

    // ========== API 绘画 1-040-005-000 ==========
    ErrorCode IMAGE_NOT_EXISTS = new ErrorCode(1_040_005_000, "图片不存在!");
    ErrorCode IMAGE_MIDJOURNEY_SUBMIT_FAIL = new ErrorCode(1_040_005_001, "Midjourney 提交失败!原因：{}");
    ErrorCode IMAGE_CUSTOM_ID_NOT_EXISTS = new ErrorCode(1_040_005_002, "Midjourney 按钮 customId 不存在! {}");
    ErrorCode IMAGE_MODEL_PLATFORM_MISMATCH = new ErrorCode(1_040_005_003,
            "操作失败，绘图模型的平台（{}）与 API 密钥的平台（{}）不一致，请修改模型配置");
    ErrorCode IMAGE_MODEL_NOT_SUPPORTED = new ErrorCode(1_040_005_004, "操作失败，绘图模型({})不可用：{}");
    ErrorCode IMAGE_OPTION_INVALID = new ErrorCode(1_040_005_005, "参数({})不合法：{}");
    ErrorCode IMAGE_REFERENCE_COUNT_EXCEED = new ErrorCode(1_040_005_006, "图片数量不正确：需要 {} 张，当前 {} 张");
    ErrorCode IMAGE_PUBLIC_NOT_EXISTS = new ErrorCode(1_040_005_007, "作品不存在");
    ErrorCode IMAGE_PUBLIC_STATUS_FAIL = new ErrorCode(1_040_005_008, "只有已完成的作品才能公开");
    ErrorCode IMAGE_MIDJOURNEY_ACTION_NOT_SUPPORTED = new ErrorCode(1_040_005_009, "Midjourney 按钮({})暂不支持");
    ErrorCode IMAGE_MIDJOURNEY_SOURCE_INVALID = new ErrorCode(1_040_005_010, "来源作品还未完成，不能执行该操作");
    ErrorCode IMAGE_OPTIMIZE_PROMPT_FAIL = new ErrorCode(1_040_005_011, "生成专业绘画指令失败，请稍后重试");

    // ========== API 音乐 1-040-006-000 ==========
    ErrorCode MUSIC_NOT_EXISTS = new ErrorCode(1_040_006_000, "音乐不存在!");
    ErrorCode MUSIC_MODEL_TYPE_ERROR = new ErrorCode(1_040_006_001, "操作失败，所选模型不是 Suno 音乐模型");
    ErrorCode MUSIC_REF_NOT_AVAILABLE = new ErrorCode(1_040_006_002, "来源音乐不存在、未完成或不属于你，无法继续创作");
    ErrorCode MUSIC_REF_NOT_EXTEND = new ErrorCode(1_040_006_003, "只有续写作品才能合并为完整歌曲");
    ErrorCode MUSIC_EXTEND_SECONDS_EXCEED = new ErrorCode(1_040_006_004, "续写起点不能超过原曲时长");
    ErrorCode MUSIC_REF_API_KEY_UNAVAILABLE = new ErrorCode(1_040_006_005, "原曲所在渠道不可用，无法续写或合并");
    ErrorCode MUSIC_STATUS_NOT_FINISHED = new ErrorCode(1_040_006_006, "音乐还在生成中，暂不能执行该操作");
    ErrorCode MUSIC_STATUS_NOT_SUCCESS = new ErrorCode(1_040_006_007, "只有已完成的音乐才能执行该操作");
    ErrorCode MUSIC_LYRIC_GENERATE_FAIL = new ErrorCode(1_040_006_009, "歌词生成失败，请稍后重试");
    ErrorCode MUSIC_UPLOAD_FILE_INVALID = new ErrorCode(1_040_006_010, "只支持 mp3、wav 格式的音频，请重新上传");

    // ========== API 写作 1-040-007-000 ==========
    ErrorCode WRITE_NOT_EXISTS = new ErrorCode(1_040_007_000, "作文不存在!");
    ErrorCode WRITE_GENERATE_FAIL = new ErrorCode(1_040_007_002, "写作生成失败：{}");

    // ========== API 思维导图 1-040-008-000 ==========
    ErrorCode MIND_MAP_NOT_EXISTS = new ErrorCode(1_040_008_000, "思维导图不存在!");
    ErrorCode MIND_MAP_GENERATE_FAIL = new ErrorCode(1_040_008_001, "思维导图生成失败：{}");

    // ========== API 知识库 1-040-009-000 ==========
    ErrorCode KNOWLEDGE_NOT_EXISTS = new ErrorCode(1_040_009_000, "知识库不存在!");
    ErrorCode KNOWLEDGE_NOT_ENABLE = new ErrorCode(1_040_009_001, "知识库未启用!");
    ErrorCode KNOWLEDGE_RERANK_MODEL_INVALID = new ErrorCode(1_040_009_002, "重排模型必须是已启用的重排序模型!");
    ErrorCode KNOWLEDGE_OCR_MODEL_INVALID = new ErrorCode(1_040_009_003, "开启图片文字识别时，必须选择已启用的 OCR 模型!");
    ErrorCode KNOWLEDGE_EMBEDDING_MODEL_INVALID = new ErrorCode(1_040_009_004, "向量模型必须是已启用的向量模型!");
    ErrorCode KNOWLEDGE_SEARCH_CONFIG_INVALID = new ErrorCode(1_040_009_005, "检索配置不合法：{}");
    ErrorCode KNOWLEDGE_PARSE_CONFIG_INVALID = new ErrorCode(1_040_009_006, "解析配置不合法：{}");
    ErrorCode KNOWLEDGE_PUBLIC_NEED_COMPLETED_DOCUMENT = new ErrorCode(1_040_009_007, "公开前知识库必须已启用，且至少有一份处理完成的文档!");

    // ========== API 知识库（历史编号 1-040-023-000，仅保留已有编号；新增接在 1-040-009-000 段末尾） ==========
    // TODO DONE @AI：应该归类到对应的 SKILL/KNOWLEDGE 里；（原「AI 资源公开」段的四条分到技能、知识库段，常量名、数值、消息不变）
    ErrorCode KNOWLEDGE_NOT_OWNER = new ErrorCode(1_040_023_002, "只能操作自己创建的知识库");
    ErrorCode KNOWLEDGE_USED_BY_AGENT = new ErrorCode(1_040_023_005, "知识库已被 Agent 使用，禁止删除");

    // ========== API 知识库（续） 1-040-009-000 ==========
    ErrorCode KNOWLEDGE_DOCUMENT_NOT_EXISTS = new ErrorCode(1_040_009_101, "文档不存在!");
    ErrorCode KNOWLEDGE_DOCUMENT_FILE_EMPTY = new ErrorCode(1_040_009_102, "文档内容为空!");
    ErrorCode KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL = new ErrorCode(1_040_009_103, "文件下载失败!");
    ErrorCode KNOWLEDGE_DOCUMENT_FILE_READ_FAIL = new ErrorCode(1_040_009_104, "文档加载失败!");
    ErrorCode KNOWLEDGE_DOCUMENT_CHUNK_RULE_INVALID = new ErrorCode(1_040_009_105, "分段规则不合法：{}");
    ErrorCode KNOWLEDGE_DOCUMENT_PROCESSING = new ErrorCode(1_040_009_106, "文档正在处理中，请稍后再试!");
    ErrorCode KNOWLEDGE_DOCUMENT_DUPLICATE = new ErrorCode(1_040_009_107, "文档重复：{}");
    ErrorCode KNOWLEDGE_DOCUMENT_NOT_COMPLETED = new ErrorCode(1_040_009_108, "只有处理完成的文档才能执行该操作!");
    ErrorCode KNOWLEDGE_DOCUMENT_PREVIEW_UNSUPPORTED = new ErrorCode(1_040_009_109, "不支持的预览类型：{}");
    ErrorCode KNOWLEDGE_DOCUMENT_OVERWRITE_CHANGED = new ErrorCode(1_040_009_110, "待覆盖的文档已变化，请重新预览：{}");

    ErrorCode KNOWLEDGE_CHUNK_NOT_EXISTS = new ErrorCode(1_040_009_202, "分段不存在!");
    ErrorCode KNOWLEDGE_CHUNK_CONTENT_TOO_LONG = new ErrorCode(1_040_009_203, "内容 Token 数为 {}，超过最大限制 {}");
    ErrorCode KNOWLEDGE_CHUNK_SMART_FAIL = new ErrorCode(1_040_009_204, "智能分段失败：{}，可改用自动分段后重试");

    ErrorCode KNOWLEDGE_SEARCH_FAIL = new ErrorCode(1_040_009_301, "知识库检索失败：{}");
    // Docling 解析、全文索引、文档图片（kb-enh）
    ErrorCode KNOWLEDGE_DOCLING_NOT_AVAILABLE = new ErrorCode(1_040_009_401, "Docling 解析服务未启用或不可用：{}");
    ErrorCode KNOWLEDGE_DOCLING_PARSE_FAIL = new ErrorCode(1_040_009_402, "Docling 解析失败：{}");
    ErrorCode KNOWLEDGE_DOCLING_FILE_TYPE_UNSUPPORTED = new ErrorCode(1_040_009_403, "Docling 不支持的文件类型：{}");
    ErrorCode KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE = new ErrorCode(1_040_009_410, "全文检索服务（Elasticsearch）未启用或不可用");
    ErrorCode KNOWLEDGE_KEYWORD_INDEX_REBUILDING = new ErrorCode(1_040_009_411, "全文索引正在重建，请稍后再试");
    ErrorCode KNOWLEDGE_DOCUMENT_IMAGE_NOT_EXISTS = new ErrorCode(1_040_009_420, "文档图片不存在!");

    // ========== AI 工作流 1-040-011-000 ==========
    ErrorCode WORKFLOW_NOT_EXISTS = new ErrorCode(1_040_011_000, "工作流不存在");
    ErrorCode WORKFLOW_CODE_EXISTS = new ErrorCode(1_040_011_001, "工作流标识已存在");
    ErrorCode WORKFLOW_GRAPH_INVALID = new ErrorCode(1_040_011_003, "工作流图不合法：{}");
    ErrorCode WORKFLOW_EXECUTE_FAIL = new ErrorCode(1_040_011_004, "工作流执行失败：{}");
    ErrorCode WORKFLOW_NOT_OWNER = new ErrorCode(1_040_011_005, "无权操作该工作流");
    ErrorCode WORKFLOW_NOT_PUBLISHED = new ErrorCode(1_040_011_006, "工作流还没有发布，请先发布版本");
    ErrorCode WORKFLOW_VERSION_NOT_EXISTS = new ErrorCode(1_040_011_007, "工作流版本不存在");
    ErrorCode WORKFLOW_PUBLISH_UNCHANGED = new ErrorCode(1_040_011_008, "草稿与线上版本一致，无需发布");
    ErrorCode WORKFLOW_PUBLISH_CONFLICT = new ErrorCode(1_040_011_009, "工作流已被其它操作发布，请刷新后重试");
    ErrorCode WORKFLOW_USED_BY_AGENT = new ErrorCode(1_040_011_010, "工作流已被 Agent 挂载，禁止删除");
    ErrorCode WORKFLOW_DISABLED = new ErrorCode(1_040_011_100, "工作流已停用，不能运行");
    ErrorCode WORKFLOW_RUN_NOT_EXISTS = new ErrorCode(1_040_011_101, "运行记录不存在");
    ErrorCode WORKFLOW_RUN_NOT_RUNNING = new ErrorCode(1_040_011_102, "运行已结束");
    ErrorCode WORKFLOW_NODE_RUN_NOT_EXISTS = new ErrorCode(1_040_011_103, "节点运行记录不存在：节点没有执行");
    ErrorCode WORKFLOW_RUN_NOT_WAITING = new ErrorCode(1_040_011_104, "运行不在等待确认：已被处理或已结束");
    ErrorCode WORKFLOW_RUN_CONFIRM_EXPIRED = new ErrorCode(1_040_011_105, "等待确认已超时，运行已结束");
    ErrorCode WORKFLOW_RUN_CONFIRM_VALUE_INVALID = new ErrorCode(1_040_011_106, "确认内容不正确：{}");
    ErrorCode WORKFLOW_WEB_SEARCH_DISABLED = new ErrorCode(1_040_011_107, "网络搜索未启用，请配置 yudao.ai.web-search");
    ErrorCode WORKFLOW_IMAGE_FAIL = new ErrorCode(1_040_011_108, "生图失败：{}");
    ErrorCode WORKFLOW_CREATION_FAIL = new ErrorCode(1_040_011_109, "{}失败：{}");
    ErrorCode WORKFLOW_RUN_NOT_OWNER = new ErrorCode(1_040_011_110, "无权操作该运行记录");
    ErrorCode WORKFLOW_NODE_DEBUG_NOT_SUPPORTED = new ErrorCode(1_040_011_111, "{}节点不支持单节点试跑");
    ErrorCode WORKFLOW_NODE_OUTPUT_INVALID = new ErrorCode(1_040_011_112, "模型输出不符合要求：{}"); // 重新调用可能成功，节点配置了重试时按次数重试

    // ========== AI PPT 1-040-012-000 ==========
    ErrorCode PPT_NOT_EXISTS = new ErrorCode(1_040_012_000, "PPT 不存在");
    ErrorCode PPT_IMAGE_MODEL_NOT_SUPPORTED = new ErrorCode(1_040_012_001, "操作失败，PPT 只支持 OpenAI、硅基流动、阿里巴巴的绘图模型");
    ErrorCode PPT_STATUS_IN_PROGRESS = new ErrorCode(1_040_012_006, "PPT 生成中，请稍后再试");
    ErrorCode PPT_STATUS_NOT_FAIL = new ErrorCode(1_040_012_007, "只有已失败的 PPT 才能继续生成");
    ErrorCode PPT_STATUS_NOT_SUCCESS = new ErrorCode(1_040_012_008, "只有已完成的 PPT 才能导出");
    ErrorCode PPT_SLIDE_NOT_EXISTS = new ErrorCode(1_040_012_009, "第 {} 页不存在");
    ErrorCode PPT_SLIDE_IMAGE_NOT_EXISTS = new ErrorCode(1_040_012_010, "第 {} 页还没有配图，请先继续生成");
    ErrorCode PPT_SLIDE_VERSION_NOT_EXISTS = new ErrorCode(1_040_012_011, "第 {} 页没有该版本，请刷新后重试");
    ErrorCode PPT_EXPORT_FORMAT_INVALID = new ErrorCode(1_040_012_012, "只支持导出 pptx、pdf 格式");
    ErrorCode PPT_EXPORT_FAIL = new ErrorCode(1_040_012_013, "导出失败：{}");
    ErrorCode PPT_IMAGE_MODEL_PLATFORM_MISMATCH = new ErrorCode(1_040_012_014,
            "操作失败，绘图模型的平台（{}）与 API 密钥的平台（{}）不一致，请修改模型配置");
    ErrorCode PPT_UPDATE_CONFLICT = new ErrorCode(1_040_012_015, "PPT 已被修改，请刷新后重试");

    // ========== AI 语音 1-040-013-000 ==========
    ErrorCode SPEECH_NOT_EXISTS = new ErrorCode(1_040_013_000, "语音不存在");
    ErrorCode SPEECH_MODEL_PLATFORM_MISMATCH = new ErrorCode(1_040_013_001,
            "操作失败，语音模型的平台（{}）与 API 密钥的平台（{}）不一致，请修改模型配置");
    ErrorCode SPEECH_MODEL_NOT_SUPPORTED = new ErrorCode(1_040_013_002, "操作失败，语音模型({})不可用：{}");
    ErrorCode SPEECH_OPTION_INVALID = new ErrorCode(1_040_013_003, "语音参数不正确：{}");
    ErrorCode SPEECH_STATUS_NOT_FINISHED = new ErrorCode(1_040_013_004, "语音还在生成中，暂不能删除");

    // ========== AI 文字识别 1-040-014-000 ==========
    ErrorCode OCR_NOT_EXISTS = new ErrorCode(1_040_014_000, "文字识别记录不存在");
    ErrorCode OCR_MODEL_PLATFORM_MISMATCH = new ErrorCode(1_040_014_001,
            "操作失败，文字识别模型的平台（{}）与 API 密钥的平台（{}）不一致，请修改模型配置");
    ErrorCode OCR_MODEL_PLATFORM_NOT_SUPPORTED = new ErrorCode(1_040_014_002, "平台({})暂不支持文字识别");
    ErrorCode OCR_CONFIG_INVALID = new ErrorCode(1_040_014_005, "文字识别配置不正确：{}");

    // ========== AI 技能 1-040-015-000 ==========
    ErrorCode SKILL_NOT_EXISTS = new ErrorCode(1_040_015_000, "技能不存在");
    ErrorCode SKILL_DISABLE = new ErrorCode(1_040_015_002, "技能({})已停用，不能绑定");
    ErrorCode SKILL_FILE_NOT_EXISTS = new ErrorCode(1_040_015_100, "技能文件不存在");
    ErrorCode SKILL_FILE_NAME_INVALID = new ErrorCode(1_040_015_101, "名称不合法：不能为空、不能为 . 或 ..，不能包含 / \\ 和控制字符，长度不超过 {} 个字符");
    ErrorCode SKILL_FILE_NAME_DUPLICATE = new ErrorCode(1_040_015_102, "同一目录下已存在名称({})");
    ErrorCode SKILL_FILE_LOCKED = new ErrorCode(1_040_015_103, "固定文件或目录不能{}");
    ErrorCode SKILL_FILE_PARENT_NOT_EXISTS = new ErrorCode(1_040_015_104, "父目录不存在");
    ErrorCode SKILL_FILE_PARENT_INVALID = new ErrorCode(1_040_015_105, "父目录必须是同一技能下的目录");
    ErrorCode SKILL_FILE_MOVE_TO_SELF = new ErrorCode(1_040_015_106, "不能移动到自身");
    ErrorCode SKILL_FILE_MOVE_TO_DESCENDANT = new ErrorCode(1_040_015_107, "不能移动到自身的子目录");
    ErrorCode SKILL_FILE_NOT_FILE = new ErrorCode(1_040_015_108, "目录不能保存内容");
    ErrorCode SKILL_FILE_TYPE_NOT_SUPPORTED = new ErrorCode(1_040_015_109, "文件({})类型不支持，只允许 {} 文本文件");
    ErrorCode SKILL_FILE_SIZE_EXCEED = new ErrorCode(1_040_015_110, "单个文件不能超过 {} KB，当前 {} KB");
    ErrorCode SKILL_FILE_TOTAL_SIZE_EXCEED = new ErrorCode(1_040_015_111, "技能文件合计不能超过 {} MB，保存后为 {} KB");
    ErrorCode SKILL_FILE_SKILL_MD_INVALID = new ErrorCode(1_040_015_112, "SKILL.md 头信息不正确：{}");
    ErrorCode SKILL_IMPORT_INVALID = new ErrorCode(1_040_015_113, "技能导入失败：{}");
    ErrorCode SKILL_DRAFT_FAIL = new ErrorCode(1_040_015_114, "AI 生成 SKILL.md 失败，请稍后重试");

    // ========== AI 技能（历史编号 1-040-023-000，仅保留已有编号；新增接在 1-040-015-000 段末尾） ==========
    ErrorCode SKILL_NOT_OWNER = new ErrorCode(1_040_023_001, "只能操作自己创建的技能");
    ErrorCode SKILL_USED_BY_AGENT = new ErrorCode(1_040_023_004, "技能已被 Agent 使用，禁止删除");

    // ========== AI 语音识别 1-040-016-000 ==========
    ErrorCode ASR_MODEL_PLATFORM_MISMATCH = new ErrorCode(1_040_016_000,
            "操作失败，语音识别模型的平台（{}）与 API 密钥的平台（{}）不一致，请修改模型配置");
    ErrorCode ASR_MODEL_NOT_SUPPORTED = new ErrorCode(1_040_016_001, "操作失败，语音识别模型({})不可用：{}");
    ErrorCode ASR_NOT_EXISTS = new ErrorCode(1_040_016_002, "语音识别记录不存在");

    // ========== AI 视频 1-040-017-000 ==========
    ErrorCode VIDEO_NOT_EXISTS = new ErrorCode(1_040_017_000, "视频不存在");
    ErrorCode VIDEO_MODEL_TYPE_ERROR = new ErrorCode(1_040_017_001, "操作失败，所选模型不是视频模型");
    ErrorCode VIDEO_MODEL_PLATFORM_MISMATCH = new ErrorCode(1_040_017_002,
            "操作失败，视频模型的平台（{}）与 API 密钥的平台（{}）不一致，请修改模型配置");
    ErrorCode VIDEO_PARAMS_INVALID = new ErrorCode(1_040_017_003, "视频参数不正确：{}");
    ErrorCode VIDEO_STATUS_NOT_FINISHED = new ErrorCode(1_040_017_004, "视频还在生成中，暂不能执行该操作");
    ErrorCode VIDEO_STATUS_NOT_SUCCESS = new ErrorCode(1_040_017_005, "只有已完成的视频才能执行该操作");

    // ========== AI 短剧 1-040-018-000 ==========
    ErrorCode DRAMA_PROJECT_NOT_EXISTS = new ErrorCode(1_040_018_000, "短剧项目不存在");
    ErrorCode DRAMA_PROJECT_PUBLIC_NOT_ALLOWED = new ErrorCode(1_040_018_001, "只有成片已完成的项目才能公开");
    ErrorCode DRAMA_SCRIPT_NOT_EXISTS = new ErrorCode(1_040_018_002, "剧本不存在，请先生成或填写剧本");
    ErrorCode DRAMA_CHAT_FAIL = new ErrorCode(1_040_018_003, "{}失败：{}");
    ErrorCode DRAMA_CHARACTER_NOT_EXISTS = new ErrorCode(1_040_018_004, "角色不存在");
    ErrorCode DRAMA_APPEARANCE_NOT_EXISTS = new ErrorCode(1_040_018_005, "角色形象不存在");
    ErrorCode DRAMA_LOCATION_NOT_EXISTS = new ErrorCode(1_040_018_006, "场景不存在");
    ErrorCode DRAMA_VISUAL_ASSET_NOT_EXISTS = new ErrorCode(1_040_018_007, "视觉资产不存在");
    ErrorCode DRAMA_AUDIO_NOT_EXISTS = new ErrorCode(1_040_018_008, "音频不存在");
    ErrorCode DRAMA_STORYBOARD_NOT_EXISTS = new ErrorCode(1_040_018_009, "分镜不存在");
    ErrorCode DRAMA_IMAGE_MODEL_ERROR = new ErrorCode(1_040_018_010, "操作失败，所选模型不是可用的绘画模型：{}");
    ErrorCode DRAMA_TASK_RUNNING = new ErrorCode(1_040_018_011, "正在生成中，请稍后再试");
    ErrorCode DRAMA_COMPOSE_STORYBOARD_NOT_SUCCESS = new ErrorCode(1_040_018_012, "镜头（{}）的视频未完成，不能合成");
    ErrorCode DRAMA_AUDIO_TYPE_ERROR = new ErrorCode(1_040_018_013, "音频类型不正确：{}");
    ErrorCode DRAMA_SPEECH_FAIL = new ErrorCode(1_040_018_014, "音频生成失败：{}");
    ErrorCode DRAMA_TASK_NOT_FAIL = new ErrorCode(1_040_018_015, "只有已失败的任务才能重新提交");
    ErrorCode DRAMA_TASK_NOT_RUNNING = new ErrorCode(1_040_018_016, "只有进行中的任务才能执行该操作");
    ErrorCode DRAMA_TASK_SYNC_NOT_SUPPORTED = new ErrorCode(1_040_018_017, "只有镜头视频支持同步状态");
    ErrorCode DRAMA_SELECTED_INDEX_INVALID = new ErrorCode(1_040_018_018, "选用的候选图不存在");
    ErrorCode DRAMA_TASK_RESUBMIT_NO_MODEL = new ErrorCode(1_040_018_019, "找不到上次使用的模型，请用户在工作台重新生成");
    ErrorCode DRAMA_TASK_SYNC_FAIL = new ErrorCode(1_040_018_020, "同步状态失败：{}");
    ErrorCode DRAMA_CHAT_RUNNING = new ErrorCode(1_040_018_021, "该项目正在{}，请等待完成后再试");
    ErrorCode DRAMA_VISUAL_ASSET_NO_PREVIOUS = new ErrorCode(1_040_018_022, "没有可撤销的上一张图片");
    ErrorCode DRAMA_PREVIOUS_STORYBOARD_NOT_EXISTS = new ErrorCode(1_040_018_023, "没有上一个镜头，或上一个镜头的视频未完成");
    ErrorCode DRAMA_FFMPEG_FAIL = new ErrorCode(1_040_018_024, "{}失败：{}");
    ErrorCode DRAMA_MATERIAL_EMPTY = new ErrorCode(1_040_018_025, "请先上传素材图片");
    ErrorCode DRAMA_FIRST_FRAME_EMPTY = new ErrorCode(1_040_018_026, "当前没有关键帧，不能修正构图");
    ErrorCode DRAMA_SCRIPT_CHANGED = new ErrorCode(1_040_018_027, "剧本已修改，请重新分析资产和生成分镜后再生成");
    ErrorCode DRAMA_CANVAS_REVISION_CONFLICT = new ErrorCode(1_040_018_028, "画布已在另一窗口更新，请重新加载后继续编辑");
    ErrorCode DRAMA_CANVAS_INVALID = new ErrorCode(1_040_018_029, "画布无效：{}");
    ErrorCode DRAMA_DIRECTOR_REVISION_CONFLICT = new ErrorCode(1_040_018_030, "导演工程已在另一窗口更新，请先导出备份，再重新加载");
    ErrorCode DRAMA_DIRECTOR_INVALID = new ErrorCode(1_040_018_031, "导演工程无效：{}");
    ErrorCode DRAMA_MOTION_REFERENCE_NOT_EXISTS = new ErrorCode(1_040_018_032, "动作参考不存在");
    ErrorCode DRAMA_MOTION_REFERENCE_INVALID = new ErrorCode(1_040_018_033, "动作参考视频不符合要求：{}");
    ErrorCode DRAMA_VIDEO_SUBMISSION_NOT_EXISTS = new ErrorCode(1_040_018_034, "视频提交记录不存在");
    ErrorCode DRAMA_VIDEO_SUBMISSION_PARAMS_CHANGED = new ErrorCode(1_040_018_035, "该请求编号已用于不同的视频参数，请重新提交");
    ErrorCode DRAMA_VIDEO_SUBMISSION_NOT_UNKNOWN = new ErrorCode(1_040_018_036, "只有提交结果未知、且仍是镜头当前提交的记录才能处理");
    ErrorCode DRAMA_VIDEO_SUBMISSION_NO_VIDEO = new ErrorCode(1_040_018_037, "该提交没有可使用的视频");
    ErrorCode DRAMA_MUSIC_NOT_READY = new ErrorCode(1_040_018_038, "AI 音乐不存在或未生成完成");
    ErrorCode DRAMA_STORYBOARD_EMPTY = new ErrorCode(1_040_018_039, "当前剧本还没有分镜，请先拆分分镜");
    ErrorCode DRAMA_CREATE_RUNNING = new ErrorCode(1_040_018_040, "初版剧本正在生成，请等待完成后再试");

    // ========== AI Agent 1-040-019-000 ==========
    ErrorCode AGENT_NOT_EXISTS = new ErrorCode(1_040_019_000, "Agent 不存在");
    ErrorCode AGENT_DISABLE = new ErrorCode(1_040_019_001, "Agent({})已停用");
    ErrorCode AGENT_NOT_ACCESSIBLE = new ErrorCode(1_040_019_002, "Agent({})不可用：不存在或无权使用");
    ErrorCode AGENT_SKILL_REQUIRED = new ErrorCode(1_040_019_004, "已开启 Skills，请至少选择一个技能");
    ErrorCode AGENT_MCP_REQUIRED = new ErrorCode(1_040_019_005, "已开启 MCP，请至少选择一个 MCP 服务");
    ErrorCode AGENT_KNOWLEDGE_REQUIRED = new ErrorCode(1_040_019_006, "已开启知识库，请至少选择一个知识库");
    ErrorCode AGENT_RESOURCE_NOT_ACCESSIBLE = new ErrorCode(1_040_019_007, "{}({})不可用：不存在、已停用或无权使用");
    ErrorCode AGENT_PRESET_QUESTION_INVALID = new ErrorCode(1_040_019_008, "预设问题最多 {} 条，每条不超过 {} 字");
    ErrorCode AGENT_DRAFT_GENERATE_FAIL = new ErrorCode(1_040_019_009, "生成 Agent 草稿失败：{}");
    ErrorCode AGENT_USED_BY_SESSION = new ErrorCode(1_040_019_010, "Agent 已存在会话，请先停用");
    ErrorCode AGENT_MAX_TOKENS_EXCEED = new ErrorCode(1_040_019_011, "最大 Token 数不能超过所选模型的上限({})");
    ErrorCode AGENT_SUB_AGENT_REQUIRED = new ErrorCode(1_040_019_012, "已开启子 Agent，请至少选择一个 Agent");
    ErrorCode AGENT_TOOL_REQUIRED = new ErrorCode(1_040_019_013, "已开启工具，请至少选择一个工具");
    ErrorCode AGENT_SENSITIVE_WORD_CONFIG_REQUIRED = new ErrorCode(1_040_019_014, "已开启敏感词过滤，请选择敏感词配置");
    ErrorCode AGENT_TOOL_CHOICE_NAME_REQUIRED = new ErrorCode(1_040_019_015, "工具选择策略为指定工具，请选择一个工具");
    ErrorCode AGENT_TOOL_CHOICE_NAME_INVALID = new ErrorCode(1_040_019_016, "指定的工具({})不在已选用的工具中");
    ErrorCode AGENT_COMPACTION_CONFIG_INVALID = new ErrorCode(1_040_019_017, "上下文压缩参数不正确：{}");
    ErrorCode AGENT_MODEL_REQUIRED = new ErrorCode(1_040_019_018, "请选择默认供应商与默认模型");
    ErrorCode AGENT_A2A_CONFIG_INVALID = new ErrorCode(1_040_019_019, "A2A 连接配置不正确：{}");
    ErrorCode AGENT_A2A_CALL_FAIL = new ErrorCode(1_040_019_020, "调用远端 A2A 智能体失败：{}");
    ErrorCode AGENT_A2A_NOT_SUPPORTED = new ErrorCode(1_040_019_021, "Agent({}) 是远端 A2A 智能体，不能在这里使用");
    ErrorCode AGENT_WORKFLOW_REQUIRED = new ErrorCode(1_040_019_022, "已开启工作流，请至少选择一个工作流");

    // ========== AI 会话 1-040-020-000 ==========
    ErrorCode SESSION_NOT_EXISTS = new ErrorCode(1_040_020_000, "会话不存在");
    ErrorCode SESSION_MESSAGE_NOT_EXISTS = new ErrorCode(1_040_020_100, "会话消息不存在");
    ErrorCode SESSION_MESSAGE_GENERATING = new ErrorCode(1_040_020_101, "上一条回复仍在生成中，请稍后再发送");
    ErrorCode SESSION_MESSAGE_IMAGE_READ_FAIL = new ErrorCode(1_040_020_102, "读取图片附件({})失败，请重新上传后重试");
    ErrorCode SESSION_WEB_SEARCH_DISABLED = new ErrorCode(1_040_020_103, "当前 Agent 未开启联网搜索");
    ErrorCode SESSION_MESSAGE_COMPACTING = new ErrorCode(1_040_020_104, "正在整理上下文，请稍后再试");
    ErrorCode SESSION_MESSAGE_ASK_NOT_PENDING = new ErrorCode(1_040_020_105, "该提问已失效，请直接发送新消息");
    ErrorCode SESSION_MESSAGE_ASK_ANSWER_INVALID = new ErrorCode(1_040_020_106, "回答无效：{}");
    ErrorCode SESSION_MESSAGE_ANSWER_SUBMIT_FAIL = new ErrorCode(1_040_020_107, "回答已保存，继续回复的任务提交失败，请重试");
    ErrorCode SESSION_SUB_AGENT_READ_ONLY = new ErrorCode(1_040_020_108, "子 Agent 会话为只读，请在上层会话中操作");
    ErrorCode SESSION_MESSAGE_TOOL_CONFIRM_NOT_WAITING = new ErrorCode(1_040_020_109, "该工具调用已不在等待确认：回复没有正常结束，或之后已发送过新消息");
    ErrorCode SESSION_WORKSPACE_UNAVAILABLE = new ErrorCode(1_040_020_110, "工作空间不可用：{}");
    ErrorCode SESSION_WORKSPACE_PATH_INVALID = new ErrorCode(1_040_020_111, "路径不正确：{}");
    ErrorCode SESSION_WORKSPACE_FILE_NOT_EXISTS = new ErrorCode(1_040_020_112, "文件不存在或已被删除");
    ErrorCode SESSION_WORKSPACE_FILE_OPERATE_FAIL = new ErrorCode(1_040_020_113, "文件操作失败：{}");
    ErrorCode SESSION_WORKSPACE_ZIP_INVALID = new ErrorCode(1_040_020_114, "压缩包不正确：{}");
    ErrorCode SESSION_MESSAGE_IMAGE_URL_NOT_SUPPORTED = new ErrorCode(1_040_020_115, "平台({})暂不支持图片链接输入，请去掉图片附件后重试");

    // ========== AI MCP 1-040-021-000 ==========
    ErrorCode MCP_NOT_EXISTS = new ErrorCode(1_040_021_000, "MCP 不存在");
    ErrorCode MCP_CONFIG_INVALID = new ErrorCode(1_040_021_001, "config 配置需为合法的 JSON 对象");
    ErrorCode MCP_COMMAND_REQUIRED = new ErrorCode(1_040_021_002, "本地（stdio）类型必须在 config 中配置 command 命令");
    ErrorCode MCP_URL_REQUIRED = new ErrorCode(1_040_021_003, "远程（http）类型必须配置服务地址");
    ErrorCode MCP_STDIO_DISABLED = new ErrorCode(1_040_021_004, "本地进程（stdio）MCP 未开启，请联系平台管理员");
    ErrorCode MCP_USED_BY_AGENT = new ErrorCode(1_040_021_006, "MCP 已被 Agent 使用，禁止删除");
    ErrorCode MCP_NOT_OWNER = new ErrorCode(1_040_021_007, "只能操作自己创建的 MCP");
    ErrorCode MCP_STDIO_FORBIDDEN = new ErrorCode(1_040_021_008, "没有登记本地进程（stdio）MCP 的权限，请联系平台管理员");
    ErrorCode MCP_ALLOWED_TOOL_INVALID = new ErrorCode(1_040_021_009, "允许的工具({})不在最近一次测试连接发现的工具清单中，请先测试连接");
    ErrorCode MCP_PUBLIC_CONDITION_NOT_MET = new ErrorCode(1_040_021_010, "MCP 需处于启用状态，且所有者已勾选允许的工具，才能公开");
    ErrorCode MCP_PLACEHOLDER_NOT_ALLOWED = new ErrorCode(1_040_021_011, "MCP 配置的占位符({})不允许使用，只能引用以 {} 开头的环境变量");
    ErrorCode MCP_PLACEHOLDER_NOT_RESOLVED = new ErrorCode(1_040_021_012, "MCP 配置的占位符({})未定义，请联系平台管理员配置对应的环境变量");
    ErrorCode MCP_URL_NOT_ALLOWED = new ErrorCode(1_040_021_013, "MCP 服务地址不允许：{}");
    ErrorCode MCP_TOOL_NOT_CALLABLE = new ErrorCode(1_040_021_014, "MCP 工具({})当前不可调用：{}");
    ErrorCode MCP_CONNECT_FAILED = new ErrorCode(1_040_021_016, "MCP 连接失败，无法校验允许的工具：{}");
    ErrorCode MCP_CONFIRM_TOOL_INVALID = new ErrorCode(1_040_021_017, "需确认的工具({})不在允许的工具中");
    ErrorCode MCP_TOOL_CALL_ERROR = new ErrorCode(1_040_021_018, "MCP 工具({})返回错误：{}");

    // ========== AI 长期记忆 1-040-022-000 ==========
    ErrorCode MEMORY_NOT_EXISTS = new ErrorCode(1_040_022_000, "长期记忆不存在");
    ErrorCode MEMORY_DISABLED = new ErrorCode(1_040_022_001, "当前 Agent 未开启长期记忆");
    ErrorCode MEMORY_CONTENT_TOO_LONG = new ErrorCode(1_040_022_004, "记忆正文不能超过 {} 个字符，当前 {} 个字符");

    // ========== AI 用量分析 1-040-024-000 ==========
    ErrorCode USAGE_DAYS_INVALID = new ErrorCode(1_040_024_002, "统计天数必须大于 0");

    // ========== AI 沙箱 1-040-025-000 ==========
    ErrorCode SANDBOX_CONFIG_NOT_EXISTS = new ErrorCode(1_040_025_000, "沙箱配置不存在");
    ErrorCode SANDBOX_CONFIG_NAME_DUPLICATE = new ErrorCode(1_040_025_001, "已存在同名的沙箱配置({})");
    ErrorCode SANDBOX_CONFIG_BACKEND_UNSUPPORTED = new ErrorCode(1_040_025_002, "不支持的执行后端({})");
    ErrorCode SANDBOX_CONFIG_WORKSPACE_ROOT_INVALID = new ErrorCode(1_040_025_004, "工作目录根必须是绝对路径，且不能包含逗号、冒号或 ..");
    ErrorCode SANDBOX_CONFIG_USER_REQUIRED = new ErrorCode(1_040_025_005, "开启沙箱配置前，请先选择可用用户");
    ErrorCode SANDBOX_CONFIG_USED_BY_AGENT = new ErrorCode(1_040_025_006, "沙箱配置已被 Agent 使用，禁止删除");
    ErrorCode SANDBOX_CONFIG_HAS_CONTAINER = new ErrorCode(1_040_025_007, "沙箱配置仍有未回收的容器，请先停用并等待回收后再删除");
    ErrorCode SANDBOX_CONFIG_NOT_USABLE = new ErrorCode(1_040_025_008, "沙箱配置({})不可用：已停用、未接入或无权使用");
    ErrorCode SANDBOX_CONFIG_WORKSPACE_ROOT_OUT_OF_BASE = new ErrorCode(1_040_025_010, "工作目录根不可用：{}");
    ErrorCode SANDBOX_UNAVAILABLE = new ErrorCode(1_040_025_011, "沙箱不可用：{}");
    ErrorCode SANDBOX_CONFIG_RUNNER_DISABLED = new ErrorCode(1_040_025_012, "服务未开启 Runner（本机、远程），请联系部署管理员开启 yudao.ai.sandbox.runner-enabled");
    ErrorCode SANDBOX_CONFIG_BACKEND_TYPE_LOCKED = new ErrorCode(1_040_025_013, "执行后端创建后不能修改，请新建沙箱配置");
    ErrorCode SANDBOX_CONFIG_REMOTE_CREDENTIAL_REQUIRED = new ErrorCode(1_040_025_014, "请填写远程主机的{}");

    // ========== AI 工具 1-040-026-000 ==========
    ErrorCode TOOL_NOT_EXISTS = new ErrorCode(1_040_026_000, "工具不存在");
    ErrorCode TOOL_NOT_OWNER = new ErrorCode(1_040_026_001, "只能操作自己创建的工具");
    ErrorCode TOOL_CODE_DUPLICATE = new ErrorCode(1_040_026_002, "已存在相同标识的工具({})");
    ErrorCode TOOL_USED_BY_AGENT = new ErrorCode(1_040_026_003, "工具已被 Agent 使用，禁止删除");
    ErrorCode TOOL_SCHEMA_INVALID = new ErrorCode(1_040_026_004, "{}必须是 JSON 对象");
    ErrorCode TOOL_BEAN_NOT_EXISTS = new ErrorCode(1_040_026_005, "内置工具的 Bean({})不存在，或不是可用的工具类型");
    ErrorCode TOOL_EXECUTE_FAIL = new ErrorCode(1_040_026_009, "工具执行失败：{}");
    ErrorCode TOOL_PUBLIC_CONDITION_NOT_MET = new ErrorCode(1_040_026_010, "工具需处于启用状态才能公开");

    // ========== AI 内容安全 1-040-027-000 ==========
    ErrorCode SENSITIVE_WORD_CONFIG_NOT_EXISTS = new ErrorCode(1_040_027_000, "敏感词配置不存在");
    ErrorCode SENSITIVE_WORD_CONFIG_NAME_DUPLICATE = new ErrorCode(1_040_027_001, "已存在同名的敏感词配置({})");
    ErrorCode SENSITIVE_WORD_CONFIG_USED_BY_AGENT = new ErrorCode(1_040_027_002, "敏感词配置已被 Agent 使用，禁止删除");
    ErrorCode SENSITIVE_WORD_CONFIG_DISABLED = new ErrorCode(1_040_027_003, "敏感词配置({})已停用");
    ErrorCode SENSITIVE_WORD_BLOCKED = new ErrorCode(1_040_027_004, "内容包含敏感词，无法发送，请修改后重试");

    // ========== AI Hook 1-040-028-000 ==========
    ErrorCode HOOK_NOT_EXISTS = new ErrorCode(1_040_028_000, "Hook 不存在");
    ErrorCode HOOK_NAME_DUPLICATE = new ErrorCode(1_040_028_001, "已存在同名的 Hook({})");
    ErrorCode HOOK_BUILTIN_READ_ONLY = new ErrorCode(1_040_028_002, "内置 Hook 不能修改、删除");
    ErrorCode HOOK_USED_BY_AGENT = new ErrorCode(1_040_028_003, "Hook 已被 Agent 使用，禁止删除");
    ErrorCode HOOK_NOT_USABLE = new ErrorCode(1_040_028_004, "Hook({})不存在或已停用");
    ErrorCode HOOK_SCRIPT_INVALID = new ErrorCode(1_040_028_006, "Hook 脚本的类需要实现 AiAgentHook 接口");

    // ========== AI 消息渠道 1-040-029-000 ==========
    ErrorCode CHANNEL_NOT_EXISTS = new ErrorCode(1_040_029_000, "消息渠道不存在");
    ErrorCode CHANNEL_NOT_OWNER = new ErrorCode(1_040_029_001, "只能操作自己的消息渠道");
    ErrorCode CHANNEL_NAME_DUPLICATE = new ErrorCode(1_040_029_002, "已存在同名的消息渠道({})");
    ErrorCode CHANNEL_DISABLE = new ErrorCode(1_040_029_003, "消息渠道({})已停用");
    ErrorCode CHANNEL_CONFIG_INVALID = new ErrorCode(1_040_029_004, "渠道配置不正确：{}");
    ErrorCode CHANNEL_SEND_FAIL = new ErrorCode(1_040_029_005, "消息渠道({})推送失败：{}");

    // ========== AI 定时任务 1-040-030-000 ==========
    ErrorCode AUTOMATION_NOT_EXISTS = new ErrorCode(1_040_030_000, "定时任务不存在");
    ErrorCode AUTOMATION_CRON_INVALID = new ErrorCode(1_040_030_001, "Cron 表达式不正确");
    ErrorCode AUTOMATION_INPUT_PAYLOAD_INVALID = new ErrorCode(1_040_030_002, "工作流的触发输入必须是 JSON 对象");
    ErrorCode AUTOMATION_AGENT_USED = new ErrorCode(1_040_030_003, "Agent 已被定时任务使用，禁止删除");
    ErrorCode AUTOMATION_WORKFLOW_USED = new ErrorCode(1_040_030_004, "工作流已被定时任务使用，禁止删除");
    ErrorCode AUTOMATION_LOG_NOT_EXISTS = new ErrorCode(1_040_030_005, "定时任务执行记录不存在");
    ErrorCode AUTOMATION_EXECUTING = new ErrorCode(1_040_030_006, "定时任务正在执行，请稍后再试");
    ErrorCode AUTOMATION_AGENT_INPUT_EMPTY = new ErrorCode(1_040_030_007, "Agent 的触发输入不能为空");

    // ========== AI 脚本 1-040-031-000 ==========
    ErrorCode SCRIPT_TYPE_NOT_SUPPORTED = new ErrorCode(1_040_031_000, "不支持的脚本类型({})");
    ErrorCode SCRIPT_GROOVY_DISABLED = new ErrorCode(1_040_031_001, "平台未开启 Groovy 脚本，请联系平台管理员开启 yudao.ai.custom-tool.groovy-enabled");
    ErrorCode SCRIPT_COMPILE_FAIL = new ErrorCode(1_040_031_002, "脚本编译失败：{}");
    ErrorCode SCRIPT_EXECUTE_FAIL = new ErrorCode(1_040_031_003, "脚本执行失败：{}");
    ErrorCode SCRIPT_JAVASCRIPT_DISABLED = new ErrorCode(1_040_031_004, "平台未开启 JavaScript 脚本，请联系平台管理员开启 yudao.ai.custom-tool.javascript-enabled");

}
