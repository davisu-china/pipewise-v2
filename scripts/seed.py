#!/usr/bin/env python3
"""演示数据：一条合同预审（AI + 网关 + 审批）、一条请假、一条报销（表单权限）。"""
import json
import urllib.request

BASE = "http://127.0.0.1:18081/api/v2"
TOKEN = ""


def login():
    global TOKEN
    req = urllib.request.Request(BASE + "/auth/login",
                                 data=json.dumps({"username": "admin", "password": "admin123"}).encode(),
                                 method="POST", headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req) as resp:
        TOKEN = json.loads(resp.read())["data"]["token"]
    print("登录成功")


def call(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    headers = {"Content-Type": "application/json"}
    if TOKEN:
        headers["Authorization"] = "Bearer " + TOKEN
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req) as resp:
            payload = json.loads(resp.read())
            if not payload.get("success"):
                print("ERR", path, payload)
            return payload.get("data")
    except urllib.error.HTTPError as e:
        print("HTTP", e.code, path, e.read().decode()[:300])
        return None


login()

# 知识库：合同付款与违约条款
kb = call("POST", "/kb", {"key": "contract_policy", "name": "合同管理办法"})
if kb:
    call("POST", "/kb/contract_policy/documents", {
        "title": "合同管理办法（2026 版）",
        "content": "第五条 付款条款。单笔合同金额超过 50 万元的，付款周期不得超过 90 日；确需延长的，应经法务与财务负责人会签。\n\n"
                   "第六条 违约责任。违约金比例一般不超过合同总额的 20%，超过的应提交法务复核。\n\n"
                   "第七条 争议解决。争议管辖地应优先约定为企业所在地法院。"
    })

agent_spec = {
    "systemPrompt": "你是一名企业法务助理，只依据给定材料判断合同风险，不决定是否签署。",
    "userTemplate": "请评估以下合同的风险。金额：{{amount}}",
    "modelPolicy": {"primary": "mock-large", "temperature": 0, "maxOutputTokens": 800},
    "confidence": {"strategy": "self_report", "suggestedThreshold": 0.7},
    "pricing": {"inputPerMillion": 8, "outputPerMillion": 24},
    "knowledge": {"kbKey": "contract_policy", "topK": 2},
}

call("POST", "/agents", {"key": "risk", "name": "合同风险评估", "type": "assess",
                         "description": "AI 时代的流程引擎演示用 Agent", "spec": agent_spec})
# 先跑评测再过门禁发布
dataset = call("POST", "/agents/risk/datasets", {"name": "合同风险 · 冒烟样本"})
for amount, level in ((100, "low"), (600000, "high"), (5000, "low")):
    call("POST", f"/datasets/{dataset['id']}/cases",
         {"input": {"amount": amount}, "expected": {"riskLevel": level}})
run = call("POST", "/agents/risk/eval-runs", {"datasetId": dataset["id"]})
print("eval gate:", run["gateResult"])
call("POST", "/agents/risk/publish", {})

contract = {
    "schemaVersion": "2", "key": "contract", "name": "合同预审",
    "settings": {"maxSteps": 500, "maxNodeActivations": 20},
    "variables": [
        {"name": "amount", "type": "number", "required": True},
        {"name": "counterparty", "type": "string"},
        {"name": "risk", "type": "object"},
    ],
    "nodes": [
        {"id": "start", "type": "start", "name": "发起"},
        {"id": "ai", "type": "ai_agent", "name": "AI 风险评估",
         "config": {"agentKey": "risk", "agentVersion": 1, "confidenceThreshold": 0.7,
                    "inputMapping": {"amount": "ctx.amount"},
                    "outputMapping": {"risk": "output"}}},
        {"id": "gw", "type": "exclusive_gateway", "name": "按风险分流"},
        {"id": "legal", "type": "approval", "name": "法务与业务并签",
         "config": {"assignees": ["role:legal", "initiator"], "signMode": "ALL",
                    "rejectStrategy": "to_start"}},
        {"id": "end", "type": "end", "name": "结束"},
    ],
    "edges": [
        {"id": "e1", "from": "start", "to": "ai"},
        {"id": "e2", "from": "ai", "to": "gw", "on": "ok"},
        {"id": "e3", "from": "gw", "to": "legal", "order": 1,
         "condition": "ctx.risk.riskLevel == 'high' || ctx.amount > 500000"},
        {"id": "e4", "from": "gw", "to": "end", "isDefault": True},
        {"id": "e5", "from": "legal", "to": "end", "on": "approve"},
    ],
}

