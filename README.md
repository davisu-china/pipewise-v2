# PipeWise v2

AI 时代的流程引擎：Agent 是流程里的一个节点，输出结构化结果写回上下文、驱动分支；不确定时自动转人工；每次调用都钉住版本、可评测、可追溯、可计费。

- 产品需求与技术方案：[在线文档](https://davisu-china.github.io/pipewise-v2/) · 仓库内 `index.html`
- 本仓库代码为 v0.1 可运行骨架，覆盖文档中的 M0–M2 主体部分，详见下方「已实现 / 未实现」。

## 目录

```
server/      Java 21 + Spring Boot 3.3 + MyBatis-Plus + PostgreSQL 16
web/         React 18 + TypeScript + Vite + React Flow
scripts/     演示数据与启动脚本
index.html   产品需求文档与技术方案（43 章）
```

## 快速开始

前置：JDK 21、Maven 3.9+、PostgreSQL 16、Node 22。

```bash
# 1) 数据库（只做一次）
sudo -u postgres psql -c "CREATE USER pipewise WITH PASSWORD 'pipewise';"
sudo -u postgres psql -c "CREATE DATABASE pipewise OWNER pipewise;"
sudo -u postgres psql -c "CREATE DATABASE pipewise_test OWNER pipewise;"   # 跑集成测试需要

# 2) 后端（Flyway 自动建表）
cd server
mvn -q -DskipTests package
java -jar target/pipewise-server-0.1.0.jar          # http://127.0.0.1:18081

# 3) 演示数据（另开终端）
python3 scripts/seed.py

# 4) 前端
cd web
npm install --include=dev
npm run dev                                          # http://127.0.0.1:5173
```

打开 <http://127.0.0.1:5173/>，左侧切换功能。当前用户用左下角输入框切换（请求头 `X-User`）。

### 测试

```bash
cd server && mvn test
```

60 个用例：40 个单元测试（签核裁决、出边选择、表达式沙箱、表单引擎、发布校验、AI 结局判定、
评测器、Copilot 模板、Webhook 签名与 SSRF 拦截、知识切分与检索），
以及 20 个集成场景（真实 PostgreSQL，部分经 MockMvc）：审批通过、否决终止、并行分支汇聚、
AI 高风险路由到法务会签、低置信度转 AI 复核、隐藏字段越权提交被丢弃、
评测门禁放行/拦截/豁免、Webhook 签名投递与失败重试、
登录与令牌校验、越权拦截、知识库检索、服务节点调用 HTTP 与等待节点定时触发。

> 集成测试类必须以 `*Test` 结尾，否则 Maven Surefire 不会执行它。

## 已实现

| 能力 | 说明 |
|---|---|
| 执行内核 | 令牌驱动、实例级行锁、作业队列（`SKIP LOCKED` + 租约 + 退避 + 死信）、事故记录 |
| 节点 | start / end / approval / form / assign / exclusive_gateway / parallel_gateway / ai_agent |
| 变量与表达式 | JSONB 变量、变更日志、Aviator 白名单式沙箱 |
| 签核 | ANY / ALL / RACE，并行与串行会签，任务 CAS 提交 |
| AI 节点 | 异步活动通道（事务外调用）、输入/输出映射、置信度阈值、强制复核、失败转人工、调用记录与成本 |
| Agent | 草稿乐观锁、不可变发布版本、测试台、Mock 与 OpenAI 兼容两种模型协议 |
| 表单 | 字段类型、必填与规则联动、子表单行数上限与行级错误、计算字段服务端复算、节点字段权限（隐藏字段不下发） |
| 前端 | 流程设计器（画布、连线、结局、变量）、实例与时间线、任务中心、表单渲染、AI 复核、Agent 工作台、运维页 |
| 评测与门禁 | 评测集、样本、规则评测器（字段匹配 / 包含）、逐样本报告；草稿内容哈希变化后旧评测失效；未过门禁不能发布，管理员可留痕豁免 |
| 流程 Copilot | 自然语言生成流程草稿，自动校验并在 mock 模式下用模板兜底；产物永远是草稿 |
| 签核动作 | 转交、加签（会话预期人数 +1）、退回发起人（轮次 +1、在途任务取消） |
| 事件总线 | 领域事件写发件箱；Webhook 至少一次投递、HMAC 签名、退避、死信、SSRF 防护；可选 RocketMQ 生产者（`pipewise.mq.enabled`） |
| 登录与权限 | PBKDF2 口令、HMAC 无状态令牌、认证过滤器；按前缀的写权限校验（ADMIN / DESIGNER / APPROVER） |
| 知识检索 | 知识库、文档、段落切分、bigram 关键词召回；Agent 绑定后检索片段进入提示词，检索测试页可查看命中 |
| 定时与服务节点 | `wait` 节点用作业的 `available_at` 做定时；`service` 节点调用 HTTP，输出按映射写回上下文 |
| 部署 | `deploy/deploy.sh`：systemd 两个服务 + 独立 Caddy（:8088，Basic Auth），不动系统 Caddy |
| 文档 | 43 章的 PRD + 技术方案 |

## 未实现（v0.2 计划）

- 向量检索与引用回链：知识检索目前是关键词召回（bigram），没有嵌入模型与 pgvector
- RocketMQ 只通过了编译与设计接入，本机没有 broker，未做运行时验证
- 任务超时策略、实例挂起/恢复、事故的界面处置按钮（有 API 语义，UI 未做）
- 组织架构同步与部门/上级解析器；表单独立版本表与移动端布局配置
- 评测只有规则评测器，没有 LLM-as-judge 与线上采样

## 实现说明（与文档的差异）

1. **单模块**：文档写的是 `pw-api / pw-engine / pw-ai / pw-form` 多模块，为了尽早可运行先做一个 Spring Boot 模块，包结构按模块划分，后续可拆。
2. **没有 `wf_activity` 表**：活动的状态由 `wf_job` + `ai_agent_run` 承载，`current_attempt` 栅栏简化为「作业状态 + 节点等待状态」双检查。
3. **并行汇聚**：分支令牌到达时在引擎入口拦截，不建汇聚节点实例；作用域表 `wf_join_scope` 记录到达数。
4. **AI 重试**：活动通道失败按作业重试，耗尽后直接以 `failed` 结局进入复核，没有做总截止时间与备用模型切换。
5. **表单**：权限矩阵按节点配置里的 `permissions` 生效，尚未拆成独立的表单版本表。

## 部署

```bash
sudo bash deploy/deploy.sh
```

安装两个 systemd 服务：`pipewise`（API + Worker，:18081）与 `pipewise-web`（独立 Caddy，:8088，
Basic Auth + 前端静态资源 + `/api` 反代）。不修改系统 Caddy；访问凭据在部署时输出，可用
`caddy hash-password` 重新生成。公网访问需要在云安全组放行 8088（当前只在本机可达）。

登录账号（首次启动自动创建）：`admin / admin123`、`designer / designer123`、`approver / approver123`。
生产部署请通过 `pipewise.auth.secret` 与数据库里的口令自行更换。

## 配置

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `PW_DB_URL` | `jdbc:postgresql://127.0.0.1:5432/pipewise` | 数据库 |
| `PW_DB_USER` / `PW_DB_PASSWORD` | `pipewise` / `pipewise` | 数据库账号 |
| `PW_AI_PROVIDER` | `mock` | `mock` 或 `openai-compatible` |
| `PW_AI_BASE_URL` | 空 | 兼容接口地址，如 `https://api.example.com/v1` |
| `PW_AI_API_KEY` | 空 | 模型密钥（不要提交到仓库） |
| `PW_AI_MODEL` | `mock-large` | 默认模型 |
| `PW_WORKER_ENABLED` | `true` | 关闭后只处理 HTTP，不跑 Worker |
