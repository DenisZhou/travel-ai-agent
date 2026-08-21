# 旅迹 AI

旅迹 AI 是基于 Spring AI 构建的多智能体旅行规划系统，通过分层智能体、Java 工作流、ReAct、Tool Calling 与 MCP，实现需求收集、实时信息查询、个性化行程规划和 PDF 生成，并支持 SSE 实时反馈及 PostgreSQL 会话持久化。

## 核心能力

- **分层智能体：** 由 `OrchestratorAgent`、`RequirementAgent` 和 `TravelPlannerAgent` 分别负责意图路由、需求收集与行程规划。
- **确定性工作流：** 使用 Java 状态机约束需求修改、用户确认和规划启动，避免模型直接控制关键业务状态。
- **Human-in-the-Loop：** 收集目的地、日期、预算、偏好等信息后生成确认摘要，只有用户明确确认才进入规划阶段。
- **ReAct 与工具调用：** 集成联网搜索、网页抓取、资源下载、文件处理和 PDF 生成，并通过工具白名单隔离高风险能力。
- **MCP 集成：** 主应用以 Stdio MCP Client 接入高德地图；仓库同时包含一个可独立运行的图片搜索 MCP Server 示例。
- **RAG 知识库：** 支持文档加载、元信息增强、查询重写、多查询扩展和向量检索。
- **实时与持久化：** 通过 `SseEmitter + CompletableFuture` 推送执行进度，使用 PostgreSQL 和 Flyway 保存会话、需求及任务阶段。

## 系统架构

```text
Vue 3 前端
    │ HTTP / SSE
    ▼
TravelWorkflowEngine
    ├── OrchestratorAgent ── 意图识别与路由
    ├── RequirementAgent  ── 需求提取、追问与确认
    └── TravelPlannerAgent ── ReAct 工具循环与方案生成
            ├── 本地 Spring AI Tools
            └── 高德地图 MCP Server
    │
    ├── PostgreSQL：会话、需求、消息与阶段
    └── RAG：旅行知识文档与向量检索
```

## 技术栈

- Java 21、Spring Boot 3.4、Spring AI 1.0
- 通义千问、Ollama
- Spring AI Tool Calling、MCP、RAG、ChatMemory、Advisor
- PostgreSQL、Flyway、PGVector（可选）
- Vue 3、Vite、Axios、Nginx
- Docker、Docker Compose

## 项目结构

```text
├── src/main/java/.../agent          # 智能体与 ReAct 执行框架
├── src/main/java/.../travel         # 旅行工作流、状态与持久化
├── src/main/java/.../tools          # 本地工具
├── src/main/java/.../rag            # RAG 处理链路
├── src/main/resources/document      # 旅行知识库文档
├── yu-ai-agent-frontend             # Vue 前端
├── yu-image-search-mcp-server       # 独立图片搜索 MCP Server 示例
├── Dockerfile                       # 后端镜像
└── compose.yml                      # 前端、后端与 PostgreSQL 编排
```

## Docker 部署

### 1. 配置环境变量

```bash
cp .env.example .env
```

填写 `.env`：

```dotenv
POSTGRES_PASSWORD=数据库密码
DASHSCOPE_API_KEY=通义千问APIKey
AMAP_MAPS_API_KEY=高德地图APIKey
SEARCHAPI_KEY=SearchApi.io密钥，可留空
PEXELS_API_KEY=Pexels密钥，仅图片MCP服务需要
```

不要将 `.env` 提交到版本库。

### 2. 构建并启动

```bash
docker compose up -d --build
```

默认只在服务器本机暴露前端：

```text
http://127.0.0.1:8080
```

生产环境建议使用宿主机 Nginx 将子域名反向代理到该地址，并保留以下 SSE 配置：

```nginx
proxy_http_version 1.1;
proxy_set_header Connection "";
proxy_buffering off;
proxy_cache off;
proxy_read_timeout 600s;
```

### 3. 检查状态

```bash
docker compose ps
docker compose logs -f backend
```

接口文档：

```text
http://127.0.0.1:8080/api/swagger-ui.html
```

## 本地开发

后端要求 Java 21 和 PostgreSQL，前端要求 Node.js 20。

```bash
# 后端
./mvnw spring-boot:run

# 前端
cd yu-ai-agent-frontend
npm ci
npm run dev
```

本地启动前请配置 `DASHSCOPE_API_KEY`、`AMAP_MAPS_API_KEY`、`POSTGRES_URL`、`POSTGRES_USER` 和 `POSTGRES_PASSWORD`。

## 说明与致谢

本项目在 [liyupi/yu-ai-agent](https://github.com/liyupi/yu-ai-agent) 教学项目基础上进行扩展和重构，新增旅行需求状态机、分层智能体编排、会话持久化、异常恢复及部署配置。感谢原作者提供的项目基础与学习资料。