leave = {
    "schemaVersion": "2", "key": "leave", "name": "请假申请",
    "variables": [{"name": "days", "type": "number", "required": True},
                  {"name": "reason", "type": "string"}],
    "nodes": [
        {"id": "start", "type": "start", "name": "发起"},
        {"id": "mgr", "type": "approval", "name": "主管审批",
         "config": {"assignees": ["initiator"], "signMode": "ANY"}},
        {"id": "end", "type": "end", "name": "结束"},
    ],
    "edges": [{"id": "e1", "from": "start", "to": "mgr"},
              {"id": "e2", "from": "mgr", "to": "end", "on": "approve"}],
}

expense = {
    "schemaVersion": "2", "key": "expense", "name": "费用报销",
    "variables": [{"name": "amount", "type": "number"}, {"name": "items", "type": "array"},
                  {"name": "tax", "type": "number"}, {"name": "bankAccount", "type": "string"}],
    "nodes": [
        {"id": "start", "type": "start", "name": "发起"},
        {"id": "fill", "type": "form", "name": "填写报销单",
         "config": {"assignees": ["initiator"], "form": {
             "fields": [
                 {"key": "amount", "type": "money", "label": "金额", "required": True},
                 {"key": "bankAccount", "type": "text", "label": "银行账号"},
                 {"key": "items", "type": "subform", "label": "明细", "maxRows": 200,
                  "columns": [{"key": "name", "type": "text", "label": "项目", "required": True},
                              {"key": "amount", "type": "money", "label": "金额"}]},
                 {"key": "tax", "type": "computed", "label": "税额", "expr": "data.amount * 0.06"},
             ],
             "rules": [{"target": "bankAccount", "when": "data.amount > 1000",
                        "do": {"required": True}}],
             "permissions": {"bankAccount": "HIDDEN"}}}},
        {"id": "mgr", "type": "approval", "name": "主管审批",
         "config": {"assignees": ["initiator"], "signMode": "ANY"}},
        {"id": "end", "type": "end", "name": "结束"},
    ],
    "edges": [{"id": "e1", "from": "start", "to": "fill"},
              {"id": "e2", "from": "fill", "to": "mgr"},
              {"id": "e3", "from": "mgr", "to": "end", "on": "approve"}],
}

for flow in (contract, leave, expense):
    call("PUT", f"/definitions/{flow['key']}/draft",
         {"name": flow["name"], "description": "", "schema": flow, "draftRev": 0})
    print("publish", flow["key"], call("POST", f"/definitions/{flow['key']}/publish", {}))

high = call("POST", "/instances", {"definitionKey": "contract", "businessKey": "HT-2026-001",
                                   "title": "服务器采购合同 · 甲方案",
                                   "variables": {"amount": 600000, "counterparty": "ACME 有限公司"}})
low = call("POST", "/instances", {"definitionKey": "contract", "businessKey": "HT-2026-002",
                                  "title": "软件维护合同 · 乙方",
                                  "variables": {"amount": 20000, "counterparty": "示例科技"}})
leave_inst = call("POST", "/instances", {"definitionKey": "leave", "businessKey": "QJ-001",
                                         "title": "张三 · 年假 3 天", "variables": {"days": 3, "reason": "陪家人"}})
exp_inst = call("POST", "/instances", {"definitionKey": "expense", "businessKey": "BX-001",
                                       "title": "李四 · 差旅报销", "variables": {}})

print("instances:", [i["id"] if i else None for i in (high, low, leave_inst, exp_inst)])
