# AI 知识库增强组件

知识库的两个可选组件，默认不启动，也不随 `script/docker-compose/docker-compose.yml` 启动：

- **docling-serve**：独立的文档解析服务，知识库“解析引擎”选 Docling 时使用（版式、表格、扫描页 OCR、图片）；
- **Elasticsearch**：知识库的全文检索、混合检索。

两者互不依赖，可以只启动其中一个。

## 启动

```bash
cd ruoyi-vue-pro/script/ai-knowledge
# 全部启动
docker compose up -d
# 只启动 Docling
docker compose up -d docling-serve
# 查看健康状态：STATUS 为 healthy 后再使用；Docling 首次启动需要下载模型，约 1-3 分钟
docker compose ps
```

停止：`docker compose down`；同时删除 Elasticsearch 数据：`docker compose down -v`。

## 端口

| 服务 | 本机地址 | 说明 |
| --- | --- | --- |
| docling-serve | `http://127.0.0.1:5001` | 只绑定回环地址，`DOCLING_PORT` 可改 |
| Elasticsearch | `http://127.0.0.1:9200` | 只绑定回环地址，`ELASTICSEARCH_PORT` 可改 |

## 环境变量

在本目录新建 `.env` 或执行前 `export`：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `DOCLING_SERVE_VERSION` | `latest` | docling-serve 镜像版本；生产请固定版本 |
| `DOCLING_API_KEY` | 空 | docling-serve 的 API Key；为空不鉴权。芋道读取同名环境变量，两边取同一个值 |
| `DOCLING_MAX_DOCUMENT_TIMEOUT` | `600` | 单文档最长处理秒数，应不小于芋道的 `docling.timeout`（默认 5 分钟） |
| `DOCLING_WORKERS` | `3` | 处理线程数；芋道的 `docling.concurrency` 不宜超过它 |
| `ELASTICSEARCH_VERSION` | `8.5.3` | Elasticsearch 镜像版本 |

## 芋道配置

在 `yudao-server` 的 `application-local.yaml`（或环境变量）中打开，其它项见 `application.yaml` 的 `yudao.ai1.knowledge` 段：

```yaml
yudao:
  ai:
    knowledge:
      docling:
        enabled: true
        url: http://127.0.0.1:5001
      elasticsearch:
        enabled: true
        uris: http://127.0.0.1:9200
```

Docling、Elasticsearch 地址属于部署配置，可以是内网地址，芋道直接访问，不需要额外配置白名单。

yudao-server 也运行在 Docker 中时，把地址改为宿主机地址（例如 macOS / Windows 的 `http://host.docker.internal:5001`），或让两边加入同一个 Docker 网络后使用服务名（`http://docling-serve:5001`、`http://elasticsearch:9200`）。

## 验证

```bash
# Docling：健康检查返回 HTTP 200
curl -fsS -o /dev/null -w "%{http_code}\n" http://127.0.0.1:5001/health
# Docling：转换一个文件（开启 API Key 时加 -H "X-Api-Key: $DOCLING_API_KEY"）
curl -fsS -X POST http://127.0.0.1:5001/v1/convert/file -F "files=@/path/to/sample.pdf" | head -c 500
# Elasticsearch：status 为 green 或 yellow
curl -fsS http://127.0.0.1:9200/_cluster/health
```

芋道侧：在「知识库配置」新建知识库，“解析引擎”选择 Docling 并上传 PDF，文档处理完成后在文档预览中查看 Markdown、解析摘要；检索模式选择全文或混合时，召回测试能返回结果。

## 中文分词

示例镜像不包含 analysis-ik 插件，芋道在 `analyzer: AUTO` 时自动退回 standard 分词（中文按字切分）。需要中文分词时，用自带 analysis-ik 的 Elasticsearch 镜像替换 `docker-compose.yml` 中的 image，并保持 `analyzer: AUTO`。
