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

39 个用例：33 个单元测试（签核裁决、出边选择、表达式沙箱、表单引擎、发布校验、AI 结局判定），
以及 6 个连真实 PostgreSQL 的集成场景：审批通过、否决终止、并行分支汇聚、
AI 高风险路由到法务会签、低置信度转 AI 复核、隐藏字段越权提交被丢弃。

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
| 文档 | 43 章的 PRD + 技术方案 |

## 未实现（v0.2 计划）

- 评测集 / 评测运行 / 发布门禁（文档 12 章）；Agent 版本目前可直接发布
- 消息总线：发件箱 → RocketMQ 中继、Webhook（32 章）
- 知识检索（13 章）、流程 Copilot（14 章）、服务节点与定时器（P1）
- 签核的加签 / 转交 / 退回 / 撤回；审批人解析只支持 `initiator`、`user:`、`role:`、`expr:`
- 用户与权限矩阵：目前用 `X-User` 头模拟，没有真实鉴权
- 表单设计器 UI：表单通过节点配置的 JSON 定义，前端只做渲染
- 并行网关：引擎与校验已实现，未写自动化用例与演示流程

## 实现说明（与文档的差异）

1. **单模块**：文档写的是 `pw-api / pw-engine / pw-ai / pw-form` 多模块，为了尽早可运行先做一个 Spring Boot 模块，包结构按模块划分，后续可拆。
2. **没有 `wf_activity` 表**：活动的状态由 `wf_job` + `ai_agent_run` 承载，`current_attempt` 栅栏简化为「作业状态 + 节点等待状态」双检查。
3. **并行汇聚**：分支令牌到达时在引擎入口拦截，不建汇聚节点实例；作用域表 `wf_join_scope` 记录到达数。
4. **AI 重试**：活动通道失败按作业重试，耗尽后直接以 `failed` 结局进入复核，没有做总截止时间与备用模型切换。
5. **表单**：权限矩阵按节点配置里的 `permissions` 生效，尚未拆成独立的表单版本表。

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
