package cn.iocoder.yudao.module.promotion.service.article;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.promotion.controller.admin.article.vo.article.ArticlePageReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.article.vo.article.ArticleSaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.article.ArticleCategoryDO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.article.ArticleDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.article.ArticleMapper;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.annotation.Resource;

import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomCommonStatus;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.ARTICLE_CATEGORY_IS_DISABLE;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.ARTICLE_CATEGORY_NOT_EXISTS;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.ARTICLE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link ArticleServiceImpl} 的单元测试类
 *
 * @author HUIHUI
 */
@Import(ArticleServiceImpl.class)
public class ArticleServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ArticleServiceImpl articleService;

    @Resource
    private ArticleMapper articleMapper;

    @MockitoBean
    private ArticleCategoryService articleCategoryService;

    @Test
    public void testCreateArticle_success() {
        // 准备参数
        ArticleSaveReqVO reqVO = randomPojo(ArticleSaveReqVO.class, o -> o.setId(Long.MAX_VALUE)); // 创建时传入的编号应被忽略
        reqVO.setStatus(randomCommonStatus());
        // mock 方法（文章分类存在）
        when(articleCategoryService.getArticleCategory(eq(reqVO.getCategoryId())))
                .thenReturn(randomPojo(ArticleCategoryDO.class, o -> {
                    o.setId(reqVO.getCategoryId());
                    o.setStatus(CommonStatusEnum.ENABLE.getStatus());
                }));

        // 调用
        Long articleId = articleService.createArticle(reqVO);
        // 断言
        assertNotNull(articleId);
        assertNotEquals(reqVO.getId(), articleId);
        // 校验记录的属性是否正确
        ArticleDO article = articleMapper.selectById(articleId);
        assertPojoEquals(reqVO, article, "id");
        assertEquals(0, article.getBrowseCount());
    }

    @Test
    public void testCreateArticle_categoryNotExists() {
        // 准备参数
        ArticleSaveReqVO reqVO = randomPojo(ArticleSaveReqVO.class);
        reqVO.setStatus(randomCommonStatus());
        // mock 方法（文章分类不存在）
        when(articleCategoryService.getArticleCategory(eq(reqVO.getCategoryId()))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> articleService.createArticle(reqVO), ARTICLE_CATEGORY_NOT_EXISTS);
        // 断言：未新增文章
        assertEquals(0, articleMapper.selectCount());
    }

    @Test
    public void testCreateArticle_categoryDisabled() {
        // 准备参数
        ArticleSaveReqVO reqVO = randomPojo(ArticleSaveReqVO.class);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        // mock 方法（文章分类已停用）
        when(articleCategoryService.getArticleCategory(eq(reqVO.getCategoryId())))
                .thenReturn(randomPojo(ArticleCategoryDO.class, o -> {
                    o.setId(reqVO.getCategoryId());
                    o.setStatus(CommonStatusEnum.DISABLE.getStatus());
                }));

        // 调用，并断言异常
        assertServiceException(() -> articleService.createArticle(reqVO), ARTICLE_CATEGORY_IS_DISABLE);
        // 断言：未新增文章
        assertEquals(0, articleMapper.selectCount());
    }

    @Test
    public void testUpdateArticle_success() {
        // mock 数据
        ArticleDO dbArticle = randomPojo(ArticleDO.class);
        articleMapper.insert(dbArticle);// @Sql: 先插入出一条存在的数据
        // 准备参数
        ArticleSaveReqVO reqVO = randomPojo(ArticleSaveReqVO.class, o -> {
            o.setStatus(randomCommonStatus());
            o.setId(dbArticle.getId()); // 设置更新的 ID
        });
        // mock 方法（文章分类存在）
        when(articleCategoryService.getArticleCategory(eq(reqVO.getCategoryId())))
                .thenReturn(randomPojo(ArticleCategoryDO.class, o -> {
                    o.setId(reqVO.getCategoryId());
                    o.setStatus(CommonStatusEnum.ENABLE.getStatus());
                }));

        // 调用
        articleService.updateArticle(reqVO);
        // 断言：校验是否更新正确
        ArticleDO article = articleMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, article);
    }

    @Test
    public void testUpdateArticle_notExists() {
        // 准备参数
        ArticleSaveReqVO reqVO = randomPojo(ArticleSaveReqVO.class);
        reqVO.setStatus(randomCommonStatus());

        // 调用，并断言异常
        assertServiceException(() -> articleService.updateArticle(reqVO), ARTICLE_NOT_EXISTS);
    }

    @Test
    public void testUpdateArticle_categoryNotExists() {
        // mock 数据
        ArticleDO dbArticle = randomPojo(ArticleDO.class);
        articleMapper.insert(dbArticle);
        // 准备参数
        ArticleSaveReqVO reqVO = randomPojo(ArticleSaveReqVO.class, o -> o.setId(dbArticle.getId()));
        reqVO.setStatus(randomCommonStatus());
        // mock 方法（文章分类不存在）
        when(articleCategoryService.getArticleCategory(eq(reqVO.getCategoryId()))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> articleService.updateArticle(reqVO), ARTICLE_CATEGORY_NOT_EXISTS);
        // 断言：原文章未被更改
        assertPojoEquals(dbArticle, articleMapper.selectById(dbArticle.getId()));
    }

    @Test
    public void testUpdateArticle_categoryDisabled() {
        // mock 数据
        ArticleDO dbArticle = randomPojo(ArticleDO.class);
        articleMapper.insert(dbArticle);
        // 准备参数
        ArticleSaveReqVO reqVO = randomPojo(ArticleSaveReqVO.class, o -> {
            o.setId(dbArticle.getId());
            o.setCategoryId(dbArticle.getCategoryId()); // 分类未变化，也不允许引用停用分类
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        // mock 方法（文章分类已停用）
        when(articleCategoryService.getArticleCategory(eq(reqVO.getCategoryId())))
                .thenReturn(randomPojo(ArticleCategoryDO.class, o -> {
                    o.setId(reqVO.getCategoryId());
                    o.setStatus(CommonStatusEnum.DISABLE.getStatus());
                }));

        // 调用，并断言异常
        assertServiceException(() -> articleService.updateArticle(reqVO), ARTICLE_CATEGORY_IS_DISABLE);
        // 断言：原文章未被更改
        assertPojoEquals(dbArticle, articleMapper.selectById(dbArticle.getId()));
    }

    @Test
    public void testDeleteArticle_success() {
        // mock 数据
        ArticleDO dbArticle = randomPojo(ArticleDO.class);
        articleMapper.insert(dbArticle);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbArticle.getId();

        // 调用
        articleService.deleteArticle(id);
        // 断言：校验数据不存在了
        assertNull(articleMapper.selectById(id));
    }

    @Test
    public void testDeleteArticle_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> articleService.deleteArticle(id), ARTICLE_NOT_EXISTS);
    }

    @Test
    public void testGetArticlePage() {
        // mock 数据
        ArticleDO dbArticle = randomPojo(ArticleDO.class, o -> { // 等会查询到
            o.setCategoryId(1L);
            o.setTitle("芋道文章");
            o.setAuthor("芋艿");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setSpuId(10L);
            o.setRecommendHot(true);
            o.setRecommendBanner(false);
            o.setCreateTime(buildTime(2023, 2, 10));
        });
        articleMapper.insert(dbArticle);
        // 测试 categoryId 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setCategoryId(2L)));
        // 测试 title 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setTitle("土豆文章")));
        // 测试 author 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setAuthor("土豆")));
        // 测试 status 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 测试 spuId 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setSpuId(20L)));
        // 测试 recommendHot 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setRecommendHot(false)));
        // 测试 recommendBanner 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setRecommendBanner(true)));
        // 测试 createTime 不匹配
        articleMapper.insert(cloneIgnoreId(dbArticle, o -> o.setCreateTime(buildTime(2023, 3, 10))));
        // 准备参数
        ArticlePageReqVO reqVO = new ArticlePageReqVO();
        reqVO.setCategoryId(1L);
        reqVO.setTitle("芋道文章");
        reqVO.setAuthor("芋艿");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setSpuId(10L);
        reqVO.setRecommendHot(true);
        reqVO.setRecommendBanner(false);
        reqVO.setCreateTime(buildBetweenTime(2023, 2, 1, 2023, 2, 28));

        // 调用
        PageResult<ArticleDO> pageResult = articleService.getArticlePage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbArticle, pageResult.getList().get(0));
    }

}
