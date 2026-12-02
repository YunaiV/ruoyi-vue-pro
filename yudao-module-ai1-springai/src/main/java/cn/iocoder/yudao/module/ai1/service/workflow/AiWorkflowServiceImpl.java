package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator.GraphError;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_CODE_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_GRAPH_INVALID;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NOT_EXISTS;

/**
 * AI 工作流 Service 实现类
 *
 * @author lesan
 */
@Service
@Slf4j
public class AiWorkflowServiceImpl implements AiWorkflowService {

    private static final String GRAPH_NOT_JSON_MESSAGE = "工作流模型不是合法的 JSON 对象";
    /**
     * 空图草稿允许出现的字段
     */
    // TODO @AI：nodes、edges 应该是枚举起来。可以放到 validateutils 或者哪里噶；
    private static final Set<String> GRAPH_DRAFT_KEYS = Set.of("nodes", "edges");

    @Resource
    private AiWorkflowMapper workflowMapper;

    @Override
    public Long createWorkflow(AiWorkflowSaveReqVO createReqVO) {
        // 1. 参数校验
        // TODO @AI：1.1 1.2 注释；
        validateCodeUnique(null, createReqVO.getCode());
        validateGraphStructure(createReqVO.getGraph());

        // 2. 插入工作流配置
        AiWorkflowDO workflow = BeanUtils.toBean(createReqVO, AiWorkflowDO.class);
        workflowMapper.insert(workflow);
        return workflow.getId();
    }

    @Override
    public void updateWorkflow(AiWorkflowSaveReqVO updateReqVO) {
        // 1. 参数校验
        // TODO @AI：1.1 1.2 注释；
        validateWorkflowExists(updateReqVO.getId());
        validateCodeUnique(updateReqVO.getId(), updateReqVO.getCode());
        validateGraphStructure(updateReqVO.getGraph());

        // 2. 更新工作流配置
        AiWorkflowDO workflow = BeanUtils.toBean(updateReqVO, AiWorkflowDO.class);
        workflowMapper.updateById(workflow);
    }

    @Override
    public void deleteWorkflow(Long id) {
        // 1. 校验存在
        validateWorkflowExists(id);

        // 2. 删除工作流配置
        workflowMapper.deleteById(id);
    }

    private AiWorkflowDO validateWorkflowExists(Long id) {
        if (ObjUtil.isNull(id)) {
            throw exception(WORKFLOW_NOT_EXISTS);
        }
        AiWorkflowDO workflow = workflowMapper.selectById(id);
        if (ObjUtil.isNull(workflow)) {
            throw exception(WORKFLOW_NOT_EXISTS);
        }
        return workflow;
    }

    private void validateCodeUnique(Long id, String code) {
        if (StrUtil.isBlank(code)) {
            return;
        }
        AiWorkflowDO workflow = workflowMapper.selectByCode(code);
        if (ObjUtil.isNull(workflow)) {
            return;
        }
        if (ObjUtil.isNull(id)) {
            throw exception(WORKFLOW_CODE_EXISTS);
        }
        if (ObjUtil.notEqual(workflow.getId(), id)) {
            throw exception(WORKFLOW_CODE_EXISTS);
        }
    }

    // TODO @AI：方法内注释；
    /**
     * 保存前校验工作流图：
     * 1. 必须是 JSON 对象
     * 2. 空图草稿（见 {@link #isEmptyDraft(JSONObject)}）不做结构校验，允许先保存基本信息
     * 3. 其它一律做结构校验（节点、边），允许保存未完成的图；拓扑与节点配置由 validate 接口与执行前的完整校验负责
     */
    private void validateGraphStructure(String graph) {
        JSONObject json = parseGraph(graph);
        if (json == null) {
            throw exception(WORKFLOW_GRAPH_INVALID, GRAPH_NOT_JSON_MESSAGE);
        }
        if (isEmptyDraft(json)) {
            return;
        }
        List<GraphError> errors = AiWorkflowRunGraphValidator.validateStructure(json);
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(WORKFLOW_GRAPH_INVALID, errors.get(0).message());
        }
    }

    @Override
    public List<GraphError> validateWorkflowGraph(String graph) {
        JSONObject json = parseGraph(graph);
        if (json == null) {
            return List.of(GraphError.ofGraph(null, GRAPH_NOT_JSON_MESSAGE));
        }
        // 与运行前使用同一完整校验，支持的节点类型与运行一致
        return AiWorkflowRunGraphValidator.validate(json).errors();
    }

    /**
     * 是否为空图草稿：只允许空对象 {}，或只含 nodes、edges 且二者均为空数组（缺省视为空）
     *
     * 例如 {"nodes":"bad","edges":[]}、{"nodes":[],"edges":[{...}]}、带其它字段的对象，都不是空图草稿
     */
    private static boolean isEmptyDraft(JSONObject json) {
        for (Map.Entry<String, Object> entry : json.entrySet()) {
            if (!GRAPH_DRAFT_KEYS.contains(entry.getKey())
                    || !(entry.getValue() instanceof JSONArray array) || !array.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析工作流图
     *
     * @return JSON 对象；为空或不是 JSON 对象时返回 null
     */
    private static JSONObject parseGraph(String graph) {
        try {
            return JSON.parseObject(graph);
        } catch (JSONException ex) {
            return null;
        }
    }

    @Override
    public AiWorkflowDO getWorkflow(Long id) {
        return workflowMapper.selectById(id);
    }

    @Override
    public PageResult<AiWorkflowDO> getWorkflowPage(AiWorkflowPageReqVO pageReqVO) {
        return workflowMapper.selectPage(pageReqVO);
    }

}
