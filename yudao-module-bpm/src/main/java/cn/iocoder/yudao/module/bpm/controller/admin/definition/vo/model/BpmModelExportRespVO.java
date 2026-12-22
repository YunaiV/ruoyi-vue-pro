package cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.model;

import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.model.simple.BpmSimpleModelNodeVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 流程模型导出 Response VO，可作为导入接口的文件内容")
@Data
public class BpmModelExportRespVO extends BpmModelMetaInfoVO {

    @Schema(description = "编号，导出时不填，导入时也不使用", example = "1024")
    private String id;

    @Schema(description = "流程标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "process_yudao")
    private String key;

    @Schema(description = "流程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道")
    private String name;

    @Schema(description = "流程分类", example = "1")
    private String category;

    @Schema(description = "BPMN XML，流程类型为 BPMN 时导出",
            example = "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\"><process id=\"process_yudao\" /></definitions>")
    private String bpmnXml;

    @Schema(description = "仿钉钉流程设计模型对象，流程类型为 SIMPLE 时导出")
    private BpmSimpleModelNodeVO simpleModel;

}
