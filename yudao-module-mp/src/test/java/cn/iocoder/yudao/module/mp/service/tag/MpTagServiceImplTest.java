package cn.iocoder.yudao.module.mp.service.tag;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.tag.vo.MpTagCreateReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.tag.vo.MpTagUpdateReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.tag.MpTagDO;
import cn.iocoder.yudao.module.mp.dal.mysql.tag.MpTagMapper;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import jakarta.annotation.Resource;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.api.WxMpUserTagService;
import me.chanjar.weixin.mp.bean.tag.WxUserTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.ACCOUNT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.TAG_CREATE_FAIL;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.TAG_DELETE_FAIL;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.TAG_UPDATE_FAIL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpTagServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MpTagServiceImpl.class)
public class MpTagServiceImplTest extends BaseDbUnitTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final String APP_ID = "wx_app";
    private static final Long OTHER_ACCOUNT_ID = 2L;
    private static final String OTHER_APP_ID = "wx_other";

    @Resource
    private MpTagServiceImpl tagService;

    @Resource
    private MpTagMapper mpTagMapper;

    @MockitoBean
    private MpAccountService mpAccountService;
    @MockitoBean
    private MpServiceFactory mpServiceFactory;

    /**
     * 公众号平台的标签接口
     */
    private WxMpUserTagService wxUserTagService;

    @BeforeEach
    public void setUp() {
        WxMpService mpService = mock(WxMpService.class);
        wxUserTagService = mock(WxMpUserTagService.class);
        when(mpServiceFactory.getRequiredMpService(eq(ACCOUNT_ID))).thenReturn(mpService);
        when(mpService.getUserTagService()).thenReturn(wxUserTagService);
        when(mpAccountService.getRequiredAccount(eq(ACCOUNT_ID)))
                .thenReturn(new MpAccountDO().setId(ACCOUNT_ID).setAppId(APP_ID));
    }

    @Test
    public void testCreateTag_success() throws WxErrorException {
        // 准备参数
        MpTagCreateReqVO reqVO = new MpTagCreateReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setName("土豆");
        // mock 方法（公众号平台创建标签）
        when(wxUserTagService.tagCreate(eq("土豆"))).thenReturn(buildWxTag(100L, "土豆", 0));

        // 调用
        tagService.createTag(reqVO);
        // 断言：保存公众号平台返回的标签编号
        List<MpTagDO> tags = mpTagMapper.selectListByAccountId(ACCOUNT_ID);
        assertEquals(1, tags.size());
        assertEquals(100L, tags.get(0).getTagId());
        assertEquals("土豆", tags.get(0).getName());
        assertEquals(0, tags.get(0).getCount());
        assertEquals(APP_ID, tags.get(0).getAppId());
    }

    @Test
    public void testCreateTag_wxError() throws WxErrorException {
        // 准备参数
        MpTagCreateReqVO reqVO = new MpTagCreateReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setName("土豆");
        // mock 方法（公众号平台报错：标签名重复）
        when(wxUserTagService.tagCreate(eq("土豆")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(45157).errorMsg("标签名非法").build()));

        // 调用，并断言异常
        assertServiceException(() -> tagService.createTag(reqVO), TAG_CREATE_FAIL, "标签名非法");
        // 断言：没有落库
        assertEquals(0, mpTagMapper.selectCount());
    }

    @Test
    public void testUpdateTag_success() throws WxErrorException {
        // mock 数据
        MpTagDO dbTag = insertTag(ACCOUNT_ID, APP_ID, 100L, "土豆", 3);
        // 准备参数
        MpTagUpdateReqVO reqVO = new MpTagUpdateReqVO();
        reqVO.setId(dbTag.getId());
        reqVO.setName("马铃薯");

        // 调用
        tagService.updateTag(reqVO);
        // 断言：用公众号平台的标签编号更新平台，再更新数据库
        verify(wxUserTagService).tagUpdate(eq(100L), eq("马铃薯"));
        assertEquals("马铃薯", mpTagMapper.selectById(dbTag.getId()).getName());
    }

    @Test
    public void testUpdateTag_wxError() throws WxErrorException {
        // mock 数据
        MpTagDO dbTag = insertTag(ACCOUNT_ID, APP_ID, 100L, "土豆", 3);
        // 准备参数
        MpTagUpdateReqVO reqVO = new MpTagUpdateReqVO();
        reqVO.setId(dbTag.getId());
        reqVO.setName("马铃薯");
        // mock 方法（公众号平台报错）
        when(wxUserTagService.tagUpdate(eq(100L), eq("马铃薯")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(45158).errorMsg("标签名过长").build()));

        // 调用，并断言异常
        assertServiceException(() -> tagService.updateTag(reqVO), TAG_UPDATE_FAIL, "标签名过长");
        // 断言：数据库未更新
        assertEquals("土豆", mpTagMapper.selectById(dbTag.getId()).getName());
    }

    @Test
    public void testDeleteTag_wxError() throws WxErrorException {
        // mock 数据
        MpTagDO dbTag = insertTag(ACCOUNT_ID, APP_ID, 100L, "土豆", 3);
        // mock 方法（公众号平台报错）
        when(wxUserTagService.tagDelete(eq(100L)))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(45058).errorMsg("不能修改 0/1/2 这三个系统默认保留的标签").build()));

        // 调用，并断言异常
        assertServiceException(() -> tagService.deleteTag(dbTag.getId()), TAG_DELETE_FAIL,
                "不能修改 0/1/2 这三个系统默认保留的标签");
        // 断言：标签未被删除
        assertNotNull(mpTagMapper.selectById(dbTag.getId()));
    }

    @Test
    public void testSyncTag_success() throws WxErrorException {
        // mock 数据（当前公众号：标签 100 仍在平台上，标签 101 已在平台上被删除）
        MpTagDO keepTag = insertTag(ACCOUNT_ID, APP_ID, 100L, "旧名字", 1);
        MpTagDO removedTag = insertTag(ACCOUNT_ID, APP_ID, 101L, "平台已删除", 2);
        // mock 数据（其它公众号的标签：标签 102 与平台新增的编号相同，标签 200 不在平台返回的列表里）
        MpTagDO otherSameTag = insertTag(OTHER_ACCOUNT_ID, OTHER_APP_ID, 102L, "其它公众号的同号标签", 5);
        MpTagDO otherTag = insertTag(OTHER_ACCOUNT_ID, OTHER_APP_ID, 200L, "其它公众号的标签", 6);
        // mock 方法（公众号平台的最新标签）
        when(wxUserTagService.tagGet()).thenReturn(Arrays.asList(
                buildWxTag(100L, "新名字", 10), buildWxTag(102L, "平台新增", 20)));

        // 调用
        tagService.syncTag(ACCOUNT_ID);
        // 断言：已有的更新、平台新增的插入、平台已删除的删除
        Map<Long, MpTagDO> tags = convertMap(mpTagMapper.selectListByAccountId(ACCOUNT_ID), MpTagDO::getTagId);
        assertEquals(2, tags.size());
        assertEquals(keepTag.getId(), tags.get(100L).getId());
        assertEquals("新名字", tags.get(100L).getName());
        assertEquals(10, tags.get(100L).getCount());
        assertEquals("平台新增", tags.get(102L).getName());
        assertEquals(20, tags.get(102L).getCount());
        assertEquals(APP_ID, tags.get(102L).getAppId());
        assertNull(mpTagMapper.selectById(removedTag.getId()));
        // 断言：其它公众号的标签既不被更新，也不被删除
        assertEquals("其它公众号的同号标签", mpTagMapper.selectById(otherSameTag.getId()).getName());
        assertEquals(5, mpTagMapper.selectById(otherSameTag.getId()).getCount());
        assertEquals("其它公众号的标签", mpTagMapper.selectById(otherTag.getId()).getName());
    }

    @Test
    public void testGetTagListByAccountId_success() {
        // mock 数据（当前公众号的标签 100、101）
        MpTagDO tag100 = insertTag(ACCOUNT_ID, APP_ID, 100L, "土豆", 1);
        MpTagDO tag101 = insertTag(ACCOUNT_ID, APP_ID, 101L, "番茄", 2);
        // mock 数据（其它公众号的同号标签 100）
        insertTag(OTHER_ACCOUNT_ID, OTHER_APP_ID, 100L, "其它公众号的同号标签", 3);

        // 调用
        List<MpTagDO> list = tagService.getTagListByAccountId(ACCOUNT_ID);
        // 断言：只返回当前公众号的标签，同号标签不串
        Map<Long, MpTagDO> tags = convertMap(list, MpTagDO::getTagId);
        assertEquals(2, list.size());
        assertEquals(tag100.getId(), tags.get(100L).getId());
        assertEquals("土豆", tags.get(100L).getName());
        assertEquals(tag101.getId(), tags.get(101L).getId());
        verify(mpAccountService).getRequiredAccount(eq(ACCOUNT_ID));
    }

    @Test
    public void testGetTagListByAccountId_empty() {
        // mock 数据（只有其它公众号有标签）
        insertTag(OTHER_ACCOUNT_ID, OTHER_APP_ID, 100L, "其它公众号的标签", 3);

        // 调用
        List<MpTagDO> list = tagService.getTagListByAccountId(ACCOUNT_ID);
        // 断言
        assertTrue(list.isEmpty());
    }

    @Test
    public void testGetTagListByAccountId_accountNotExists() {
        // mock 数据（账号不属于当前租户，但库里有它的标签）
        insertTag(OTHER_ACCOUNT_ID, OTHER_APP_ID, 100L, "其它租户的标签", 3);
        // mock 方法（账号校验不通过）
        when(mpAccountService.getRequiredAccount(eq(OTHER_ACCOUNT_ID))).thenThrow(exception(ACCOUNT_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> tagService.getTagListByAccountId(OTHER_ACCOUNT_ID), ACCOUNT_NOT_EXISTS);
    }

    private MpTagDO insertTag(Long accountId, String appId, Long tagId, String name, Integer count) {
        MpTagDO tag = new MpTagDO().setAccountId(accountId).setAppId(appId)
                .setTagId(tagId).setName(name).setCount(count);
        mpTagMapper.insert(tag);
        // 主键是 IdType.INPUT，插入后实体上不一定回填编号，这里按公众号账号 + 标签编号查回来
        return mpTagMapper.selectOne(MpTagDO::getAccountId, accountId, MpTagDO::getTagId, tagId);
    }

    private static WxUserTag buildWxTag(Long id, String name, Integer count) {
        WxUserTag wxTag = new WxUserTag();
        wxTag.setId(id);
        wxTag.setName(name);
        wxTag.setCount(count);
        return wxTag;
    }

}
