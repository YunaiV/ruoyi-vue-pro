package cn.iocoder.yudao.module.ai1.service.creation.drama;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.drama.vo.canvas.AiDramaCanvasSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.drama.vo.canvas.AiDramaDirectorSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.drama.AiDramaCanvasDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.drama.AiDramaDirectorDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.creation.drama.AiDramaCanvasMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.creation.drama.AiDramaDirectorMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiDramaCanvasServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiDramaCanvasServiceImplTest extends BaseMockitoUnitTest {

    private static final Long USER_ID = 1L;
    private static final Long PROJECT_ID = 100L;

    @InjectMocks
    private AiDramaCanvasServiceImpl canvasService;

    @Mock
    private AiDramaCanvasMapper canvasMapper;
    @Mock
    private AiDramaDirectorMapper directorMapper;
    @Mock
    private AiDramaProjectService projectService;

    // ========== 画布 ==========

    @Test
    public void testSaveCanvasMy_firstConcurrent() {
        when(canvasMapper.insert(any(AiDramaCanvasDO.class))).thenThrow(new DuplicateKeyException("uk_project_id"));

        assertServiceException(() -> canvasService.saveCanvasMy(USER_ID, canvasReqVO(0L, document())),
                DRAMA_CANVAS_REVISION_CONFLICT);
    }

    @Test
    public void testSaveCanvasMy_updateNotMatched() {
        // mock 方法：读到的修订号与请求一致，但条件更新不命中（读取后已被其它窗口保存）
        when(canvasMapper.selectByProjectId(PROJECT_ID)).thenReturn(new AiDramaCanvasDO().setId(5L).setRevision(3L));
        when(canvasMapper.updateByIdAndRevision(eq(5L), eq(3L), any())).thenReturn(0);

        // 调用，并断言异常
        assertServiceException(() -> canvasService.saveCanvasMy(USER_ID, canvasReqVO(3L, document())),
                DRAMA_CANVAS_REVISION_CONFLICT);
    }

    @Test
    public void testValidateCanvasDocument_cycle() {
        Map<String, Object> document = ImmutableMap.of("schema", 1,
                "nodes", ImmutableList.of(node("a", "text"), node("b", "image")),
                "edges", ImmutableList.of(ImmutableMap.of("id", "e1", "source", "a", "target", "b"),
                        ImmutableMap.of("id", "e2", "source", "b", "target", "a")));

        assertServiceException(() -> AiDramaCanvasServiceImpl.validateCanvasDocument(JsonUtils.parseTree(
                JsonUtils.toJsonString(document))), DRAMA_CANVAS_INVALID, "连线不能形成循环");
    }

    @Test
    public void testValidateCanvasDocument_edgeToGroup() {
        Map<String, Object> document = ImmutableMap.of("schema", 1,
                "nodes", ImmutableList.of(node("a", "text"), node("g", "group")),
                "edges", ImmutableList.of(ImmutableMap.of("id", "e1", "source", "a", "target", "g")));

        assertServiceException(() -> AiDramaCanvasServiceImpl.validateCanvasDocument(JsonUtils.parseTree(
                JsonUtils.toJsonString(document))), DRAMA_CANVAS_INVALID, "连线端点无效");
    }

    // ========== 3D 导演 ==========

    @Test
    public void testSaveDirectorMy_nodeNotInCanvas() {
        // 画布中的同名节点不是预演节点
        when(canvasMapper.selectByProjectId(PROJECT_ID)).thenReturn(new AiDramaCanvasDO().setId(5L).setRevision(1L)
                .setDocument(document()));
        AiDramaDirectorSaveReqVO reqVO = new AiDramaDirectorSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setNodeId("a");
        reqVO.setRevision(0L);
        reqVO.setDocument(ImmutableMap.of("schema", 1));

        assertServiceException(() -> canvasService.saveDirectorMy(USER_ID, reqVO), DRAMA_DIRECTOR_INVALID,
                "预演节点不在画布中，请先保存画布");
        verify(directorMapper, never()).insert(any(AiDramaDirectorDO.class));
    }

    /**
     * 真实 H2 的用例：画布、导演台按修订号保存，Mapper 真实读写；项目归属校验仍 mock
     *
     * 覆盖首次写入、按修订号更新、读到过期修订号被拒后数据库现值保留。
     * 读取后、条件更新前被其它窗口保存（条件更新不命中）和首次并发插入撞唯一键，要真实并发才能到达，
     * 由外层 Mockito 用例 testSaveCanvasMy_updateNotMatched、testSaveCanvasMy_firstConcurrent 覆盖
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @Import(AiDramaCanvasServiceImpl.class)
    class DbTest extends BaseDbUnitTest {

        // 与外层的 mock 同名：本类内是 Spring 容器中的真实实现
        @Resource
        private AiDramaCanvasServiceImpl canvasService;
        @Resource
        private AiDramaCanvasMapper canvasMapper;
        @Resource
        private AiDramaDirectorMapper directorMapper;

        @MockitoBean
        private AiDramaProjectService projectService;

        @Test
        public void testSaveCanvasMy() {
            // 准备参数：首次保存、再次保存的文档
            Map<String, Object> firstDocument = document();
            Map<String, Object> secondDocument = ImmutableMap.of("schema", 1,
                    "nodes", ImmutableList.of(node("a", "text"), node("b", "previs"), node("c", "image")), "edges", ImmutableList.of());

            // 调用：首次保存
            Long firstRevision = canvasService.saveCanvasMy(USER_ID, canvasReqVO(0L, firstDocument));
            // 断言：新增，修订号为 1
            assertEquals(1L, firstRevision);
            AiDramaCanvasDO canvas = canvasMapper.selectByProjectId(PROJECT_ID);
            assertEquals(1L, canvas.getRevision());
            assertEquals(firstDocument, canvas.getDocument());

            // 调用：按修订号 1 再次保存
            Long secondRevision = canvasService.saveCanvasMy(USER_ID, canvasReqVO(1L, secondDocument));
            // 断言：更新同一行，修订号加 1
            assertEquals(2L, secondRevision);
            AiDramaCanvasDO updated = canvasMapper.selectById(canvas.getId());
            assertEquals(2L, updated.getRevision());
            assertEquals(secondDocument, updated.getDocument());
            assertEquals(1L, canvasMapper.selectCount());

            // 调用，并断言异常：按过期的修订号 1 保存
            assertServiceException(() -> canvasService.saveCanvasMy(USER_ID, canvasReqVO(1L, firstDocument)),
                    DRAMA_CANVAS_REVISION_CONFLICT);
            // 断言：数据库中仍是修订号 2 的文档
            AiDramaCanvasDO kept = canvasMapper.selectById(canvas.getId());
            assertEquals(2L, kept.getRevision());
            assertEquals(secondDocument, kept.getDocument());
            verify(projectService, times(3)).validateProjectMy(PROJECT_ID, USER_ID);
        }

        @Test
        public void testSaveDirectorMy() {
            // mock 数据：画布中有预演节点 b
            canvasMapper.insert(new AiDramaCanvasDO().setProjectId(PROJECT_ID).setRevision(1L).setDocument(document()));
            // 准备参数：首次保存、再次保存的文档
            Map<String, Object> firstDocument = directorDocument(2);
            Map<String, Object> secondDocument = directorDocument(3);

            // 调用：首次保存
            Long firstRevision = canvasService.saveDirectorMy(USER_ID, directorReqVO(0L, firstDocument));
            // 断言：新增，修订号为 1
            assertEquals(1L, firstRevision);
            AiDramaDirectorDO director = directorMapper.selectByProjectIdAndNodeId(PROJECT_ID, "b");
            assertEquals(1L, director.getRevision());
            assertEquals(firstDocument, director.getDocument());

            // 调用：按修订号 1 再次保存
            Long secondRevision = canvasService.saveDirectorMy(USER_ID, directorReqVO(1L, secondDocument));
            // 断言：更新同一行，修订号加 1
            assertEquals(2L, secondRevision);
            AiDramaDirectorDO updated = directorMapper.selectById(director.getId());
            assertEquals(2L, updated.getRevision());
            assertEquals(secondDocument, updated.getDocument());
            assertEquals(1L, directorMapper.selectCount());

            // 调用，并断言异常：按过期的修订号 1 保存
            assertServiceException(() -> canvasService.saveDirectorMy(USER_ID, directorReqVO(1L, firstDocument)),
                    DRAMA_DIRECTOR_REVISION_CONFLICT);
            // 断言：数据库中仍是修订号 2 的文档
            AiDramaDirectorDO kept = directorMapper.selectById(director.getId());
            assertEquals(2L, kept.getRevision());
            assertEquals(secondDocument, kept.getDocument());
            verify(projectService, times(3)).validateProjectMy(PROJECT_ID, USER_ID);
        }

    }

    // ========== 工具 ==========

    private static Map<String, Object> document() {
        return ImmutableMap.of("schema", 1, "nodes", ImmutableList.of(node("a", "text"), node("b", "previs")),
                "edges", ImmutableList.of(ImmutableMap.of("id", "e1", "source", "a", "target", "b")));
    }

    private static Map<String, Object> node(String id, String kind) {
        return ImmutableMap.of("id", id, "kind", kind, "data", ImmutableMap.of(), "position", ImmutableMap.of("x", 0, "y", 0));
    }

    private static AiDramaCanvasSaveReqVO canvasReqVO(Long revision, Map<String, Object> document) {
        AiDramaCanvasSaveReqVO reqVO = new AiDramaCanvasSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setRevision(revision);
        reqVO.setDocument(document);
        return reqVO;
    }

    /**
     * 构建预演节点 b 的导演台保存请求
     */
    private static AiDramaDirectorSaveReqVO directorReqVO(Long revision, Map<String, Object> document) {
        AiDramaDirectorSaveReqVO reqVO = new AiDramaDirectorSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setNodeId("b");
        reqVO.setRevision(revision);
        reqVO.setDocument(document);
        return reqVO;
    }

    /**
     * 构建最小的有效导演台文档：没有场景对象，只有第 0 帧的机位
     */
    private static Map<String, Object> directorDocument(int duration) {
        Map<String, Object> cameraKey = ImmutableMap.of("frame", 0, "position", ImmutableList.of(0, 1, 5), "target", ImmutableList.of(0, 1, 0),
                "fov", 50, "roll", 0);
        return ImmutableMap.of("schema", 1, "fps", 24, "duration", duration, "aspect", "16:9", "objects", ImmutableList.of(),
                "camera", ImmutableMap.of("keys", ImmutableList.of(cameraKey)));
    }

}
