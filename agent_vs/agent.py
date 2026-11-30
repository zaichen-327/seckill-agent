from dotenv import load_dotenv
load_dotenv()
from opentelemetry import trace
from opentelemetry.sdk.trace import TracerProvider
from opentelemetry.sdk.trace.export import SimpleSpanProcessor, ConsoleSpanExporter
from opentelemetry.sdk.resources import Resource

trace.set_tracer_provider(TracerProvider(resource=Resource.create({"service.name": "seckill-agent"})))
trace.get_tracer_provider().add_span_processor(SimpleSpanProcessor(ConsoleSpanExporter()))
tracer = trace.get_tracer("seckill-agent")

import json
import os

from openai import OpenAI

from tools import login, get_metrics, get_business_metrics, get_activities, get_orders, publish_activity

DEEPSEEK_API_KEY = os.environ.get("DEEPSEEK_API_KEY")
if not DEEPSEEK_API_KEY:
    raise Exception("请先设置环境变量 DEEPSEEK_API_KEY")

client = OpenAI(api_key=DEEPSEEK_API_KEY, base_url="https://api.deepseek.com/v1")

SYSTEM_PROMPT = """你是一个电商秒杀系统的运维助手，回答运营人员关于秒杀活动的问题。
你可以使用工具查询真实数据，遇到没有的可以说没查到，绝对不要编造数字。
如果问题需要写操作（发布活动），必须先向用户确认，得到同意后再调用工具。
测试环境说明：活动 3（MacBook Pro，已售罄）是测试用的种子活动，人为设成已售罄（availableStock=0），
没有订单，也没有 Redis 缓存。看到它不要当成故障，也不要发布预热它。对账时把它排除在外，只看活动 1、2。
redisStock 为 null 的判断顺序：先看 redis.up（false→Redis 连通性问题）；
再看是不是所有活动都是 null（是→都没预热/没发布，或 key 拼写错误）；
单个 null 先查订单数再下结论：有订单且库存扣到 0→可能是售罄后 key 被删；
订单是 0→活动未预热（没发布过）。不许凭名字和 availableStock=0 就断定“确实卖完了”；
库存 key 没设 TTL，不会过期。
在查卖出去的订单数时，要调用工具找dbOrderCount的值，而不是自己去数订单数。
业务指标要用 get_business_metrics 查：GMV = 秒杀价 × 已支付/已完成订单数；
支付率 = 已支付/已完成 / 创建订单数；售罄率 = sold / total；
取消率 = 已取消 / 创建订单数；退款率 = 已退款 /（已支付/已完成 + 已退款）。
"""

TOOLS = [
    {
        "type": "function",
        "function": {
            "name": "get_metrics",
            "description": "查询秒杀系统的运维指标：每个活动的库存、订单数、状态，以及消息队列深度和 Redis 状态。",
            "parameters": {"type": "object", "properties": {}},
        },
    },
    {
        "type": "function",
        "function": {
            "name": "get_business_metrics",
            "description": "查询整体和按活动的业务指标：GMV、支付率、售罄率、取消率、退款率、库存、待处理对账差异数。",
            "parameters": {"type": "object", "properties": {}},
        },
    },
    {
        "type": "function",
        "function": {
            "name": "get_activities",
            "description": "查询所有秒杀活动的列表：名称、价格、库存、时间窗、状态。",
            "parameters": {"type": "object", "properties": {}},
        },
    },
    {
        "type": "function",
        "function": {
            "name": "get_orders",
            "description": "查询最近的秒杀订单，可按活动过滤。",
            "parameters": {
                "type": "object",
                "properties": {
                    "activity_id": {"type": "integer", "description": "活动 id，不传就是查全部活动的订单"},
                    "limit": {"type": "integer", "description": "最多返回几条，默认 20"},
                },
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "publish_activity",
            "description": "发布预热一个秒杀活动，把库存写进 Redis。写操作，调用前必须先向用户确认。",
            "parameters": {
                "type": "object",
                "properties": {
                    "activity_id": {"type": "integer", "description": "要发布的活动 id"},
                },
                "required": ["activity_id"],
            },
        },
    },
]


def run_agent(question, token, messages):
    def call_tool(name, args):
        if name == "get_metrics":
            return get_metrics(token)
        if name == "get_business_metrics":
            return get_business_metrics(token)
        if name == "get_activities":
            return get_activities(token)
        if name == "get_orders":
            return get_orders(token, activity_id=args.get("activity_id"), limit=args.get("limit", 20))
        if name == "publish_activity":
            activity_id = args["activity_id"]
            confirm = input(f"我准备发布活动 {activity_id}，确认吗？(y/n)：")
            if confirm.lower() != "y":
                return "用户取消了发布"
            return publish_activity(token, activity_id)
        return "未知工具：" + name

    messages.append({"role": "user", "content": question})
        
    for step in range(5):
        with tracer.start_as_current_span("llm.call") as span:
            resp = client.chat.completions.create(
                model="deepseek-chat",
                messages=messages,
                tools=TOOLS,
            )
            if resp.usage:
                span.set_attribute("llm.usage.prompt_tokens", resp.usage.prompt_tokens)
                span.set_attribute("llm.usage.completion_tokens", resp.usage.completion_tokens)
                span.set_attribute("llm.usage.total_tokens", resp.usage.total_tokens)
        msg = resp.choices[0].message
        messages.append(msg)

        if not msg.tool_calls:
            print("Agent 回答：", msg.content)
            return msg.content

        for tool_call in msg.tool_calls:
            name = tool_call.function.name
            args = json.loads(tool_call.function.arguments)
            print(f"调用工具：{name}，参数：{args}")
            with tracer.start_as_current_span(f"tool.call.{name}") as span:
                try:
                    result = call_tool(name, args)
                except Exception as e:
                    result = f"工具 {name} 调用失败：{e}"
                    span.set_attribute("error", True)
            messages.append({
                "role": "tool",
                "tool_call_id": tool_call.id,
                "content": json.dumps(result, ensure_ascii=False),
            })

    print("Agent 回答：步数用完了，还没得出答案")
    return "步数用完了，还没得出答案"


if __name__ == "__main__":
    username = input("用户名：")
    password = input("密码：")
    token = login(username, password)
    print("登录成功")
    messages = [
        {"role": "system", "content": SYSTEM_PROMPT},
    ]
    while True:
        question = input("提问 Agent：")
        if question.strip()=="/exit":
            print("谢谢使用，下次见！")
            break
        if not question.strip():
            continue
        with tracer.start_as_current_span("agent.run") as span:
            span.set_attribute("agent.question", question)
            run_agent(question, token, messages)
