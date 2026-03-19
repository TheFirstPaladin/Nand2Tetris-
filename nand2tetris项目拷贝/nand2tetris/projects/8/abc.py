# 加载模型和分词器
from transformers import AutoTokenizer, AutoModelForCausalLM

model_path = "C:\\Users\\lord\\.ollama\\models\\manifests\\registry.ollama.ai\\library\\qwen"  # 你下载的模型文件夹路径
tokenizer = AutoTokenizer.from_pretrained(model_path)
model = AutoModelForCausalLM.from_pretrained(
    model_path,
    device_map="cpu",  # 强制用CPU跑（你的核显没用）
    load_in_4bit=True  # 开启INT4量化，进一步降低内存占用
)

# 提问测试（纯中文）
prompt = "用中文介绍一下你自己"
inputs = tokenizer(prompt, return_tensors="pt")
outputs = model.generate(**inputs, max_new_tokens=200)
print(tokenizer.decode(outputs[0], skip_special_tokens=True))